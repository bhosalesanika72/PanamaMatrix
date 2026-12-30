package com.panamamatrix.benchmark;

/**
 * Immutable benchmark measurement record containing timing distribution,
 * throughput, effective memory bandwidth, JVM heap/GC observations, and
 * numerical agreement status.
 */
public record BenchmarkResult(
        String implementation,
        int dataSize,
        long averageNanos,
        long minimumNanos,
        long maximumNanos,
        long medianNanos,
        long p95Nanos,
        double stdDevNanos,
        double throughputOperationsPerSecond,
        double bandwidthMBPerSecond,
        long heapUsedBytes,
        long gcCountDelta,
        long gcTimeMillisDelta,
        boolean resultsMatch
) {
    /**
     * Backwards-compatible 10-argument constructor used by existing callers and tests.
     */
    public BenchmarkResult(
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
        this(
                implementation,
                dataSize,
                averageNanos,
                minimumNanos,
                maximumNanos,
                averageNanos,
                maximumNanos,
                0.0,
                throughputOperationsPerSecond,
                (dataSize * (double) Float.BYTES * 1_000_000_000.0) / (Math.max(1L, averageNanos) * 1_048_576.0),
                heapUsedBytes,
                gcCountDelta,
                gcTimeMillisDelta,
                resultsMatch
        );
    }

    public BenchmarkResult {
        if (implementation == null || implementation.isBlank()) {
            throw new IllegalArgumentException("Implementation name must not be blank.");
        }
        if (dataSize < 0) {
            throw new IllegalArgumentException("Data size must be non-negative.");
        }
        if (averageNanos <= 0L || minimumNanos <= 0L || maximumNanos <= 0L
                || medianNanos <= 0L || p95Nanos <= 0L) {
            throw new IllegalArgumentException("Benchmark timings must be positive.");
        }
        if (stdDevNanos < 0.0) {
            throw new IllegalArgumentException("Standard deviation must not be negative.");
        }
        if (throughputOperationsPerSecond < 0.0 || bandwidthMBPerSecond < 0.0) {
            throw new IllegalArgumentException("Throughput and bandwidth must not be negative.");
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

    public double medianMillis() {
        return medianNanos / 1_000_000.0;
    }

    public double p95Millis() {
        return p95Nanos / 1_000_000.0;
    }

    public double stdDevMillis() {
        return stdDevNanos / 1_000_000.0;
    }

    public double relativeSpeedup(BenchmarkResult baseline) {
        if (baseline == null) {
            throw new IllegalArgumentException("Baseline result must not be null.");
        }
        return (double) baseline.averageNanos() / averageNanos;
    }

    public double relativeMedianSpeedup(BenchmarkResult baseline) {
        if (baseline == null) {
            throw new IllegalArgumentException("Baseline result must not be null.");
        }
        return (double) baseline.medianNanos() / medianNanos;
    }
}
