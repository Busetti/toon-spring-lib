package io.github.toon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.BigIntegerNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ToonParser {
    private final String input;
    private final int length;
    private int index;

    ToonParser(String input) {
        this.input = input == null ? "" : input;
        this.length = this.input.length();
    }

    JsonNode parse() {
        skipWhitespace();
        JsonNode value;
        if (startsWith("@{")) {
            expect('@');
            Map<String, String> aliases = readDictionary();
            value = expandAliases(readValue(), aliases);
        } else {
            value = readValue();
        }
        skipWhitespace();
        if (!isEnd()) {
            throw error("Unexpected trailing content");
        }
        return value;
    }

    private Map<String, String> readDictionary() {
        ObjectNode dictionary = readObject();
        Map<String, String> aliases = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = dictionary.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!field.getValue().isTextual()) {
                throw error("Dictionary values must be strings");
            }
            aliases.put(field.getKey(), field.getValue().textValue());
        }
        if (aliases.isEmpty()) {
            throw error("Dictionary must not be empty");
        }
        return aliases;
    }

    private JsonNode expandAliases(JsonNode node, Map<String, String> aliases) {
        if (node.isObject()) {
            ObjectNode expanded = JsonNodeFactory.instance.objectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                String key = aliases.getOrDefault(field.getKey(), field.getKey());
                expanded.set(key, expandAliases(field.getValue(), aliases));
            }
            return expanded;
        }
        if (node.isArray()) {
            ArrayNode expanded = JsonNodeFactory.instance.arrayNode();
            for (JsonNode item : node) {
                expanded.add(expandAliases(item, aliases));
            }
            return expanded;
        }
        return node;
    }

    private JsonNode readValue() {
        skipWhitespace();
        if (isEnd()) {
            throw error("Expected value");
        }
        char ch = peek();
        return switch (ch) {
            case '{' -> readObject();
            case '[' -> readArray();
            case '"' -> TextNode.valueOf(readString());
            case '@' -> readDirective();
            case 't' -> readLiteral("true", BooleanNode.TRUE);
            case 'f' -> readLiteral("false", BooleanNode.FALSE);
            case 'n' -> readLiteral("null", NullNode.getInstance());
            default -> {
                if (ch == '-' || isDigit(ch)) {
                    yield readNumber();
                }
                throw error("Unexpected value");
            }
        };
    }

    private JsonNode readDirective() {
        expect('@');
        if (startsWith("rows")) {
            index += "rows".length();
            return readRows();
        }
        throw error("Unknown directive");
    }

    private ArrayNode readRows() {
        List<RowColumn> schema = readRowSchema();
        expect('[');
        ArrayNode rows = JsonNodeFactory.instance.arrayNode();
        skipWhitespace();
        if (consume(']')) {
            return rows;
        }

        while (true) {
            rows.add(readRow(schema));
            skipWhitespace();
            if (consume(']')) {
                return rows;
            }
            expect(',');
        }
    }

    private List<RowColumn> readRowSchema() {
        expect('[');
        List<RowColumn> schema = new ArrayList<>();
        skipWhitespace();
        if (consume(']')) {
            return schema;
        }

        while (true) {
            skipWhitespace();
            String key = peek() == '"' ? readString() : readBareKey();
            RowType type = RowType.ANY;
            if (consume(':')) {
                type = readRowType();
            }
            schema.add(new RowColumn(key, type));
            skipWhitespace();
            if (consume(']')) {
                return schema;
            }
            expect(',');
        }
    }

    private RowType readRowType() {
        if (isEnd()) {
            throw error("Expected row type");
        }
        char code = input.charAt(index++);
        return switch (code) {
            case 'b' -> RowType.BOOLEAN;
            case 'z' -> RowType.NULL;
            default -> throw error("Unknown row type");
        };
    }

    private ObjectNode readRow(List<RowColumn> schema) {
        expect('[');
        ObjectNode row = JsonNodeFactory.instance.objectNode();
        skipWhitespace();

        for (int i = 0; i < schema.size(); i++) {
            if (i > 0) {
                expect(',');
            }
            RowColumn column = schema.get(i);
            row.set(column.key, readTypedRowValue(column.type));
            skipWhitespace();
        }

        expect(']');
        return row;
    }

    private JsonNode readTypedRowValue(RowType type) {
        if (type == RowType.BOOLEAN) {
            if (consume('1')) {
                return BooleanNode.TRUE;
            }
            if (consume('0')) {
                return BooleanNode.FALSE;
            }
            throw error("Expected typed boolean value");
        }
        if (type == RowType.NULL) {
            expect('_');
            return NullNode.getInstance();
        }
        return readValue();
    }

    private ObjectNode readObject() {
        expect('{');
        ObjectNode object = JsonNodeFactory.instance.objectNode();
        skipWhitespace();
        if (consume('}')) {
            return object;
        }
        while (true) {
            skipWhitespace();
            String key = peek() == '"' ? readString() : readBareKey();
            skipWhitespace();
            expect(':');
            object.set(key, readValue());
            skipWhitespace();
            if (consume('}')) {
                return object;
            }
            expect(',');
        }
    }

    private ArrayNode readArray() {
        expect('[');
        ArrayNode array = JsonNodeFactory.instance.arrayNode();
        skipWhitespace();
        if (consume(']')) {
            return array;
        }
        while (true) {
            array.add(readValue());
            skipWhitespace();
            if (consume(']')) {
                return array;
            }
            expect(',');
        }
    }

    private JsonNode readLiteral(String literal, JsonNode value) {
        if (!input.startsWith(literal, index)) {
            throw error("Invalid literal");
        }
        index += literal.length();
        return value;
    }

    private JsonNode readNumber() {
        int start = index;
        consume('-');
        if (consume('0')) {
            if (!isEnd() && isDigit(peek())) {
                throw error("Invalid number");
            }
        } else {
            readDigits();
        }
        boolean decimal = false;
        if (consume('.')) {
            decimal = true;
            readDigits();
        }
        if (!isEnd() && (peek() == 'e' || peek() == 'E')) {
            decimal = true;
            index++;
            if (!isEnd() && (peek() == '+' || peek() == '-')) {
                index++;
            }
            readDigits();
        }
        String raw = input.substring(start, index);
        try {
            if (decimal) {
                return DecimalNode.valueOf(new BigDecimal(raw));
            }
            return BigIntegerNode.valueOf(new BigInteger(raw));
        } catch (NumberFormatException ex) {
            throw error("Invalid number");
        }
    }

    private void readDigits() {
        int start = index;
        while (!isEnd() && isDigit(peek())) {
            index++;
        }
        if (start == index) {
            throw error("Expected digit");
        }
    }

    private String readBareKey() {
        if (isEnd() || !isBareKeyStart(peek())) {
            throw error("Expected object key");
        }
        int start = index++;
        while (!isEnd() && isBareKeyPart(peek())) {
            index++;
        }
        return input.substring(start, index);
    }

    private String readString() {
        expect('"');
        StringBuilder value = new StringBuilder();
        while (!isEnd()) {
            char ch = input.charAt(index++);
            if (ch == '"') {
                return value.toString();
            }
            if (ch != '\\') {
                if (ch < 0x20) {
                    throw error("Unescaped control character in string");
                }
                value.append(ch);
                continue;
            }
            if (isEnd()) {
                throw error("Unterminated escape sequence");
            }
            char escaped = input.charAt(index++);
            switch (escaped) {
                case '"' -> value.append('"');
                case '\\' -> value.append('\\');
                case '/' -> value.append('/');
                case 'b' -> value.append('\b');
                case 'f' -> value.append('\f');
                case 'n' -> value.append('\n');
                case 'r' -> value.append('\r');
                case 't' -> value.append('\t');
                case 'u' -> value.append(readUnicodeEscape());
                default -> throw error("Invalid escape sequence");
            }
        }
        throw error("Unterminated string");
    }

    private char readUnicodeEscape() {
        if (index + 4 > length) {
            throw error("Invalid unicode escape");
        }
        int codePoint = 0;
        for (int i = 0; i < 4; i++) {
            int digit = Character.digit(input.charAt(index++), 16);
            if (digit < 0) {
                throw error("Invalid unicode escape");
            }
            codePoint = (codePoint << 4) + digit;
        }
        return (char) codePoint;
    }

    private void skipWhitespace() {
        while (!isEnd()) {
            char ch = peek();
            if (ch != ' ' && ch != '\n' && ch != '\r' && ch != '\t') {
                return;
            }
            index++;
        }
    }

    private void expect(char expected) {
        if (!consume(expected)) {
            throw error("Expected '" + expected + "'");
        }
    }

    private boolean consume(char expected) {
        if (!isEnd() && peek() == expected) {
            index++;
            return true;
        }
        return false;
    }

    private boolean startsWith(String value) {
        return input.startsWith(value, index);
    }

    private char peek() {
        return input.charAt(index);
    }

    private boolean isEnd() {
        return index >= length;
    }

    private boolean isDigit(char ch) {
        return ch >= '0' && ch <= '9';
    }

    private boolean isBareKeyStart(char ch) {
        return (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || ch == '_';
    }

    private boolean isBareKeyPart(char ch) {
        return isBareKeyStart(ch) || isDigit(ch) || ch == '.' || ch == '$' || ch == '-';
    }

    private ToonException error(String message) {
        return new ToonException(message + " at character " + index);
    }

    private record RowColumn(String key, RowType type) {
    }

    private enum RowType {
        ANY,
        BOOLEAN,
        NULL
    }
}
