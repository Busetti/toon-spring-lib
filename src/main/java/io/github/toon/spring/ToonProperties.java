package io.github.toon.spring;

import io.github.toon.ToonOptions;
import io.github.toon.ToonMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "toon")
public class ToonProperties {
    private final Strategy strategy = new Strategy();

    public Strategy getStrategy() {
        return strategy;
    }

    public ToonOptions toOptions() {
        return ToonOptions.builder()
                .mode(strategy.mode)
                .rowEncodingEnabled(strategy.rowEncodingEnabled)
                .typedRowEncodingEnabled(strategy.typedRowEncodingEnabled)
                .dictionaryEncodingEnabled(strategy.dictionaryEncodingEnabled)
                .minimumSavings(strategy.minimumSavings)
                .build();
    }

    public static class Strategy {
        /**
         * OPTIMIZED chooses the shortest enabled strategy, PLAIN emits deterministic plain TOON,
         * and STREAMING uses one-pass JSON-to-plain-TOON encoding where possible.
         */
        private ToonMode mode = ToonMode.OPTIMIZED;

        /**
         * Encode arrays of same-shape objects as schema plus rows when shorter.
         */
        private boolean rowEncodingEnabled = true;

        /**
         * Add compact type hints to row columns when they reduce payload size.
         */
        private boolean typedRowEncodingEnabled = true;

        /**
         * Replace repeated keys with generated aliases when shorter.
         */
        private boolean dictionaryEncodingEnabled = true;

        /**
         * Required character savings before a compact candidate replaces plain TOON.
         */
        private int minimumSavings = 1;

        public ToonMode getMode() {
            return mode;
        }

        public void setMode(ToonMode mode) {
            this.mode = mode;
        }

        public boolean isRowEncodingEnabled() {
            return rowEncodingEnabled;
        }

        public void setRowEncodingEnabled(boolean rowEncodingEnabled) {
            this.rowEncodingEnabled = rowEncodingEnabled;
        }

        public boolean isTypedRowEncodingEnabled() {
            return typedRowEncodingEnabled;
        }

        public void setTypedRowEncodingEnabled(boolean typedRowEncodingEnabled) {
            this.typedRowEncodingEnabled = typedRowEncodingEnabled;
        }

        public boolean isDictionaryEncodingEnabled() {
            return dictionaryEncodingEnabled;
        }

        public void setDictionaryEncodingEnabled(boolean dictionaryEncodingEnabled) {
            this.dictionaryEncodingEnabled = dictionaryEncodingEnabled;
        }

        public int getMinimumSavings() {
            return minimumSavings;
        }

        public void setMinimumSavings(int minimumSavings) {
            this.minimumSavings = minimumSavings;
        }
    }
}
