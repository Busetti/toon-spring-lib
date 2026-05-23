package io.github.toon;

/**
 * Selects the encoder's top-level behavior.
 */
public enum ToonMode {
    /**
     * Inspect the payload and choose the shortest enabled reversible strategy.
     */
    OPTIMIZED,

    /**
     * Emit plain TOON without row encoding or dictionary aliasing.
     */
    PLAIN,

    /**
     * Stream JSON tokens into plain TOON for lower encode memory usage.
     */
    STREAMING
}
