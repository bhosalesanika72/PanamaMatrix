package com.panamamatrix.benchmark;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;

/**
 * Shared timing, statistics, and coarse JVM GC/heap measurement helper for Module 4.
 *
 * <p>Keeps warm-up, nanosecond sampling, percentile computation, and GC delta logic
 * consistent across {@link ComputationBenchmark} and {@link MemoryBenchmark}.
 */
final class BenchmarkSupport {
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final double BYTES_PER_MIB = 1_048_576.0;

    private BenchmarkSupport() {
    }

    static BenchmarkResult measure(
            String implementation,
            int dataSize,
            long bytesPerIteration,
            BenchmarkConfiguration configuration,
            Runnable operation,
            boolean resultsMatch
    ) {
        for (int i = 0; i < configuration.warmupIterations(); i++) {
            operation.run();
        }

        GcSnapshot gcBefore = GcSnapshot.capture();
        Runtime runtime = Runtime.getRuntime();
        long heapBefore = runtime.totalMemory() - runtime.freeMemory();

        long[] samples = new long[configuration.measurementIterations()];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            operation.run();
            samples[i] = Math.max(1L, System.nanoTime() - start);
        }

        GcSnapshot gcAfter = GcSnapshot.capture();
        long heapAfter = runtime.totalMemory() - runtime.freeMemory();

        Arrays.sort(samples);
        long sum = 0L;
        for (long sample : samples) {
            sum += sample;
        }
        long average = Math.max(1L, sum / samples.length);
        long minimum = samples[0];
        long maximum = samples[samples.length - 1];
        long median = percentile(samples, 0.50);
        long p95 = percentile(samples, 0.95);
        double stdDev = standardDeviation(samples, (double) sum / samples.length);

        double throughputOpsPerSecond = dataSize * NANOS_PER_SECOND / average;
        double bandwidthMBPerSecond = (bytesPerIteration * NANOS_PER_SECOND) / (average * BYTES_PER_MIB);

        return new BenchmarkResult(
                implementation,
                dataSize,
                average,
                minimum,
                maximum,
                median,
                p95,
                stdDev,
                throughputOpsPerSecond,
                bandwidthMBPerSecond,
                Math.max(0L, heapAfter - heapBefore),
                Math.max(0L, gcAfter.count() - gcBefore.count()),
                Math.max(0L, gcAfter.timeMillis() - gcBefore.timeMillis()),
                resultsMatch
        );
    }

    static long percentile(long[] sortedSamples, double quantile) {
        int n = sortedSamples.length;
        if (n == 1) {
            return sortedSamples[0];
        }
        if (quantile == 0.50 && n % 2 == 0) {
            return Math.max(1L, (sortedSamples[n / 2 - 1] + sortedSamples[n / 2]) / 2L);
        }
        int index = (int) Math.ceil(quantile * n) - 1;
        index = Math.max(0, Math.min(n - 1, index));
        return Math.max(1L, sortedSamples[index]);
    }

    private static double standardDeviation(long[] samples, double mean) {
        if (samples.length <= 1) {
            return 0.0;
        }
        double varianceSum = 0.0;
        for (long sample : samples) {
            double diff = sample - mean;
            varianceSum += diff * diff;
        }
        return Math.sqrt(varianceSum / (samples.length - 1));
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
