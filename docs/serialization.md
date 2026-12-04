---
description: Serialize JSON deterministically with JsonWriter: compact, pretty, canonical output, and streaming writes to output streams.
---

# Serialization

artifact-json offers three serialization paths:

1. `JsonNode.toString()` for compact strings from the model.
2. `JsonWriter` for compact, pretty, direct, and canonical output.
3. `JsonStreamWriter` for event-based output without a tree.

## Compact strings

```java
String json = root.toString();
```

All node types implement `toString()`. The output is compact and preserves object
field order.

## JsonWriter

`JsonWriter` writes to an `Appendable` or `OutputStream` and can return a string.

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonWriter;

String compact = JsonWriter.toString(root);
String pretty = JsonWriter.toPrettyString(root, 2);
```

Direct output avoids an intermediate string:

```java
JsonWriter.write(root, outputStream);          // compact
JsonWriter.write(root, outputStream, 2);       // two-space indent
JsonWriter.write(root, appendable, 4);         // four-space indent
```

`JsonWriter.write(node, OutputStream)` flushes the internal writer but does not
close the caller's stream.

## Canonical output

```java
String canonical = JsonWriter.toCanonicalString(root);
JsonWriter.writeCanonical(root, appendable);
```

Canonical output is deterministic:

- Object keys are sorted lexicographically.
- Integral numbers are rendered as integers.
- Decimal values have trailing zeros stripped.
- Negative zero becomes `0`.
- Non-finite numbers (`NaN`, positive infinity, negative infinity) are rejected.

This is suitable for equality checks, content hashes, cache keys, and signatures
where the same logical document must produce the same bytes. It is an
in-house deterministic form, not a claim of full RFC 8785 coverage for every
JavaScript number edge case.

## Model pretty printing

For convenience, objects and arrays expose:

```java
String pretty = object.toPrettyString(2);
String prettyArray = array.toPrettyString(4);
```

For production output, prefer `JsonWriter.toPrettyString(node, indent)` so the
same writer is used consistently.

## Unicode and escaping

String escaping is centralized in `JsonEscape`. Quotes, backslashes, control
characters, and other JSON-sensitive characters are escaped. Field names and
string values use the same rules.

## Streaming output

When the document is too large to build in memory, use
[`JsonStreamWriter`](streaming.md#stream-output):

```java
try (var writer = new JsonStreamWriter(outputStream)) {
    writer.beginArray();
    for (var record : records) {
        writer.writeNode(record);
    }
    writer.endArray();
}
```

## Choosing an API

| Need | API |
| :--- | :--- |
| Compact string | `node.toString()` or `JsonWriter.toString` |
| Pretty string | `JsonWriter.toPrettyString` |
| Direct stream output | `JsonWriter.write` |
| Deterministic output | `JsonWriter.toCanonicalString` |
| Incremental generation | `JsonStreamWriter` |
| NDJSON | `JsonLines.write` |

## Round-trip guarantee

For valid JSON values supported by the model, compact serialization followed by
parsing produces an equivalent tree:

```java
JsonNode first = FastJsonEngine.parse(source);
JsonNode second = FastJsonEngine.parse(first.toString());
assert first.deepEquals(second);
```

Number representation may change when lossless parsing is not enabled. Use
`ParseOptions.withLosslessNumbers(true)` when exact decimal preservation matters.
