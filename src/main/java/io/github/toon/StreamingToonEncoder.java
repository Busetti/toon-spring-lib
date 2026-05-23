package io.github.toon;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Pattern;

final class StreamingToonEncoder {
    private static final Pattern SIMPLE_KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_.$-]*");

    private final ObjectMapper mapper;

    StreamingToonEncoder(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    void encode(InputStream json, Writer toon) throws IOException {
        try (JsonParser parser = mapper.getFactory().createParser(json)) {
            write(parser, toon);
        }
    }

    void encode(Reader json, Writer toon) throws IOException {
        try (JsonParser parser = mapper.getFactory().createParser(json)) {
            write(parser, toon);
        }
    }

    private void write(JsonParser parser, Writer toon) throws IOException {
        Deque<Context> stack = new ArrayDeque<>();
        JsonToken token;
        while ((token = parser.nextToken()) != null) {
            switch (token) {
                case START_OBJECT -> {
                    beforeValue(stack, toon);
                    toon.write('{');
                    stack.push(new Context(true));
                }
                case END_OBJECT -> {
                    toon.write('}');
                    stack.pop();
                }
                case START_ARRAY -> {
                    beforeValue(stack, toon);
                    toon.write('[');
                    stack.push(new Context(false));
                }
                case END_ARRAY -> {
                    toon.write(']');
                    stack.pop();
                }
                case FIELD_NAME -> {
                    Context object = stack.peek();
                    if (object == null || !object.object) {
                        throw new ToonException("Unexpected JSON field outside object");
                    }
                    if (!object.first) {
                        toon.write(',');
                    }
                    object.first = false;
                    writeKey(parser.currentName(), toon);
                    toon.write(':');
                }
                case VALUE_STRING -> {
                    beforeValue(stack, toon);
                    toon.write(mapper.writeValueAsString(parser.getText()));
                }
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT -> {
                    beforeValue(stack, toon);
                    toon.write(parser.getText());
                }
                case VALUE_TRUE -> {
                    beforeValue(stack, toon);
                    toon.write("true");
                }
                case VALUE_FALSE -> {
                    beforeValue(stack, toon);
                    toon.write("false");
                }
                case VALUE_NULL -> {
                    beforeValue(stack, toon);
                    toon.write("null");
                }
                default -> throw new ToonException("Unsupported JSON token: " + token);
            }
        }
        toon.flush();
    }

    private void beforeValue(Deque<Context> stack, Writer toon) throws IOException {
        Context context = stack.peek();
        if (context != null && !context.object) {
            if (!context.first) {
                toon.write(',');
            }
            context.first = false;
        }
    }

    private void writeKey(String key, Writer out) throws IOException {
        if (SIMPLE_KEY.matcher(key).matches()
                && !"true".equals(key)
                && !"false".equals(key)
                && !"null".equals(key)) {
            out.write(key);
            return;
        }
        out.write(mapper.writeValueAsString(key));
    }

    private static final class Context {
        private final boolean object;
        private boolean first = true;

        private Context(boolean object) {
            this.object = object;
        }
    }
}
