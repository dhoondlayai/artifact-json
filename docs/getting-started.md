---
description: Install artifact-json and get started with parsing, modifying, serializing, streaming, and reactive processing.
---

# Installation and quick start

## Requirements

- **Java 25 or newer.**
- Maven 3.9+ or Gradle 8+ for building from source.

artifact-json has no runtime dependencies. The only test dependency is JUnit 5.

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

## Parse and read

```java
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.model.JsonObject;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;

// Parse JSON from a text block
JsonNode root = FastJsonEngine.parse("""
        {
          "company": "Dhoondlay",
          "active": true,
          "users": ["Ada", "Grace", "Linus"]
        }
        """);

// Safe navigation with typed accessors
JsonObject object = root.asObject();
String company = object.getString("company").orElse("unknown");
int userCount = object.getArray("users").orElseThrow().size();
```

> **Note:** `asObject()` and `asArray()` throw a descriptive `JsonTypeException` when the node has a different type. Use `isObject()` and `isArray()` when the type is not known in advance.

## Modify

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonEdit;
import io.github.dhoondlayai.artifact.json.model.JsonValue;

// Add a field at the root
root.asObject().put("version", new JsonValue(2.1));

// Edit at any depth — creates missing intermediate objects and arrays
JsonEdit.set(root, "/metadata/deployed/region", "eu-west-1");
JsonEdit.append(root, "/users", "Barbara");
```

> **Tip:** `JsonEdit` creates missing intermediate objects and arrays. See [Deep editing](editing.md) for the full API.

## Serialize

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonWriter;

String compact = JsonWriter.toString(root);
String pretty = JsonWriter.toPrettyString(root, 2);
String canonical = JsonWriter.toCanonicalString(root);
```

> **Note:** Use `JsonWriter.write(root, outputStream)` to write directly to a stream without building an intermediate string.

## Stream an array

!!! note "Use streaming for large arrays"
    `JsonStreamReader` keeps memory proportional to one element rather than the whole document. Use it instead of `FastJsonEngine.parse` for large inputs.

```java
import io.github.dhoondlayai.artifact.json.streaming.JsonStreamReader;
import io.github.dhoondlayai.artifact.json.streaming.ParseOptions;

try (var reader = new JsonStreamReader(inputStream, ParseOptions.DEFAULT)) {
    reader.streamArray(node -> process(node));
}
```

See [Streaming arrays](streaming.md) and [NDJSON](ndjson.md) for large-data processing.

## Reactive processing

```java
import io.github.dhoondlayai.artifact.json.reactive.JsonFlow;
import java.util.List;

List<JsonNode> records = JsonFlow
        .collect(JsonFlow.filter(
                JsonFlow.lines(inputStream),
                node -> node.get("status").asText().equals("active")))
        .join();
```

See [Reactive streams](reactive.md) for map, filter, collect, and writers.

## Build from source

!!! tip "Java 25 required"
    artifact-json is built for Java 25 and uses sealed types, records, sequenced collections, and virtual threads. Older JDKs are not supported.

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

## Build this documentation

```bash
python -m pip install -r requirements-docs.txt
python -m mkdocs serve
```

Build a static site into `site/`:

```bash
python -m mkdocs build --strict
```

## Next steps

- [Core model](core-model.md)
- [Parsing and options](parsing.md)
- [Deep search](search.md)
- [SQL-like queries](query.md)
- [Benchmarks](benchmarks.md)