---
description: A zero-dependency JSON toolkit for Java 25. Parsing, streaming, patching, deep search and editing, reactive streams, queries, and format conversion in one JAR.
---

[![Maven Central](https://img.shields.io/maven-central/v/io.github.dhoondlayai/artifact-json.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22io.github.dhoondlayai%22%20AND%20a:%22artifact-json%22)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://www.oracle.com/java/technologies/downloads/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![Documentation](https://img.shields.io/badge/docs-GitHub%20Pages-blue.svg)](https://dhoondlayai.github.io/artifact-json/)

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

## Why artifact-json

| Area | What you get |
| :--- | :--- |
| Runtime | A single JAR with no transitive dependencies |
| Java version | Built for Java 25 and modern JVM data structures |
| Parsing | `String`, `byte[]`, `ByteBuffer`, `InputStream`, and `Reader` entry points |
| Streaming | Bounded-memory array streaming and virtual-thread NDJSON processing |
| Model | Sealed `JsonNode` hierarchy with pattern matching and typed access |
| Standards | RFC 8259 parsing, RFC 6901 pointers, RFC 6902 patch, RFC 7386 merge patch |
| Search | Iterative deep search with RFC 6901 paths for every match |
| Editing | Create missing containers and set values at any depth in one call |
| Reactive | `java.util.concurrent.Flow` publishers, map, filter, collect, and writers |
| Queries | SQL-like select, where, order, limit, join, and aggregation |
| Conversion | JSON, CSV, XML, YAML, Properties, Markdown, and HTML tables |

## Documentation map

- [Installation and quick start](getting-started.md)
- [Core model](core-model.md)
- [Parsing and options](parsing.md)
- [Streaming arrays](streaming.md)
- [NDJSON](ndjson.md)
- [Serialization](serialization.md)
- [Deep search](search.md)
- [Deep editing](editing.md)
- [JSON Pointer and Patch](pointer-patch.md)
- [Reactive streams](reactive.md)
- [SQL-like queries](query.md)
- [Format conversion](conversion.md)
- [Security and masking](security.md)
- [Data binding and proxies](data-binding.md)
- [Benchmarks](benchmarks.md)
- [Contributing](contributing.md)

## Design principles

1. **In-house code.** Parsing, serialization, search, editing, patching, and streaming are implemented in this repository. There is no runtime delegation to another JSON library.
2. **Predictable behavior.** RFC-based addressing and patching, deterministic canonical output, and explicit exceptions for invalid paths and types.
3. **Modern JVM.** Sealed types, pattern matching, sequenced collections, and virtual threads are used where they improve correctness or throughput.
4. **Bounded resources.** Parse limits, streaming readers, and backpressure-aware reactive publishers make large inputs manageable.

## License

Apache License 2.0. See [LICENSE](https://github.com/dhoondlayai/artifact-json/blob/main/LICENSE).