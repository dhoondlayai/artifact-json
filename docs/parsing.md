---
description: Parse JSON with FastJsonEngine, configure ParseOptions safety limits, enable lossless numbers, and handle encoding and errors.
---

# Parsing and options

`FastJsonEngine` is the byte-oriented parser. It accepts the same document in several forms and applies optional safety limits.

## Entry points

```java
JsonNode fromString = FastJsonEngine.parse("{\"a\":1}");
JsonNode fromBytes = FastJsonEngine.parse(bytes);
JsonNode fromBuffer = FastJsonEngine.parse(byteBuffer);
JsonNode fromStream = FastJsonEngine.parse(inputStream);
JsonNode fromReader = FastJsonEngine.parse(reader);
```

Every overload has a variant that accepts `ParseOptions`:

```java
JsonNode root = FastJsonEngine.parse(inputStream, options);
```

> **Note:** `parse(InputStream)` and `parse(Reader)` read the entire stream into memory. They do not close the caller's stream. For large inputs, use [streaming arrays](streaming.md) instead.

## ParseOptions

`ParseOptions` is an immutable record. The defaults are:

| Option | Default | Purpose |
| :--- | :--- | :--- |
| `maxDepth` | `1000` | Maximum nesting depth |
| `maxStringLength` | `64 * 1024 * 1024` | Maximum decoded string length |
| `maxDocumentSize` | `-1` | Maximum document size in bytes; `-1` means unlimited |
| `losslessNumbers` | `false` | Parse decimals as `BigDecimal` |

Build options with the fluent `with...` methods:

```java
ParseOptions options = ParseOptions.DEFAULT
        .withMaxDepth(256)
        .withMaxStringLength(8 * 1024 * 1024)
        .withMaxDocumentSize(32L * 1024 * 1024)
        .withLosslessNumbers(true);
```

Use `ParseOptions.unlimited()` when limits are managed elsewhere.

## Lossless numbers

By default, decimal numbers are parsed as `double` for speed. Enable lossless mode when exact decimal precision matters:

```java
ParseOptions lossless = ParseOptions.defaults().withLosslessNumbers(true);
JsonNode value = FastJsonEngine.parse("12345678901234567890.123", lossless);

BigDecimal exact = value.asBigDecimal();
```

Serialization of `BigDecimal` values preserves the decimal representation unless canonical output is requested, which strips trailing zeros.

## Safety limits

!!! warning "Always set limits for untrusted input"
    When parsing payloads from untrusted sources, always set `maxDepth`, `maxDocumentSize`, and `maxStringLength`. Unbounded parsing can exhaust memory or the stack. See [Security and masking](security.md).

Limits are enforced during parsing and throw `JsonParseException` before the document can consume unbounded resources:

```java
byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);

assertThrows(JsonParseException.class, () ->
        FastJsonEngine.parse(body, ParseOptions.defaults().withMaxDocumentSize(2)));

assertThrows(JsonParseException.class, () ->
        FastJsonEngine.parse("[[[[1]]]]", ParseOptions.defaults().withMaxDepth(2)));
```

## Error reporting

Syntax errors include a line and column:

```text
[line 1, col 8] Expected ':' after object field name
```

Invalid UTF-8, trailing commas, unterminated strings, and unexpected trailing content are rejected.

## UTF-8 and BOM

The byte parser decodes UTF-8 and accepts a leading UTF-8 byte order mark. The `String` and `Reader` entry points operate on already-decoded text.

## Related pages

- [Core model](core-model.md)
- [Streaming arrays](streaming.md)
- [Serialization](serialization.md)