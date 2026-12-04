package io.github.dhoondlayai.artifact.json.streaming;

/**
 * <h2>ParseOptions â€” Tunable Parser Configuration</h2>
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
 * @param maxDepth        maximum nesting depth, or {@code -1} for unlimited
 * @param maxStringLength maximum length of a single string, or {@code -1} for
 *                        unlimited
 * @param maxDocumentSize maximum input size in bytes, or {@code -1} for
 *                        unlimited
 * @param losslessNumbers parse decimals as {@link java.math.BigDecimal}
 * @author artifact-json
 * @version 2.1
 */
public record ParseOptions(int maxDepth, int maxStringLength, long maxDocumentSize, boolean losslessNumbers) {

    /** Production-safe defaults. */
    public static final ParseOptions DEFAULT = new ParseOptions(1000, 64 * 1024 * 1024, -1L, false);

    /** Convenience alias for {@link #DEFAULT}. */
    public static ParseOptions defaults() {
        return DEFAULT;
    }

    public ParseOptions {
        if (maxDepth == 0 || maxDepth < -1)
            throw new IllegalArgumentException("maxDepth must be -1 (unlimited) or >= 1");
        if (maxStringLength == 0 || maxStringLength < -1)
            throw new IllegalArgumentException("maxStringLength must be -1 (unlimited) or >= 1");
        if (maxDocumentSize == 0 || maxDocumentSize < -1)
            throw new IllegalArgumentException("maxDocumentSize must be -1 (unlimited) or >= 1");
    }

    /** Returns a copy with the given maximum nesting depth. */
    public ParseOptions withMaxDepth(int value) {
        return new ParseOptions(value, maxStringLength, maxDocumentSize, losslessNumbers);
    }

    /** Returns a copy with the given maximum string length. */
    public ParseOptions withMaxStringLength(int value) {
        return new ParseOptions(maxDepth, value, maxDocumentSize, losslessNumbers);
    }

    /** Returns a copy with the given maximum document size in bytes. */
    public ParseOptions withMaxDocumentSize(long value) {
        return new ParseOptions(maxDepth, maxStringLength, value, losslessNumbers);
    }

    /** Returns a copy that parses decimal numbers as {@link java.math.BigDecimal}. */
    public ParseOptions withLosslessNumbers(boolean value) {
        return new ParseOptions(maxDepth, maxStringLength, maxDocumentSize, value);
    }

    /** Returns a copy with all limits disabled (useful for trusted input). */
    public ParseOptions unlimited() {
        return new ParseOptions(-1, -1, -1L, losslessNumbers);
    }
}
