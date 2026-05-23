package io.github.toon;

/**
 * Controls which reversible compaction strategies the encoder may use.
 */
public final class ToonOptions {
    private static final ToonOptions DEFAULT = builder().build();

    private final boolean rowEncodingEnabled;
    private final boolean typedRowEncodingEnabled;
    private final boolean dictionaryEncodingEnabled;
    private final int minimumSavings;
    private final ToonMode mode;

    private ToonOptions(Builder builder) {
        this.rowEncodingEnabled = builder.rowEncodingEnabled;
        this.typedRowEncodingEnabled = builder.typedRowEncodingEnabled;
        this.dictionaryEncodingEnabled = builder.dictionaryEncodingEnabled;
        this.minimumSavings = builder.minimumSavings;
        this.mode = builder.mode;
    }

    public static ToonOptions defaults() {
        return DEFAULT;
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean isRowEncodingEnabled() {
        return rowEncodingEnabled;
    }

    public boolean isTypedRowEncodingEnabled() {
        return typedRowEncodingEnabled;
    }

    public boolean isDictionaryEncodingEnabled() {
        return dictionaryEncodingEnabled;
    }

    public int getMinimumSavings() {
        return minimumSavings;
    }

    public ToonMode getMode() {
        return mode;
    }

    public static final class Builder {
        private boolean rowEncodingEnabled = true;
        private boolean typedRowEncodingEnabled = true;
        private boolean dictionaryEncodingEnabled = true;
        private int minimumSavings = 1;
        private ToonMode mode = ToonMode.OPTIMIZED;

        private Builder() {
        }

        public Builder rowEncodingEnabled(boolean rowEncodingEnabled) {
            this.rowEncodingEnabled = rowEncodingEnabled;
            return this;
        }

        public Builder typedRowEncodingEnabled(boolean typedRowEncodingEnabled) {
            this.typedRowEncodingEnabled = typedRowEncodingEnabled;
            return this;
        }

        public Builder dictionaryEncodingEnabled(boolean dictionaryEncodingEnabled) {
            this.dictionaryEncodingEnabled = dictionaryEncodingEnabled;
            return this;
        }

        public Builder minimumSavings(int minimumSavings) {
            if (minimumSavings < 0) {
                throw new IllegalArgumentException("minimumSavings must be zero or greater");
            }
            this.minimumSavings = minimumSavings;
            return this;
        }

        public Builder mode(ToonMode mode) {
            this.mode = mode == null ? ToonMode.OPTIMIZED : mode;
            return this;
        }

        public ToonOptions build() {
            return new ToonOptions(this);
        }
    }
}
