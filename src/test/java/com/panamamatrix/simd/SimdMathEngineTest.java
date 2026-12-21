package com.panamamatrix.simd;

import jdk.incubator.vector.FloatVector;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Basic test structure for Module 2 ({@code com.panamamatrix.simd}).
 *
 * <p>Tests for {@link VectorConfiguration}, {@link ScalarMathEngine}, and
 * Module 2 skeleton contracts run immediately. SIMD calculation tests are
 * prepared and marked {@code @Disabled} until full SIMD implementation is approved.
 */
class SimdMathEngineTest {

    private static final float EPSILON = 1e-5f;

    // ---- Vector configuration tests ----

    @Test
    void defaultConfigurationUses256BitFloatSpecies() {
        VectorConfiguration config = new VectorConfiguration();

        assertEquals(FloatVector.SPECIES_256, config.getSpecies());
        assertEquals(256, config.getVectorBitSize());
        assertEquals(8, config.getLaneCount());
        assertTrue(config.describe().contains("256-bit"));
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
        ScalarMathEngine scalar = new ScalarMathEngine();
        float[] a = {10.0f, 20.0f, 30.0f, 40.0f};
        float[] b = {2.0f, 4.0f, 5.0f, 8.0f};

        assertArrayEquals(new float[]{12.0f, 24.0f, 35.0f, 48.0f}, scalar.add(a, b), EPSILON);
        assertArrayEquals(new float[]{8.0f, 16.0f, 25.0f, 32.0f}, scalar.subtract(a, b), EPSILON);
        assertArrayEquals(new float[]{20.0f, 80.0f, 150.0f, 320.0f}, scalar.multiply(a, b), EPSILON);
        assertArrayEquals(new float[]{5.0f, 5.0f, 6.0f, 5.0f}, scalar.divide(a, b), EPSILON);
    }

    @Test
    void scalarMathHandlesArrayLengthsNotMultipleOfVectorSize() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        // Length 10 is not a multiple of 8 (SPECIES_256 lane count).
        float[] a = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        float[] b = {10, 9, 8, 7, 6, 5, 4, 3, 2, 1};

        float[] sum = scalar.add(a, b);
        assertEquals(10, sum.length);
        for (float value : sum) {
            assertEquals(11.0f, value, EPSILON);
        }
    }

    @Test
    void scalarMathRejectsNullAndMismatchedArrays() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        assertThrows(IllegalArgumentException.class, () -> scalar.add(null, new float[]{1.0f}));
        assertThrows(IllegalArgumentException.class, () -> scalar.subtract(new float[]{1.0f}, null));
        assertThrows(IllegalArgumentException.class,
                () -> scalar.multiply(new float[]{1.0f, 2.0f}, new float[]{1.0f}));
        assertThrows(IllegalArgumentException.class,
                () -> scalar.divide(new float[]{1.0f}, new float[]{1.0f, 2.0f}));
    }

    // ---- Module 2 basic structure tests ----

    @Test
    void simdEngineUses256BitConfigurationByDefaultAndMarksStubsPending() {
        SimdMathEngine simd = new SimdMathEngine();
        assertEquals(FloatVector.SPECIES_256, simd.getSpecies());
        assertTrue(simd.getStatus().contains("basic structure created"));

        float[] a = {1.0f, 2.0f};
        float[] b = {3.0f, 4.0f};
        assertThrows(UnsupportedOperationException.class, () -> simd.add(a, b));
        assertThrows(UnsupportedOperationException.class, () -> simd.subtract(a, b));
        assertThrows(UnsupportedOperationException.class, () -> simd.multiply(a, b));
        assertThrows(UnsupportedOperationException.class, () -> simd.divide(a, b));
        assertThrows(IllegalArgumentException.class, () -> new SimdMathEngine(null));
    }

    @Test
    void benchmarkStructureInitializesCorrectly() {
        SimdBenchmark benchmark = new SimdBenchmark();
        assertEquals(FloatVector.SPECIES_256, benchmark.getConfiguration().getSpecies());
        assertThrows(UnsupportedOperationException.class, () -> benchmark.compareAdd(1024));
        assertThrows(IllegalArgumentException.class, () -> new SimdBenchmark(null, new SimdMathEngine()));
    }

    // ---- Prepared SIMD tests (enable after full SIMD implementation is approved) ----

    @Test
    @Disabled("Module 2 is structure-only; enable after full SIMD implementation is approved.")
    void simdAddMatchesScalar() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        SimdMathEngine simd = new SimdMathEngine();
        float[] a = {1, 2, 3, 4, 5, 6, 7, 8};
        float[] b = {8, 7, 6, 5, 4, 3, 2, 1};

        assertArrayEquals(scalar.add(a, b), simd.add(a, b), EPSILON);
    }

    @Test
    @Disabled("Module 2 is structure-only; enable after full SIMD implementation is approved.")
    void simdSubtractMatchesScalar() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        SimdMathEngine simd = new SimdMathEngine();
        float[] a = {10, 20, 30, 40, 50, 60, 70, 80};
        float[] b = {1, 2, 3, 4, 5, 6, 7, 8};

        assertArrayEquals(scalar.subtract(a, b), simd.subtract(a, b), EPSILON);
    }

    @Test
    @Disabled("Module 2 is structure-only; enable after full SIMD implementation is approved.")
    void simdMultiplyMatchesScalar() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        SimdMathEngine simd = new SimdMathEngine();
        float[] a = {1, 2, 3, 4, 5, 6, 7, 8};
        float[] b = {2, 3, 4, 5, 6, 7, 8, 9};

        assertArrayEquals(scalar.multiply(a, b), simd.multiply(a, b), EPSILON);
    }

    @Test
    @Disabled("Module 2 is structure-only; enable after full SIMD implementation is approved.")
    void simdDivideMatchesScalar() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        SimdMathEngine simd = new SimdMathEngine();
        float[] a = {10, 20, 30, 40, 50, 60, 70, 80};
        float[] b = {2, 4, 5, 8, 10, 12, 14, 16};

        assertArrayEquals(scalar.divide(a, b), simd.divide(a, b), EPSILON);
    }

    @Test
    @Disabled("Module 2 is structure-only; enable after full SIMD implementation is approved.")
    void simdHandlesArrayLengthsNotMultipleOfVectorSize() {
        ScalarMathEngine scalar = new ScalarMathEngine();
        SimdMathEngine simd = new SimdMathEngine();
        // Length 11 = 1 full 256-bit vector (8 floats) + 3 tail elements.
        float[] a = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
        float[] b = {11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1};

        assertArrayEquals(scalar.add(a, b), simd.add(a, b), EPSILON);
        assertArrayEquals(scalar.subtract(a, b), simd.subtract(a, b), EPSILON);
        assertArrayEquals(scalar.multiply(a, b), simd.multiply(a, b), EPSILON);
        assertArrayEquals(scalar.divide(a, b), simd.divide(a, b), EPSILON);
    }
}
