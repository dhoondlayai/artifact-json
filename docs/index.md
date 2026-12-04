---
description: A zero-dependency JSON toolkit for Java 25. Parsing, streaming, patching, deep search and editing, reactive streams, queries, and format conversion in one jar.
---

[![Maven Central](https://img.shields.io/maven-central/v/io.github.dhoondlayai/artifact-json.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22io.github.dhoondlayai%22%20AND%20a:%22artifact-json%22)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://www.oracle.com/java/technologies/downloads/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![Documentation](https://img.shields.io/badge/docs-GitHub%20Pages-blue.svg)](https://dhoondlayai.github.io/artifact-json/)

# artifact-json

## A single-jar JSON toolkit for Java 25

artifact-json is a complete, zero-dependency JSON library in one jar: a fast
parser, a mutable sealed model, streaming and NDJSON readers, deterministic
serialization, RFC 6901/6902/7386 support, deep search and editing, a reactive
`Flow` bridge, a SQL-like query engine, and native format conversion.

It has **no third-party runtime dependencies**: no external JSON binding library
and no transitive artifacts in the dependency graph. Just add one dependency
and start coding.

## One minute to your first JSON

**Maven:**

```xml
<dependency>
    <groupId>io.github.dhoondlayai</groupId>
    <artifactId>artifact-json</artifactId>
    <version>2.1.2</version>
</dependency>
```

**Gradle:**

```groovy
implementation 'io.github.dhoondlayai:artifact-json:2.1.2'
```

Java 25 or newer is required.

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

## What you can do

| Task | Go to |
|------|-------|
| Install and run your first example | [Getting started](getting-started.md) |
| Understand the sealed `JsonNode` model | [Core model](core-model.md) |
| Parse with safety limits and lossless numbers | [Parsing and options](parsing.md) |
| Stream large arrays in bounded memory | [Streaming arrays](streaming.md) |
| Read and write NDJSON records | [NDJSON](ndjson.md) |
| Serialize compact, pretty, or canonical JSON | [Serialization](serialization.md) |
| Search and edit at any depth | [Deep search](search.md) · [Deep editing](editing.md) |
| Apply JSON Pointer, Patch, and merge patch | [JSON Pointer and Patch](pointer-patch.md) |
| Query JSON with SQL-like syntax | [SQL-like queries](query.md) |
| Process JSON as reactive `Flow` streams | [Reactive streams](reactive.md) |
| Convert between JSON, CSV, XML, YAML, and more | [Format conversion](conversion.md) |
| Parse untrusted input safely and redact secrets | [Security and masking](security.md) |
| Bind Java objects to and from JSON | [Data binding and proxies](data-binding.md) |
| See throughput and bandwidth numbers | [Benchmarks](benchmarks.md) |
| Contribute to the project | [Contributing](contributing.md) |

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
