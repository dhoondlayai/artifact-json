---
description: Security controls for parsing untrusted input: bounds, safe access with JsonShield, redaction with JsonMasker, PII annotations, validation, and audit trails.
---

# Security and masking

artifact-json is designed for services that parse untrusted input and for code
that must redact sensitive values before logging or returning a response.

## Dependency surface

The published jar has no third-party runtime dependencies. Its runtime dependency
graph contains no external JSON binding library, logging facade, collection
library, or other transitive artifact. This removes third-party runtime CVE
exposure from the dependency graph; it does not mean the JDK itself can never have
a vulnerability. Keep your JDK patched.

The build uses JUnit only for tests.

## Bound parser resources

`ParseOptions` limits work before a hostile payload can exhaust memory or the
stack.

```java
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.streaming.ParseOptions;

ParseOptions options = ParseOptions.DEFAULT
        .withMaxDepth(64)
        .withMaxDocumentSize(8L * 1024 * 1024)
        .withMaxStringLength(1_000_000);

JsonNode root = FastJsonEngine.parse(untrustedBytes, options);
```

| Option | Default | Purpose |
| :--- | :--- | :--- |
| `maxDepth` | `1000` | Rejects deeply nested payloads |
| `maxStringLength` | `64 MiB` | Bounds one string allocation |
| `maxDocumentSize` | `-1` (unlimited) | Rejects an oversized document |
| `losslessNumbers` | `false` | Parses decimals as `BigDecimal` when enabled |

`-1` disables a limit, and `ParseOptions.unlimited()` disables all limits. Use it
only for trusted input.

Set `maxDocumentSize` for request bodies. For byte arrays and strings the whole
input is already in memory; the limit rejects it before a tree is built. For an
`InputStream`, the engine reads the stream and then checks the size, so combine
the limit with a bounded transport or a streaming reader.

## Safe access with defaults

`JsonShield` provides dot-path access that never throws for a missing or
mismatched value:

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonShield;

JsonShield config = new JsonShield(root);

String host = config.getString("server.host", "localhost");
int port = config.getInt("server.port", 8080);
long timeout = config.getLong("timeout.ms", 30_000L);
double ratio = config.getDouble("sampling.ratio", 0.1);
boolean debug = config.getBoolean("logging.debug", false);

Optional<JsonNode> raw = config.get("server");
boolean present = config.exists("server.host");
```

Dot paths support array indexes:

```java
String firstRole = config.getString("users[0].role", "guest");
```

Use `JsonPointer` when you need RFC 6901 addressing or a clear exception for a
malformed path.

## Redaction

Both redactors return a new tree and leave the original unchanged. Matching is
case-insensitive at every nesting level.

`JsonShield.redact` replaces matching values with `"[REDACTED]"`:

```java
JsonNode safe = new JsonShield(root).redact("password", "token", "ssn");
```

`JsonMasker` uses a configurable mask string and a reusable key set:

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonMasker;

JsonMasker masker = new JsonMasker("****")
        .addSensitiveKey("password")
        .addSensitiveKey("credit_card")
        .addSensitiveKey("ssn");

JsonNode masked = masker.mask(root);
```

Only object fields with a matching key are masked. A sensitive key whose value is
an object or array is replaced by the mask string, so its children are not
exposed.

## PII annotations

`CustomObjectMapper` masks fields marked with `@PII` during serialization and
never reads them during deserialization:

```java
import io.github.dhoondlayai.artifact.json.annotation.PII;

public class Patient {
    private String name;

    @PII(mask = "***-**-****")
    private String ssn;
}
```

The default mask is `"****"`. `@PII` is useful when the model itself defines
which fields are sensitive. Use a tree-level masker when the model is not under
your control.

## Field-level validation

`JsonValidator` checks a set of dot paths and returns the failed paths:

```java
import io.github.dhoondlayai.artifact.json.validation.JsonValidator;

List<String> violations = new JsonValidator()
        .isString("user.name")
        .isNumber("user.age")
        .require("user.email", node -> node.asText().contains("@"))
        .verify(root);
```

An empty list means every rule passed. A missing path is a violation.
`require` accepts any `Predicate<JsonNode>`.

Validation is explicit: parsing does not run schema rules automatically.

## Audit trails

`JsonAuditor` records changes that application code reports to it:

```java
import io.github.dhoondlayai.artifact.json.audit.JsonAuditor;

JsonAuditor auditor = new JsonAuditor();
auditor.trackChange("set", "/user/email", oldEmail, newEmail);

List<JsonAuditor.AuditLog> history = auditor.getHistory();
```

It is a manual audit log, not an automatic interceptor on every mutation. Pair it
with a narrow mutation service that records each accepted change.

## Patch and pointer safety

- `JsonPatch.apply` and `JsonPatch.mergePatch` work on a deep copy and do not
  mutate the input document.
- Invalid pointers, out-of-range indices, failed `test` operations, and missing
  paths raise `JsonPathException` or `JsonPatchException`.
- Apply patches inside a try block and reject the whole change when any operation
  fails. Do not return a partially transformed document.
- Treat generated patches as untrusted input until reviewed.

## Logging guidance

!!! warning "Never log raw request bodies"
    Do not put raw request bodies into exception messages in production, and never
    log access tokens from headers, query strings, or JSON fields. Redact secrets
    before logging, tracing, or returning an error payload.

1. Parse with explicit limits.
2. Validate required fields before use.
3. Redact secrets before logging, tracing, or returning an error payload.
4. Never put raw request bodies into exception messages in production.
5. Do not log access tokens from headers, query strings, or JSON fields.

## Thread safety

`ParseOptions` and `JsonValue` are immutable and safe to share. `JsonObject` and
`JsonArray` are mutable and unsynchronized. Do not mutate one tree from multiple
threads without coordination. Parallel NDJSON processing gives each consumer call
its own parsed record, but the consumer itself must be thread-safe.

## Related pages

- [Parsing and options](parsing.md)
- [JSON Pointer and Patch](pointer-patch.md)
- [Data binding and proxies](data-binding.md)
