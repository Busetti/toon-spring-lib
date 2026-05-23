package io.github.toon;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class ToonEncoder {
    private static final Pattern SIMPLE_KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_.$-]*");

    private final ObjectMapper mapper;
    private final ToonOptions options;

    ToonEncoder(ObjectMapper mapper, ToonOptions options) {
        this.mapper = mapper;
        this.options = options;
    }

    String encode(JsonNode node) {
        if (options.getMode() == ToonMode.PLAIN || options.getMode() == ToonMode.STREAMING) {
            return encode(node, Map.of(), false);
        }

        String plain = encode(node, Map.of(), false);
        String best = plain;

        if (options.isRowEncodingEnabled()) {
            best = shorterIfEnoughSavings(best, encode(node, Map.of(), true));
        }

        Map<String, Integer> keyCounts = new LinkedHashMap<>();
        Set<String> allKeys = new HashSet<>();
        collectKeys(node, keyCounts, allKeys);

        if (options.isDictionaryEncodingEnabled()) {
            Map<String, String> aliases = buildAliases(keyCounts, allKeys);
            if (!aliases.isEmpty()) {
                best = shorterIfEnoughSavings(best, encodeWithDictionary(node, aliases, false));
                if (options.isRowEncodingEnabled()) {
                    best = shorterIfEnoughSavings(best, encodeWithDictionary(node, aliases, true));
                }
            }
        }

        return best;
    }

    private String encode(JsonNode node, Map<String, String> aliases, boolean rowEncoding) {
        StringBuilder out = new StringBuilder(Math.max(32, node.toString().length()));
        write(node, out, aliases, rowEncoding);
        return out.toString();
    }

    private String encodeWithDictionary(JsonNode node, Map<String, String> aliases, boolean rowEncoding) {
        StringBuilder compact = new StringBuilder(Math.max(32, node.toString().length()));
        writeDictionary(aliases, compact);
        write(node, compact, aliases, rowEncoding);
        return compact.toString();
    }

    void write(JsonNode node, StringBuilder out) {
        write(node, out, Map.of(), false);
    }

    private void write(JsonNode node, StringBuilder out, Map<String, String> aliases, boolean rowEncoding) {
        if (node == null || node.isNull()) {
            out.append("null");
            return;
        }
        if (node.isObject()) {
            writeObject(node, out, aliases, rowEncoding);
            return;
        }
        if (node.isArray()) {
            writeArray(node, out, aliases, rowEncoding);
            return;
        }
        if (node.isTextual()) {
            writeJsonString(node.textValue(), out);
            return;
        }
        if (node.isNumber()) {
            out.append(node.asText());
            return;
        }
        if (node.isBoolean()) {
            out.append(node.booleanValue());
            return;
        }
        writeJsonString(node.asText(), out);
    }

    private void writeObject(JsonNode node, StringBuilder out, Map<String, String> aliases, boolean rowEncoding) {
        out.append('{');
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        boolean first = true;
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!first) {
                out.append(',');
            }
            first = false;
            String alias = aliases.get(field.getKey());
            writeKey(alias == null ? field.getKey() : alias, out);
            out.append(':');
            write(field.getValue(), out, aliases, rowEncoding);
        }
        out.append('}');
    }

    private void writeArray(JsonNode node, StringBuilder out, Map<String, String> aliases, boolean rowEncoding) {
        List<String> schema = rowEncoding ? rowSchema(node) : List.of();
        if (!schema.isEmpty()) {
            writeBestRows(node, schema, out, aliases, rowEncoding);
            return;
        }

        out.append('[');
        for (int i = 0; i < node.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            write(node.get(i), out, aliases, rowEncoding);
        }
        out.append(']');
    }

    private void writeBestRows(JsonNode array, List<String> schema, StringBuilder out, Map<String, String> aliases, boolean rowEncoding) {
        StringBuilder plainRows = new StringBuilder();
        writeRows(array, schema, List.of(), plainRows, aliases, rowEncoding);

        if (!options.isTypedRowEncodingEnabled()) {
            out.append(plainRows);
            return;
        }

        List<RowType> types = rowTypes(array, schema);
        if (types.stream().allMatch(type -> type == RowType.ANY)) {
            out.append(plainRows);
            return;
        }

        StringBuilder typedRows = new StringBuilder();
        writeRows(array, schema, types, typedRows, aliases, rowEncoding);
        out.append(typedRows.length() < plainRows.length() ? typedRows : plainRows);
    }

    private void writeRows(JsonNode array, List<String> schema, List<RowType> types, StringBuilder out, Map<String, String> aliases, boolean rowEncoding) {
        out.append("@rows[");
        for (int i = 0; i < schema.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            String key = schema.get(i);
            writeKey(aliases.getOrDefault(key, key), out);
            RowType type = types.isEmpty() ? RowType.ANY : types.get(i);
            if (type != RowType.ANY) {
                out.append(':').append(type.code);
            }
        }
        out.append("][");
        for (int rowIndex = 0; rowIndex < array.size(); rowIndex++) {
            if (rowIndex > 0) {
                out.append(',');
            }
            JsonNode row = array.get(rowIndex);
            out.append('[');
            for (int columnIndex = 0; columnIndex < schema.size(); columnIndex++) {
                if (columnIndex > 0) {
                    out.append(',');
                }
                JsonNode value = row.get(schema.get(columnIndex));
                RowType type = types.isEmpty() ? RowType.ANY : types.get(columnIndex);
                writeTypedRowValue(value, type, out, aliases, rowEncoding);
            }
            out.append(']');
        }
        out.append(']');
    }

    private void writeTypedRowValue(JsonNode value, RowType type, StringBuilder out, Map<String, String> aliases, boolean rowEncoding) {
        if (type == RowType.BOOLEAN) {
            out.append(value.booleanValue() ? '1' : '0');
            return;
        }
        if (type == RowType.NULL) {
            out.append('_');
            return;
        }
        write(value, out, aliases, rowEncoding);
    }

    private List<RowType> rowTypes(JsonNode array, List<String> schema) {
        List<RowType> types = new ArrayList<>(schema.size());
        for (String key : schema) {
            RowType type = detectRowType(array, key);
            types.add(type);
        }
        return types;
    }

    private RowType detectRowType(JsonNode array, String key) {
        boolean allBoolean = true;
        boolean allNull = true;
        for (JsonNode row : array) {
            JsonNode value = row.get(key);
            allBoolean &= value.isBoolean();
            allNull &= value.isNull();
        }
        if (allBoolean && array.size() > 1) {
            return RowType.BOOLEAN;
        }
        if (allNull && array.size() > 1) {
            return RowType.NULL;
        }
        return RowType.ANY;
    }

    private List<String> rowSchema(JsonNode array) {
        if (array.size() < 2) {
            return List.of();
        }

        JsonNode first = array.get(0);
        if (!first.isObject() || first.isEmpty()) {
            return List.of();
        }

        List<String> schema = new ArrayList<>();
        Iterator<String> firstNames = first.fieldNames();
        while (firstNames.hasNext()) {
            schema.add(firstNames.next());
        }

        for (int i = 1; i < array.size(); i++) {
            JsonNode item = array.get(i);
            if (!item.isObject() || item.size() != schema.size()) {
                return List.of();
            }
            Iterator<String> fieldNames = item.fieldNames();
            for (String expected : schema) {
                if (!fieldNames.hasNext() || !expected.equals(fieldNames.next())) {
                    return List.of();
                }
            }
            if (fieldNames.hasNext()) {
                return List.of();
            }
        }
        return schema;
    }

    private void collectKeys(JsonNode node, Map<String, Integer> keyCounts, Set<String> allKeys) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                keyCounts.merge(field.getKey(), 1, Integer::sum);
                allKeys.add(field.getKey());
                collectKeys(field.getValue(), keyCounts, allKeys);
            }
            return;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                collectKeys(item, keyCounts, allKeys);
            }
        }
    }

    private Map<String, String> buildAliases(Map<String, Integer> keyCounts, Set<String> allKeys) {
        Map<String, String> aliases = new LinkedHashMap<>();
        int aliasIndex = 0;
        for (Map.Entry<String, Integer> entry : keyCounts.entrySet()) {
            String key = entry.getKey();
            int count = entry.getValue();
            String renderedKey = renderKey(key);
            if (count < 2 || renderedKey.length() <= 4) {
                continue;
            }
            String alias = nextAlias(allKeys, aliasIndex++);
            while (allKeys.contains(alias) || aliases.containsValue(alias)) {
                alias = nextAlias(allKeys, aliasIndex++);
            }
            int estimatedHeaderCost = alias.length() + 1 + renderString(key).length() + 1;
            int estimatedBodySavings = (renderedKey.length() - alias.length()) * count;
            if (estimatedBodySavings > estimatedHeaderCost) {
                aliases.put(key, alias);
            }
        }
        return aliases;
    }

    private String nextAlias(Set<String> allKeys, int index) {
        String alias;
        do {
            alias = "_t" + toBase62(index++);
        } while (allKeys.contains(alias));
        return alias;
    }

    private String toBase62(int value) {
        char[] alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();
        if (value == 0) {
            return "0";
        }
        StringBuilder out = new StringBuilder();
        int current = value;
        while (current > 0) {
            out.append(alphabet[current % alphabet.length]);
            current /= alphabet.length;
        }
        return out.reverse().toString();
    }

    private void writeDictionary(Map<String, String> aliases, StringBuilder out) {
        out.append('@').append('{');
        boolean first = true;
        for (Map.Entry<String, String> entry : aliases.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeKey(entry.getValue(), out);
            out.append(':');
            writeJsonString(entry.getKey(), out);
        }
        out.append('}');
    }

    private void writeKey(String key, StringBuilder out) {
        if (SIMPLE_KEY.matcher(key).matches()
                && !"true".equals(key)
                && !"false".equals(key)
                && !"null".equals(key)) {
            out.append(key);
            return;
        }
        writeJsonString(key, out);
    }

    private String renderKey(String key) {
        StringBuilder out = new StringBuilder(key.length() + 2);
        writeKey(key, out);
        return out.toString();
    }

    private String renderString(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2);
        writeJsonString(value, out);
        return out.toString();
    }

    private String shorterIfEnoughSavings(String current, String candidate) {
        return current.length() - candidate.length() >= options.getMinimumSavings() ? candidate : current;
    }

    private void writeJsonString(String value, StringBuilder out) {
        try {
            out.append(mapper.writeValueAsString(value));
        } catch (JsonProcessingException ex) {
            throw new ToonException("Unable to encode string", ex);
        }
    }

    private enum RowType {
        ANY('\0'),
        BOOLEAN('b'),
        NULL('z');

        private final char code;

        RowType(char code) {
            this.code = code;
        }
    }
}
