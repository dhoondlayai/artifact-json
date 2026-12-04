---
description: Java 25 compatibility, thread safety, dependency surface, and platform requirements for artifact-json.
---

# Compatibility

## Java version

artifact-json 2.1 targets **Java 25**. The build sets `--release 25`, and the
library uses JDK APIs introduced after Java 17:

- `SequencedMap`, `SequencedCollection`, and their reversed views for ordered
  object and array traversal.
- `Thread.ofVirtual()` and `Executors.newVirtualThreadPerTaskExecutor()` for
  NDJSON and reactive producers.
- Records, sealed interfaces, and pattern matching throughout the model.

The project does not ship or support a Java 17 build. If you need Java 17,
use artifact-json 2.0.x.

## Runtime dependencies

There are none. The published jar contains the parser, model, streaming layer,
query engine, converters, patching, search, editing, and reactive bridge. It does
not depend on an external JSON binding library, a reactive framework, or any
other transitive artifact.

Test scope uses JUnit 5 only.

## Build tools

Maven:

```xml
<dependency>
    <groupId>io.github.dhoondlayai</groupId>
    <artifactId>artifact-json</artifactId>
    <version>2.1.2</version>
</dependency>
```

Gradle:

```groovy
implementation 'io.github.dhoondlayai:artifact-json:2.1.2'
```

## Thread safety

`JsonValue` is an immutable record and can be shared freely. `JsonObject` and
`JsonArray` are mutable and are not thread-safe. Read-only concurrent access is
safe only after the tree is fully constructed and safely published.

For concurrent processing:

- Use `JsonLines.readParallel(...)` to parse independent NDJSON records on
  virtual threads.
- Use `JsonFlow` publishers, which emit values on a virtual thread and honour
  backpressure through `SubmissionPublisher`.
- Do not append to a shared `JsonArray` from parallel streams without a lock.

## Reactive compatibility

`JsonFlow` uses `java.util.concurrent.Flow`, the reactive-streams SPI in the JDK.
Reactive libraries that support `Flow` can adapt these publishers without adding
artifact-json as a reactive dependency. The library itself does not depend on
any reactive implementation.

## Versioning

The project follows semantic versioning. Version 2.1.0 adds new APIs and raises
the runtime baseline to Java 25. Existing 2.0 APIs remain available unless noted
in the release notes.

## Migration notes from 2.0

- The Java baseline is now 25. Update the compiler release and CI images.
- `JsonObject` is backed by `LinkedHashMap` and exposes `fieldsSequenced()`,
  `putFirst`, and `putLast`.
- `JsonArray` exposes `addFirst`, `addLast`, `removeFirst`, and `removeLast`.
- Deep search (`JsonSearch`), deep editing (`JsonEdit`), and reactive streams
  (`JsonFlow`) are new packages.
- `JsonWriter`, `ParseOptions`, and `JsonLines` are stable public APIs.

## License

Apache License 2.0. See the repository `LICENSE` file.
