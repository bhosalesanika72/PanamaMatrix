package com.panamamatrix.benchmark;

import com.panamamatrix.memory.OffHeapMemoryManager;
import com.panamamatrix.nativeinterop.NativeMathEngine;
import com.panamamatrix.simd.ScalarMathEngine;
import com.panamamatrix.simd.SimdMathEngine;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ComputationBenchmark {
    private static final float TOLERANCE = 1e-3f;
    private final ScalarMathEngine scalar = new ScalarMathEngine();
    private final SimdMathEngine simd = new SimdMathEngine();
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

        float[] reference = scalar.add(scalar.multiply(left, right), third);
        float referenceSum = scalar.sum(reference);

        ArrayList<BenchmarkResult> results = new ArrayList<>();
        results.add(measure("Heap + Scalar", size, configuration, () ->
                sink = scalar.sum(scalar.add(scalar.multiply(left, right), third)),
                referenceSum));

        results.add(measure("Heap + SIMD", size, configuration, () ->
                sink = simd.sum(simd.add(simd.multiply(left, right), third)),
                referenceSum));

        if (size > 0) {
            try (OffHeapMemoryManager leftMemory = new OffHeapMemoryManager(size);
                 OffHeapMemoryManager rightMemory = new OffHeapMemoryManager(size);
                 OffHeapMemoryManager thirdMemory = new OffHeapMemoryManager(size);
                 OffHeapMemoryManager resultMemory = new OffHeapMemoryManager(size)) {
                leftMemory.writeFloats(left);
                rightMemory.writeFloats(right);
                thirdMemory.writeFloats(third);

                results.add(measure("Off-Heap + Scalar", size, configuration,
                        () -> sink = offHeapScalar(leftMemory, rightMemory, thirdMemory, resultMemory),
                        referenceSum));
                results.add(measure("Off-Heap + SIMD", size, configuration,
                        () -> {
                            simd.multiply(leftMemory, rightMemory, resultMemory);
                            simd.add(resultMemory, thirdMemory, resultMemory);
                            sink = scalarSumOffHeap(resultMemory);
                        },
                        referenceSum));
            }
        }

        NativeMathEngine nativeEngine = new NativeMathEngine();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment nativeLeft = copyToNative(arena, left);
            MemorySegment nativeRight = copyToNative(arena, right);
            MemorySegment nativeThird = copyToNative(arena, third);
            MemorySegment nativeResult = arena.allocate((long) size * Float.BYTES, Float.BYTES);
            MemorySegment nativeSum = arena.allocate(ValueLayout.JAVA_FLOAT);
            results.add(measure("Native C", size, configuration,
                    () -> sink = nativeEngine.multiplyAdd(
                            nativeLeft, nativeRight, nativeThird, nativeResult, size, nativeSum),
                    referenceSum));
        }
        return List.copyOf(results);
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

    private MemorySegment copyToNative(Arena arena, float[] values) {
        if (values.length == 0) {
            return MemorySegment.NULL;
        }
        MemorySegment segment = arena.allocate((long) values.length * Float.BYTES, Float.BYTES);
        for (int i = 0; i < values.length; i++) {
            segment.setAtIndex(ValueLayout.JAVA_FLOAT, i, values[i]);
        }
        return segment;
    }

    private float offHeapScalar(
            OffHeapMemoryManager left,
            OffHeapMemoryManager right,
            OffHeapMemoryManager third,
            OffHeapMemoryManager result
    ) {
        MemorySegment leftSegment = left.getMemorySegment();
        MemorySegment rightSegment = right.getMemorySegment();
        MemorySegment thirdSegment = third.getMemorySegment();
        MemorySegment resultSegment = result.getMemorySegment();
        double total = 0.0;
        for (int i = 0; i < left.getElementCount(); i++) {
            float value = leftSegment.getAtIndex(ValueLayout.JAVA_FLOAT, i)
                    * rightSegment.getAtIndex(ValueLayout.JAVA_FLOAT, i)
                    + thirdSegment.getAtIndex(ValueLayout.JAVA_FLOAT, i);
            resultSegment.setAtIndex(ValueLayout.JAVA_FLOAT, i, value);
            total += value;
        }
        return (float) total;
    }

    private float scalarSumOffHeap(OffHeapMemoryManager values) {
        double total = 0.0;
        MemorySegment segment = values.getMemorySegment();
        for (int i = 0; i < values.getElementCount(); i++) {
            total += segment.getAtIndex(ValueLayout.JAVA_FLOAT, i);
        }
        return (float) total;
    }

    private BenchmarkResult measure(
            String implementation,
            int size,
            BenchmarkConfiguration configuration,
            Runnable operation,
            float referenceSum
    ) {
        float measured = 0.0f;
        for (int i = 0; i < configuration.warmupIterations(); i++) {
            operation.run();
        }
        operation.run();
        measured = sink;
        boolean matches = Math.abs(measured - referenceSum) <= TOLERANCE
                || (Float.isNaN(measured) && Float.isNaN(referenceSum));

        GcSnapshot gcBefore = GcSnapshot.capture();
        Runtime runtime = Runtime.getRuntime();
        long heapBefore = runtime.totalMemory() - runtime.freeMemory();
        long[] samples = new long[configuration.measurementIterations()];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            operation.run();
            samples[i] = System.nanoTime() - start;
        }
        GcSnapshot gcAfter = GcSnapshot.capture();
        long heapAfter = runtime.totalMemory() - runtime.freeMemory();
        Arrays.sort(samples);
        long average = Arrays.stream(samples).sum() / samples.length;
        if (average <= 0L) {
            average = 1L;
        }
        long minimum = Math.max(1L, samples[0]);
        long maximum = Math.max(1L, samples[samples.length - 1]);
        double throughput = size * 1_000_000_000.0 / average;
        if (!matches) {
            throw new IllegalStateException(
                    implementation + " result differed from scalar reference: "
                            + measured + " vs " + referenceSum);
        }
        return new BenchmarkResult(
                implementation, size, average, minimum, maximum, throughput,
                Math.max(0L, heapAfter - heapBefore),
                gcAfter.count() - gcBefore.count(),
                gcAfter.timeMillis() - gcBefore.timeMillis(),
                true);
    }

    private record GcSnapshot(long count, long timeMillis) {
        static GcSnapshot capture() {
            long count = 0L;
            long time = 0L;
            for (GarbageCollectorMXBean collector :
                    ManagementFactory.getGarbageCollectorMXBeans()) {
                count += Math.max(0L, collector.getCollectionCount());
                time += Math.max(0L, collector.getCollectionTime());
            }
            return new GcSnapshot(count, time);
        }
    }
}
