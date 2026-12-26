package com.panamamatrix.benchmark;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class BenchmarkReportGenerator {
    public String formatText(List<BenchmarkResult> results) {
        StringBuilder report = new StringBuilder();
        report.append("=== PanamaMatrix Module 4 Performance Report ===\n");
        report.append(systemInfo()).append('\n');
        report.append(String.format(
                "%-24s %10s %12s %12s %12s %15s %10s %12s %12s%n",
                "Implementation", "Elements", "Avg ms", "Min ms", "Max ms",
                "Ops/s", "Speedup", "GC count", "GC ms"));
        report.append("-".repeat(135)).append('\n');
        for (int i = 0; i < results.size(); i++) {
            BenchmarkResult result = results.get(i);
            BenchmarkResult baseline = baselineFor(results, result);
            report.append(String.format(
                    "%-24s %,10d %12.3f %12.3f %12.3f %15.0f %9.2fx %12d %12d%n",
                    result.implementation(), result.dataSize(), result.averageMillis(),
                    result.minimumMillis(), result.maximumMillis(),
                    result.throughputOperationsPerSecond(),
                    result.relativeSpeedup(baseline), result.gcCountDelta(),
                    result.gcTimeMillisDelta()));
        }
        return report.toString();
    }

    public String formatCsv(List<BenchmarkResult> results) {
        StringBuilder csv = new StringBuilder(
                "Implementation,Elements,Average_ns,Minimum_ns,Maximum_ns,Throughput_ops_s,Speedup,"
                        + "Heap_used_bytes,GC_count_delta,GC_time_ms_delta,Results_match\n");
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
                    Boolean.toString(result.resultsMatch()))).append('\n');
        }
        return csv.toString();
    }

    public void writeCsv(Path path, List<BenchmarkResult> results) throws Exception {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Files.writeString(path, formatCsv(results), StandardCharsets.UTF_8);
    }

    public String systemInfo() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        return "JVM=" + System.getProperty("java.version")
                + " | VM=" + System.getProperty("java.vm.name")
                + " | OS=" + os.getName() + " " + os.getVersion()
                + " | Architecture=" + os.getArch();
    }

    private BenchmarkResult baselineFor(
            List<BenchmarkResult> results,
            BenchmarkResult result
    ) {
        if (result.implementation().startsWith("Heap memory")
                || result.implementation().startsWith("Off-heap memory")) {
            return results.stream()
                    .filter(r -> r.dataSize() == result.dataSize()
                            && r.implementation().equals("Heap memory copy"))
                    .findFirst()
                    .orElse(result);
        }
        return results.stream()
                .filter(r -> r.dataSize() == result.dataSize()
                        && r.implementation().equals("Heap + Scalar"))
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
