package com.panamamatrix.simd;

/**
 * Basic structure for comparing execution times between {@link ScalarMathEngine}
 * and {@link SimdMathEngine}.
 *
 * <p><strong>Note:</strong> No performance improvement is measured or claimed yet.
 * Actual benchmarking should be executed only after the SIMD operations in
 * {@link SimdMathEngine} are implemented and warmed up properly.
 */
public class SimdBenchmark {

    private final ScalarMathEngine scalarEngine;
    private final SimdMathEngine simdEngine;
    private final VectorConfiguration configuration;

    /**
     * Immutable container for a single scalar vs. SIMD timing comparison.
     *
     * @param operation       name of the mathematical operation (e.g., "add")
     * @param dataSize        number of float elements processed
     * @param scalarTimeNanos elapsed time for scalar execution in nanoseconds
     * @param simdTimeNanos   elapsed time for SIMD execution in nanoseconds
     */
    public record BenchmarkResult(
            String operation,
            int dataSize,
            long scalarTimeNanos,
            long simdTimeNanos
    ) {
        /**
         * Calculates the observed speedup ratio ({@code scalarTime / simdTime}).
         * Meaningful only after real warmed-up benchmark runs.
         */
        public double speedupRatio() {
            if (simdTimeNanos <= 0L) {
                throw new IllegalStateException("SIMD time must be positive to compute a ratio.");
            }
            return (double) scalarTimeNanos / simdTimeNanos;
        }
    }

    /**
     * Creates a benchmark runner using default scalar, SIMD, and vector configurations.
     */
    public SimdBenchmark() {
        this(new ScalarMathEngine(), new SimdMathEngine());
    }

    /**
     * Creates a benchmark runner with custom scalar and SIMD engines.
     */
    public SimdBenchmark(ScalarMathEngine scalarEngine, SimdMathEngine simdEngine) {
        if (scalarEngine == null || simdEngine == null) {
            throw new IllegalArgumentException("ScalarMathEngine and SimdMathEngine must not be null.");
        }
        this.scalarEngine = scalarEngine;
        this.simdEngine = simdEngine;
        this.configuration = simdEngine.getConfiguration();
    }

    public VectorConfiguration getConfiguration() {
        return configuration;
    }

    public BenchmarkResult compareAdd(int dataSize) {
        throw new UnsupportedOperationException("Benchmark compareAdd is pending full SIMD implementation.");
    }

    public BenchmarkResult compareSubtract(int dataSize) {
        throw new UnsupportedOperationException("Benchmark compareSubtract is pending full SIMD implementation.");
    }

    public BenchmarkResult compareMultiply(int dataSize) {
        throw new UnsupportedOperationException("Benchmark compareMultiply is pending full SIMD implementation.");
    }

    public BenchmarkResult compareDivide(int dataSize) {
        throw new UnsupportedOperationException("Benchmark compareDivide is pending full SIMD implementation.");
    }

    /**
     * Helper to create deterministic sample float input data for future benchmarks.
     */
    protected float[] generateSampleData(int size, float startValue) {
        if (size < 0) {
            throw new IllegalArgumentException("Data size must be non-negative, got: " + size);
        }
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = startValue + i;
        }
        return data;
    }

    /**
     * Helper to measure wall-clock elapsed time of a task in nanoseconds.
     */
    protected long measureNanos(Runnable task) {
        long start = System.nanoTime();
        task.run();
        return System.nanoTime() - start;
    }
}
