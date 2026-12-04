package io.github.dhoondlayai.artifact.json.bench;

import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.streaming.JsonStreamReader;
import io.github.dhoondlayai.artifact.json.streaming.JsonWriter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.function.LongSupplier;

/**
 * <h2>JsonBenchmark â€” Zero-Dependency Throughput Harness</h2>
 *
 * <p>
 * A small, dependency-free benchmark you can run yourself to measure parse and
 * serialize throughput on your hardware. Each phase warms up the JIT and then
 * runs for a fixed wall-clock window, so results are comparable regardless of
 * machine speed.
 * </p>
 *
 * <pre>{@code
 * java -cp artifact-json.jar io.github.dhoondlayai.artifact.json.bench.JsonBenchmark 20000
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonBenchmark {

    private static final long WARMUP_NANOS = 700_000_000L;
    private static final long MEASURE_NANOS = 1_200_000_000L;
    private static final int ROUNDS = 3;

    private static volatile long blackhole;

    private JsonBenchmark() {
    }

    public static void main(String[] args) {
        int records = args.length > 0 ? Integer.parseInt(args[0]) : 20_000;
        String json = sample(records);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        double mb = bytes.length / (1024.0 * 1024.0);

        System.out.println("artifact-json benchmark");
        System.out.printf("payload : %,d records, %,d bytes (%.2f MiB)%n", records, bytes.length, mb);
        System.out.printf("java    : %s %s%n%n", System.getProperty("java.vendor"),
                System.getProperty("java.version"));

        JsonNode[] parsed = { null };
        run("parse(byte[])", mb, () -> (parsed[0] = FastJsonEngine.parse(bytes)).size());
        run("parse(String)", mb, () -> (parsed[0] = FastJsonEngine.parse(json)).size());

        JsonNode node = FastJsonEngine.parse(bytes);
        run("serialize (JsonWriter)", mb, () -> JsonWriter.toString(node).length());
        run("serialize (toString)", mb, () -> node.toString().length());

        run("streamArray (StreamReader)", mb, () -> {
            try (var reader = new JsonStreamReader(new ByteArrayInputStream(bytes))) {
                long[] count = { 0 };
                reader.streamArray(e -> count[0]++);
                return count[0];
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        System.out.printf("%n(checksum %d)%n", blackhole);
    }

    private static void run(String label, double mb, LongSupplier op) {
        long warmEnd = System.nanoTime() + WARMUP_NANOS;
        while (System.nanoTime() < warmEnd)
            blackhole += op.getAsLong();

        double[] rates = new double[ROUNDS];
        for (int round = 0; round < ROUNDS; round++) {
            long ops = 0;
            long start = System.nanoTime();
            long deadline = start + MEASURE_NANOS;
            do {
                blackhole += op.getAsLong();
                ops++;
            } while (System.nanoTime() < deadline);
            double seconds = (System.nanoTime() - start) / 1_000_000_000.0;
            rates[round] = ops / seconds;
        }
        java.util.Arrays.sort(rates);
        double median = rates[ROUNDS / 2];

        System.out.printf("%-22s %,12.0f ops/s   %,10.1f MiB/s%n", label, median, median * mb);
    }

    private static String sample(int records) {
        StringBuilder sb = new StringBuilder(records * 160);
        sb.append('[');
        for (int i = 0; i < records; i++) {
            if (i > 0)
                sb.append(',');
            sb.append("{\"id\":").append(i)
                    .append(",\"name\":\"user-").append(i).append("\"")
                    .append(",\"email\":\"user").append(i).append("@example.com\"")
                    .append(",\"active\":").append(i % 2 == 0)
                    .append(",\"score\":").append(i % 100).append(".5")
                    .append(",\"tags\":[\"alpha\",\"beta\",\"gamma\"]")
                    .append(",\"profile\":{\"city\":\"Metropolis\",\"zip\":\"1000").append(i % 10).append("\"}")
                    .append('}');
        }
        return sb.append(']').toString();
    }
}
