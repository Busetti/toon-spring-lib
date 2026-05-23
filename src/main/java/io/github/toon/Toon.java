package io.github.toon;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * Main entry point for reversible JSON <-> TOON conversion.
 */
public final class Toon {
    private static final ObjectMapper DEFAULT_MAPPER = new ObjectMapper();

    private final ObjectMapper mapper;
    private final ToonOptions options;

    public Toon() {
        this(DEFAULT_MAPPER, ToonOptions.defaults());
    }

    public Toon(ObjectMapper mapper) {
        this(mapper, ToonOptions.defaults());
    }

    public Toon(ToonOptions options) {
        this(DEFAULT_MAPPER, options);
    }

    public Toon(ObjectMapper mapper, ToonOptions options) {
        this.mapper = mapper;
        this.options = options;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String encode(String json) {
        try {
            if (options.getMode() == ToonMode.STREAMING) {
                java.io.StringWriter out = new java.io.StringWriter();
                new StreamingToonEncoder(mapper).encode(new java.io.StringReader(json), out);
                return out.toString();
            }
            return encode(mapper.readTree(json));
        } catch (JsonProcessingException ex) {
            throw new ToonException("Invalid JSON input", ex);
        } catch (IOException ex) {
            throw new ToonException("Unable to encode JSON", ex);
        }
    }

    public String encode(JsonNode json) {
        return new ToonEncoder(mapper, options).encode(json);
    }

    public void encode(InputStream json, Writer toon) {
        try {
            if (options.getMode() == ToonMode.STREAMING) {
                new StreamingToonEncoder(mapper).encode(json, toon);
            } else {
                writeEncoded(mapper.readTree(json), toon);
            }
        } catch (IOException ex) {
            throw new ToonException("Unable to encode JSON stream", ex);
        }
    }

    public void encode(Reader json, Writer toon) {
        try {
            if (options.getMode() == ToonMode.STREAMING) {
                new StreamingToonEncoder(mapper).encode(json, toon);
            } else {
                writeEncoded(mapper.readTree(json), toon);
            }
        } catch (IOException ex) {
            throw new ToonException("Unable to encode JSON reader", ex);
        }
    }

    public void encode(InputStream json, OutputStream toon) {
        try {
            Writer writer = new OutputStreamWriter(toon, StandardCharsets.UTF_8);
            encode(json, writer);
            writer.flush();
        } catch (IOException ex) {
            throw new ToonException("Unable to encode JSON stream", ex);
        }
    }

    public String decode(String toon) {
        try {
            return mapper.writeValueAsString(decodeToNode(toon));
        } catch (JsonProcessingException ex) {
            throw new ToonException("Unable to serialize decoded TOON as JSON", ex);
        }
    }

    public JsonNode decodeToNode(String toon) {
        return new ToonParser(toon).parse();
    }

    public void decode(Reader toon, Writer json) {
        try {
            JsonNode node = decodeToNode(readAll(toon));
            json.write(mapper.writeValueAsString(node));
            json.flush();
        } catch (IOException ex) {
            throw new ToonException("Unable to decode TOON reader", ex);
        }
    }

    public void decode(InputStream toon, OutputStream json) {
        try {
            Reader reader = new InputStreamReader(toon, StandardCharsets.UTF_8);
            Writer writer = new OutputStreamWriter(json, StandardCharsets.UTF_8);
            decode(reader, writer);
            writer.flush();
        } catch (IOException ex) {
            throw new ToonException("Unable to decode TOON stream", ex);
        }
    }

    public ToonOptions options() {
        return options;
    }

    private void writeEncoded(JsonNode json, Writer toon) throws IOException {
        toon.write(encode(json));
        toon.flush();
    }

    private String readAll(Reader reader) throws IOException {
        StringBuilder out = new StringBuilder();
        char[] buffer = new char[8192];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            out.append(buffer, 0, read);
        }
        return out.toString();
    }

    public static final class Builder {
        private ObjectMapper mapper = DEFAULT_MAPPER;
        private ToonOptions options = ToonOptions.defaults();

        private Builder() {
        }

        public Builder objectMapper(ObjectMapper mapper) {
            this.mapper = mapper;
            return this;
        }

        public Builder options(ToonOptions options) {
            this.options = options;
            return this;
        }

        public Builder rowEncodingEnabled(boolean enabled) {
            this.options = ToonOptions.builder()
                    .mode(options.getMode())
                    .rowEncodingEnabled(enabled)
                    .typedRowEncodingEnabled(options.isTypedRowEncodingEnabled())
                    .dictionaryEncodingEnabled(options.isDictionaryEncodingEnabled())
                    .minimumSavings(options.getMinimumSavings())
                    .build();
            return this;
        }

        public Builder dictionaryEncodingEnabled(boolean enabled) {
            this.options = ToonOptions.builder()
                    .mode(options.getMode())
                    .rowEncodingEnabled(options.isRowEncodingEnabled())
                    .typedRowEncodingEnabled(options.isTypedRowEncodingEnabled())
                    .dictionaryEncodingEnabled(enabled)
                    .minimumSavings(options.getMinimumSavings())
                    .build();
            return this;
        }

        public Builder minimumSavings(int minimumSavings) {
            this.options = ToonOptions.builder()
                    .mode(options.getMode())
                    .rowEncodingEnabled(options.isRowEncodingEnabled())
                    .typedRowEncodingEnabled(options.isTypedRowEncodingEnabled())
                    .dictionaryEncodingEnabled(options.isDictionaryEncodingEnabled())
                    .minimumSavings(minimumSavings)
                    .build();
            return this;
        }

        public Builder mode(ToonMode mode) {
            this.options = ToonOptions.builder()
                    .mode(mode)
                    .rowEncodingEnabled(options.isRowEncodingEnabled())
                    .typedRowEncodingEnabled(options.isTypedRowEncodingEnabled())
                    .dictionaryEncodingEnabled(options.isDictionaryEncodingEnabled())
                    .minimumSavings(options.getMinimumSavings())
                    .build();
            return this;
        }

        public Builder typedRowEncodingEnabled(boolean enabled) {
            this.options = ToonOptions.builder()
                    .mode(options.getMode())
                    .rowEncodingEnabled(options.isRowEncodingEnabled())
                    .typedRowEncodingEnabled(enabled)
                    .dictionaryEncodingEnabled(options.isDictionaryEncodingEnabled())
                    .minimumSavings(options.getMinimumSavings())
                    .build();
            return this;
        }

        public Toon build() {
            return new Toon(mapper, options);
        }
    }
}
