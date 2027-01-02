package com.panamamatrix.benchmark;

import com.panamamatrix.simd.VectorConfiguration;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Generates clean console tables and machine-readable CSV reports for Module 4 benchmarks.
 */
public final class BenchmarkReportGenerator {

    private static final String COMPUTATION_BASELINE = "Heap + Scalar";
    private static final String MEMORY_BASELINE = "Heap memory copy";

    public String formatText(List<BenchmarkResult> results) {
        StringBuilder report = new StringBuilder();
        report.append("=== PanamaMatrix Module 4 Performance Report ===\n");
        report.append(systemInfo()).append('\n');

        List<BenchmarkResult> computationRows = results.stream()
                .filter(r -> !isMemoryRow(r))
                .toList();
        List<BenchmarkResult> memoryRows = results.stream()
                .filter(this::isMemoryRow)
                .toList();

        if (!computationRows.isEmpty()) {
            report.append("\n[1] Computation Benchmarks: result[i] = left[i] * right[i] + third[i] (followed by sum)\n");
            report.append("    Baseline for Speedup: ").append(COMPUTATION_BASELINE).append('\n');
            appendTable(report, computationRows, results);
        }

        if (!memoryRows.isEmpty()) {
            report.append("\n[2] Memory Copy Benchmarks (Heap vs. Off-Heap)\n");
            report.append("    Baseline for Speedup: ").append(MEMORY_BASELINE).append('\n');
            appendTable(report, memoryRows, results);
        }

        appendComparisonSummaries(report, computationRows);
        return report.toString();
    }

    public String formatCsv(List<BenchmarkResult> results) {
        // Preserves all original 11 columns in exact order and appends statistical columns.
        StringBuilder csv = new StringBuilder(
                "Implementation,Elements,Average_ns,Minimum_ns,Maximum_ns,Throughput_ops_s,Speedup,"
                        + "Heap_used_bytes,GC_count_delta,GC_time_ms_delta,Results_match,"
                        + "Median_ns,P95_ns,StdDev_ns,Bandwidth_MB_s\n");
        for (BenchmarkResult result : results) {
            BenchmarkResult baseline = baselineFor(results, result);
            csv.append(String.join(",",
                    escape(result.implementation()),
                    Integer.toString(result.dataSize()),
                    Long.toString(result.averageNanos()),
                    Long.toString(result.minimumNanos()),
                    Long.toString(result.maximumNanos()),
                    Double.toString(result.throughputOperationsPerSecond()),
                    Double.toString(result.relativeSpeedup(baseline)),
                    Long.toString(result.heapUsedBytes()),
                    Long.toString(result.gcCountDelta()),
                    Long.toString(result.gcTimeMillisDelta()),
                    Boolean.toString(result.resultsMatch()),
                    Long.toString(result.medianNanos()),
                    Long.toString(result.p95Nanos()),
                    Double.toString(result.stdDevNanos()),
                    Double.toString(result.bandwidthMBPerSecond())
            )).append('\n');
        }
        return csv.toString();
    }

    public void writeCsv(Path path, List<BenchmarkResult> results) throws Exception {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, formatCsv(results), StandardCharsets.UTF_8);
    }

    public String systemInfo() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        int processors = Runtime.getRuntime().availableProcessors();
        VectorConfiguration vectorConfig = VectorConfiguration.forSpecies256();
        return "JVM=" + System.getProperty("java.version")
                + " | VM=" + System.getProperty("java.vm.name")
                + " | OS=" + os.getName() + " " + os.getVersion()
                + " | Arch=" + os.getArch()
                + " | Cores=" + processors
                + " | Vector=" + vectorConfig.getVectorBitSize() + "-bit ("
                + vectorConfig.getLaneCount() + " floats/lane, preferred="
                + vectorConfig.getHardwarePreferredBitSize() + "-bit, "
                + (vectorConfig.isSupportedNativelyByHardware() ? "hardware-supported" : "split/emulated")
                + ")";
    }

    private void appendTable(
            StringBuilder report,
            List<BenchmarkResult> rows,
            List<BenchmarkResult> allResults
    ) {
        report.append(String.format(
                "%-28s %10s %9s %9s %9s %9s %11s %9s %9s %8s %6s%n",
                "Implementation", "Elements", "Avg ms", "Med ms", "P95 ms", "StdDev",
                "M elem/s", "BW GiB/s", "Speedup", "GC #/ms", "Match"));
        report.append("-".repeat(126)).append('\n');
        for (BenchmarkResult result : rows) {
            BenchmarkResult baseline = baselineFor(allResults, result);
            double mOpsPerSec = result.throughputOperationsPerSecond() / 1_000_000.0;
            double bwGBPerSec = result.bandwidthMBPerSecond() / 1024.0;
            String gcSummary = result.gcCountDelta() + "/" + result.gcTimeMillisDelta();
            report.append(String.format(
                    "%-28s %,10d %9.3f %9.3f %9.3f %9.3f %11.2f %9.2f %8.2fx %8s %6s%n",
                    result.implementation(),
                    result.dataSize(),
                    result.averageMillis(),
                    result.medianMillis(),
                    result.p95Millis(),
                    result.stdDevMillis(),
                    mOpsPerSec,
                    bwGBPerSec,
                    result.relativeSpeedup(baseline),
                    gcSummary,
                    result.resultsMatch() ? "YES" : "NO"));
        }
    }

    private void appendComparisonSummaries(
            StringBuilder report,
            List<BenchmarkResult> computationRows
    ) {
        Set<Integer> sizes = new LinkedHashSet<>();
        for (BenchmarkResult row : computationRows) {
            sizes.add(row.dataSize());
        }
        if (sizes.isEmpty()) {
            return;
        }

        report.append("\n[3] Scalar vs. SIMD & Java vs. Native C Summary (Average-Time Speedup)\n");
        report.append(String.format(
                "%10s %18s %20s %20s %20s%n",
                "Elements", "Heap SIMD speedup", "Off-heap SIMD speedup",
                "Native vs. heap speedup", "Native vs. off-heap speedup"));
        report.append("-".repeat(94)).append('\n');

        for (int size : sizes) {
            BenchmarkResult heapScalar = find(computationRows, size, "Heap + Scalar");
            BenchmarkResult heapSimd = find(computationRows, size, "Heap + SIMD");
            BenchmarkResult offHeapScalar = find(computationRows, size, "Off-Heap + Scalar");
            BenchmarkResult offHeapSimd = find(computationRows, size, "Off-Heap + SIMD");
            BenchmarkResult nativeC = find(computationRows, size, "Native C");

            report.append(String.format(
                    "%,10d %18s %20s %20s %20s%n",
                    size,
                    formatRatio(heapSimd, heapScalar),
                    formatRatio(offHeapSimd, offHeapScalar),
                    formatRatio(nativeC, heapScalar),
                    formatRatio(nativeC, offHeapSimd)));
        }
    }

    private BenchmarkResult find(List<BenchmarkResult> rows, int size, String implementation) {
        return rows.stream()
                .filter(r -> r.dataSize() == size && r.implementation().equals(implementation))
                .findFirst()
                .orElse(null);
    }

    private String formatRatio(BenchmarkResult candidate, BenchmarkResult baseline) {
        if (candidate == null || baseline == null) {
            return "n/a";
        }
        return String.format("%.2fx", candidate.relativeSpeedup(baseline));
    }

    private boolean isMemoryRow(BenchmarkResult result) {
        String name = result.implementation();
        return name.startsWith("Heap memory")
                || name.startsWith("Heap array")
                || name.startsWith("Off-heap");
    }

    private BenchmarkResult baselineFor(
            List<BenchmarkResult> results,
            BenchmarkResult result
    ) {
        String baselineName = isMemoryRow(result) ? MEMORY_BASELINE : COMPUTATION_BASELINE;
        return results.stream()
                .filter(r -> r.dataSize() == result.dataSize()
                        && r.implementation().equals(baselineName))
                .findFirst()
                .orElse(result);
    }

    private String escape(String value) {
        if (value.contains(",")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
