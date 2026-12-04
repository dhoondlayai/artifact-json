package io.github.dhoondlayai.artifact.json.reactive;

import io.github.dhoondlayai.artifact.json.model.JsonArray;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.streaming.JsonLines;
import io.github.dhoondlayai.artifact.json.streaming.JsonStreamReader;
import io.github.dhoondlayai.artifact.json.streaming.JsonWriter;
import io.github.dhoondlayai.artifact.json.streaming.ParseOptions;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.SubmissionPublisher;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * <h2>JsonFlow - reactive JSON streams with zero dependencies</h2>
 *
 * <p>
 * {@code JsonFlow} exposes JSON documents through the JDK's
 * {@link java.util.concurrent.Flow} API, the standard reactive-streams SPI on the
 * JVM. No Project Reactor, RxJava, or Reactive Streams artifact is required. The
 * publisher honours backpressure through {@link SubmissionPublisher} and produces
 * values from a virtual thread, so the caller never blocks on I/O.
 * </p>
 *
 * <p>
 * Because {@code java.util.concurrent.Flow} is the standard bridge, results can be
 * adapted to any reactive library with its built-in {@code Flow} adapter.
 * </p>
 *
 * <h3>Examples:</h3>
 * <pre>{@code
 * // NDJSON from a file or socket
 * JsonFlow.lines(inputStream)
 *         .subscribe(node -> System.out.println(node.get("id")));
 *
 * // Transform and collect without blocking the caller
 * CompletableFuture<List<JsonNode>> result =
 *         JsonFlow.collect(JsonFlow.map(JsonFlow.lines(inputStream), node -> node.get("payload")));
 *
 * // Write a reactive stream back out as newline-delimited JSON
 * JsonFlow.writeLines(JsonFlow.from(array), outputStream).join();
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonFlow {

    private JsonFlow() {
    }

    //
    // Publishers
    //

    /** Streams the elements of a JSON array from an {@link InputStream}. */
    public static Flow.Publisher<JsonNode> array(InputStream in) {
        return array(in, ParseOptions.DEFAULT);
    }

    /** Streams the elements of a JSON array with custom parse options. */
    public static Flow.Publisher<JsonNode> array(InputStream in, ParseOptions options) {
        Objects.requireNonNull(in, "in");
        ParseOptions opts = options == null ? ParseOptions.DEFAULT : options;
        return publish(publisher -> {
            try (JsonStreamReader reader = new JsonStreamReader(in, opts)) {
                reader.streamArray(publisher::submit);
            }
        });
    }

    /** Streams newline-delimited JSON (NDJSON) from an {@link InputStream}. */
    public static Flow.Publisher<JsonNode> lines(InputStream in) {
        return lines(in, ParseOptions.DEFAULT);
    }

    /** Streams newline-delimited JSON with custom parse options. */
    public static Flow.Publisher<JsonNode> lines(InputStream in, ParseOptions options) {
        Objects.requireNonNull(in, "in");
        ParseOptions opts = options == null ? ParseOptions.DEFAULT : options;
        return publish(publisher -> JsonLines.read(in, opts, publisher::submit));
    }

    /** Emits a complete JSON document as a single item. */
    public static Flow.Publisher<JsonNode> document(InputStream in) {
        return document(in, ParseOptions.DEFAULT);
    }

    /** Emits a complete JSON document as a single item with custom parse options. */
    public static Flow.Publisher<JsonNode> document(InputStream in, ParseOptions options) {
        Objects.requireNonNull(in, "in");
        ParseOptions opts = options == null ? ParseOptions.DEFAULT : options;
        return publish(publisher -> publisher.submit(FastJsonEngine.parse(in, opts)));
    }

    /** Emits each node of an {@link Iterable} in order. */
    public static Flow.Publisher<JsonNode> from(Iterable<? extends JsonNode> nodes) {
        Objects.requireNonNull(nodes, "nodes");
        return publish(publisher -> {
            for (JsonNode node : nodes)
                publisher.submit(node);
        });
    }

    /** Emits each element of a {@link JsonArray} in order. */
    public static Flow.Publisher<JsonNode> from(JsonArray array) {
        return from((Iterable<JsonNode>) Objects.requireNonNull(array, "array"));
    }

    //
    // Operators
    //

    /**
     * Lazily maps each item, preserving backpressure. Mapper exceptions terminate the
     * stream with {@code onError}.
     */
    public static Flow.Publisher<JsonNode> map(Flow.Publisher<JsonNode> source,
            Function<JsonNode, JsonNode> mapper) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(mapper, "mapper");
        return bridge(output -> source.subscribe(new BaseSubscriber() {
            @Override
            public void onNext(JsonNode item) {
                try {
                    output.submit(mapper.apply(item));
                    requestOne();
                } catch (Throwable t) {
                    cancel();
                    output.closeExceptionally(t);
                }
            }

            @Override
            public void onError(Throwable throwable) {
                output.closeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                output.close();
            }
        }));
    }

    /**
     * Lazily filters items, preserving backpressure. Predicate exceptions terminate
     * the stream with {@code onError}.
     */
    public static Flow.Publisher<JsonNode> filter(Flow.Publisher<JsonNode> source,
            Predicate<JsonNode> predicate) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(predicate, "predicate");
        return bridge(output -> source.subscribe(new BaseSubscriber() {
            @Override
            public void onNext(JsonNode item) {
                try {
                    if (predicate.test(item))
                        output.submit(item);
                    requestOne();
                } catch (Throwable t) {
                    cancel();
                    output.closeExceptionally(t);
                }
            }

            @Override
            public void onError(Throwable throwable) {
                output.closeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                output.close();
            }
        }));
    }

    //
    // Terminal operations
    //

    /** Collects every item into a future list. */
    public static CompletableFuture<List<JsonNode>> collect(Flow.Publisher<JsonNode> publisher) {
        Objects.requireNonNull(publisher, "publisher");
        CompletableFuture<List<JsonNode>> result = new CompletableFuture<>();
        List<JsonNode> items = Collections.synchronizedList(new ArrayList<>());
        publisher.subscribe(new BaseSubscriber() {
            @Override
            public void onNext(JsonNode item) {
                items.add(item);
                requestOne();
            }

            @Override
            public void onError(Throwable throwable) {
                result.completeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                result.complete(List.copyOf(items));
            }
        });
        return result;
    }

    /**
     * Writes the stream as JSON Lines (one compact document per line). The underlying
     * {@link OutputStream} is flushed but not closed.
     */
    public static CompletableFuture<Void> writeLines(Flow.Publisher<JsonNode> publisher, OutputStream out) {
        Objects.requireNonNull(publisher, "publisher");
        Objects.requireNonNull(out, "out");
        CompletableFuture<Void> result = new CompletableFuture<>();
        Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 1 << 16);
        publisher.subscribe(new BaseSubscriber() {
            @Override
            public void onNext(JsonNode item) {
                try {
                    JsonWriter.write(item, (Appendable) writer);
                    writer.write('\n');
                    requestOne();
                } catch (Throwable t) {
                    cancel();
                    result.completeExceptionally(t);
                }
            }

            @Override
            public void onError(Throwable throwable) {
                result.completeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                try {
                    writer.flush();
                    result.complete(null);
                } catch (IOException e) {
                    result.completeExceptionally(e);
                }
            }
        });
        return result;
    }

    /**
     * Writes the stream as a single JSON array. The underlying {@link OutputStream} is
     * flushed but not closed.
     */
    public static CompletableFuture<Void> writeArray(Flow.Publisher<JsonNode> publisher, OutputStream out) {
        Objects.requireNonNull(publisher, "publisher");
        Objects.requireNonNull(out, "out");
        CompletableFuture<Void> result = new CompletableFuture<>();
        Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 1 << 16);
        publisher.subscribe(new BaseSubscriber() {
            private boolean first = true;

            @Override
            public void onNext(JsonNode item) {
                try {
                    writer.write(first ? '[' : ',');
                    first = false;
                    JsonWriter.write(item, (Appendable) writer);
                    requestOne();
                } catch (Throwable t) {
                    cancel();
                    result.completeExceptionally(t);
                }
            }

            @Override
            public void onError(Throwable throwable) {
                result.completeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                try {
                    writer.write(']');
                    writer.flush();
                    result.complete(null);
                } catch (IOException e) {
                    result.completeExceptionally(e);
                }
            }
        });
        return result;
    }

    //
    // Internals
    //

    private static Flow.Publisher<JsonNode> publish(Producer producer) {
        return subscriber -> {
            SubmissionPublisher<JsonNode> publisher = new SubmissionPublisher<>();
            publisher.subscribe(subscriber);
            Thread.ofVirtual().name("artifact-json-flow").start(() -> {
                try {
                    producer.produce(publisher);
                    publisher.close();
                } catch (Throwable t) {
                    publisher.closeExceptionally(t);
                }
            });
        };
    }

    /**
     * Like {@link #publish(Producer)}, but the producer drives completion itself
     * through the supplied publisher. Used by operators that bridge another
     * publisher.
     */
    private static Flow.Publisher<JsonNode> bridge(Producer producer) {
        return subscriber -> {
            SubmissionPublisher<JsonNode> output = new SubmissionPublisher<>();
            output.subscribe(subscriber);
            Thread.ofVirtual().name("artifact-json-flow").start(() -> {
                try {
                    producer.produce(output);
                } catch (Throwable t) {
                    output.closeExceptionally(t);
                }
            });
        };
    }

    @FunctionalInterface
    private interface Producer {
        void produce(SubmissionPublisher<JsonNode> publisher) throws Exception;
    }

    private abstract static class BaseSubscriber implements Flow.Subscriber<JsonNode> {
        private Flow.Subscription subscription;

        @Override
        public final void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }

        protected final void requestOne() {
            subscription.request(1);
        }

        protected final void cancel() {
            subscription.cancel();
        }
    }
}
