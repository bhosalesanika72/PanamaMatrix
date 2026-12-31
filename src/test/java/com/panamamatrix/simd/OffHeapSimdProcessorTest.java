package com.panamamatrix.simd;

import com.panamamatrix.memory.OffHeapMemoryManager;
import jdk.incubator.vector.FloatVector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OffHeapSimdProcessorTest {

    private final SimdMathEngine simd = new SimdMathEngine();
    private final ScalarMathEngine scalar = new ScalarMathEngine();

    @Test
    void processesEveryOperationOffHeapIncludingScalarTail() {
        float[] leftValues = {12, 20, 33, 40, 55, 60, 77, 80, 90, 100, -11};
        float[] rightValues = {2, 4, 3, 8, 5, 12, 7, 16, 9, 20, 2};
        try (OffHeapMemoryManager left = new OffHeapMemoryManager(leftValues.length);
             OffHeapMemoryManager right = new OffHeapMemoryManager(rightValues.length);
             OffHeapMemoryManager result = new OffHeapMemoryManager(leftValues.length)) {
            left.writeFloats(leftValues);
            right.writeFloats(rightValues);

            simd.add(left, right, result);
            assertArrayEquals(scalar.add(leftValues, rightValues), result.readAllFloats(), 1e-6f);
            simd.subtract(left, right, result);
            assertArrayEquals(scalar.subtract(leftValues, rightValues), result.readAllFloats(), 1e-6f);
            simd.multiply(left, right, result);
            assertArrayEquals(scalar.multiply(leftValues, rightValues), result.readAllFloats(), 1e-6f);
            simd.divide(left, right, result);
            assertArrayEquals(scalar.divide(leftValues, rightValues), result.readAllFloats(), 1e-6f);
        }
    }

    @Test
    void rejectsNullClosedAndMismatchedMemoryManagers() {
        OffHeapSimdProcessor processor = new OffHeapSimdProcessor();
        assertThrows(IllegalArgumentException.class, () -> processor.add(null, null, null));

        try (OffHeapMemoryManager left = new OffHeapMemoryManager(3);
             OffHeapMemoryManager right = new OffHeapMemoryManager(2);
             OffHeapMemoryManager result = new OffHeapMemoryManager(3)) {
            assertThrows(IllegalArgumentException.class, () -> processor.add(left, right, result));
        }

        OffHeapMemoryManager closed = new OffHeapMemoryManager(1);
        closed.close();
        try (OffHeapMemoryManager right = new OffHeapMemoryManager(1);
             OffHeapMemoryManager result = new OffHeapMemoryManager(1)) {
            assertThrows(IllegalStateException.class, () -> processor.add(closed, right, result));
        }
    }

    @Test
    void leavesModuleOneArenaLifecycleWithItsOwner() {
        OffHeapMemoryManager left = new OffHeapMemoryManager(1);
        try (OffHeapMemoryManager right = new OffHeapMemoryManager(1);
             OffHeapMemoryManager result = new OffHeapMemoryManager(1)) {
            left.writeFloat(0, 2.0f);
            right.writeFloat(0, 3.0f);
            simd.multiply(left, right, result);

            assertArrayEquals(new float[]{6.0f}, result.readAllFloats());
            assertArrayEquals(new float[]{2.0f}, left.readAllFloats());
            org.junit.jupiter.api.Assertions.assertTrue(left.isAllocated());
        } finally {
            left.close();
        }
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> left.readFloat(0));
    }

    @Test
    void respectsConfiguredVectorSpeciesAndRejectsNullConfig() {
        assertThrows(IllegalArgumentException.class, () -> new OffHeapSimdProcessor(null));

        VectorConfiguration config128 = new VectorConfiguration(FloatVector.SPECIES_128);
        SimdMathEngine engine128 = new SimdMathEngine(config128);
        OffHeapSimdProcessor processor128 = new OffHeapSimdProcessor(config128);
        assertEquals(FloatVector.SPECIES_128, processor128.getConfiguration().getSpecies());

        float[] leftValues = {1, 2, 3, 4, 5, 6, 7};
        float[] rightValues = {7, 6, 5, 4, 3, 2, 1};
        try (OffHeapMemoryManager left = new OffHeapMemoryManager(leftValues.length);
             OffHeapMemoryManager right = new OffHeapMemoryManager(rightValues.length);
             OffHeapMemoryManager result = new OffHeapMemoryManager(leftValues.length)) {
            left.writeFloats(leftValues);
            right.writeFloats(rightValues);

            engine128.add(left, right, result);
            assertArrayEquals(scalar.add(leftValues, rightValues), result.readAllFloats(), 1e-6f);
            processor128.multiply(left, right, result);
            assertArrayEquals(scalar.multiply(leftValues, rightValues), result.readAllFloats(), 1e-6f);
        }
    }
}
