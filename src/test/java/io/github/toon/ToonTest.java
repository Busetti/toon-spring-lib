package io.github.toon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToonTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Toon toon = new Toon(mapper);

    @Test
    void roundTripsNestedJsonWithoutDataLoss() throws Exception {
        String json = """
                {
                  "id": 42,
                  "name": "Ada Lovelace",
                  "active": true,
                  "meta": null,
                  "tags": ["math", "logic", "a,b:c"],
                  "profile": {
                    "score": 99.50,
                    "unicode": "hello \\u263A",
                    "escaped": "line\\nbreak"
                  }
                }
                """;

        String encoded = toon.encode(json);
        String decoded = toon.decode(encoded);

        assertJsonEquals(json, decoded);
        assertTrue(encoded.length() < mapper.writeValueAsString(mapper.readTree(json)).length());
    }

    @Test
    void quotesKeysThatCannotBeBare() throws Exception {
        String json = """
                {"first name":"Grace","true":1,"spaces and/symbols":"ok","_safe-key.1":2}
                """;

        String encoded = toon.encode(json);
        String decoded = toon.decode(encoded);

        assertEquals("{\"first name\":\"Grace\",\"true\":1,\"spaces and/symbols\":\"ok\",_safe-key.1:2}", encoded);
        assertJsonEquals(json, decoded);
    }

    @Test
    void preservesArraysNullsBooleansAndNumbers() throws Exception {
        String json = "[null,true,false,0,-12,12345678901234567890,1.23,1e-7,{\"x\":[]}]";

        assertJsonEquals(json, toon.decode(toon.encode(json)));
    }

    @Test
    void usesDictionaryAliasesWhenRepeatedKeysSaveSpace() throws Exception {
        String json = """
                [
                  {"customerIdentifier":"c-1"},
                  {"status":"active","customerIdentifier":"c-2"},
                  {"customerIdentifier":"c-3","billingRegion":"EU"}
                ]
                """;

        String encoded = toon.encode(json);
        String compactJson = mapper.writeValueAsString(mapper.readTree(json));

        assertTrue(encoded.startsWith("@{"), encoded);
        assertTrue(encoded.length() < compactJson.length(), encoded);
        assertJsonEquals(json, toon.decode(encoded));
    }

    @Test
    void usesRowEncodingForArraysOfSameShapeObjects() throws Exception {
        String json = """
                [
                  {"customerIdentifier":"c-1","subscriptionStatus":"active","billingRegion":"IN"},
                  {"customerIdentifier":"c-2","subscriptionStatus":"paused","billingRegion":"US"},
                  {"customerIdentifier":"c-3","subscriptionStatus":"active","billingRegion":"EU"}
                ]
                """;

        String encoded = toon.encode(json);
        String compactJson = mapper.writeValueAsString(mapper.readTree(json));

        assertTrue(encoded.startsWith("@rows["), encoded);
        assertTrue(encoded.length() < compactJson.length(), encoded);
        assertJsonEquals(json, toon.decode(encoded));
    }

    @Test
    void usesTypedRowEncodingForBooleanAndNullColumns() throws Exception {
        String json = """
                [
                  {"id":1,"active":true,"deleted":null},
                  {"id":2,"active":false,"deleted":null},
                  {"id":3,"active":true,"deleted":null}
                ]
                """;

        String encoded = toon.encode(json);

        assertTrue(encoded.startsWith("@rows["), encoded);
        assertTrue(encoded.contains("active:b"), encoded);
        assertTrue(encoded.contains("deleted:z"), encoded);
        assertTrue(encoded.contains("[1,1,_]"), encoded);
        assertJsonEquals(json, toon.decode(encoded));
    }

    @Test
    void decodesExplicitRowEncoding() throws Exception {
        String encoded = "@rows[id,name,active][[1,\"Ada\",true],[2,\"Grace\",false]]";
        String json = """
                [
                  {"id":1,"name":"Ada","active":true},
                  {"id":2,"name":"Grace","active":false}
                ]
                """;

        assertJsonEquals(json, toon.decode(encoded));
    }

    @Test
    void decodesExplicitTypedRowEncoding() throws Exception {
        String encoded = "@rows[id,active:b,deleted:z][[1,1,_],[2,0,_]]";
        String json = """
                [
                  {"id":1,"active":true,"deleted":null},
                  {"id":2,"active":false,"deleted":null}
                ]
                """;

        assertJsonEquals(json, toon.decode(encoded));
    }

    @Test
    void canDisableCompactionStrategies() throws Exception {
        Toon plainOnly = Toon.builder()
                .mode(ToonMode.PLAIN)
                .build();
        String json = """
                [
                  {"customerIdentifier":"c-1","subscriptionStatus":"active"},
                  {"customerIdentifier":"c-2","subscriptionStatus":"paused"}
                ]
                """;

        String encoded = plainOnly.encode(json);

        assertEquals("[{customerIdentifier:\"c-1\",subscriptionStatus:\"active\"},{customerIdentifier:\"c-2\",subscriptionStatus:\"paused\"}]", encoded);
        assertJsonEquals(json, plainOnly.decode(encoded));
    }

    @Test
    void canDisableTypedRowEncodingOnly() throws Exception {
        Toon untypedRows = Toon.builder()
                .typedRowEncodingEnabled(false)
                .build();
        String json = """
                [
                  {"id":1,"active":true},
                  {"id":2,"active":false}
                ]
                """;

        String encoded = untypedRows.encode(json);

        assertEquals("@rows[id,active][[1,true],[2,false]]", encoded);
        assertJsonEquals(json, untypedRows.decode(encoded));
    }

    @Test
    void streamingModeEncodesPlainToonWithoutBuildingCompactionOutput() throws Exception {
        Toon streaming = Toon.builder()
                .mode(ToonMode.STREAMING)
                .build();
        String json = """
                [
                  {"customerIdentifier":"c-1","subscriptionStatus":"active"},
                  {"customerIdentifier":"c-2","subscriptionStatus":"paused"}
                ]
                """;

        StringWriter encoded = new StringWriter();
        streaming.encode(new StringReader(json), encoded);

        assertEquals("[{customerIdentifier:\"c-1\",subscriptionStatus:\"active\"},{customerIdentifier:\"c-2\",subscriptionStatus:\"paused\"}]", encoded.toString());
        assertJsonEquals(json, streaming.decode(encoded.toString()));
    }

    @Test
    void supportsReaderAndWriterStreamingApi() throws Exception {
        String json = """
                [
                  {"id":1,"name":"Ada","active":true},
                  {"id":2,"name":"Grace","active":false}
                ]
                """;

        StringWriter encoded = new StringWriter();
        toon.encode(new StringReader(json), encoded);

        StringWriter decoded = new StringWriter();
        toon.decode(new StringReader(encoded.toString()), decoded);

        assertTrue(encoded.toString().startsWith("@rows["), encoded.toString());
        assertJsonEquals(json, decoded.toString());
    }

    @Test
    void supportsUtf8InputAndOutputStreams() throws Exception {
        String json = "{\"message\":\"hello ☺\",\"items\":[{\"name\":\"one\"},{\"name\":\"two\"}]}";
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();

        toon.encode(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), encoded);

        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        toon.decode(new ByteArrayInputStream(encoded.toByteArray()), decoded);

        assertJsonEquals(json, decoded.toString(StandardCharsets.UTF_8));
    }

    private void assertJsonEquals(String expected, String actual) throws Exception {
        JsonNode expectedNode = mapper.readTree(expected);
        JsonNode actualNode = mapper.readTree(actual);
        assertEquals(expectedNode, actualNode);
    }
}
