package com.panamamatrix.benchmark;

public record BenchmarkResult(
        String implementation,
        int dataSize,
        long averageNanos,
        long minimumNanos,
        long maximumNanos,
        double throughputOperationsPerSecond,
        long heapUsedBytes,
        long gcCountDelta,
        long gcTimeMillisDelta,
        boolean resultsMatch
) {
    public BenchmarkResult {
        if (averageNanos <= 0L || minimumNanos <= 0L || maximumNanos <= 0L) {
            throw new IllegalArgumentException("Benchmark timings must be positive.");
        }
        if (throughputOperationsPerSecond < 0.0) {
            throw new IllegalArgumentException("Throughput must not be negative.");
        }
    }

    public double averageMillis() {
        return averageNanos / 1_000_000.0;
    }

    public double minimumMillis() {
        return minimumNanos / 1_000_000.0;
    }

    public double maximumMillis() {
        return maximumNanos / 1_000_000.0;
    }

    public double relativeSpeedup(BenchmarkResult baseline) {
        if (baseline == null) {
            throw new IllegalArgumentException("Baseline result must not be null.");
        }
        return (double) baseline.averageNanos() / averageNanos;
    }
}
