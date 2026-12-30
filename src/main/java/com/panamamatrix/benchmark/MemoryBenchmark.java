package com.panamamatrix.benchmark;

import com.panamamatrix.memory.OffHeapMemoryManager;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.Arrays;

/**
 * Compares heap and off-heap memory copy paths using both allocation-and-copy
 * and pre-allocated buffer-reuse patterns.
 */
public final class MemoryBenchmark {
    private static final float TOLERANCE = 1e-6f;
    private volatile float sink;

    /**
     * Allocates a new heap {@code float[]} and copies {@code source} on every iteration.
     */
    public BenchmarkResult runHeapCopy(int size, BenchmarkConfiguration configuration) {
        validateSize(size);
        float[] source = generatedData(size);
        boolean matches = size == 0 || Arrays.equals(source, source.clone());
        return BenchmarkSupport.measure(
                "Heap memory copy",
                size,
                copyBytes(size),
                configuration,
                () -> {
                    float[] copy = source.clone();
                    sink = copy.length == 0 ? 0.0f : copy[copy.length / 2];
                },
                matches
        );
    }

    /**
     * Copies {@code source} into a pre-allocated heap {@code float[]} using
     * {@link System#arraycopy(Object, int, Object, int, int)}.
     */
    public BenchmarkResult runHeapCopyReuse(int size, BenchmarkConfiguration configuration) {
        validateSize(size);
        float[] source = generatedData(size);
        float[] destination = new float[size];
        if (size > 0) {
            System.arraycopy(source, 0, destination, 0, size);
        }
        boolean matches = Arrays.equals(source, destination);
        return BenchmarkSupport.measure(
                "Heap array copy (reuse)",
                size,
                copyBytes(size),
                configuration,
                () -> {
                    if (size > 0) {
                        System.arraycopy(source, 0, destination, 0, size);
                        sink = destination[size / 2];
                    } else {
                        sink = 0.0f;
                    }
                },
                matches
        );
    }

    /**
     * Copies {@code source} into a pre-allocated off-heap {@link OffHeapMemoryManager}
     * using Module 1's checked {@code writeFloats} method.
     */
    public BenchmarkResult runOffHeapCopy(int size, BenchmarkConfiguration configuration) {
        validateSize(size);
        if (size == 0) {
            return BenchmarkSupport.measure(
                    "Off-heap memory copy", 0, 0L, configuration, () -> sink = 0.0f, true);
        }
        float[] source = generatedData(size);
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(size)) {
            manager.writeFloats(source);
            boolean matches = floatArraysMatch(source, manager.readAllFloats());
            return BenchmarkSupport.measure(
                    "Off-heap memory copy",
                    size,
                    copyBytes(size),
                    configuration,
                    () -> {
                        manager.writeFloats(source);
                        sink = manager.readFloat(size / 2);
                    },
                    matches
            );
        }
    }

    /**
     * Copies {@code source} into a pre-allocated off-heap {@link OffHeapMemoryManager}
     * using bulk {@link MemorySegment#copy} for an apples-to-apples comparison against
     * {@link System#arraycopy}.
     */
    public BenchmarkResult runOffHeapBulkCopy(int size, BenchmarkConfiguration configuration) {
        validateSize(size);
        if (size == 0) {
            return BenchmarkSupport.measure(
                    "Off-heap bulk copy (reuse)", 0, 0L, configuration, () -> sink = 0.0f, true);
        }
        float[] source = generatedData(size);
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(size)) {
            MemorySegment destination = manager.getMemorySegment();
            MemorySegment.copy(source, 0, destination, ValueLayout.JAVA_FLOAT, 0L, size);
            boolean matches = floatArraysMatch(source, manager.readAllFloats());
            return BenchmarkSupport.measure(
                    "Off-heap bulk copy (reuse)",
                    size,
                    copyBytes(size),
                    configuration,
                    () -> {
                        MemorySegment.copy(source, 0, destination, ValueLayout.JAVA_FLOAT, 0L, size);
                        sink = destination.getAtIndex(ValueLayout.JAVA_FLOAT, size / 2);
                    },
                    matches
            );
        }
    }

    private void validateSize(int size) {
        if (size < 0) {
            throw new IllegalArgumentException("Size must be non-negative.");
        }
    }

    private long copyBytes(int size) {
        // One read from source + one write to destination per float element.
        return 2L * size * Float.BYTES;
    }

    private boolean floatArraysMatch(float[] expected, float[] actual) {
        if (expected.length != actual.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (Math.abs(expected[i] - actual[i]) > TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private float[] generatedData(int size) {
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = 1.25f + (i % 1000) * 0.01f;
        }
        return data;
    }
}
