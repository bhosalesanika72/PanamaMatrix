package com.panamamatrix.benchmark;

import com.panamamatrix.memory.OffHeapMemoryManager;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;

public final class MemoryBenchmark {
    private volatile float sink;

    public BenchmarkResult runHeapCopy(int size, BenchmarkConfiguration configuration) {
        if (size < 0) {
            throw new IllegalArgumentException("Size must be non-negative.");
        }
        float[] source = generatedData(size);
        return measure("Heap memory copy", size, configuration,
                () -> {
                    float[] copy = source.clone();
                    sink = copy[copy.length == 0 ? 0 : copy.length / 2];
                });
    }

    public BenchmarkResult runOffHeapCopy(int size, BenchmarkConfiguration configuration) {
        if (size < 0) {
            throw new IllegalArgumentException("Size must be non-negative.");
        }
        if (size == 0) {
            return measure("Off-heap memory copy", size, configuration, () -> sink = 0.0f);
        }
        float[] source = generatedData(size);
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(size)) {
            return measure("Off-heap memory copy", size, configuration,
                    () -> {
                        manager.writeFloats(source);
                        if (size == 0) {
                            sink = 0.0f;
                        } else {
                            sink = manager.readFloat(size / 2);
                        }
                    });
        }
    }

    private float[] generatedData(int size) {
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = 1.25f + (i % 1000) * 0.01f;
        }
        return data;
    }

    private BenchmarkResult measure(
            String name,
            int size,
            BenchmarkConfiguration configuration,
            Runnable operation
    ) {
        for (int i = 0; i < configuration.warmupIterations(); i++) {
            operation.run();
        }

        long[] samples = new long[configuration.measurementIterations()];
        GcSnapshot beforeGc = GcSnapshot.capture();
        Runtime runtime = Runtime.getRuntime();
        long heapBefore = runtime.totalMemory() - runtime.freeMemory();
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            operation.run();
            samples[i] = System.nanoTime() - start;
        }
        GcSnapshot afterGc = GcSnapshot.capture();
        long heapAfter = runtime.totalMemory() - runtime.freeMemory();
        Arrays.sort(samples);
        long average = Arrays.stream(samples).sum() / samples.length;
        if (average <= 0L) {
            average = 1L;
        }
        long minimum = Math.max(1L, samples[0]);
        long maximum = Math.max(1L, samples[samples.length - 1]);
        double throughput = size * 1_000_000_000.0 / average;
        return new BenchmarkResult(
                name, size, average, minimum, maximum, throughput,
                Math.max(0L, heapAfter - heapBefore),
                afterGc.count() - beforeGc.count(),
                afterGc.timeMillis() - beforeGc.timeMillis(),
                true);
    }

    private record GcSnapshot(long count, long timeMillis) {
        static GcSnapshot capture() {
            long count = 0L;
            long time = 0L;
            List<GarbageCollectorMXBean> collectors =
                    ManagementFactory.getGarbageCollectorMXBeans();
            for (GarbageCollectorMXBean collector : collectors) {
                count += Math.max(0L, collector.getCollectionCount());
                time += Math.max(0L, collector.getCollectionTime());
            }
            return new GcSnapshot(count, time);
        }
    }
}
