package io.github.dhoondlayai.artifact.json.streaming;

import io.github.dhoondlayai.artifact.json.model.JsonNode;

import java.io.BufferedWriter;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * <h2>JsonLines â€” NDJSON / JSON Lines Support</h2>
 *
 * <p>
 * NDJSON (newline-delimited JSON) stores one JSON value per line and is the de
 * facto format for logs, streaming pipelines, and machine-learning datasets. It
 * can be appended to, split, and processed without loading the whole file.
 * </p>
 *
 * <h3>Example:</h3>
 * <pre>{@code
 * // Stream
 * JsonLines.read(inputStream, node -> process(node));
 *
 * // Write
 * JsonLines.write(outputStream, iterableOfNodes);
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonLines {

    private JsonLines() {
    }

    /** Streams each non-blank line as a {@link JsonNode}. */
    public static void read(InputStream in, Consumer<JsonNode> consumer) throws IOException {
        try (JsonStreamReader reader = new JsonStreamReader(in)) {
            reader.streamLines(consumer);
        }
    }

    /** Streams each non-blank line as a {@link JsonNode} with custom options. */
    public static void read(InputStream in, ParseOptions options, Consumer<JsonNode> consumer) throws IOException {
        try (JsonStreamReader reader = new JsonStreamReader(in, options)) {
            reader.streamLines(consumer);
        }
    }

    /** Streams each non-blank line as a {@link JsonNode}. */
    public static void read(Reader reader, Consumer<JsonNode> consumer) throws IOException {
        try (JsonStreamReader stream = new JsonStreamReader(reader)) {
            stream.streamLines(consumer);
        }
    }

    //
    // Parallel NDJSON (Java 21+ virtual threads)
    //

    /**
     * Parses NDJSON concurrently on <b>virtual threads</b>. Every non-blank line is
     * an independent document, so one virtual thread per document lets the JVM parse
     * across all available cores while the reader keeps streaming.
     *
     * <p>Backpressure is bounded to {@code availableProcessors()} in-flight lines, so
     * a fast producer cannot exhaust memory. The consumer is invoked concurrently
     * (and out of order) and <b>must be thread-safe</b>.</p>
     */
    public static void readParallel(InputStream in, Consumer<JsonNode> consumer) throws IOException {
        readParallel(new InputStreamReader(in, StandardCharsets.UTF_8), ParseOptions.DEFAULT, consumer);
    }

    /** Parallel NDJSON parsing with custom limits/lossless options. */
    public static void readParallel(InputStream in, ParseOptions options, Consumer<JsonNode> consumer)
            throws IOException {
        readParallel(new InputStreamReader(in, StandardCharsets.UTF_8), options, consumer);
    }

    /** Parallel NDJSON parsing from a character stream. */
    public static void readParallel(Reader reader, Consumer<JsonNode> consumer) throws IOException {
        readParallel(reader, ParseOptions.DEFAULT, consumer);
    }

    /**
     * Parallel NDJSON parsing from a character stream.
     *
     * <p>The consumer runs on multiple virtual threads and records may arrive out of
     * order; it must be thread-safe.</p>
     */
    public static void readParallel(Reader reader, ParseOptions options, Consumer<JsonNode> consumer)
            throws IOException {
        Objects.requireNonNull(reader, "reader");
        Objects.requireNonNull(consumer, "consumer");
        ParseOptions opts = options == null ? ParseOptions.DEFAULT : options;

        AtomicReference<Throwable> failure = new AtomicReference<>();
        Semaphore permits = new Semaphore(Math.max(2, Runtime.getRuntime().availableProcessors()));
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            try (BufferedReader buffered = reader instanceof BufferedReader br
                    ? br
                    : new BufferedReader(reader, 1 << 16)) {
                String line;
                while ((line = buffered.readLine()) != null) {
                    if (line.isBlank())
                        continue;
                    if (failure.get() != null)
                        break;
                    permits.acquire();
                    String document = line;
                    executor.execute(() -> {
                        try {
                            if (failure.get() == null)
                                consumer.accept(FastJsonEngine.parse(document, opts));
                        } catch (Throwable t) {
                            failure.compareAndSet(null, t);
                        } finally {
                            permits.release();
                        }
                    });
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while reading NDJSON", e);
        } finally {
            executor.shutdown();
            awaitTermination(executor);
        }

        Throwable t = failure.get();
        if (t != null) {
            if (t instanceof IOException io)
                throw io;
            if (t instanceof RuntimeException re)
                throw re;
            if (t instanceof Error err)
                throw err;
            throw new IOException("Parallel NDJSON processing failed", t);
        }
    }

    private static void awaitTermination(ExecutorService executor) {
        boolean interrupted = false;
        while (true) {
            try {
                if (executor.awaitTermination(1, TimeUnit.SECONDS))
                    break;
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted)
            Thread.currentThread().interrupt();
    }

    /** Writes each node as a single compact line (UTF-8). */
    public static void write(OutputStream out, Iterable<? extends JsonNode> nodes) throws IOException {
        Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 16384);
        write(writer, nodes);
        writer.flush();
    }

    /** Writes each node as a single compact line. */
    public static void write(Writer writer, Iterable<? extends JsonNode> nodes) throws IOException {
        for (JsonNode node : nodes) {
            JsonWriter.write(node, (Appendable) writer);
            writer.write('\n');
        }
    }

    /** Writes one node followed by a newline. */
    public static void writeOne(Writer writer, JsonNode node) throws IOException {
        JsonWriter.write(node, (Appendable) writer);
        writer.write('\n');
    }
}
