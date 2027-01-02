package com.panamamatrix.benchmark;

import com.panamamatrix.memory.OffHeapMemoryManager;
import com.panamamatrix.nativeinterop.NativeMathEngine;
import com.panamamatrix.simd.ScalarMathEngine;
import com.panamamatrix.simd.VectorConfiguration;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * Benchmarks equivalent fused multiply-add-reduce workloads across:
 * <ul>
 *   <li>Heap + Scalar (pre-allocated result array, single pass)</li>
 *   <li>Heap + SIMD (256-bit Vector API, pre-allocated result array, single pass)</li>
 *   <li>Off-Heap + Scalar (borrowed Module 1 segments, single pass)</li>
 *   <li>Off-Heap + SIMD (256-bit Vector API over borrowed Module 1 segments, single pass)</li>
 *   <li>Native C (batched {@code panama_multiply_add} FFM downcall, confined Arena)</li>
 * </ul>
 *
 * <p>Every implementation computes {@code result[i] = left[i] * right[i] + third[i]}
 * and returns the sum of {@code result}, verified against the scalar reference.
 */
public final class ComputationBenchmark {
    private static final float SUM_TOLERANCE = 1e-3f;
    private static final float ELEMENT_TOLERANCE = 1e-5f;
    private static final ValueLayout.OfFloat FLOAT_LAYOUT = ValueLayout.JAVA_FLOAT;

    private final ScalarMathEngine scalar = new ScalarMathEngine();
    private final VectorConfiguration vectorConfig = VectorConfiguration.forSpecies256();
    private final VectorSpecies<Float> species = vectorConfig.getSpecies();
    private volatile float sink;

    public record Pair<T>(T value, BenchmarkResult measurement) {
    }

    public List<BenchmarkResult> runAll(int size, BenchmarkConfiguration configuration) {
        if (size < 0) {
            throw new IllegalArgumentException("Data size must be non-negative.");
        }

        float[] left = generatedLeft(size);
        float[] right = generatedRight(size);
        float[] third = generatedThird(size);
        float[] heapResult = new float[size];

        // Compute baseline reference using existing ScalarMathEngine.
        float[] reference = scalar.add(scalar.multiply(left, right), third);
        float referenceSum = scalar.sum(reference);
        long bytesPerIteration = 4L * size * Float.BYTES; // 3 reads + 1 write per element

        ArrayList<BenchmarkResult> results = new ArrayList<>();

        // 1. Heap + Scalar (single fused pass into pre-allocated array)
        results.add(measureAndVerify("Heap + Scalar", size, bytesPerIteration, configuration,
                () -> sink = heapScalarMultiplyAdd(left, right, third, heapResult),
                reference, heapResult, referenceSum));

        // 2. Heap + SIMD (single fused Vector API pass into pre-allocated array)
        results.add(measureAndVerify("Heap + SIMD", size, bytesPerIteration, configuration,
                () -> sink = heapSimdMultiplyAdd(left, right, third, heapResult),
                reference, heapResult, referenceSum));

        // 3 & 4. Off-Heap + Scalar and Off-Heap + SIMD (reuse Module 1 managers)
        if (size > 0) {
            try (OffHeapMemoryManager leftMemory = new OffHeapMemoryManager(size);
                 OffHeapMemoryManager rightMemory = new OffHeapMemoryManager(size);
                 OffHeapMemoryManager thirdMemory = new OffHeapMemoryManager(size);
                 OffHeapMemoryManager resultMemory = new OffHeapMemoryManager(size)) {
                leftMemory.writeFloats(left);
                rightMemory.writeFloats(right);
                thirdMemory.writeFloats(third);

                results.add(measureAndVerifySegment(
                        "Off-Heap + Scalar", size, bytesPerIteration, configuration,
                        () -> sink = offHeapScalarMultiplyAdd(
                                leftMemory, rightMemory, thirdMemory, resultMemory),
                        reference, resultMemory.getMemorySegment(), referenceSum));

                results.add(measureAndVerifySegment(
                        "Off-Heap + SIMD", size, bytesPerIteration, configuration,
                        () -> sink = offHeapSimdMultiplyAdd(
                                leftMemory, rightMemory, thirdMemory, resultMemory),
                        reference, resultMemory.getMemorySegment(), referenceSum));
            }
        }

        // 5. Native C (batched Panama FFM downcall over confined Arena)
        NativeMathEngine nativeEngine = new NativeMathEngine();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment nativeLeft = copyToNative(arena, left);
            MemorySegment nativeRight = copyToNative(arena, right);
            MemorySegment nativeThird = copyToNative(arena, third);
            MemorySegment nativeResult = arena.allocate((long) size * Float.BYTES, Float.BYTES);
            MemorySegment nativeSum = arena.allocate(FLOAT_LAYOUT);

            results.add(measureAndVerifySegment(
                    "Native C", size, bytesPerIteration, configuration,
                    () -> sink = nativeEngine.multiplyAdd(
                            nativeLeft, nativeRight, nativeThird, nativeResult, size, nativeSum),
                    reference, nativeResult, referenceSum));
        }

        return List.copyOf(results);
    }

    private float heapScalarMultiplyAdd(
            float[] left, float[] right, float[] third, float[] result
    ) {
        double total = 0.0;
        for (int i = 0; i < left.length; i++) {
            float value = left[i] * right[i] + third[i];
            result[i] = value;
            total += value;
        }
        return (float) total;
    }

    private float heapSimdMultiplyAdd(
            float[] left, float[] right, float[] third, float[] result
    ) {
        int length = left.length;
        int laneCount = species.length();
        int upperBound = species.loopBound(length);

        FloatVector sumVector = FloatVector.zero(species);
        double total = 0.0;
        int vectorsSinceFlush = 0;
        int i = 0;
        for (; i < upperBound; i += laneCount) {
            FloatVector va = FloatVector.fromArray(species, left, i);
            FloatVector vb = FloatVector.fromArray(species, right, i);
            FloatVector vc = FloatVector.fromArray(species, third, i);
            FloatVector vr = va.mul(vb).add(vc);
            vr.intoArray(result, i);
            sumVector = sumVector.add(vr);
            if (++vectorsSinceFlush == 32) {
                // Periodically flush float lanes into double to avoid float32 accumulation drift.
                total += sumVector.reduceLanes(VectorOperators.ADD);
                sumVector = FloatVector.zero(species);
                vectorsSinceFlush = 0;
            }
        }

        total += sumVector.reduceLanes(VectorOperators.ADD);
        for (; i < length; i++) {
            float value = left[i] * right[i] + third[i];
            result[i] = value;
            total += value;
        }
        return (float) total;
    }

    private float offHeapScalarMultiplyAdd(
            OffHeapMemoryManager left,
            OffHeapMemoryManager right,
            OffHeapMemoryManager third,
            OffHeapMemoryManager result
    ) {
        MemorySegment leftSegment = left.getMemorySegment();
        MemorySegment rightSegment = right.getMemorySegment();
        MemorySegment thirdSegment = third.getMemorySegment();
        MemorySegment resultSegment = result.getMemorySegment();
        int length = left.getElementCount();

        double total = 0.0;
        for (int i = 0; i < length; i++) {
            float value = leftSegment.getAtIndex(FLOAT_LAYOUT, i)
                    * rightSegment.getAtIndex(FLOAT_LAYOUT, i)
                    + thirdSegment.getAtIndex(FLOAT_LAYOUT, i);
            resultSegment.setAtIndex(FLOAT_LAYOUT, i, value);
            total += value;
        }
        return (float) total;
    }

    private float offHeapSimdMultiplyAdd(
            OffHeapMemoryManager left,
            OffHeapMemoryManager right,
            OffHeapMemoryManager third,
            OffHeapMemoryManager result
    ) {
        MemorySegment leftSegment = left.getMemorySegment();
        MemorySegment rightSegment = right.getMemorySegment();
        MemorySegment thirdSegment = third.getMemorySegment();
        MemorySegment resultSegment = result.getMemorySegment();
        int length = left.getElementCount();
        int laneCount = species.length();
        int upperBound = species.loopBound(length);
        ByteOrder nativeOrder = ByteOrder.nativeOrder();

        FloatVector sumVector = FloatVector.zero(species);
        double total = 0.0;
        int vectorsSinceFlush = 0;
        int i = 0;
        for (; i < upperBound; i += laneCount) {
            long byteOffset = (long) i * Float.BYTES;
            FloatVector va = FloatVector.fromMemorySegment(species, leftSegment, byteOffset, nativeOrder);
            FloatVector vb = FloatVector.fromMemorySegment(species, rightSegment, byteOffset, nativeOrder);
            FloatVector vc = FloatVector.fromMemorySegment(species, thirdSegment, byteOffset, nativeOrder);
            FloatVector vr = va.mul(vb).add(vc);
            vr.intoMemorySegment(resultSegment, byteOffset, nativeOrder);
            sumVector = sumVector.add(vr);
            if (++vectorsSinceFlush == 32) {
                // Periodically flush float lanes into double to avoid float32 accumulation drift.
                total += sumVector.reduceLanes(VectorOperators.ADD);
                sumVector = FloatVector.zero(species);
                vectorsSinceFlush = 0;
            }
        }

        total += sumVector.reduceLanes(VectorOperators.ADD);
        for (; i < length; i++) {
            float value = leftSegment.getAtIndex(FLOAT_LAYOUT, i)
                    * rightSegment.getAtIndex(FLOAT_LAYOUT, i)
                    + thirdSegment.getAtIndex(FLOAT_LAYOUT, i);
            resultSegment.setAtIndex(FLOAT_LAYOUT, i, value);
            total += value;
        }
        return (float) total;
    }

    private BenchmarkResult measureAndVerify(
            String implementation,
            int size,
            long bytesPerIteration,
            BenchmarkConfiguration configuration,
            Runnable operation,
            float[] reference,
            float[] actual,
            float referenceSum
    ) {
        operation.run();
        float measuredSum = sink;
        boolean matches = sumMatches(measuredSum, referenceSum) && arraysMatch(reference, actual);
        verifyOrThrow(implementation, matches, measuredSum, referenceSum);
        return BenchmarkSupport.measure(
                implementation, size, bytesPerIteration, configuration, operation, matches);
    }

    private BenchmarkResult measureAndVerifySegment(
            String implementation,
            int size,
            long bytesPerIteration,
            BenchmarkConfiguration configuration,
            Runnable operation,
            float[] reference,
            MemorySegment actual,
            float referenceSum
    ) {
        operation.run();
        float measuredSum = sink;
        boolean matches = sumMatches(measuredSum, referenceSum) && segmentMatches(reference, actual);
        verifyOrThrow(implementation, matches, measuredSum, referenceSum);
        return BenchmarkSupport.measure(
                implementation, size, bytesPerIteration, configuration, operation, matches);
    }

    private boolean sumMatches(float measured, float expected) {
        if (Float.isNaN(measured) && Float.isNaN(expected)) {
            return true;
        }
        float scale = Math.max(1.0f, Math.abs(expected));
        return Math.abs(measured - expected) <= SUM_TOLERANCE * scale * 1e-3f
                || Math.abs(measured - expected) <= SUM_TOLERANCE;
    }

    private boolean arraysMatch(float[] expected, float[] actual) {
        if (expected.length != actual.length) {
            return false;
        }
        for (int index = 0; index < expected.length; index++) {
            if (!Float.isFinite(expected[index]) || !Float.isFinite(actual[index])
                    || Math.abs(expected[index] - actual[index]) > ELEMENT_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private boolean segmentMatches(float[] expected, MemorySegment actual) {
        if (actual.byteSize() < (long) expected.length * Float.BYTES) {
            return false;
        }
        for (int index = 0; index < expected.length; index++) {
            float actualValue = actual.getAtIndex(FLOAT_LAYOUT, index);
            if (!Float.isFinite(expected[index]) || !Float.isFinite(actualValue)
                    || Math.abs(expected[index] - actualValue) > ELEMENT_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private void verifyOrThrow(String implementation, boolean matches, float measured, float expected) {
        if (!matches) {
            throw new IllegalStateException(
                    implementation + " result differed from scalar reference: "
                            + measured + " vs " + expected);
        }
    }

    private MemorySegment copyToNative(Arena arena, float[] values) {
        if (values.length == 0) {
            return MemorySegment.NULL;
        }
        MemorySegment segment = arena.allocate((long) values.length * Float.BYTES, Float.BYTES);
        MemorySegment.copy(values, 0, segment, FLOAT_LAYOUT, 0L, values.length);
        return segment;
    }

    private float[] generatedLeft(int size) {
        float[] values = new float[size];
        for (int i = 0; i < size; i++) {
            values[i] = 1.0f + (i % 100) * 0.01f;
        }
        return values;
    }

    private float[] generatedRight(int size) {
        float[] values = new float[size];
        for (int i = 0; i < size; i++) {
            values[i] = 0.5f + (i % 50) * 0.02f;
        }
        return values;
    }

    private float[] generatedThird(int size) {
        float[] values = new float[size];
        for (int i = 0; i < size; i++) {
            values[i] = 0.25f + (i % 25) * 0.01f;
        }
        return values;
    }
}
