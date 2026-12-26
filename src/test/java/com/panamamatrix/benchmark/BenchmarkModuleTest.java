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
            assertTrue(results.stream().allMatch(BenchmarkResult::resultsMatch));
            assertTrue(results.stream().allMatch(result -> result.averageNanos() > 0L));
            assertTrue(results.stream().allMatch(result ->
                    result.throughputOperationsPerSecond() > 0.0));
        }
    }

    @Test
    void computationBenchmarkSupportsEmptyArraysAndLargeArrays() {
        ComputationBenchmark benchmark = new ComputationBenchmark();
        BenchmarkConfiguration emptyConfig =
                new BenchmarkConfiguration(new int[]{0}, 0, 1);
        List<BenchmarkResult> empty = benchmark.runAll(0, emptyConfig);
        assertEquals(3, empty.size());
        assertTrue(empty.stream().allMatch(BenchmarkResult::resultsMatch));

        BenchmarkConfiguration largeConfig =
                new BenchmarkConfiguration(new int[]{100_003}, 0, 1);
        List<BenchmarkResult> large = benchmark.runAll(100_003, largeConfig);
        assertEquals(5, large.size());
        assertTrue(large.stream().allMatch(BenchmarkResult::resultsMatch));
    }

    @Test
    void memoryBenchmarkComparesHeapAndOffHeapAndCleansUpResources() {
        BenchmarkConfiguration configuration =
                new BenchmarkConfiguration(new int[]{1_000}, 1, 2);
        MemoryBenchmark benchmark = new MemoryBenchmark();
        BenchmarkResult heap = benchmark.runHeapCopy(1_000, configuration);
        BenchmarkResult offHeap = benchmark.runOffHeapCopy(1_000, configuration);
        assertEquals("Heap memory copy", heap.implementation());
        assertEquals("Off-heap memory copy", offHeap.implementation());
        assertTrue(heap.throughputOperationsPerSecond() > 0.0);
        assertTrue(offHeap.throughputOperationsPerSecond() > 0.0);

        BenchmarkResult empty = benchmark.runOffHeapCopy(0, configuration);
        assertEquals(0, empty.dataSize());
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
                new BenchmarkConfiguration(new int[]{1_000}, 0, 1);
        BenchmarkResult result = new ComputationBenchmark()
                .runAll(1_000, configuration).getFirst();
        BenchmarkReportGenerator generator = new BenchmarkReportGenerator();
        String text = generator.formatText(List.of(result));
        String csv = generator.formatCsv(List.of(result));
        assertTrue(text.contains("PanamaMatrix Module 4"));
        assertTrue(text.contains("Heap + Scalar"));
        assertTrue(csv.contains("Implementation,Elements"));
        assertTrue(csv.contains("Heap + Scalar"));
        assertTrue(generator.systemInfo().contains("JVM="));
    }
}
