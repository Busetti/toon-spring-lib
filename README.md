# TOON

TOON is a small Java 21 library that converts JSON into a compact, deterministic text representation and back again.

The goal is simple: reduce avoidable token overhead in LLM payloads while preserving every field, value, datatype, array, object, null, and escaped character.

## Install

```xml
<dependency>
  <groupId>io.github.toon</groupId>
  <artifactId>toon</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## Usage

```java
import io.github.toon.Toon;

Toon toon = new Toon();

String encoded = toon.encode("""
  {"id":42,"name":"Ada","tags":["math","logic"],"meta":null}
  """);

String json = toon.decode(encoded);
```

For larger payload integrations, use stream-friendly overloads:

```java
try (InputStream json = request.getInputStream();
     Writer toonPayload = response.getWriter()) {
    toon.encode(json, toonPayload);
}
```

```java
toon.encode(jsonInputStream, toonOutputStream);
toon.decode(toonInputStream, jsonOutputStream);
```

These APIs avoid requiring application code to hold both the input and output as strings. The current optimizer still parses into Jackson's tree model internally so it can choose row encoding and dictionary aliasing deterministically.

Strategies can be configured in plain Java:

```java
Toon toon = Toon.builder()
    .mode(ToonMode.OPTIMIZED)
    .rowEncodingEnabled(true)
    .typedRowEncodingEnabled(true)
    .dictionaryEncodingEnabled(true)
    .minimumSavings(1)
    .build();
```

Modes:

- `OPTIMIZED`: default; chooses the shortest enabled reversible strategy.
- `PLAIN`: emits plain deterministic TOON without row encoding or dictionary aliases.
- `STREAMING`: one-pass JSON-to-plain-TOON encoding for lower encode memory usage.

## Strategy Guide

TOON separates the top-level mode from individual compression strategies.

`mode=optimized` is the default and usually the best choice for LLM payloads. It parses the payload, generates multiple reversible candidates, and returns the smallest candidate that saves at least `minimum-savings` characters. In this mode, row encoding, typed row encoding, and dictionary encoding can all participate.

`mode=plain` emits deterministic plain TOON. It still removes safe object-key quotes, but it does not use row encoding, typed row hints, or dictionary aliases. This is useful for debugging, golden-file tests, or when you want the most predictable human-readable output.

`mode=streaming` performs one-pass JSON-to-plain-TOON encoding for lower encode memory usage. It does not use row encoding or dictionary aliases because those require looking across the full payload first. Use it when memory pressure matters more than maximum token reduction.

Strategies:

- `row-encoding-enabled`: converts same-shape object arrays into `@rows[...]`, storing keys once and rows as ordered values.
- `typed-row-encoding-enabled`: adds compact type hints inside row schemas when shorter, currently `:b` for boolean columns and `:z` for all-null columns.
- `dictionary-encoding-enabled`: replaces repeated irregular keys with generated aliases when row encoding does not fit.
- `minimum-savings`: only accepts a compact candidate when it beats the current candidate by at least this many characters.

Default configuration:

```yaml
toon:
  strategy:
    mode: optimized
    row-encoding-enabled: true
    typed-row-encoding-enabled: true
    dictionary-encoding-enabled: true
    minimum-savings: 1
```

## Spring Boot

Add the library to any Spring Boot 3 application. TOON auto-registers:

- `Toon`
- `ToonService`

Example service usage:

```java
import io.github.toon.ToonService;
import org.springframework.stereotype.Service;

@Service
class LlmPayloadService {
    private final ToonService toonService;

    LlmPayloadService(ToonService toonService) {
        this.toonService = toonService;
    }

    String compact(String json) {
        return toonService.encode(json);
    }
}
```

Configuration:

```yaml
toon:
  strategy:
    mode: optimized
    row-encoding-enabled: true
    typed-row-encoding-enabled: true
    dictionary-encoding-enabled: true
    minimum-savings: 1
```

Set a strategy to `false` if you want predictable output for debugging or compatibility testing.

Example output:

```toon
{id:42,name:"Ada",tags:["math","logic"],meta:null}
```

For repeated object shapes, TOON automatically chooses row encoding when it is shorter:

```json
[
  {"customerIdentifier":"c-1","subscriptionStatus":"active"},
  {"customerIdentifier":"c-2","subscriptionStatus":"paused"}
]
```

```toon
@rows[customerIdentifier,subscriptionStatus][["c-1","active"],["c-2","paused"]]
```

## Format

TOON keeps JSON's value model, but removes quotes from object keys when the key is safe to read unquoted.

For arrays of objects with the same field order, TOON can encode the array as rows:

```toon
@rows[id,name,active][[1,"Ada",true],[2,"Grace",false]]
```

When typed row encoding is enabled, stable boolean and null columns can be shortened:

```toon
@rows[id,active:b,deleted:z][[1,1,_],[2,0,_]]
```

This decodes to:

```json
[{"id":1,"active":true,"deleted":null},{"id":2,"active":false,"deleted":null}]
```

For irregular repeated keys where row encoding does not apply, TOON can add a compact dictionary prefix and replace repeated keys with short aliases.

Supported values:

- objects: `{id:1,name:"Ada"}`
- arrays: `[1,2,3]`
- strings: JSON escaped strings
- numbers: JSON numbers
- booleans: `true` and `false`
- null: `null`

Keys containing spaces, punctuation, reserved literals, or other unsafe characters stay quoted:

```toon
{"first name":"Ada","true":1,safe_key:2}
```

## Reversibility

TOON does not summarize or remove JSON content. Decoding expands aliases and produces equivalent minified JSON. Object field order is preserved by Jackson's tree model.

## Why This Can Reduce LLM Tokens

JSON repeats quote characters around every object key. LLM tokenizers often charge for those punctuation boundaries. TOON removes those quotes for common keys while keeping a readable, JSON-like structure that models can still understand.

The biggest win comes from row encoding. API payloads often contain arrays of objects with the same keys repeated many times. TOON stores the field names once, then sends each object as an ordered row of values. The decoder expands those rows back to ordinary JSON objects.

Dictionary aliasing is still useful for irregular repeated keys. TOON stores each repeated key once in a prefix dictionary and uses short aliases in the body. The decoder expands those aliases back to the original keys.

TOON is different from gzip, MessagePack, BSON, or Protobuf because it remains plain text. Binary encodings are excellent for transport and storage, but they are not directly useful as LLM prompt content.

## Current Scope

This first version is intentionally small:

- `JSON -> TOON`
- `TOON -> JSON`
- Jackson integration
- deterministic formatting
- automatic row encoding for same-shape object arrays when it reduces size
- typed row encoding for boolean and null columns when it reduces size
- automatic dictionary key aliasing when it reduces size
- `OPTIMIZED`, `PLAIN`, and `STREAMING` modes
- stream-friendly `InputStream`, `OutputStream`, `Reader`, and `Writer` APIs, with one-pass JSON-to-plain-TOON encoding in `STREAMING` mode
- Spring Boot 3 auto-configuration
- configurable strategies through Java builder or `application.yml`
- JUnit round-trip tests

Future versions can add true incremental token streaming, token-aware benchmarking, shared dictionaries, and schema learning once the core format settles.

## Sample UI

A Spring Boot sample app is available in [samples/toon-sample-ui](samples/toon-sample-ui). It lets you paste JSON, switch modes and strategies, encode/decode TOON, and inspect character/token estimates.

Run it locally:

```bash
mvn install
cd samples/toon-sample-ui
mvn spring-boot:run
```

Open:

```text
http://localhost:8080
```
