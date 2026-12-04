package io.github.dhoondlayai.artifact.json.streaming;

/**
 * <h2>ParseOptions — Tunable Parser Configuration</h2>
 *
 * <p>
 * Immutable configuration for {@link FastJsonEngine}. All options are safe to
 * share between threads. Use {@link #defaults()} for production defaults, or
 * {@link #builder()} style {@code withX(...)} methods to derive a customized
 * instance.
 * </p>
 *
 * <h3>Security hardening</h3>
 * <ul>
 * <li>{@code maxDepth} prevents stack-overflow attacks from deeply nested
 * payloads (default {@code 1000}).</li>
 * <li>{@code maxStringLength} bounds individual string allocations (default
 * {@code 64 MiB}).</li>
 * <li>{@code maxDocumentSize} rejects oversized documents before parsing
 * (default {@code -1} = unlimited).</li>
 * </ul>
 *
 * <h3>Precision</h3>
 * <p>
 * Set {@link #withLosslessNumbers(boolean)} to parse decimal literals as
 * {@link java.math.BigDecimal} instead of {@code double}. This is essential for
 * financial data and avoids silent precision loss.
 * </p>
 *
 * <h3>Throughput</h3>
 * <ul>
 * <li>{@code internKeys} — repeated object keys (common in arrays of records)
 * are interned once and shared, cutting allocations and hashing cost.</li>
 * <li>{@code initialCapacity} — pre-sizes freshly parsed objects/arrays so the
 * backing collections grow once instead of repeatedly.</li>
 * <li>{@code parallelism} — worker count for the parallel NDJSON reader.</li>
 * </ul>
 *
 * @param maxDepth         maximum nesting depth, or {@code -1} for unlimited
 * @param maxStringLength  maximum length of a single string, or {@code -1} for
 *                         unlimited
 * @param maxDocumentSize  maximum input size in bytes, or {@code -1} for
 *                         unlimited
 * @param losslessNumbers  parse decimals as {@link java.math.BigDecimal}
 * @param internKeys       intern repeated object keys to share one instance
 * @param initialCapacity  initial capacity for parsed objects/arrays
 * @param parallelism      worker count for parallel NDJSON parsing
 * @author artifact-json
 * @version 2.1
 */
public record ParseOptions(int maxDepth, int maxStringLength, long maxDocumentSize, boolean losslessNumbers,
                           boolean internKeys, int initialCapacity, int parallelism) {

    /** Production-safe defaults. */
    public static final ParseOptions DEFAULT = new ParseOptions(1000, 64 * 1024 * 1024, -1L, false,
            false, 16, Runtime.getRuntime().availableProcessors());

    /** Convenience alias for {@link #DEFAULT}. */
    public static ParseOptions defaults() {
        return DEFAULT;
    }

    /**
     * Backward-compatible constructor that keeps the original four-argument
     * signature and applies the default throughput settings.
     */
    public ParseOptions(int maxDepth, int maxStringLength, long maxDocumentSize, boolean losslessNumbers) {
        this(maxDepth, maxStringLength, maxDocumentSize, losslessNumbers,
                false, 16, Runtime.getRuntime().availableProcessors());
    }

    public ParseOptions {
        if (maxDepth == 0 || maxDepth < -1)
            throw new IllegalArgumentException("maxDepth must be -1 (unlimited) or >= 1");
        if (maxStringLength == 0 || maxStringLength < -1)
            throw new IllegalArgumentException("maxStringLength must be -1 (unlimited) or >= 1");
        if (maxDocumentSize == 0 || maxDocumentSize < -1)
            throw new IllegalArgumentException("maxDocumentSize must be -1 (unlimited) or >= 1");
        if (initialCapacity < 1)
            throw new IllegalArgumentException("initialCapacity must be >= 1");
        if (parallelism < 1)
            throw new IllegalArgumentException("parallelism must be >= 1");
    }

    /** Returns a copy with the given maximum nesting depth. */
    public ParseOptions withMaxDepth(int value) {
        return new ParseOptions(value, maxStringLength, maxDocumentSize, losslessNumbers,
                internKeys, initialCapacity, parallelism);
    }

    /** Returns a copy with the given maximum string length. */
    public ParseOptions withMaxStringLength(int value) {
        return new ParseOptions(maxDepth, value, maxDocumentSize, losslessNumbers,
                internKeys, initialCapacity, parallelism);
    }

    /** Returns a copy with the given maximum document size in bytes. */
    public ParseOptions withMaxDocumentSize(long value) {
        return new ParseOptions(maxDepth, maxStringLength, value, losslessNumbers,
                internKeys, initialCapacity, parallelism);
    }

    /** Returns a copy that parses decimal numbers as {@link java.math.BigDecimal}. */
    public ParseOptions withLosslessNumbers(boolean value) {
        return new ParseOptions(maxDepth, maxStringLength, maxDocumentSize, value,
                internKeys, initialCapacity, parallelism);
    }

    /** Returns a copy that interns repeated object keys to a shared instance. */
    public ParseOptions withInternKeys(boolean value) {
        return new ParseOptions(maxDepth, maxStringLength, maxDocumentSize, losslessNumbers,
                value, initialCapacity, parallelism);
    }

    /** Returns a copy that pre-sizes parsed objects/arrays to the given capacity. */
    public ParseOptions withInitialCapacity(int value) {
        return new ParseOptions(maxDepth, maxStringLength, maxDocumentSize, losslessNumbers,
                internKeys, value, parallelism);
    }

    /** Returns a copy with the given worker count for parallel NDJSON parsing. */
    public ParseOptions withParallelism(int value) {
        return new ParseOptions(maxDepth, maxStringLength, maxDocumentSize, losslessNumbers,
                internKeys, initialCapacity, value);
    }

    /** Returns a copy with all limits disabled (useful for trusted input). */
    public ParseOptions unlimited() {
        return new ParseOptions(-1, -1, -1L, losslessNumbers, internKeys, initialCapacity, parallelism);
    }
}