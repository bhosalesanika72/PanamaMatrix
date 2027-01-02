package com.panamamatrix.benchmark;

import com.panamamatrix.memory.OffHeapMemoryManager;
import com.panamamatrix.nativeinterop.NativeMathEngine;
import org.junit.jupiter.api.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkModuleTest {
    @Test
    void benchmarkConfigurationAndResultCalculationsWork() {
        BenchmarkConfiguration configuration =
                new BenchmarkConfiguration(new int[]{1_000, 10_000}, 2, 3);
        assertArrayEquals(new int[]{1_000, 10_000}, configuration.dataSizesCopy());
        assertTrue(configuration.summary().contains("Warm-up=2"));

        BenchmarkResult baseline = new BenchmarkResult(
                "baseline", 1_000, 2_000L, 1_800L, 2_200L, 500.0,
                1024L, 1L, 2L, true);
        BenchmarkResult optimized = new BenchmarkResult(
                "optimized", 1_000, 1_000L, 900L, 1_100L, 1_000.0,
                512L, 0L, 0L, true);
        assertEquals(2.0, optimized.relativeSpeedup(baseline), 1e-12);
        assertEquals(0.002, baseline.averageMillis(), 1e-12);
        assertEquals(900L / 1_000_000.0, optimized.minimumMillis(), 1e-12);
        assertThrows(IllegalArgumentException.class,
                () -> new BenchmarkConfiguration(new int[]{}, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new BenchmarkConfiguration(new int[]{100}, -1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new BenchmarkConfiguration(new int[]{100}, 1, 0));
    }

    @Test
    void computationBenchmarkSupportsConfiguredSizesAndEquivalentResults() {
        BenchmarkConfiguration configuration =
                new BenchmarkConfiguration(new int[]{1_000, 10_000}, 1, 2);
        ComputationBenchmark benchmark = new ComputationBenchmark();
        for (int size : configuration.dataSizesCopy()) {
            List<BenchmarkResult> results = benchmark.runAll(size, configuration);
            assertEquals(size == 0 ? 3 : 5, results.size());
            assertTrue(results.stream().allMatch(result -> result.resultsMatch()));
            assertTrue(results.stream().allMatch(result -> result.averageNanos() > 0L));
            assertTrue(results.stream().allMatch(result -> result.medianNanos() > 0L));
            assertTrue(results.stream().allMatch(result -> result.p95Nanos() >= result.medianNanos()));
            assertTrue(results.stream().allMatch(result ->
                    result.throughputOperationsPerSecond() > 0.0));
            assertTrue(results.stream().allMatch(result -> result.bandwidthMBPerSecond() > 0.0));
        }
    }

    @Test
    void computationBenchmarkSupportsEmptyArraysAndLargeArrays() {
        ComputationBenchmark benchmark = new ComputationBenchmark();
        BenchmarkConfiguration emptyConfig =
                new BenchmarkConfiguration(new int[]{0}, 0, 1);
        List<BenchmarkResult> empty = benchmark.runAll(0, emptyConfig);
        assertEquals(3, empty.size());
        assertTrue(empty.stream().allMatch(result -> result.resultsMatch()));

        BenchmarkConfiguration largeConfig =
                new BenchmarkConfiguration(new int[]{100_003}, 0, 1);
        List<BenchmarkResult> large = benchmark.runAll(100_003, largeConfig);
        assertEquals(5, large.size());
        assertTrue(large.stream().allMatch(result -> result.resultsMatch()));
    }

    @Test
    void memoryBenchmarkComparesHeapAndOffHeapAndCleansUpResources() {
        BenchmarkConfiguration configuration =
                new BenchmarkConfiguration(new int[]{1_000}, 1, 2);
        MemoryBenchmark benchmark = new MemoryBenchmark();
        BenchmarkResult heap = benchmark.runHeapCopy(1_000, configuration);
        BenchmarkResult heapReuse = benchmark.runHeapCopyReuse(1_000, configuration);
        BenchmarkResult offHeap = benchmark.runOffHeapCopy(1_000, configuration);
        BenchmarkResult offHeapBulk = benchmark.runOffHeapBulkCopy(1_000, configuration);

        assertEquals("Heap memory copy", heap.implementation());
        assertEquals("Heap array copy (reuse)", heapReuse.implementation());
        assertEquals("Off-heap memory copy", offHeap.implementation());
        assertEquals("Off-heap bulk copy (reuse)", offHeapBulk.implementation());
        assertTrue(heap.resultsMatch());
        assertTrue(heapReuse.resultsMatch());
        assertTrue(offHeap.resultsMatch());
        assertTrue(offHeapBulk.resultsMatch());
        assertTrue(heap.throughputOperationsPerSecond() > 0.0);
        assertTrue(offHeap.throughputOperationsPerSecond() > 0.0);

        // Regression test: size == 0 must not throw ArrayIndexOutOfBoundsException.
        assertEquals(0, benchmark.runHeapCopy(0, configuration).dataSize());
        assertEquals(0, benchmark.runHeapCopyReuse(0, configuration).dataSize());
        assertEquals(0, benchmark.runOffHeapCopy(0, configuration).dataSize());
        assertEquals(0, benchmark.runOffHeapBulkCopy(0, configuration).dataSize());
    }

    @Test
    void offHeapManagerCanBeReusedAndClosesSafely() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(8)) {
            manager.writeFloats(new float[]{1, 2, 3, 4, 5, 6, 7, 8});
            assertEquals(8, manager.getElementCount());
            assertTrue(manager.isSegmentAlive());
        }
        OffHeapMemoryManager manager = new OffHeapMemoryManager();
        manager.close();
        assertFalse(manager.isSegmentAlive());
        assertThrows(IllegalStateException.class, () -> manager.getMemorySegment());
    }

    @Test
    void nativeBatchMultiplyAddMatchesScalarCalculation() {
        float[] left = {1.0f, 2.0f, 3.0f};
        float[] right = {4.0f, 5.0f, 6.0f};
        float[] third = {0.5f, 0.25f, 0.125f};
        NativeMathEngine engine = new NativeMathEngine();

        try (Arena arena = Arena.ofConfined()) {
            MemorySegment leftSegment = arena.allocate(12L, Float.BYTES);
            MemorySegment rightSegment = arena.allocate(12L, Float.BYTES);
            MemorySegment thirdSegment = arena.allocate(12L, Float.BYTES);
            MemorySegment resultSegment = arena.allocate(12L, Float.BYTES);
            MemorySegment sumSegment = arena.allocate(ValueLayout.JAVA_FLOAT);
            for (int i = 0; i < left.length; i++) {
                leftSegment.setAtIndex(ValueLayout.JAVA_FLOAT, i, left[i]);
                rightSegment.setAtIndex(ValueLayout.JAVA_FLOAT, i, right[i]);
                thirdSegment.setAtIndex(ValueLayout.JAVA_FLOAT, i, third[i]);
            }
            float sum = engine.multiplyAdd(
                    leftSegment, rightSegment, thirdSegment,
                    resultSegment, left.length, sumSegment);
            assertEquals(32.875f, sum, 1e-5f);
            assertEquals(4.5f, resultSegment.getAtIndex(ValueLayout.JAVA_FLOAT, 0), 1e-6f);
            assertEquals(10.25f, resultSegment.getAtIndex(ValueLayout.JAVA_FLOAT, 1), 1e-6f);
            assertEquals(18.125f, resultSegment.getAtIndex(ValueLayout.JAVA_FLOAT, 2), 1e-6f);
        }
    }

    @Test
    void reportGeneratorProducesTextAndCsvWithActualMeasuredFields() {
        BenchmarkConfiguration configuration =
                new BenchmarkConfiguration(new int[]{1_000}, 1, 2);
        PerformanceBenchmark benchmark = new PerformanceBenchmark(configuration);
        List<BenchmarkResult> results = benchmark.runAll();

        // 5 computation rows + 4 memory copy rows.
        assertEquals(9, results.size());
        assertTrue(results.stream().allMatch(result -> result.resultsMatch()));

        BenchmarkReportGenerator generator = benchmark.getReportGenerator();
        String text = generator.formatText(results);
        String csv = generator.formatCsv(results);
        assertTrue(text.contains("PanamaMatrix Module 4"));
        assertTrue(text.contains("Computation Benchmarks"));
        assertTrue(text.contains(
                "result[i] = left[i] * right[i] + third[i] (followed by sum)"));
        assertTrue(text.contains("Memory Copy Benchmarks"));
        assertTrue(text.contains("Scalar vs. SIMD & Java vs. Native C Summary"));
        assertTrue(text.contains("Average-Time Speedup"));
        assertTrue(text.contains("M elem/s"));
        assertTrue(text.contains("BW GiB/s"));
        assertTrue(text.contains("Heap SIMD speedup"));
        assertTrue(text.contains("Heap + Scalar"));
        assertTrue(text.contains("Off-heap bulk copy (reuse)"));
        assertTrue(csv.contains("Implementation,Elements,Average_ns,Minimum_ns,Maximum_ns"));
        assertTrue(csv.contains("Median_ns,P95_ns,StdDev_ns,Bandwidth_MB_s"));
        assertTrue(generator.systemInfo().contains("JVM="));
        assertTrue(generator.systemInfo().contains("Cores="));
        assertTrue(generator.systemInfo().contains("preferred="));
    }

    @Test
    void benchmarkPercentileAndExtendedStatsWorkCorrectly() {
        assertEquals(10L, BenchmarkSupport.percentile(new long[]{10L}, 0.50));
        assertEquals(25L, BenchmarkSupport.percentile(new long[]{10L, 20L, 30L, 40L}, 0.50));
        assertEquals(30L, BenchmarkSupport.percentile(new long[]{10L, 20L, 30L, 40L, 50L}, 0.50));
        assertEquals(100L, BenchmarkSupport.percentile(
                new long[]{10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L, 100L}, 0.95));

        BenchmarkResult base = new BenchmarkResult(
                "base", 100, 2_000L, 1_800L, 2_500L, 1_900L, 2_400L, 150.0,
                50_000_000.0, 762.9, 0L, 0L, 0L, true);
        BenchmarkResult fast = new BenchmarkResult(
                "fast", 100, 1_000L, 900L, 1_200L, 950L, 1_150L, 80.0,
                100_000_000.0, 1525.8, 0L, 0L, 0L, true);
        assertEquals(2.0, fast.relativeMedianSpeedup(base), 1e-12);
        assertEquals(0.0019, base.medianMillis(), 1e-12);
        assertEquals(0.0024, base.p95Millis(), 1e-12);
        assertEquals(0.00015, base.stdDevMillis(), 1e-12);
    }

    @Test
    void benchmarkConfigurationRejectsInvalidSystemPropertySizes() {
        String key = "panamamatrix.benchmark.sizes";
        String previous = System.getProperty(key);
        try {
            System.setProperty(key, "1000,not_a_number");
            assertThrows(IllegalArgumentException.class, BenchmarkConfiguration::fromSystemProperties);
            System.setProperty(key, "1000,,2000");
            assertThrows(IllegalArgumentException.class, BenchmarkConfiguration::fromSystemProperties);
        } finally {
            if (previous == null) {
                System.clearProperty(key);
            } else {
                System.setProperty(key, previous);
            }
        }
    }

    @Test
    void benchmarkConfigurationRejectsMalformedIterationProperties() {
        String warmupKey = "panamamatrix.benchmark.warmup";
        String iterationsKey = "panamamatrix.benchmark.iterations";
        String previousWarmup = System.getProperty(warmupKey);
        String previousIterations = System.getProperty(iterationsKey);
        try {
            System.setProperty(warmupKey, "not_a_number");
            assertThrows(IllegalArgumentException.class, BenchmarkConfiguration::fromSystemProperties);
            System.setProperty(warmupKey, "5");
            System.setProperty(iterationsKey, "not_a_number");
            assertThrows(IllegalArgumentException.class, BenchmarkConfiguration::fromSystemProperties);
        } finally {
            if (previousWarmup == null) {
                System.clearProperty(warmupKey);
            } else {
                System.setProperty(warmupKey, previousWarmup);
            }
            if (previousIterations == null) {
                System.clearProperty(iterationsKey);
            } else {
                System.setProperty(iterationsKey, previousIterations);
            }
        }
    }
}
