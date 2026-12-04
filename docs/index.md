# artifact-json

**A zero-dependency JSON library for Java 25.**

[![Maven Central](https://img.shields.io/maven-central/v/io.github.dhoondlayai/artifact-json.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22io.github.dhoondlayai%22%20AND%20a:%22artifact-json%22)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://www.oracle.com/java/technologies/downloads/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

artifact-json is a complete JSON toolkit in a single jar: a fast parser, a mutable
sealed model, streaming and NDJSON readers, deterministic serialization,
RFC 6901/6902/7386 support, deep search and editing, a reactive `Flow` bridge, a
SQL-like query engine, and native format conversion.

It has **no third-party runtime dependencies**: no external JSON binding library
and no transitive artifacts in the dependency graph.

## Why artifact-json

| Area | What you get |
| :--- | :--- |
| Runtime | A single jar with no transitive dependencies |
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

## Quick start

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonEdit;
import io.github.dhoondlayai.artifact.json.extensions.JsonPointer;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.streaming.JsonWriter;

JsonNode root = FastJsonEngine.parse("""
        {
          "user": {
            "name": "Ada",
            "roles": ["admin"]
          }
        }
        """);

String name = root.get("user").get("name").asText();

String city = JsonPointer
        .resolveOptional(root, "/user/address/city")
        .map(JsonNode::asText)
        .orElse("unknown");

JsonEdit.set(root, "/user/address/city", "London");
JsonEdit.append(root, "/user/roles", "engineer");

String canonical = JsonWriter.toCanonicalString(root);
```

The same operations work without a schema, generated classes, or reflection.

## Install

Maven:

```xml
<dependency>
    <groupId>io.github.dhoondlayai</groupId>
    <artifactId>artifact-json</artifactId>
    <version>2.1.0</version>
</dependency>
```

Gradle:

```groovy
implementation 'io.github.dhoondlayai:artifact-json:2.1.0'
```

Java 25 or newer is required. The library has no runtime dependencies.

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

1. **In-house code.** Parsing, serialization, search, editing, patching, and
   streaming are implemented in this repository. There is no runtime delegation
   to another JSON library.
2. **Predictable behavior.** RFC-based addressing and patching, deterministic
   canonical output, and explicit exceptions for invalid paths and types.
3. **Modern JVM.** Sealed types, pattern matching, sequenced collections, and
   virtual threads are used where they improve correctness or throughput.
4. **Bounded resources.** Parse limits, streaming readers, and backpressure-aware
   reactive publishers make large inputs manageable.

## License

Apache License 2.0. See [LICENSE](https://github.com/dhoondlayai/artifact-json/blob/main/LICENSE).
