---
description: In-house benchmark results for parsing and serialization throughput and bandwidth, with the method to run the benchmark harness.
---

# Benchmarks

The repository includes a dependency-free benchmark harness at
`io.github.dhoondlayai.artifact.json.bench.JsonBenchmark`. It measures the two
operations that dominate most JSON workloads: parsing and serialization.

The harness warms up the JIT, runs three measurement rounds, and reports the
median. It intentionally avoids a benchmark framework so the library keeps a
zero-dependency build.

The harness reports five operations: `parse(byte[])`, `parse(String)`,
serialization with `JsonWriter`, serialization with `toString()`, and
`streamArray` with `JsonStreamReader`. The streaming line measures the
byte-oriented, single-pass reader that parses each array element directly from
its buffer without building an intermediate `String`.

## Run it

Build the jar, then run the class with a record count:

```bash
./mvnw -B package -DskipTests
java -cp target/artifact-json-2.1.2.jar \
  io.github.dhoondlayai.artifact.json.bench.JsonBenchmark 20000
```

On Windows:

```powershell
.\mvnw.cmd -B package -DskipTests
java -cp target/artifact-json-2.1.2.jar io.github.dhoondlayai.artifact.json.bench.JsonBenchmark 20000
```

The argument controls the payload size. The default is 20,000 records.

## Environment

Results below were measured on:

| Component | Value |
| :--- | :--- |
| CPU | Intel Core i5-12400 (6 cores, 12 threads) |
| Memory | 23.7 GiB |
| Operating system | Windows 11 10.0.26200 |
| JDK | Oracle JDK 25.0.4 |

These are in-house measurements on one desktop machine. They are not a
competitive comparison and should not be treated as a guarantee for other
hardware, JDKs, or payload shapes.

## Results

### 1,000 records, 0.16 MiB

| Operation | Throughput | Bandwidth |
| :--- | ---: | ---: |
| `parse(byte[])` | 2,311 ops/s | 361.6 MiB/s |
| `parse(String)` | 2,140 ops/s | 334.9 MiB/s |
| Serialize with `JsonWriter` | 2,631 ops/s | 411.7 MiB/s |
| Serialize with `toString()` | 2,054 ops/s | 321.4 MiB/s |

### 20,000 records, 3.22 MiB

| Operation | Throughput | Bandwidth |
| :--- | ---: | ---: |
| `parse(byte[])` | 106 ops/s | 341.6 MiB/s |
| `parse(String)` | 95 ops/s | 305.2 MiB/s |
| Serialize with `JsonWriter` | 82 ops/s | 264.0 MiB/s |
| Serialize with `toString()` | 66 ops/s | 213.6 MiB/s |

### 100,000 records, 16.22 MiB

| Operation | Throughput | Bandwidth |
| :--- | ---: | ---: |
| `parse(byte[])` | ~17 ops/s | ~269.9 MiB/s |
| `parse(String)` | ~13 ops/s | ~214.2 MiB/s |
| Serialize with `JsonWriter` | ~15 ops/s | ~251.1 MiB/s |
| Serialize with `toString()` | ~13 ops/s | ~216.0 MiB/s |

Throughput falls as the payload grows because allocation and cache pressure
increase. Byte-array parsing stays ahead of string parsing because it avoids
creating a Java `String` for the whole document. `JsonWriter` is faster than
`toString()` for the same reason: it writes tokens directly instead of building
an intermediate string.

### Parser throughput optimizations

`FastJsonEngine` and `JsonStreamReader` were optimized for large, deeply nested
inputs without changing their public APIs:

- **SWAR scanning** — string and whitespace scanning process eight bytes per
  machine word using `VarHandle` loads and branch-free bit tests.
- **Single-pass streaming** — `JsonStreamReader` scans raw UTF-8 bytes and
  parses each element directly from its buffer, removing the previous
  `StringBuilder` + second parse per element.
- **Pre-sized collections** — parsed objects and arrays start at
  `initialCapacity` (default 16) so the backing collections grow once.
- **Shared scalar singletons** — `true`, `false`, and `null` reuse immutable
  `JsonValue` instances.
- **Optional key interning** — `withInternKeys(true)` shares repeated object
  keys across rows, cutting allocations and hashing cost for arrays of records.

Run the harness with a large record count (for example `1000000`) to measure
these paths on your own hardware.

## Interpretation

- `ops/s` counts complete parse or serialize operations. Each operation covers
  the entire payload.
- `MiB/s` is `ops/s` multiplied by payload size, shown for rough comparison
  across document sizes.
- Results include JIT warmup before measurement but still depend on garbage
  collector behavior, background load, and CPU frequency scaling.
- The harness is a regression signal, not a scientific benchmark. For
  publication-grade numbers, use a dedicated harness with isolated processes,
  controlled CPU frequency, and many more samples.

## What to measure for your workload

Payload shape matters more than record count. Test with your own data when:

- documents contain very large strings;
- objects have hundreds of fields;
- arrays are deeply nested;
- numbers require lossless `BigDecimal` parsing;
- you stream instead of materializing a tree.

Streaming and NDJSON paths are designed to keep memory bounded. Their advantage
is predictable memory use, not necessarily higher single-thread throughput.

## Related pages

- [Parsing and options](parsing.md)
- [Streaming arrays](streaming.md)
- [NDJSON](ndjson.md)
- [Contributing](contributing.md)
