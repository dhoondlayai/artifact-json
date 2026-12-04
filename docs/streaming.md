---
description: Stream large JSON arrays in bounded memory with JsonStreamReader, and process NDJSON records with virtual-thread parallelism.
---

# Streaming arrays

Large JSON arrays do not need to be loaded into a tree. `JsonStreamReader` parses one array element at a time and hands it to a consumer, keeping memory proportional to the largest single element rather than the whole document.

The reader is **byte-oriented** and **single-pass**: it scans raw UTF-8 bytes (no per-character decode) and parses each element directly from its byte buffer. There is no intermediate `String` and no second parse pass, which makes streaming large arrays substantially faster than materializing a tree.

## Read an array incrementally

```java
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.streaming.JsonStreamReader;
import io.github.dhoondlayai.artifact.json.streaming.ParseOptions;

try (var reader = new JsonStreamReader(inputStream, ParseOptions.DEFAULT)) {
    reader.streamArray(element -> process(element));
}
```

The reader expects a root-level array. It rejects trailing commas, missing commas, and unexpected content after the closing bracket.

### Filter while streaming

`streamFilteredArray` reads every element but forwards only objects whose field matches a value. This avoids materializing a filtered copy of the array.

```java
try (var reader = new JsonStreamReader(inputStream)) {
    reader.streamFilteredArray("status", "active", this::process);
}
```

### Read NDJSON lines

`streamLines` reads one JSON value per line and skips blank lines:

```java
try (var reader = new JsonStreamReader(inputStream)) {
    reader.streamLines(this::process);
}
```

For higher throughput and virtual-thread parallelism, use [`JsonLines.readParallel`](ndjson.md).

### Read the whole document

`readFull()` loads the remaining stream as a tree. Use it only when the document fits comfortably in memory.

```java
try (var reader = new JsonStreamReader(inputStream)) {
    JsonNode root = reader.readFull();
}
```

## Stream output

`JsonStreamWriter` is an event-based writer. It writes tokens directly to an `OutputStream` or `Writer` and never builds a `JsonNode` tree.

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonStreamWriter;

try (var writer = new JsonStreamWriter(outputStream)) {
    writer.beginArray();
    for (Record record : records) {
        writer.beginObject()
                .field("id", record.id())
                .field("name", record.name())
                .field("score", record.score())
                .endObject();
    }
    writer.endArray();
}
```

Nested structures are supported:

```java
writer.beginObject()
        .field("type", "order")
        .field("id", 42)
        .beginArray()
            .value("a")
            .value("b")
        .endArray()
        .nullField("cancelledAt")
        .endObject();
```

> **Note:** Use `writeNode(node)` to embed an existing tree and `rawField(key, json)` only when the raw text is already valid JSON and trusted.

## Low-level interfaces

The streaming package also exposes:

- `JsonParser`, a tokenizer interface for pull-based parsing.
- `JsonNodeVisitor<R>`, a visitor for object, array, and value nodes.
- `StreamingProcessor`, an NIO-oriented interface for `ReadableByteChannel` and `ByteBuffer` pipelines.

These interfaces are useful when integrating artifact-json with an existing pipeline. Most applications should use `JsonStreamReader` or `JsonLines`.

## Memory and ownership

- `JsonStreamReader.close()` closes the underlying stream or reader.
- `JsonLines.read` and `JsonLines.readParallel` also close the input.
- `JsonStreamWriter.close()` flushes and closes the underlying output.
- Parsed elements are independent trees. They can be retained, transformed, or discarded without affecting the reader.

## Related pages

- [NDJSON](ndjson.md)
- [Reactive streams](reactive.md)
- [Parsing and options](parsing.md)