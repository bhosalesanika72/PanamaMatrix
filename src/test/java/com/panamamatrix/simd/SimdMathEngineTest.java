package com.panamamatrix.simd;

import jdk.incubator.vector.FloatVector;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Module 2 ({@code com.panamamatrix.simd}).
 * Verifies vector configuration, scalar baseline operations, SIMD operations across
 * edge and large array sizes, division-by-zero semantics, validation, and benchmarking.
 */
class SimdMathEngineTest {

    private static final float EPSILON = 1e-5f;

    private final ScalarMathEngine scalar = new ScalarMathEngine();
    private final SimdMathEngine simd = new SimdMathEngine();

    // ---- Vector configuration tests ----

    @Test
    void defaultConfigurationUses256BitFloatSpecies() {
        VectorConfiguration config = new VectorConfiguration();

        assertEquals(FloatVector.SPECIES_256, config.getSpecies());
        assertEquals(256, config.getVectorBitSize());
        assertEquals(8, config.getLaneCount());
        assertTrue(config.getHardwarePreferredBitSize() > 0);
        assertTrue(config.describe().contains("256-bit"));
        assertTrue(config.describe().contains("8 floats per vector"));
    }

    @Test
    void factoryHelpersCreateValidConfigurations() {
        VectorConfiguration species256 = VectorConfiguration.forSpecies256();
        assertEquals(FloatVector.SPECIES_256, species256.getSpecies());

        VectorConfiguration preferred = VectorConfiguration.forPreferredSpecies();
        assertNotNull(preferred.getSpecies());
        assertTrue(preferred.getLaneCount() > 0);
        assertTrue(preferred.isSupportedNativelyByHardware());
    }

    @Test
    void computesLoopBoundForMultipleAndNonMultipleLengths() {
        VectorConfiguration config = new VectorConfiguration();

        assertEquals(0, config.getLoopBound(0));
        assertEquals(0, config.getLoopBound(5));
        assertEquals(8, config.getLoopBound(8));
        assertEquals(8, config.getLoopBound(10));
        assertEquals(16, config.getLoopBound(16));
        assertEquals(16, config.getLoopBound(19));
    }

    @Test
    void rejectsInvalidVectorConfigurationInputs() {
        assertThrows(IllegalArgumentException.class, () -> new VectorConfiguration(null));
        VectorConfiguration config = new VectorConfiguration();
        assertThrows(IllegalArgumentException.class, () -> config.getLoopBound(-1));
    }

    // ---- Scalar mathematical operation tests ----

    @Test
    void scalarMathOperationsProduceExpectedResults() {
        float[] a = {10.0f, 20.0f, 30.0f, 40.0f};
        float[] b = {2.0f, 4.0f, 5.0f, 8.0f};

        assertArrayEquals(new float[]{12.0f, 24.0f, 35.0f, 48.0f}, scalar.add(a, b), EPSILON);
        assertArrayEquals(new float[]{8.0f, 16.0f, 25.0f, 32.0f}, scalar.subtract(a, b), EPSILON);
        assertArrayEquals(new float[]{20.0f, 80.0f, 150.0f, 320.0f}, scalar.multiply(a, b), EPSILON);
        assertArrayEquals(new float[]{5.0f, 5.0f, 6.0f, 5.0f}, scalar.divide(a, b), EPSILON);
    }

    @Test
    void scalarMathRejectsNullAndMismatchedArrays() {
        assertThrows(IllegalArgumentException.class, () -> scalar.add(null, new float[]{1.0f}));
        assertThrows(IllegalArgumentException.class, () -> scalar.subtract(new float[]{1.0f}, null));
        assertThrows(IllegalArgumentException.class,
                () -> scalar.multiply(new float[]{1.0f, 2.0f}, new float[]{1.0f}));
        assertThrows(IllegalArgumentException.class,
                () -> scalar.divide(new float[]{1.0f}, new float[]{1.0f, 2.0f}));
    }

    // ---- SIMD core operation tests ----

    @Test
    void simdEngineStatusAndValidationWorkCorrectly() {
        assertEquals(FloatVector.SPECIES_256, simd.getSpecies());
        assertTrue(simd.getStatus().contains("active"));
        assertThrows(IllegalArgumentException.class, () -> new SimdMathEngine(null));

        assertThrows(IllegalArgumentException.class, () -> simd.add(null, new float[]{1.0f}));
        assertThrows(IllegalArgumentException.class, () -> simd.subtract(new float[]{1.0f}, null));
        assertThrows(IllegalArgumentException.class,
                () -> simd.multiply(new float[]{1.0f, 2.0f}, new float[]{1.0f}));
        assertThrows(IllegalArgumentException.class,
                () -> simd.divide(new float[]{1.0f}, new float[]{1.0f, 2.0f}));
    }

    @Test
    void simdAllOperationsMatchScalarForEmptyArrays() {
        float[] empty = new float[0];
        assertAllOperationsMatchScalar(empty, empty);
    }

    @Test
    void simdAllOperationsMatchScalarForSingleElementArrays() {
        float[] a = {42.5f};
        float[] b = {2.5f};
        assertAllOperationsMatchScalar(a, b);
    }

    @Test
    void simdAllOperationsMatchScalarForSizeSmallerThanVectorWidth() {
        // Length 5 < 8 (SPECIES_256 lane count): processed entirely by scalar tail loop.
        float[] a = {1.5f, -2.5f, 3.0f, 4.25f, 10.0f};
        float[] b = {0.5f, 5.0f, -1.5f, 2.0f, 4.0f};
        assertAllOperationsMatchScalar(a, b);
    }

    @Test
    void simdAllOperationsMatchScalarForSizeEqualToVectorWidth() {
        // Length 8 == 8 (exactly one 256-bit float vector).
        float[] a = {10, 20, 30, 40, 50, 60, 70, 80};
        float[] b = {2, 4, 5, 8, 10, 12, 14, 16};
        assertAllOperationsMatchScalar(a, b);
    }

    @Test
    void simdAllOperationsMatchScalarForSizesNotDivisibleByVectorWidth() {
        // Length 11 = 1 vector (8 floats) + 3 tail elements.
        float[] a11 = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
        float[] b11 = {11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1};
        assertAllOperationsMatchScalar(a11, b11);

        // Length 19 = 2 vectors (16 floats) + 3 tail elements.
        float[] a19 = createSequence(19, 1.25f);
        float[] b19 = createDivisors(19);
        assertAllOperationsMatchScalar(a19, b19);
    }

    @Test
    void simdAllOperationsMatchScalarForLargeArrays() {
        // Length 100,003 exercises thousands of full 256-bit vectors plus a 3-element tail.
        int size = 100_003;
        float[] a = createSequence(size, 0.75f);
        float[] b = createDivisors(size);
        assertAllOperationsMatchScalar(a, b);
    }

    @Test
    void simdDivisionByZeroMatchesScalarIeee754Behavior() {
        // Includes division by zero inside both the main 8-element SIMD lane and the tail loop.
        float[] a = {1.0f, -1.0f, 0.0f, 5.0f, 10.0f, -20.0f, 0.0f, 8.0f, 3.0f, -4.0f, 0.0f};
        float[] b = {0.0f, 0.0f, 0.0f, 2.0f, 0.0f, 0.0f, 0.0f, 4.0f, 0.0f, 0.0f, 0.0f};

        float[] expected = scalar.divide(a, b);
        float[] actual = simd.divide(a, b);

        assertEquals(Float.POSITIVE_INFINITY, actual[0]);
        assertEquals(Float.NEGATIVE_INFINITY, actual[1]);
        assertTrue(Float.isNaN(actual[2]));
        assertEquals(2.5f, actual[3], EPSILON);
        assertEquals(Float.POSITIVE_INFINITY, actual[8]);
        assertEquals(Float.NEGATIVE_INFINITY, actual[9]);
        assertTrue(Float.isNaN(actual[10]));

        assertArraysClose(expected, actual);
    }

    @Test
    void reductionsMatchScalarForLargeArrayWithTail() {
        float[] values = createSequence(100_003, -25.0f);

        assertEquals(scalar.sum(values), simd.sum(values), 1.0f);
        assertEquals(scalar.average(values), simd.average(values), EPSILON);
        assertEquals(scalar.minimum(values), simd.minimum(values));
        assertEquals(scalar.maximum(values), simd.maximum(values));
    }

    @Test
    void sumOfEmptyArrayIsZeroAndOtherReductionsRejectEmptyOrNull() {
        float[] empty = new float[0];
        assertEquals(0.0f, scalar.sum(empty));
        assertEquals(0.0f, simd.sum(empty));
        assertThrows(IllegalArgumentException.class, () -> scalar.sum(null));
        assertThrows(IllegalArgumentException.class, () -> simd.sum(null));

        assertThrows(IllegalArgumentException.class, () -> scalar.average(empty));
        assertThrows(IllegalArgumentException.class, () -> scalar.minimum(empty));
        assertThrows(IllegalArgumentException.class, () -> scalar.maximum(empty));
        assertThrows(IllegalArgumentException.class, () -> simd.average(empty));
        assertThrows(IllegalArgumentException.class, () -> simd.minimum(empty));
        assertThrows(IllegalArgumentException.class, () -> simd.maximum(empty));
        assertThrows(IllegalArgumentException.class, () -> simd.average(null));
        assertThrows(IllegalArgumentException.class, () -> simd.minimum(null));
        assertThrows(IllegalArgumentException.class, () -> simd.maximum(null));
    }

    // ---- Benchmark tests ----

    @Test
    void benchmarkExecutesAndVerifiesEquivalentResults() {
        SimdBenchmark benchmark = new SimdBenchmark(scalar, simd);
        assertEquals(FloatVector.SPECIES_256, benchmark.getConfiguration().getSpecies());

        List<SimdBenchmark.BenchmarkResult> results = benchmark.runAll(10_003, 2, 3);
        assertEquals(4, results.size());

        for (SimdBenchmark.BenchmarkResult result : results) {
            assertEquals(10_003, result.dataSize());
            assertTrue(result.resultsMatch());
            assertTrue(result.scalarTimeNanos() >= 0L);
            assertTrue(result.simdTimeNanos() > 0L);
            assertTrue(result.speedupRatio() >= 0.0);
            assertTrue(result.scalarThroughputElementsPerSecond() > 0.0);
            assertTrue(result.simdThroughputElementsPerSecond() > 0.0);
        }

        String report = benchmark.formatReport(results, 2, 3);
        assertTrue(report.contains("add"));
        assertTrue(report.contains("subtract"));
        assertTrue(report.contains("multiply"));
        assertTrue(report.contains("divide"));
        assertTrue(report.contains("YES"));
        assertTrue(report.contains("Scalar M/s"));
        assertTrue(report.contains("SIMD M/s"));
    }

    @Test
    void benchmarkRunsSeveralArraySizes() {
        SimdBenchmark benchmark = new SimdBenchmark(scalar, simd);
        List<SimdBenchmark.BenchmarkResult> results = benchmark.runAll(new int[]{7, 8, 11}, 0, 1);

        assertEquals(12, results.size());
        assertTrue(results.stream().allMatch(SimdBenchmark.BenchmarkResult::resultsMatch));
        assertEquals(List.of(7, 7, 7, 7, 8, 8, 8, 8, 11, 11, 11, 11),
                results.stream().map(SimdBenchmark.BenchmarkResult::dataSize).toList());
    }

    @Test
    void benchmarkRejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> new SimdBenchmark(null, simd));
        assertThrows(IllegalArgumentException.class, () -> new SimdBenchmark(scalar, null));

        SimdBenchmark benchmark = new SimdBenchmark(scalar, simd);
        assertThrows(IllegalArgumentException.class, () -> benchmark.compareAdd(0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> benchmark.compareAdd(100, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> benchmark.compareAdd(100, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> benchmark.runAll(new int[0], 0, 1));
    }

    @Test
    void benchmarkRejectsNaNMismatchBetweenScalarAndSimdResults() {
        ScalarMathEngine scalarWithNaN = new ScalarMathEngine() {
            @Override
            public float[] add(float[] a, float[] b) {
                float[] result = new float[a.length];
                java.util.Arrays.fill(result, Float.NaN);
                return result;
            }
        };
        SimdBenchmark benchmark = new SimdBenchmark(scalarWithNaN, simd);

        IllegalStateException error = assertThrows(
                IllegalStateException.class, () -> benchmark.compareAdd(9, 0, 1));
        assertTrue(error.getMessage().contains("results differed"));
    }

    // ---- Helpers ----

    private void assertAllOperationsMatchScalar(float[] a, float[] b) {
        assertArraysClose(scalar.add(a, b), simd.add(a, b));
        assertArraysClose(scalar.subtract(a, b), simd.subtract(a, b));
        assertArraysClose(scalar.multiply(a, b), simd.multiply(a, b));
        assertArraysClose(scalar.divide(a, b), simd.divide(a, b));
    }

    private void assertArraysClose(float[] expected, float[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            if (Float.isNaN(expected[i])) {
                assertTrue(Float.isNaN(actual[i]), "Expected NaN at index " + i);
            } else if (Float.isInfinite(expected[i])) {
                assertEquals(expected[i], actual[i], "Infinity mismatch at index " + i);
            } else {
                assertEquals(expected[i], actual[i], EPSILON, "Value mismatch at index " + i);
            }
        }
    }

    private float[] createSequence(int size, float start) {
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = start + (i % 500) * 0.5f;
        }
        return data;
    }

    private float[] createDivisors(int size) {
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = 1.0f + (i % 73) * 0.25f;
        }
        return data;
    }
}
