package com.panamamatrix.benchmark;

import java.util.Arrays;

/**
 * Configures dataset sizes, warm-up runs, and measurement iterations for Module 4 benchmarks.
 */
public record BenchmarkConfiguration(
        int[] dataSizes,
        int warmupIterations,
        int measurementIterations
) {
    private static final int[] DEFAULT_SIZES =
            {1_000, 10_000, 100_000, 1_000_000};
    public static final int[] DEFAULT_DATA_SIZES = DEFAULT_SIZES.clone();

    public BenchmarkConfiguration {
        if (dataSizes == null || dataSizes.length == 0) {
            throw new IllegalArgumentException("Data sizes must not be null or empty.");
        }
        dataSizes = dataSizes.clone();
        for (int size : dataSizes) {
            if (size < 0) {
                throw new IllegalArgumentException("Data sizes must be non-negative.");
            }
        }
        if (warmupIterations < 0) {
            throw new IllegalArgumentException("Warm-up iterations must be non-negative.");
        }
        if (measurementIterations <= 0) {
            throw new IllegalArgumentException("Measurement iterations must be positive.");
        }
    }

    public static BenchmarkConfiguration defaults() {
        return fromSystemProperties();
    }

    public static BenchmarkConfiguration fromSystemProperties() {
        int warmup = integerProperty("panamamatrix.benchmark.warmup", 5);
        int iterations = integerProperty("panamamatrix.benchmark.iterations", 10);
        String configuredSizes = System.getProperty("panamamatrix.benchmark.sizes");
        int[] sizes = DEFAULT_SIZES.clone();
        if (configuredSizes != null && !configuredSizes.isBlank()) {
            try {
                String[] entries = configuredSizes.split(",", -1);
                sizes = new int[entries.length];
                for (int index = 0; index < entries.length; index++) {
                    String entry = entries[index].trim();
                    if (entry.isEmpty()) {
                        throw new NumberFormatException("empty size");
                    }
                    sizes[index] = Integer.parseInt(entry);
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(
                        "Invalid panamamatrix.benchmark.sizes value: '" + configuredSizes + "'.", ex);
            }
        }
        return new BenchmarkConfiguration(sizes, warmup, iterations);
    }

    private static int integerProperty(String name, int defaultValue) {
        String value = System.getProperty(name);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + name + " value: '" + value + "'.", ex);
        }
    }

    public int[] dataSizesCopy() {
        return dataSizes.clone();
    }

    public String summary() {
        return "Sizes=" + Arrays.toString(dataSizes)
                + " | Warm-up=" + warmupIterations
                + " | Measurements=" + measurementIterations;
    }
}
