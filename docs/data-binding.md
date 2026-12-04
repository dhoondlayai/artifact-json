---
description: Data binding with CustomObjectMapper: serialize and deserialize Java objects with annotations for naming, aliases, ignore rules, PII masking, and type adapters.
---

# Data binding and proxies

artifact-json has three ways to connect Java objects and JSON:

1. `CustomObjectMapper` for bidirectional POJO mapping with annotations.
2. `FastObjectMapper` for high-throughput one-way serialization.
3. `JsonProxy` for zero-copy interface access to a live `JsonObject`.

There is no annotation processor and no generated mapper code.

## CustomObjectMapper

```java
import io.github.dhoondlayai.artifact.json.databind.CustomObjectMapper;

CustomObjectMapper mapper = new CustomObjectMapper();

JsonNode json = mapper.serialize(order);
Order restored = mapper.deserialize(json, Order.class);
```

Serialization handles primitives, strings, collections, maps, arrays, nested objects, superclass fields, and any registered `TypeAdapter`.

Deserialization requires a public no-arg constructor. Numeric and boolean fields are coerced from JSON values. A `null` JSON value becomes a Java `null` for reference types.

### Annotations

| Annotation | Serialization | Deserialization |
| :--- | :--- | :--- |
| `@JsonProperty("name")` | Uses the given field name | Reads the given field name |
| `@JsonProperty(required = true)` | No effect | Missing field raises `JsonMappingException` |
| `@JsonAlias({"old", "legacy"})` | No effect | Tries alternate names when the primary is absent |
| `@JsonIgnore` | Omitted | Ignored |
| `@JsonNaming(...)` | Applies a class-wide naming strategy | Applies the same strategy |
| `@JsonInclude(...)` | Omits fields by strategy | No effect |
| `@JsonDefault("value")` | No effect | Applies the value when the key is absent |
| `@JsonUnwrapped(prefix, suffix)` | Flattens the nested object into the parent | Not supported |
| `@JsonVirtual` | Emits the annotated no-arg method result | No effect |
| `@JsonReadOnly` | Emitted | Not read from input |
| `@JsonWriteOnly` | Omitted | Read from input |
| `@PII(mask, value)` | Replaced by the mask | Not read from input |
| `@JsonValidate(...)` | No effect | Validates after mapping |

Naming strategies are `CAMEL_CASE`, `SNAKE_CASE`, `KEBAB_CASE`, and `PASCAL_CASE`.

`@JsonInclude` supports `ALWAYS`, `NON_NULL`, `NON_EMPTY`, and `NON_DEFAULT`. A field-level annotation overrides the class-level annotation.

`@JsonValidate` supports a required check, a regex for strings, and a numeric minimum and maximum.

```java
import io.github.dhoondlayai.artifact.json.annotation.*;

@JsonNaming(JsonNaming.NamingStrategy.SNAKE_CASE)
public class Account {
    @JsonProperty("account_id")
    private String accountId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String nickname;

    @JsonDefault("true")
    private boolean enabled;

    @JsonAlias({"mail", "email_address"})
    private String email;

    @JsonWriteOnly
    private String password;

    @PII
    private String taxId;
}
```

### Custom adapters

Use an adapter when a field type needs custom text or structure:

```java
import io.github.dhoondlayai.artifact.json.databind.TypeAdapter;
import io.github.dhoondlayai.artifact.json.model.JsonValue;
import java.time.LocalDate;

mapper.registerAdapter(LocalDate.class, new TypeAdapter<LocalDate>() {
    @Override
    public JsonNode toJson(LocalDate value) {
        return new JsonValue(value.toString());
    }

    @Override
    public LocalDate fromJson(JsonNode node) {
        return LocalDate.parse(node.asText());
    }
});
```

Adapters are matched on the exact runtime class during serialization and the declared target class during deserialization.

### Collections

A `List` or `Set` serializes to a `JsonArray`. During deserialization, collection elements are produced as `Object` values because generic element types are not captured. Use an adapter or a typed DTO when element types must be preserved.

### Diff

`diff(source, target)` returns a `JsonObject` containing added and changed fields. An empty object means no differences. Removed fields are not represented, and arrays are treated as replaced values.

```java
JsonNode changes = mapper.diff(before, after);
```

For a standards-based change format, use [`JsonPatchGenerator`](pointer-patch.md).

## FastObjectMapper

`FastObjectMapper` serializes Java objects with `MethodHandle` field access. It does not deserialize.

```java
import io.github.dhoondlayai.artifact.json.databind.FastObjectMapper;

FastObjectMapper fast = new FastObjectMapper();
JsonNode json = fast.serialize(order);
```

It supports `@JsonProperty`, `@JsonIgnore`, and class-level `@JsonNaming`. Prefer it for write-only, high-volume paths where bidirectional mapping and the full annotation set are unnecessary.

## JsonProxy

`JsonProxy` creates a dynamic proxy over an interface. Getters read directly from the backing `JsonObject`; setters write directly to it. No POJO is created.

```java
import io.github.dhoondlayai.artifact.json.proxy.JsonProxy;

public interface UserProfile {
    String getName();
    void setName(String name);
    int getAge();
    boolean isActive();
    Address getAddress();
}

UserProfile profile = JsonProxy.create(UserProfile.class, userObject);

String name = profile.getName();
profile.setName("Ada");
```

Changes are visible immediately in the underlying tree:

```java
profile.setName("Ada");
userObject.getString("name");   // Optional[Ada]
```

Nested interfaces are supported. When a getter returns an interface and the backing field is a `JsonObject`, the proxy creates a nested proxy over that object.

Property names come from the method name (`getName` to `name`, `isActive` to `active`) and can be overridden with `@JsonProperty` on the method.

Supported scalar getter types are `String`, `int`/`Integer`, `double`/`Double`, and `boolean`/`Boolean`. Setters accept `String`, `Number`, `Boolean`, `null`, and another proxy. Collection properties and arbitrary methods are not supported; unsupported calls throw `UnsupportedOperationException`.

`JsonProxy` is best for configuration, read-heavy response views, and gradual migration away from generated DTOs.

## Choosing an approach

| Need | Use |
| :--- | :--- |
| Full POJO mapping with annotations | `CustomObjectMapper` |
| Very fast one-way serialization | `FastObjectMapper` |
| Live read/write view without copying | `JsonProxy` |
| No schema at all | `JsonNode`, `JsonPointer`, `JsonEdit` |

## Related pages

- [Core model](core-model.md)
- [JSON Pointer and Patch](pointer-patch.md)
- [Security and masking](security.md)