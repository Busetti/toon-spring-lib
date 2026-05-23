package io.github.toon;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;

/**
 * Spring-friendly facade around {@link Toon}.
 */
public final class ToonService {
    private final Toon toon;

    public ToonService(Toon toon) {
        this.toon = toon;
    }

    public String encode(String json) {
        return toon.encode(json);
    }

    public String encode(JsonNode json) {
        return toon.encode(json);
    }

    public void encode(InputStream json, Writer toonPayload) {
        toon.encode(json, toonPayload);
    }

    public void encode(Reader json, Writer toonPayload) {
        toon.encode(json, toonPayload);
    }

    public void encode(InputStream json, OutputStream toonPayload) {
        toon.encode(json, toonPayload);
    }

    public String decode(String toonPayload) {
        return toon.decode(toonPayload);
    }

    public JsonNode decodeToNode(String toonPayload) {
        return toon.decodeToNode(toonPayload);
    }

    public void decode(Reader toonPayload, Writer json) {
        toon.decode(toonPayload, json);
    }

    public void decode(InputStream toonPayload, OutputStream json) {
        toon.decode(toonPayload, json);
    }

    public Toon toon() {
        return toon;
    }
}
