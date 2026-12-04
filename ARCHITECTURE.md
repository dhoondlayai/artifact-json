# artifact-json Architecture Document

This document describes the internal architecture of **artifact-json**, a zero-dependency JSON library for Java 25. It is designed to help AI agents quickly understand the codebase structure, key components, and data flows.

---

## 1. Project Overview

**artifact-json** is a single-JAR JSON toolkit with **zero third-party runtime dependencies**. Built for **Java 25**, it leverages modern JVM features:
- Sealed interfaces & pattern matching (`JsonNode` hierarchy)
- Virtual threads (`JsonFlow` reactive streams)
- `VarHandle` + SWAR (SIMD-within-a-register) for fast byte parsing
- `java.util.concurrent.Flow` as the standard reactive bridge

### Core Capabilities
| Module | Purpose |
|--------|---------|
| **Model** (`model/`) | Sealed `JsonNode` hierarchy: `JsonObject`, `JsonArray`, `JsonValue` |
| **Parsing** (`streaming/`) | `FastJsonEngine` — zero-copy, byte-oriented RFC 8259 parser |
| **Streaming** (`streaming/`) | `JsonStreamReader` — pull-based array/NDJSON streaming (bounded memory) |
| **NDJSON** (`streaming/`) | `JsonLines` — parallel virtual-thread NDJSON read/write |
| **Pointer/Patch** (`extensions/`) | RFC 6901 (Pointer), RFC 6902 (Patch), RFC 7386 (Merge Patch) |
| **Search/Edit** (`extensions/`, `query/`) | `JsonSearch` (deep key search), `JsonEdit` (create missing paths) |
| **Query Engine** (`query/`) | `JsonQuery` — in-memory SQL-like engine on `JsonArray` |
| **Reactive** (`reactive/`) | `JsonFlow` — JDK `Flow` publishers, map/filter/collect/write |
| **Serialization** (`streaming/`) | `JsonWriter` — compact, pretty, canonical (deterministic) output |
| **Conversion** (`convert/`) | `JsonConverter` — JSON ↔ CSV, XML, YAML, Properties, Markdown, HTML |
| **Security** (`extensions/`, `validation/`) | `JsonMasker` (PII redaction), `JsonValidator` (schema-less rules) |
| **Data Binding** (`databind/`) | `CustomObjectMapper` / `FastObjectMapper` — annotation-driven POJO ↔ JSON |
| **Codegen** (`codegen/`) | `JsonCodeGenerator` — generates Java records from JSON schemas |

---

## 2. Module Dependency Graph

```
                    ┌─────────────────────┐
                    │     JsonNode        │  (sealed interface)
                    │  (model/JsonNode)   │
                    └──────────┬──────────┘
                               │
         ┌─────────────────────┼─────────────────────┐
         ▼                     ▼                     ▼
┌─────────────────┐   ┌───────────────┐    ┌─────────────────┐
│  JsonObject     │   │  JsonArray    │    │  JsonValue      │
│  (mutable map)  │   │  (mutable list)│   │  (String/Number/│
│                 │   │               │    │   Boolean/Null) │
└────────┬────────┘   └───────┬───────┘    └────────┬────────┘
         │                    │                     │
         │                    │                     │
         └────────────────────┼─────────────────────┘
                              │
         ┌────────────────────┼────────────────────┐
         ▼                    ▼                    ▼
┌────────────────┐   ┌────────────────┐   ┌────────────────┐
│  FastJsonEngine│   │ JsonStreamReader│   │  JsonWriter    │
│  (parse)       │   │ (streamArray)   │   │ (serialize)    │
└───────┬────────┘   └───────┬────────┘   └───────┬────────┘
        │                    │                    │
        ▼                    ▼                    ▼
┌─────────────────────────────────────────────────────────────┐
│                    Extensions / Higher-level APIs            │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐        │
│  │JsonPointer│ │ JsonPatch │ │ JsonEdit  │ │JsonSearch │        │
│  └────┬─────┘ └────┬─────┘ └────┬─────┘ └────┬─────┘        │
│       │            │            │            │               │
│       └────────────┴────────────┴────────────┘               │
│                              │                                 │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐        │
│  │JsonQuery │ │ JsonFlow │ │JsonConverter│ │JsonMasker │        │
│  │(SQL-like)│ │(reactive)│ │(8 formats) │ │(redact)   │        │
│  └────┬─────┘ └────┬─────┘ └────┬─────┘ └────┬─────┘        │
└───────┼─────────────┼────────────┼────────────┼──────────────┘
        │             │            │            │
        ▼             ▼            ▼            ▼
┌─────────────────────────────────────────────────────────────┐
│                      Data Binding Layer                      │
│  ┌─────────────────┐  ┌─────────────────┐                    │
│  │ CustomObjectMapper│ │ FastObjectMapper │                   │
│  │ (annotations)    │ │ (reflection-free)│                    │
│  └────────┬────────┘  └────────┬────────┘                    │
└───────────┼────────────────────┼─────────────────────────────┘
            ▼                    ▼
    ┌─────────────────────────────────────┐
    │         TypeAdapter (SPI)           │
    │    (custom serializers/deserializers)│
    └─────────────────────────────────────┘
```

**Key principle**: All higher-level modules (`JsonPointer`, `JsonQuery`, `JsonFlow`, etc.) operate **only on the `JsonNode` tree** — no separate internal representations, no translation layers.

---

## 3. Core Data Model (`model/`)

### 3.1 Type Hierarchy
```java
public sealed interface JsonNode permits JsonObject, JsonArray, JsonValue { ... }

public final class JsonObject implements JsonNode { ... }   // Map<String, JsonNode>
public final class JsonArray implements JsonNode { ... }    // List<JsonNode>
public final class JsonValue implements JsonNode { ... }    // Object value (String, Number, Boolean, null)
```

### 3.2 Design Decisions
- **Mutable** — `JsonObject.put()`, `JsonArray.add()` modify in place
- **Sealed** — enables exhaustive pattern matching, no `instanceof` chains
- **No getters for collections** — fields/elements accessed via `get(key)`, `get(index)`
- **`deepCopy()`** — structural clone for immutable operations (patch, merge)
- **`toString()` = compact JSON** — `JsonWriter.toPrettyString()`, `toCanonicalString()` for alternatives

### 3.3 Key Methods on `JsonNode`
| Category | Methods |
|----------|---------|
| Type checks | `isObject()`, `isArray()`, `isValue()`, `isNull()`, `isString()`, `isNumber()`, `isBoolean()` |
| Safe casts | `asObject()`, `asArray()`, `asValue()` — throw `JsonTypeException` on mismatch |
| Child access | `get(String key)`, `get(int index)` — return `null` if missing/wrong type |
| Value extraction | `asText()`, `asInt()`, `asLong()`, `asDouble()`, `asBigDecimal()`, `asBoolean()` (with defaults) |
| Path navigation | `find("a.b[0].c")` → `Optional<JsonNode>`, `findAll("key")` → `List<JsonNode>` |
| Equality | `deepEquals(JsonNode)` — structural comparison via canonical string |
| Size | `size()` — fields count / elements count / 1 for values |

---

## 4. Parsing Engine (`streaming/FastJsonEngine.java`)

### 4.1 Architecture
```
Input Sources → FastJsonEngine.parse() → Parser (inner class) → JsonNode tree
     │                                              │
     │                                              ├─ SWAR byte scanning (8 bytes/word)
     │                                              ├─ Manual integer parsing (no substring)
     │                                              ├─ String fast-path (single String ctor)
     │                                              ├─ Escape handling (StringBuilder slow-path)
     │                                              ├─ Lossless numbers (BigDecimal/BigInteger)
     │                                              └─ Depth / size / string length limits
     │
     └─ String, byte[], ByteBuffer, InputStream, Reader
```

### 4.2 Performance Techniques
| Technique | Implementation |
|-----------|----------------|
| **SWAR whitespace/quote scan** | `VarHandle` + `MethodHandles.byteArrayViewVarHandle` processes 8 bytes per loop |
| **Integer parsing** | Manual digit accumulation in `long` (negative space for `Long.MIN_VALUE`) |
| **String allocation** | Fast path: single `new String(byte[], off, len, ISO_8859_1/UTF_8)`; slow path only on escapes |
| **Key interning** | Optional `HashMap<String,String>` for repeated object keys (`ParseOptions.internKeys()`) |
| **Pre-sized collections** | `JsonObject(int initialCapacity)`, `JsonArray(int initialCapacity)` |

### 4.3 ParseOptions (Builder)
```java
ParseOptions.DEFAULT
    .withMaxDepth(64)
    .withMaxDocumentSize(8 * 1024 * 1024)
    .withMaxStringLength(1_000_000)
    .withLosslessNumbers(true)      // BigDecimal for decimals
    .withInternKeys(true)           // intern repeated keys
    .withInitialCapacity(16)        // pre-size collections
```

---

## 5. Streaming Reader (`streaming/JsonStreamReader.java`)

### 5.1 Purpose
Process **root-level JSON arrays** or **NDJSON** with memory bounded by the **largest single element**, not the document size.

### 5.2 Architecture
```
InputStream → JsonStreamReader (64KB buffer) → ByteBuf (growable)
     │                                              │
     │                                              ├─ State machine: depth counter + inString/escaped flags
     │                                              ├─ Collects bytes until container closes (depth == 0)
     │                                              ├─ Delegates to FastJsonEngine.parseRange() per element
     │                                              └─ Yields JsonNode to Consumer
     │
     └─ Methods:
         streamArray(Consumer<JsonNode>)        // root array elements
         streamFilteredArray(field, value, ...) // server-side filter
         streamLines(Consumer<JsonNode>)        // NDJSON (one JSON per line)
         readFull()                             // load all (fallback)
```

### 5.3 Key Implementation Detail
The reader **does not fully parse** while scanning — it tracks bracket/brace depth and string escapes to find element boundaries, then hands the byte slice to `FastJsonEngine.parseRange()` for actual parsing.

---

## 6. NDJSON & Parallel Processing (`streaming/JsonLines.java`)

### 6.1 Sequential
```java
JsonLines.read(inputStream, options, record -> process(record));
JsonLines.write(outputStream, records);
```

### 6.2 Parallel (Virtual Threads)
```java
// Bounded in-flight records, virtual-thread per record
JsonLines.readParallel(inputStream, options, record -> index.add(record));

// Configurable parallelism
JsonLines.readParallel(inputStream, options, 
    record -> process(record), 
    Runtime.getRuntime().availableProcessors() * 2);
```

### 6.3 Architecture
- Uses `ExecutorService` backed by **virtual threads** (`Executors.newVirtualThreadPerTaskExecutor()`)
- `Semaphore` limits in-flight records (backpressure)
- Each task: parse line → callback → release permit

---

## 7. JSON Pointer / Patch / Merge Patch (`extensions/`)

### 7.1 JsonPointer (RFC 6901)
```java
JsonNode title = JsonPointer.resolve(root, "/store/books/0/title");
Optional<JsonNode> missing = JsonPointer.resolveOptional(root, "/store/missing");
```
- Unescapes `~0` → `~`, `~1` → `/`
- Creates intermediate containers via `JsonEdit` when setting

### 7.2 JsonPatch (RFC 6902)
```java
JsonNode patched = JsonPatch.apply(root, patchArray);  // deep copy, never mutates source
```
Operations: `add`, `remove`, `replace`, `move`, `copy`, `test`

### 7.3 JsonMergePatch (RFC 7386)
```java
JsonNode merged = JsonPatch.mergePatch(root, mergePatch);
```
- `null` value = remove key
- Recursive object merge

---

## 8. Search & Edit (`extensions/JsonSearch.java`, `extensions/JsonEdit.java`)

### 8.1 JsonSearch
```java
for (JsonMatch match : JsonSearch.byKey(root, "status")) {
    // match.path() → RFC 6901 pointer (e.g., "/orders/3/status")
    // match.node() → live JsonNode
    JsonEdit.set(root, match.path(), "archived");
}
```
- Iterative DFS (stack-based, no recursion limit)
- Returns `JsonMatch` with both **path** and **live node**

### 8.2 JsonEdit
```java
JsonEdit.set(root, "/user/address/city", "London");      // creates missing objects
JsonEdit.append(root, "/user/roles", "engineer");        // creates array if missing
JsonEdit.remove(root, "/user/address");
```
- Single-call deep mutation with auto-creation of intermediate containers

---

## 9. Query Engine (`query/JsonQuery.java`)

### 9.1 Architecture
```
JsonArray source → JsonQuery builder → Stream<JsonObject> pipeline → JsonArray result
                         │
                         ├─ select / selectAs          (projection)
                         ├─ where* predicates          (filter, AND/OR)
                         ├─ orderBy / thenBy           (sorting)
                         ├─ limit / offset / page      (pagination)
                         ├─ distinct                   (deduplication)
                         ├─ parallel()                 (parallelStream)
                         ├─ join(right, leftKey, rightKey)  (hash join)
                         ├─ groupBy(field)             (Map<String, JsonArray>)
                         └─ Terminal: count/sum/avg/min/max/findFirst
```

### 9.2 Execution Flow (`execute()`)
1. Build `rightIndex` HashMap for JOIN (if used)
2. Create stream: `source.stream()` or `source.parallelStream()`
3. Filter to `JsonObject` → apply `whereClause` predicates
4. Sort (if `orderBy`)
5. Skip/limit (pagination)
6. Collect to `List<JsonObject>`
7. Apply `distinct` (by JSON string)
8. For each row: apply transformers → project (SELECT + JOIN merge) → add to result array

### 9.3 Aggregation (Terminal, no `execute()`)
```java
long count = query.count();
double sum = query.sum("amount");
OptionalDouble avg = query.avg("score");
Map<String, JsonArray> groups = query.groupBy("category");
```

---

## 10. Reactive Streams (`reactive/JsonFlow.java`)

### 10.1 Architecture
```
Publisher Sources → Operators → Terminal Operations
       │                │                │
       │                ├─ map(fn)       ├─ collect() → CompletableFuture<List<JsonNode>>
       │                ├─ filter(pred)  ├─ writeLines(pub, out) → CompletableFuture<Void>
       │                └─ (chainable)   └─ writeArray(pub, out) → CompletableFuture<Void>
       │
       ├─ array(InputStream)     // root JSON array elements
       ├─ lines(InputStream)     // NDJSON
       ├─ document(InputStream)  // single document
       ├─ from(Iterable/JsonArray) // in-memory
```

### 10.2 Implementation Details
- **Zero dependencies** — uses only `java.util.concurrent.Flow` + `SubmissionPublisher`
- **Virtual threads** — each publisher runs producer in `Thread.ofVirtual().start()`
- **Backpressure** — `SubmissionPublisher` handles demand via `request(n)`
- **Bridge pattern** — operators (`map`, `filter`) create new `SubmissionPublisher` and subscribe to upstream with `BaseSubscriber` that requests 1 at a time

### 10.3 BaseSubscriber
```java
abstract class BaseSubscriber implements Flow.Subscriber<JsonNode> {
    Flow.Subscription subscription;
    onSubscribe(s) { subscription = s; s.request(1); }
    requestOne() { subscription.request(1); }
    cancel() { subscription.cancel(); }
}
```

---

## 11. Serialization (`streaming/JsonWriter.java`)

### 11.1 Output Modes
```java
String compact  = JsonWriter.toString(root);              // no whitespace
String pretty   = JsonWriter.toPrettyString(root, 2);     // indented
String canonical= JsonWriter.toCanonicalString(root);     // sorted keys, normalized numbers
```

### 11.2 Canonical Form (Deterministic)
- Object keys sorted lexicographically (UTF-16 code units)
- Numbers normalized: no leading zeros, no trailing zeros in fraction, no `+` exponent
- Used for: cache keys, content hashes, signatures, equality checks

### 11.3 Streaming Write
```java
JsonWriter.write(node, appendable);  // writes directly to Appendable (Writer, StringBuilder)
JsonWriter.write(node, outputStream); // via OutputStreamWriter
```

---

## 12. Format Conversion (`convert/JsonConverter.java`)

### 12.1 Supported Formats (Bidirectional where noted)
| Format | Read | Write | Notes |
|--------|------|-------|-------|
| CSV | ✓ | ✓ | Header row, configurable delimiter |
| XML | ✗ | ✓ | Root element name configurable |
| YAML | ✓ (subset) | ✓ | Basic YAML 1.2 subset |
| Properties | ✓ | ✓ | Flat key=value |
| Markdown Table | ✗ | ✓ | GitHub-flavored |
| HTML Table | ✗ | ✓ | `<table><thead>...` |

### 12.2 Architecture
- **JSON → Target**: Walk `JsonNode` tree, emit format-specific representation
- **Target → JSON**: Parse target format into intermediate structure, build `JsonNode` tree
- No external libraries — pure Java implementation

---

## 13. Security & Masking (`extensions/JsonMasker.java`, `validation/JsonValidator.java`)

### 13.1 JsonMasker (PII Redaction)
```java
JsonNode safe = new JsonMasker("****")
    .addSensitiveKey("password")
    .addSensitiveKey("ssn")
    .addSensitiveKeyPattern(".*_secret$")
    .mask(root);  // returns NEW tree, original unchanged
```
- Deep walk, creates new nodes for masked values
- Configurable mask string, key patterns (regex), value patterns

### 13.2 JsonValidator
```java
JsonValidator validator = JsonValidator.builder()
    .requireField("id", JsonNode::isNumber)
    .requireField("email", n -> n.isString() && n.asText().contains("@"))
    .maxDepth(10)
    .maxStringLength(1000)
    .build();

ValidationResult result = validator.validate(root);
// result.isValid(), result.errors() → List<ValidationError>
```
- Schema-less, rule-based validation
- Composable rules: required fields, type checks, custom predicates, structural limits

---

## 14. Data Binding (`databind/`)

### 14.1 CustomObjectMapper (Annotation-Driven)
```java
CustomObjectMapper mapper = new CustomObjectMapper();
JsonNode json = mapper.serialize(order);
Order restored = mapper.deserialize(json, Order.class);
```

#### Supported Annotations
| Annotation | Purpose |
|------------|---------|
| `@JsonProperty("name")` | Field name override |
| `@JsonAlias("alt1", "alt2")` | Alternative names for deserialization |
| `@JsonIgnore` | Exclude field |
| `@JsonInclude(Include.NON_NULL)` | Conditional inclusion |
| `@JsonNaming(PropertyNamingStrategy.SnakeCase.class)` | Naming strategy |
| `@JsonFormat(pattern = "yyyy-MM-dd")` | Date/number formatting |
| `@JsonDefault("value")` | Default for missing fields |
| `@JsonValidate` | Custom validation |
| `@JsonVirtual` | Computed field (serialize only) |
| `@JsonUnwrapped` | Flatten nested object |
| `@JsonFlatten` | Flatten map/collection |
| `@JsonReadOnly` / `@JsonWriteOnly` | Direction control |
| `@PII` | Auto-mask via `JsonMasker` |
| `@JsonTypeAdapter(CustomAdapter.class)` | Custom serializer/deserializer |

### 14.2 FastObjectMapper (Reflection-Free)
- Uses `MethodHandles` + `VarHandle` for field access
- No runtime reflection, no annotation processing
- Faster for hot paths, fewer features

### 14.3 TypeAdapter (SPI)
```java
public interface TypeAdapter<T> {
    JsonNode serialize(T value);
    T deserialize(JsonNode node);
}
```
Registered via `CustomObjectMapper.registerAdapter(type, adapter)`.

---

## 15. Code Generation (`codegen/JsonCodeGenerator.java`)

### 15.1 Purpose
Generate Java **records** from JSON sample or schema.

### 15.2 Usage
```java
JsonCodeGenerator generator = new JsonCodeGenerator()
    .setPackageName("com.example.model")
    .setClassName("User")
    .setGenerateBuilder(true)
    .setUseAnnotations(true);

String javaCode = generator.generate(jsonSample);
// or from JSON Schema
String javaCode = generator.generateFromSchema(jsonSchema);
```

### 15.3 Output Features
- Java records with `JsonProperty` annotations
- Optional builder pattern
- Nested records for nested objects
- Collections for arrays
- `BigDecimal` for lossless numbers option

---

## 16. Exception Hierarchy (`exception/`)

```
JsonException (base)
├── JsonParseException      // parsing errors (with line/column)
├── JsonTypeException       // wrong type casts
├── JsonPathException       // JsonPointer path errors
├── JsonPatchException      // patch application errors
├── JsonQueryException      // query execution errors
├── JsonMappingException    // data binding errors
└── JsonConversionException // format conversion errors
```

All carry structured context (path, line, column, offending value).

---

## 17. Build & Testing

### 17.1 Build (Maven)
```xml
<properties>
    <maven.compiler.release>25</maven.compiler.release>
</properties>
<!-- Zero runtime dependencies -->
<dependencies>
    <dependency> <!-- test only --> junit-jupiter </dependency>
</dependencies>
```

### 17.2 Test Organization
```
src/test/java/io/github/dhoondlayai/artifact/json/
├── *.java                          // Core model, parsing, streaming tests
├── convert/                        // JsonConverter tests
├── databind/                       // CustomObjectMapper, TypeAdapter tests
├── extensions/                     // JsonPointer, Patch, Edit, Search, Masker tests
├── query/                          // JsonQuery tests (SQL-like, join, aggregation)
├── reactive/                       // JsonFlow tests
├── streaming/                      // FastJsonEngine, JsonStreamReader, JsonLines tests
└── validation/                     // JsonValidator tests
```

### 17.3 Benchmarks
- In-jar harness: `JsonBenchmark` (runnable via `java -jar artifact-json.jar benchmark`)
- Measures: parse throughput, serialize throughput, query throughput
- Test payloads: 20K records / 3.22 MiB, various shapes

---

## 18. Key Design Principles for AI Agents

| Principle | Implication |
|-----------|-------------|
| **Single source of truth** | All modules operate on `JsonNode` tree — no parallel representations |
| **Zero dependencies** | No external JARs at runtime — all algorithms implemented in-tree |
| **Java 25 features** | Sealed types, virtual threads, `VarHandle`, pattern matching used throughout |
| **Mutable model + immutable operations** | `JsonNode` mutable; `deepCopy()`, patch, merge return new trees |
| **Bounded memory streaming** | `JsonStreamReader` / `JsonLines` memory ∝ largest element, not document |
| **Standards compliance** | RFC 8259, 6901, 6902, 7386 implemented faithfully |
| **Deterministic output** | Canonical serialization for hashing/signing |
| **Backpressure-aware reactive** | `JsonFlow` uses JDK `Flow` + virtual threads, no blocking I/O |

---

## 19. Quick Navigation for Common Tasks

| Task | Entry Point |
|------|-------------|
| Parse JSON string/bytes | `FastJsonEngine.parse(...)` |
| Stream large array | `new JsonStreamReader(in).streamArray(consumer)` |
| Read NDJSON | `JsonLines.read(in, opts, consumer)` |
| Parallel NDJSON | `JsonLines.readParallel(in, opts, consumer)` |
| Deep search by key | `JsonSearch.byKey(root, "key")` |
| Edit at path (auto-create) | `JsonEdit.set(root, "/a/b/c", value)` |
| JSON Pointer resolve | `JsonPointer.resolve(root, "/a/b/c")` |
| Apply RFC 6902 patch | `JsonPatch.apply(root, patchArray)` |
| SQL-like query | `JsonQuery.from(array).select(...).where(...).execute()` |
| Reactive stream from file | `JsonFlow.lines(inputStream)` |
| Canonical serialization | `JsonWriter.toCanonicalString(root)` |
| Convert to CSV/XML/YAML | `JsonConverter.toCsv(array)` etc. |
| Redact PII | `new JsonMasker("****").addSensitiveKey("pwd").mask(root)` |
| Validate structure | `JsonValidator.builder().requireField(...).build().validate(root)` |
| POJO ↔ JSON | `new CustomObjectMapper().serialize(obj)` / `.deserialize(json, Type.class)` |
| Generate Java records | `new JsonCodeGenerator().generate(jsonSample)` |

---

## 20. File Structure Summary

```
src/main/java/io/github/dhoondlayai/artifact/json/
├── model/              # JsonNode, JsonObject, JsonArray, JsonValue, JsonTraversal, JsonMerger
├── streaming/          # FastJsonEngine, JsonStreamReader, JsonLines, JsonWriter, ParseOptions, JsonParser, JsonNodeVisitor
├── extensions/         # JsonPointer, JsonPatch, JsonEdit, JsonSearch, JsonMasker, JsonExpression, JsonToXml, JsonShield
├── query/              # JsonQuery, JsonSearch, JsonMatch
├── reactive/           # JsonFlow
├── convert/            # JsonConverter
├── validation/         # JsonValidator
├── databind/           # CustomObjectMapper, FastObjectMapper, TypeAdapter
├── codegen/            # JsonCodeGenerator
├── annotation/         # All @Json* annotations, @PII
├── proxy/              # JsonProxy (dynamic proxy for JsonObject)
├── exception/          # Exception hierarchy
├── audit/              # JsonAuditor (change tracking)
├── bench/              # JsonBenchmark
└── ArtifactJsonProjectDemo.java  // Main class for fat JAR demo
```

---

*This architecture document is maintained alongside the codebase. Update it when adding new modules or changing core designs.*