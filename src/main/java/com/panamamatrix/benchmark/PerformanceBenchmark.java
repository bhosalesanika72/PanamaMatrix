package com.panamamatrix.benchmark;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Entry point for Module 4 – runs computation (Heap/Off-Heap, Scalar/SIMD, Native C)
 * and memory-copy (allocation+copy and reuse) benchmarks across configured dataset sizes.
 */
public final class PerformanceBenchmark {
    private final BenchmarkConfiguration configuration;
    private final ComputationBenchmark computationBenchmark;
    private final MemoryBenchmark memoryBenchmark;
    private final BenchmarkReportGenerator reportGenerator;

    public PerformanceBenchmark() {
        this(BenchmarkConfiguration.defaults());
    }

    public PerformanceBenchmark(BenchmarkConfiguration configuration) {
        if (configuration == null) {
            throw new IllegalArgumentException("Benchmark configuration must not be null.");
        }
        this.configuration = configuration;
        this.computationBenchmark = new ComputationBenchmark();
        this.memoryBenchmark = new MemoryBenchmark();
        this.reportGenerator = new BenchmarkReportGenerator();
    }

    public List<BenchmarkResult> runAll() {
        ArrayList<BenchmarkResult> results = new ArrayList<>();
        for (int size : configuration.dataSizesCopy()) {
            results.addAll(computationBenchmark.runAll(size, configuration));
            results.add(memoryBenchmark.runHeapCopy(size, configuration));
            results.add(memoryBenchmark.runHeapCopyReuse(size, configuration));
            results.add(memoryBenchmark.runOffHeapCopy(size, configuration));
            results.add(memoryBenchmark.runOffHeapBulkCopy(size, configuration));
        }
        return List.copyOf(results);
    }

    public BenchmarkReportGenerator getReportGenerator() {
        return reportGenerator;
    }

    public BenchmarkConfiguration getConfiguration() {
        return configuration;
    }

    public static void main(String[] args) throws Exception {
        PerformanceBenchmark benchmark = new PerformanceBenchmark();
        BenchmarkConfiguration configuration = benchmark.getConfiguration();
        System.out.println(configuration.summary());

        List<BenchmarkResult> results = benchmark.runAll();
        BenchmarkReportGenerator generator = benchmark.getReportGenerator();
        System.out.print(generator.formatText(results));

        Path csvPath = args.length == 0
                ? Path.of("target", "module4-results.csv")
                : Path.of(args[0]);
        generator.writeCsv(csvPath, results);
        System.out.println("\nCSV report: " + csvPath.toAbsolutePath());
    }
}
