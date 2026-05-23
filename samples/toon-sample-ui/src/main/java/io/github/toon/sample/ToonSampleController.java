package io.github.toon.sample;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.toon.Toon;
import io.github.toon.ToonMode;
import io.github.toon.ToonOptions;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/toon")
class ToonSampleController {
    private final ObjectMapper mapper;

    ToonSampleController(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping("/sample")
    SamplePayload sample() {
        String json = """
                [
                  {"id":1,"name":"Ada","active":true,"deleted":null,"plan":"pro","region":"IN"},
                  {"id":2,"name":"Grace","active":false,"deleted":null,"plan":"pro","region":"US"},
                  {"id":3,"name":"Linus","active":true,"deleted":null,"plan":"free","region":"EU"},
                  {"id":4,"name":"Katherine","active":true,"deleted":null,"plan":"pro","region":"IN"}
                ]
                """;
        return new SamplePayload(json);
    }

    @PostMapping("/encode")
    ResponseEntity<ConversionResponse> encode(@RequestBody EncodeRequest request) {
        try {
            Toon toon = toonFor(request.strategy());
            JsonNode input = mapper.readTree(request.json());
            String compactJson = mapper.writeValueAsString(input);
            long started = System.nanoTime();
            String toonPayload = toon.encode(input);
            long encodeNanos = System.nanoTime() - started;
            String decoded = toon.decode(toonPayload);
            boolean reversible = mapper.readTree(decoded).equals(input);
            Metrics metrics = metrics(compactJson, toonPayload, encodeNanos);
            return ResponseEntity.ok(new ConversionResponse(toonPayload, decoded, reversible, metrics, null));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(ConversionResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/decode")
    ResponseEntity<DecodeResponse> decode(@RequestBody DecodeRequest request) {
        try {
            Toon toon = new Toon(mapper);
            long started = System.nanoTime();
            String json = toon.decode(request.toon());
            long decodeNanos = System.nanoTime() - started;
            String pretty = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json));
            return ResponseEntity.ok(new DecodeResponse(pretty, decodeNanos / 1_000_000.0, null));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(new DecodeResponse("", 0, ex.getMessage()));
        }
    }

    private Toon toonFor(Strategy strategy) {
        Strategy actual = strategy == null ? Strategy.defaults() : strategy;
        ToonOptions options = ToonOptions.builder()
                .mode(parseMode(actual.mode()))
                .rowEncodingEnabled(actual.rowEncodingEnabled())
                .typedRowEncodingEnabled(actual.typedRowEncodingEnabled())
                .dictionaryEncodingEnabled(actual.dictionaryEncodingEnabled())
                .minimumSavings(Math.max(0, actual.minimumSavings()))
                .build();
        return new Toon(mapper, options);
    }

    private ToonMode parseMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return ToonMode.OPTIMIZED;
        }
        return ToonMode.valueOf(mode.trim().toUpperCase());
    }

    private Metrics metrics(String json, String toon, long encodeNanos) {
        int jsonChars = json.length();
        int toonChars = toon.length();
        double savings = jsonChars == 0 ? 0 : ((jsonChars - toonChars) * 100.0) / jsonChars;
        return new Metrics(
                jsonChars,
                toonChars,
                estimateTokens(json),
                estimateTokens(toon),
                savings,
                encodeNanos / 1_000_000.0
        );
    }

    private int estimateTokens(String value) {
        return (int) Math.ceil(value.length() / 4.0);
    }

    record SamplePayload(String json) {
    }

    record EncodeRequest(String json, Strategy strategy) {
    }

    record DecodeRequest(String toon) {
    }

    record Strategy(
            String mode,
            boolean rowEncodingEnabled,
            boolean typedRowEncodingEnabled,
            boolean dictionaryEncodingEnabled,
            int minimumSavings
    ) {
        static Strategy defaults() {
            return new Strategy("optimized", true, true, true, 1);
        }
    }

    record Metrics(
            int jsonChars,
            int toonChars,
            int estimatedJsonTokens,
            int estimatedToonTokens,
            double savingsPercent,
            double encodeMillis
    ) {
    }

    record ConversionResponse(
            String toon,
            String decodedJson,
            boolean reversible,
            Metrics metrics,
            String error
    ) {
        static ConversionResponse error(String message) {
            return new ConversionResponse("", "", false, null, message);
        }
    }

    record DecodeResponse(String json, double decodeMillis, String error) {
    }
}
