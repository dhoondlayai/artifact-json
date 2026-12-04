---
description: Reactive streams with JsonFlow: java.util.concurrent.Flow publishers, map, filter, collect, and writers with virtual-thread backpressure.
---

# Reactive streams

`JsonFlow` publishes parsed JSON values through `java.util.concurrent.Flow`, the reactive-streams SPI in the JDK. No Reactor, RxJava, or Reactive Streams artifact is required.

Publishers are lazy. Parsing starts when a subscriber subscribes, on a dedicated virtual thread. Values are delivered through `SubmissionPublisher`, so a slow subscriber applies backpressure to the producer.

## Publishers

| Method | Emits |
| :--- | :--- |
| `array(InputStream)` | Each element of one root-level JSON array |
| `lines(InputStream)` | Each line of NDJSON |
| `document(InputStream)` | One complete JSON document |
| `from(Iterable)` | Each supplied node |
| `from(JsonArray)` | Each element of an in-memory array |

Each method has an overload that accepts `ParseOptions`.

```java
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.reactive.JsonFlow;
import java.util.concurrent.Flow;

Flow.Publisher<JsonNode> publisher = JsonFlow.lines(inputStream);
```

## Subscribe

`Flow.Publisher` has no lambda-based `subscribe` overload. Implement a `Flow.Subscriber`, or use `collect` when the result fits in memory.

```java
publisher.subscribe(new Flow.Subscriber<JsonNode>() {
    private Flow.Subscription subscription;

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        this.subscription = subscription;
        subscription.request(1);
    }

    @Override
    public void onNext(JsonNode item) {
        process(item);
        subscription.request(1);
    }

    @Override
    public void onError(Throwable throwable) {
        report(throwable);
    }

    @Override
    public void onComplete() {
        finished();
    }
});
```

> **Tip:** Request more than one item at a time when per-item work is cheap:
> ```java
> subscription.request(64);
> ```

`SubmissionPublisher` buffers between the producer and the subscriber. Demand is still respected, so an unbounded request does not make the producer allocate the whole input.

## Transform

```java
Flow.Publisher<JsonNode> payloads = JsonFlow.map(
        JsonFlow.lines(inputStream),
        node -> node.get("payload"));
```

`map` and `filter` are lazy and preserve order. Exceptions thrown by a mapper, predicate, or upstream parser terminate the stream through `onError`.

```java
Flow.Publisher<JsonNode> active = JsonFlow.filter(
        JsonFlow.lines(inputStream),
        node -> node.get("status").asText().equals("active"));
```

> **Note:** Only `map` and `filter` are built in. Chain any other `Flow` operator by subscribing to the publisher from your own subscriber.

## Collect

```java
import java.util.List;
import java.util.concurrent.CompletableFuture;

CompletableFuture<List<JsonNode>> future =
        JsonFlow.collect(JsonFlow.filter(
                JsonFlow.lines(inputStream),
                node -> node.get("score").asInt() > 90));

List<JsonNode> matches = future.join();
```

The returned list is an immutable copy. The future completes exceptionally if parsing or an operator fails. `join` wraps the original failure in a `CompletionException`; `get` throws `ExecutionException`.

> **Warning:** Use `collect` only when the result fits in memory. Otherwise consume items in `onNext` and write or aggregate incrementally.

## Write a stream

```java
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

OutputStream out = Files.newOutputStream(path);

JsonFlow.writeLines(JsonFlow.from(array), out).join();
```

`writeLines` writes one compact document per line. `writeArray` writes a single JSON array. Both methods flush the underlying stream when the stream completes and leave it open.

```java
JsonFlow.writeArray(
        JsonFlow.map(JsonFlow.lines(inputStream), this::sanitize),
        outputStream).join();
```

This is a streaming replacement for loading an entire NDJSON file, transforming it, and writing an array.

## Errors and cancellation

- A parse failure terminates the publisher with the parse exception.
- An operator failure cancels upstream and completes downstream exceptionally.
- A writer failure cancels the publisher and completes its future exceptionally.
- Cancelling the subscription stops delivery. The producer's virtual thread ends when the source closes or the next submission observes cancellation.

Handle failures by completing the returned future or by implementing `onError`. Do not swallow them: the source stream may already have been consumed.

## Stream ownership

- `array` and `lines` close the input stream when the stream ends, fails, or is cancelled.
- `document` reads the whole stream but does not close it.
- `from` does not own any stream.
- Writers flush but do not close the output stream.

## Choosing an API

| Need | API |
| :--- | :--- |
| Blocking, sequential read | `JsonStreamReader`, `JsonLines.read` |
| Parallel NDJSON with virtual threads | `JsonLines.readParallel` |
| Asynchronous pipeline with backpressure | `JsonFlow` |
| Collect a bounded result | `JsonFlow.collect` |
| Stream results to disk | `JsonFlow.writeLines`, `writeArray` |

## Related pages

- [Streaming arrays](streaming.md)
- [NDJSON](ndjson.md)
- [Parsing and options](parsing.md)