---
description: Read and write NDJSON (JSON Lines) with JsonLines, including parallel virtual-thread processing and bounded in-flight records.
---

# NDJSON and JSON Lines

NDJSON, also called JSON Lines, stores one JSON document per line. It is a common
format for logs, exports, event streams, and machine-learning datasets.

`JsonLines` reads and writes NDJSON without external dependencies.

## Read sequentially

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonLines;
import io.github.dhoondlayai.artifact.json.streaming.ParseOptions;

JsonLines.read(inputStream, ParseOptions.DEFAULT, new Consumer<JsonNode>() {
    @Override
    public void accept(JsonNode record) {
        process(record);
    }
});
```

Blank lines are skipped. Each non-blank line is parsed as an independent JSON
document. A malformed line fails the read with a `JsonParseException`.

`JsonLines.read` closes the input stream or reader when it returns.

## Read in parallel

```java
JsonLines.readParallel(inputStream, ParseOptions.DEFAULT, record -> {
    index.add(record);
});
```

`readParallel` uses a virtual-thread-per-task executor. A semaphore limits the
number of in-flight records to at least two and approximately the number of
available processors. This provides bounded memory and backpressure.

Important properties:

- The consumer runs on multiple virtual threads and must be thread-safe.
- Records may arrive out of order. If order matters, collect them with an index
  field or use the sequential read.
- A parse or consumer failure is recorded, later lines are skipped, and the
  failure is rethrown after the executor terminates.
- The input is closed when the method returns.

## Write NDJSON

```java
import java.io.OutputStream;

JsonArray records = loadRecords();
JsonLines.write(outputStream, records);
```

`JsonLines.write(OutputStream, Iterable)` writes one compact document per line,
flushes the UTF-8 writer, and leaves the stream open.

The `Writer` overload does not flush automatically:

```java
try (var writer = Files.newBufferedWriter(path)) {
    JsonLines.write(writer, records);
}
```

For a single record:

```java
JsonLines.writeOne(writer, record);
```

## Round trip

```java
ByteArrayOutputStream out = new ByteArrayOutputStream();
JsonLines.write(out, records);

List<JsonNode> restored = new ArrayList<>();
JsonLines.read(new ByteArrayInputStream(out.toByteArray()), restored::add);
```

## Choosing between NDJSON and a JSON array

| Use case | Recommended API |
| :--- | :--- |
| One document per line | `JsonLines` |
| A single large JSON array | `JsonStreamReader.streamArray` |
| Small in-memory documents | `FastJsonEngine.parse` |
| Reactive pipeline | `JsonFlow.lines` |

## Related pages

- [Streaming arrays](streaming.md)
- [Reactive streams](reactive.md)
- [Parsing and options](parsing.md)
