# artifact-json

[![Maven Central](https://img.shields.io/maven-central/v/io.github.dhoondlayai/artifact-json.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22io.github.dhoondlayai%22%20AND%20a:%22artifact-json%22)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://www.oracle.com/java/technologies/downloads/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![Documentation](https://img.shields.io/badge/docs-GitHub%20Pages-blue.svg)](https://dhoondlayai.github.io/artifact-json/)

**A zero-dependency JSON library for Java 25.**

artifact-json is a complete JSON toolkit in a single JAR: a fast parser, a mutable sealed model, streaming and NDJSON readers, deterministic serialization, RFC 6901/6902/7386 support, deep search and editing, a reactive `Flow` bridge, a SQL-like query engine, and native format conversion.

It has no third-party runtime dependencies: no external JSON binding library and no transitive artifacts in the dependency graph.

## Why artifact-json

| Area | What you get |
| :--- | :--- |
| Runtime | One JAR with no transitive runtime dependencies |
| Java version | Built for Java 25 and modern JVM data structures |
| Parsing | `String`, `byte[]`, `ByteBuffer`, `InputStream`, and `Reader` entry points |
| Streaming | Byte-oriented, single-pass array streaming and virtual-thread NDJSON processing |
| Model | Sealed `JsonNode` hierarchy with pattern matching and typed access |
| Standards | RFC 8259 parsing, RFC 6901 pointers, RFC 6902 patch, RFC 7386 merge patch |
| Search | Iterative deep search with RFC 6901 paths for every match |
| Editing | Create missing containers and set values at any depth in one call |
| Reactive | `java.util.concurrent.Flow` publishers, map, filter, collect, and writers |
| Queries | SQL-like select, where, order, limit, join, grouping, and aggregation |
| Conversion | JSON, CSV, XML, YAML, Properties, Markdown, and HTML tables |
| Security | Parse limits, safe access, redaction, PII masking, and field validation |

## Install

### Maven

```xml
<dependency>
    <groupId>io.github.dhoondlayai</groupId>
    <artifactId>artifact-json</artifactId>
    <version>2.1.2</version>
</dependency>
```

### Gradle

```groovy
implementation 'io.github.dhoondlayai:artifact-json:2.1.2'
```

> **Requirements:** Java 25 or newer. The library has no runtime dependencies.

## Quick start

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonEdit;
import io.github.dhoondlayai.artifact.json.extensions.JsonPointer;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.streaming.JsonWriter;

// Parse JSON from a text block
JsonNode root = FastJsonEngine.parse("""
        {
          "user": {
            "name": "Ada",
            "roles": ["admin"]
          }
        }
        """);

// Read values with safe navigation
String name = root.get("user").get("name").asText();

// Resolve optional paths using JSON Pointer (RFC 6901)
String city = JsonPointer
        .resolveOptional(root, "/user/address/city")
        .map(JsonNode::asText)
        .orElse("unknown");

// Edit at any depth — creates missing containers automatically
JsonEdit.set(root, "/user/address/city", "London");
JsonEdit.append(root, "/user/roles", "engineer");

// Serialize with canonical (deterministic) output
String canonical = JsonWriter.toCanonicalString(root);
```

The same operations work without a schema, generated classes, or reflection.

## Core capabilities

### Parse with limits

```java
import io.github.dhoondlayai.artifact.json.streaming.ParseOptions;

ParseOptions options = ParseOptions.DEFAULT
        .withMaxDepth(64)
        .withMaxDocumentSize(8L * 1024 * 1024)
        .withLosslessNumbers(true);

JsonNode root = FastJsonEngine.parse(bytes, options);
```

Parse limits reject deeply nested or oversized documents. Lossless mode parses decimals as `BigDecimal` for exact financial values.

### Stream large arrays

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonStreamReader;

try (var reader = new JsonStreamReader(inputStream, ParseOptions.DEFAULT)) {
    reader.streamArray(element -> process(element));
}
```

Memory stays proportional to one element rather than the whole document.

### Read and write NDJSON

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonLines;

JsonLines.read(inputStream, ParseOptions.DEFAULT, record -> process(record));
JsonLines.write(outputStream, records);

// Parallel processing with virtual threads and bounded in-flight records
JsonLines.readParallel(inputStream, ParseOptions.DEFAULT, record -> index.add(record));
```

### Search and edit at any depth

```java
import io.github.dhoondlayai.artifact.json.query.JsonSearch;

for (JsonMatch match : JsonSearch.byKey(root, "status")) {
    JsonEdit.set(root, match.path(), "archived");
}
```

Search returns live nodes and RFC 6901 paths. Editing creates missing intermediate objects and arrays.

### Apply pointers and patches

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonPatch;

JsonNode title = JsonPointer.resolve(root, "/store/books/0/title");
Optional<JsonNode> missing = JsonPointer.resolveOptional(root, "/store/missing");

JsonNode patched = JsonPatch.apply(root, patchArray);       // RFC 6902
JsonNode merged = JsonPatch.mergePatch(root, mergePatch);   // RFC 7386
```

Patch operations work on a deep copy and never mutate the source document.

### Query arrays

```java
import io.github.dhoondlayai.artifact.json.query.JsonQuery;

JsonArray result = JsonQuery.from(orders)
        .select("id", "customerId", "total")
        .whereGt("total", 100.0)
        .whereContains("status", "paid")
        .orderBy("total", true)
        .limit(10)
        .execute();
```

Terminal aggregation methods include `count`, `sum`, `avg`, `min`, `max`, `groupBy`, and `findFirst`.

### Reactive streams

```java
import io.github.dhoondlayai.artifact.json.reactive.JsonFlow;
import java.util.List;

List<JsonNode> active = JsonFlow
        .collect(JsonFlow.filter(
                JsonFlow.lines(inputStream),
                node -> node.get("status").asText().equals("active")))
        .join();
```

`JsonFlow` publishes through the JDK `Flow` API with virtual-thread producers and backpressure. No Reactor or RxJava dependency is required.

### Serialize deterministically

```java
String compact = JsonWriter.toString(root);
String pretty = JsonWriter.toPrettyString(root, 2);
String canonical = JsonWriter.toCanonicalString(root);
```

Canonical output sorts object keys and normalizes numbers for stable equality, cache keys, content hashes, and signatures. It is an in-house deterministic form, not a claim of full RFC 8785 coverage for every JavaScript number edge case.

### Convert formats

```java
import io.github.dhoondlayai.artifact.json.convert.JsonConverter;

String csv = JsonConverter.toCsv(array);
String xml = JsonConverter.toXml(root, "root");
String yaml = JsonConverter.toYaml(root);
String properties = JsonConverter.toProperties(root);
String markdown = JsonConverter.toMarkdownTable(array);
String html = JsonConverter.toHtmlTable(array);
```

CSV and a simple YAML subset can also be read back into JSON.

### Redact sensitive data

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonMasker;

JsonNode safe = new JsonMasker("****")
        .addSensitiveKey("password")
        .addSensitiveKey("ssn")
        .mask(root);
```

Redaction walks the whole tree and returns a new document. The original remains unchanged.

### Bind Java objects

```java
import io.github.dhoondlayai.artifact.json.databind.CustomObjectMapper;

CustomObjectMapper mapper = new CustomObjectMapper();
JsonNode json = mapper.serialize(order);
Order restored = mapper.deserialize(json, Order.class);
```

Annotations cover property names, aliases, ignore rules, naming strategies, inclusion rules, defaults, required fields, validation, virtual fields, unwrapped objects, PII masking, and custom type adapters.

## Documentation

Full documentation, guides, and API examples are published at **https://dhoondlayai.github.io/artifact-json/**.

Key pages:

- [Installation and quick start](docs/getting-started.md)
- [Core model](docs/core-model.md)
- [Parsing and options](docs/parsing.md)
- [Streaming arrays](docs/streaming.md)
- [NDJSON and JSON Lines](docs/ndjson.md)
- [Serialization](docs/serialization.md)
- [Deep search](docs/search.md)
- [Deep editing](docs/editing.md)
- [JSON Pointer and Patch](docs/pointer-patch.md)
- [Reactive streams](docs/reactive.md)
- [SQL-like queries](docs/query.md)
- [Format conversion](docs/conversion.md)
- [Security and masking](docs/security.md)
- [Data binding and proxies](docs/data-binding.md)
- [Benchmarks](docs/benchmarks.md)
- [Contributing](CONTRIBUTING.md)

### Architecture

For a detailed architecture overview including module dependency graphs, data flows, and design principles, see **[ARCHITECTURE.md](ARCHITECTURE.md)**.

```mermaid
graph TD
    JsonNode[JsonNode<br/>sealed interface]
    JsonObject[JsonObject]
    JsonArray[JsonArray]
    JsonValue[JsonValue]
    FastJsonEngine[FastJsonEngine]
    JsonStreamReader[JsonStreamReader]
    JsonWriter[JsonWriter]
    Extensions[Extensions / Higher-level APIs]
    DataBinding[Data Binding Layer]
    TypeAdapter[TypeAdapter SPI]

    JsonNode --> JsonObject
    JsonNode --> JsonArray
    JsonNode --> JsonValue
    JsonObject --> FastJsonEngine
    JsonArray --> FastJsonEngine
    JsonValue --> FastJsonEngine
    JsonObject --> JsonStreamReader
    JsonArray --> JsonStreamReader
    JsonValue --> JsonStreamReader
    JsonObject --> JsonWriter
    JsonArray --> JsonWriter
    JsonValue --> JsonWriter
    FastJsonEngine --> Extensions
    JsonStreamReader --> Extensions
    JsonWriter --> Extensions
    Extensions --> DataBinding
    DataBinding --> TypeAdapter
```

## Build from source

### Windows

```powershell
.\mvnw.cmd -B test
.\mvnw.cmd -B package
```

### Linux and macOS

```bash
./mvnw -B test
./mvnw -B package
```

### Build the documentation

```bash
python -m pip install -r requirements-docs.txt
python -m mkdocs build --strict
python -m mkdocs serve
```

## Benchmarks

In-house measurements on an Intel Core i5-12400 with Oracle JDK 25.0.4 and a 3.22 MiB payload of 20,000 records:

| Operation | Throughput | Bandwidth |
| :--- | ---: | ---: |
| `parse(byte[])` | 106 ops/s | 341.6 MiB/s |
| `parse(String)` | 95 ops/s | 305.2 MiB/s |
| Serialize with `JsonWriter` | 82 ops/s | 264.0 MiB/s |
| Serialize with `toString()` | 66 ops/s | 213.6 MiB/s |
| `streamArray` (`JsonStreamReader`) | streaming | bounded memory |

The parser is tuned for large, deeply nested inputs: SWAR scanning (eight bytes
per word), single-pass byte-oriented streaming with no intermediate `String`,
pre-sized collections, shared `true`/`false`/`null` singletons, and optional key
interning via `ParseOptions.withInternKeys(true)`. Run the harness with a large
record count (for example `1000000`) to measure these paths on your hardware.

These numbers are a regression signal and vary by hardware, JDK, payload shape, and system load. The dependency-free benchmark harness is in the JAR; see [Benchmarks](docs/benchmarks.md) for the full method and additional payload sizes.

## Compatibility

- Java 25 or newer.
- No third-party runtime dependencies.
- The model uses sealed types, records, sequenced collections, and virtual threads where they improve correctness or throughput.
- The library does not require modules, annotation processors, or generated code.

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) for the build, test, documentation, benchmark, and pull request workflow.

For security issues, follow [SECURITY.md](SECURITY.md) and report privately.

## License

Apache License 2.0. See [LICENSE](LICENSE).