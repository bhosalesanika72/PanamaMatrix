package com.panamamatrix.simd;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BinaryOperator;

/**
 * Benchmarks execution time and verifies equivalence between {@link ScalarMathEngine}
 * and {@link SimdMathEngine}.
 *
 * <p>Uses warm-up iterations before timing so the JVM JIT compiler can optimize both
 * scalar and SIMD loops, runs multiple measurement iterations, and consumes output
 * values via a {@code volatile} sink to prevent dead-code elimination.
 *
 * <p>No fixed speedup is assumed; all reported values reflect actual measured timings.
 */
public class SimdBenchmark {

    public static final int DEFAULT_DATA_SIZE = 1_000_000;
    public static final int DEFAULT_WARMUP_ITERATIONS = 10;
    public static final int DEFAULT_MEASUREMENT_ITERATIONS = 20;
    private static final float COMPARISON_TOLERANCE = 1e-5f;

    // Prevents the JIT compiler from optimizing away computed result arrays during timing.
    private static volatile float blackhole;

    private final ScalarMathEngine scalarEngine;
    private final SimdMathEngine simdEngine;
    private final VectorConfiguration configuration;

    /**
     * Immutable container for a scalar vs. SIMD benchmark comparison.
     *
     * @param operation       name of the operation (e.g., "add")
     * @param dataSize        number of float elements processed per iteration
     * @param scalarTimeNanos average scalar execution time in nanoseconds
     * @param simdTimeNanos   average SIMD execution time in nanoseconds
     * @param resultsMatch    whether scalar and SIMD results matched within tolerance
     */
    public record BenchmarkResult(
            String operation,
            int dataSize,
            long scalarTimeNanos,
            long simdTimeNanos,
            boolean resultsMatch
    ) {
        /**
         * Returns the observed speedup ratio ({@code scalarTime / simdTime}).
         * Values &gt; 1.0 mean SIMD was faster; values &lt; 1.0 mean scalar was faster.
         */
        public double speedupRatio() {
            if (simdTimeNanos <= 0L) {
                throw new IllegalStateException("SIMD time must be positive to compute a ratio.");
            }
            return (double) scalarTimeNanos / simdTimeNanos;
        }

        public double scalarTimeMillis() {
            return scalarTimeNanos / 1_000_000.0;
        }

        public double simdTimeMillis() {
            return simdTimeNanos / 1_000_000.0;
        }

        public double scalarThroughputElementsPerSecond() {
            return dataSize * 1_000_000_000.0 / scalarTimeNanos;
        }

        public double simdThroughputElementsPerSecond() {
            return dataSize * 1_000_000_000.0 / simdTimeNanos;
        }
    }

    /**
     * Creates a benchmark runner using default scalar, SIMD, and 256-bit vector configurations.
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
        return compareAdd(dataSize, DEFAULT_WARMUP_ITERATIONS, DEFAULT_MEASUREMENT_ITERATIONS);
    }

    public BenchmarkResult compareAdd(int dataSize, int warmupIterations, int measurementIterations) {
        return runComparison("add", dataSize, warmupIterations, measurementIterations,
                scalarEngine::add, simdEngine::add);
    }

    public BenchmarkResult compareSubtract(int dataSize) {
        return compareSubtract(dataSize, DEFAULT_WARMUP_ITERATIONS, DEFAULT_MEASUREMENT_ITERATIONS);
    }

    public BenchmarkResult compareSubtract(int dataSize, int warmupIterations, int measurementIterations) {
        return runComparison("subtract", dataSize, warmupIterations, measurementIterations,
                scalarEngine::subtract, simdEngine::subtract);
    }

    public BenchmarkResult compareMultiply(int dataSize) {
        return compareMultiply(dataSize, DEFAULT_WARMUP_ITERATIONS, DEFAULT_MEASUREMENT_ITERATIONS);
    }

    public BenchmarkResult compareMultiply(int dataSize, int warmupIterations, int measurementIterations) {
        return runComparison("multiply", dataSize, warmupIterations, measurementIterations,
                scalarEngine::multiply, simdEngine::multiply);
    }

    public BenchmarkResult compareDivide(int dataSize) {
        return compareDivide(dataSize, DEFAULT_WARMUP_ITERATIONS, DEFAULT_MEASUREMENT_ITERATIONS);
    }

    public BenchmarkResult compareDivide(int dataSize, int warmupIterations, int measurementIterations) {
        return runComparison("divide", dataSize, warmupIterations, measurementIterations,
                scalarEngine::divide, simdEngine::divide);
    }

    /**
     * Runs all four operation benchmarks using the given size and iteration counts.
     */
    public List<BenchmarkResult> runAll(int dataSize, int warmupIterations, int measurementIterations) {
        return List.of(
                compareAdd(dataSize, warmupIterations, measurementIterations),
                compareSubtract(dataSize, warmupIterations, measurementIterations),
                compareMultiply(dataSize, warmupIterations, measurementIterations),
                compareDivide(dataSize, warmupIterations, measurementIterations)
        );
    }

    /**
     * Runs the four arithmetic benchmarks for each requested input size.
     */
    public List<BenchmarkResult> runAll(
            int[] dataSizes,
            int warmupIterations,
            int measurementIterations
    ) {
        if (dataSizes == null || dataSizes.length == 0) {
            throw new IllegalArgumentException("Data sizes must not be null or empty.");
        }
        ArrayList<BenchmarkResult> results = new ArrayList<>();
        for (int dataSize : dataSizes) {
            results.addAll(runAll(dataSize, warmupIterations, measurementIterations));
        }
        return List.copyOf(results);
    }

    /**
     * Formats benchmark results as a readable comparison table.
     */
    public String formatReport(List<BenchmarkResult> results, int warmupIterations, int measurementIterations) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== Scalar vs. SIMD Benchmark Report ===\n");
        sb.append("Configuration : ").append(configuration.describe()).append('\n');
        sb.append("Warm-up runs  : ").append(warmupIterations)
                .append(" | Measured runs: ").append(measurementIterations).append('\n');
        sb.append(String.format("%-10s %10s %12s %12s %9s %12s %12s %8s%n",
                "Operation", "Elements", "Scalar (ms)", "SIMD (ms)", "Speedup",
                "Scalar M/s", "SIMD M/s", "Match"));
        sb.append("----------------------------------------------------------------------------------------------\n");
        for (BenchmarkResult r : results) {
            sb.append(String.format("%-10s %,10d %12.3f %12.3f %8.2fx %12.2f %12.2f %8s%n",
                    r.operation(),
                    r.dataSize(),
                    r.scalarTimeMillis(),
                    r.simdTimeMillis(),
                    r.speedupRatio(),
                    r.scalarThroughputElementsPerSecond() / 1_000_000.0,
                    r.simdThroughputElementsPerSecond() / 1_000_000.0,
                    r.resultsMatch() ? "YES" : "NO"));
        }
        return sb.toString();
    }

    /**
     * Runs a small SIMD sample demo followed by a full scalar-vs-SIMD benchmark.
     */
    public static void main(String[] args) {
        ScalarMathEngine scalar = new ScalarMathEngine();
        SimdMathEngine simd = new SimdMathEngine();

        System.out.println("=== Module 2: Sample SIMD Operations ===");
        System.out.println(simd.getStatus());

        // Length 10 = 1 full 256-bit vector (8 floats) + 2 scalar tail elements.
        float[] sampleA = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
        float[] sampleB = {2, 4, 5, 8, 10, 12, 14, 16, 18, 20};
        System.out.println("Input A  : " + Arrays.toString(sampleA));
        System.out.println("Input B  : " + Arrays.toString(sampleB));
        System.out.println("Add      : " + Arrays.toString(simd.add(sampleA, sampleB)));
        System.out.println("Subtract : " + Arrays.toString(simd.subtract(sampleA, sampleB)));
        System.out.println("Multiply : " + Arrays.toString(simd.multiply(sampleA, sampleB)));
        System.out.println("Divide   : " + Arrays.toString(simd.divide(sampleA, sampleB)));
        System.out.println();

        SimdBenchmark benchmark = new SimdBenchmark(scalar, simd);
        int[] dataSizes = {1_000, 100_000, DEFAULT_DATA_SIZE};
        List<BenchmarkResult> results = benchmark.runAll(
                dataSizes, DEFAULT_WARMUP_ITERATIONS, DEFAULT_MEASUREMENT_ITERATIONS);
        System.out.print(benchmark.formatReport(
                results, DEFAULT_WARMUP_ITERATIONS, DEFAULT_MEASUREMENT_ITERATIONS));
    }

    private BenchmarkResult runComparison(
            String operation,
            int dataSize,
            int warmupIterations,
            int measurementIterations,
            BinaryOperator<float[]> scalarOp,
            BinaryOperator<float[]> simdOp
    ) {
        if (dataSize <= 0) {
            throw new IllegalArgumentException("Data size must be greater than 0, got: " + dataSize);
        }
        if (warmupIterations < 0) {
            throw new IllegalArgumentException("Warm-up iterations must be non-negative, got: " + warmupIterations);
        }
        if (measurementIterations <= 0) {
            throw new IllegalArgumentException(
                    "Measurement iterations must be greater than 0, got: " + measurementIterations);
        }

        // Deterministic non-zero values so division benchmarks stay finite and reproducible.
        float[] a = generateSampleData(dataSize, 1.5f);
        float[] b = generateDivisorData(dataSize);

        // Correctness check before timing.
        float[] scalarRef = scalarOp.apply(a, b);
        float[] simdRef = simdOp.apply(a, b);
        boolean matches = arraysApproximatelyEqual(scalarRef, simdRef, COMPARISON_TOLERANCE);
        if (!matches) {
            throw new IllegalStateException(
                    "Scalar and SIMD results differed beyond tolerance for operation: " + operation);
        }

        // Warm-up phase so HotSpot JIT compiles both scalar and SIMD loops.
        for (int i = 0; i < warmupIterations; i++) {
            blackhole = consume(scalarOp.apply(a, b));
            blackhole = consume(simdOp.apply(a, b));
        }

        // Measurement phase: compute average elapsed time per iteration.
        long totalScalarNanos = 0L;
        for (int i = 0; i < measurementIterations; i++) {
            totalScalarNanos += measureNanos(() -> blackhole = consume(scalarOp.apply(a, b)));
        }

        long totalSimdNanos = 0L;
        for (int i = 0; i < measurementIterations; i++) {
            totalSimdNanos += measureNanos(() -> blackhole = consume(simdOp.apply(a, b)));
        }

        long avgScalarNanos = Math.max(1L, totalScalarNanos / measurementIterations);
        long avgSimdNanos = Math.max(1L, totalSimdNanos / measurementIterations);

        return new BenchmarkResult(operation, dataSize, avgScalarNanos, avgSimdNanos, matches);
    }

    /**
     * Generates deterministic sample float input data.
     */
    protected float[] generateSampleData(int size, float startValue) {
        if (size < 0) {
            throw new IllegalArgumentException("Data size must be non-negative, got: " + size);
        }
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = startValue + (i % 1000) * 0.25f;
        }
        return data;
    }

    /**
     * Generates deterministic non-zero divisor values for division benchmarks.
     */
    private float[] generateDivisorData(int size) {
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = 1.0f + (i % 97) * 0.5f;
        }
        return data;
    }

    private float consume(float[] result) {
        if (result.length == 0) {
            return 0.0f;
        }
        return result[0] + result[result.length / 2] + result[result.length - 1];
    }

    private boolean arraysApproximatelyEqual(float[] expected, float[] actual, float tolerance) {
        if (expected.length != actual.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            float e = expected[i];
            float a = actual[i];
            if (Float.isNaN(e) && Float.isNaN(a)) {
                continue;
            }
            if (Float.isNaN(e) || Float.isNaN(a)) {
                return false;
            }
            if (e == a) {
                continue;
            }
            if (Math.abs(e - a) > tolerance) {
                return false;
            }
        }
        return true;
    }

    /**
     * Measures wall-clock elapsed time of a task in nanoseconds.
     */
    protected long measureNanos(Runnable task) {
        long start = System.nanoTime();
        task.run();
        return System.nanoTime() - start;
    }
}
