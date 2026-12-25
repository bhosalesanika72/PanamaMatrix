package com.panamamatrix.nativeinterop;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.pricing.OptionType;

import java.nio.file.Path;
import java.util.Arrays;

/** Compares warmed native C and Java fallback Monte Carlo throughput. */
public final class NativePricingBenchmark {

    private static final int WARMUP_RUNS = 2;
    private static final int MEASURED_RUNS = 5;
    private static final long WARMUP_PATHS = 100_000;

    private NativePricingBenchmark() {
    }

    public static void main(String[] args) {
        long pathCount = args.length == 0 ? 1_000_000L : Long.parseLong(args[0]);
        if (pathCount <= 0) {
            throw new IllegalArgumentException("Path count must be positive.");
        }

        NativePricingEngine nativeEngine = new NativePricingEngine();
        if (!nativeEngine.isNativeAvailable()) {
            throw new IllegalStateException(
                    "Cannot benchmark native performance: " + nativeEngine.getBackendDescription());
        }
        Path missingLibrary = Path.of("target", "native", "not-installed.dll");
        NativePricingEngine javaEngine = new NativePricingEngine(missingLibrary);
        PricingInput input = new PricingInput(100.0, 105.0, 0.25, 0.04, 1.5);
        long seed = 123456789L;

        for (int i = 0; i < WARMUP_RUNS; i++) {
            nativeEngine.monteCarloPrice(input, OptionType.CALL, WARMUP_PATHS, seed);
            javaEngine.monteCarloPrice(input, OptionType.CALL, WARMUP_PATHS, seed);
        }

        double nativePrice = nativeEngine.monteCarloPrice(input, OptionType.CALL, pathCount, seed);
        double javaPrice = javaEngine.monteCarloPrice(input, OptionType.CALL, pathCount, seed);
        if (Math.abs(nativePrice - javaPrice) > 1e-8) {
            throw new IllegalStateException(
                    "Native and Java benchmark results differ: "
                            + nativePrice + " versus " + javaPrice + ".");
        }

        long[] nativeTimes = measure(nativeEngine, input, pathCount, seed);
        long[] javaTimes = measure(javaEngine, input, pathCount, seed);
        long nativeMedian = median(nativeTimes);
        long javaMedian = median(javaTimes);
        double nativeThroughput = pathCount * 1_000_000_000.0 / nativeMedian;
        double javaThroughput = pathCount * 1_000_000_000.0 / javaMedian;
        System.out.printf("Paths per run: %,d%n", pathCount);
        System.out.printf("Native C median: %,d ns (%,.0f paths/s)%n",
                nativeMedian, nativeThroughput);
        System.out.printf("Java fallback median: %,d ns (%,.0f paths/s)%n",
                javaMedian, javaThroughput);
        System.out.printf("Native speedup: %.2fx%n", (double) javaMedian / nativeMedian);
        System.out.printf("Price agreement: %.12f vs %.12f%n", nativePrice, javaPrice);
    }

    private static long[] measure(
            NativePricingEngine engine,
            PricingInput input,
            long pathCount,
            long seed
    ) {
        long[] elapsed = new long[MEASURED_RUNS];
        for (int i = 0; i < MEASURED_RUNS; i++) {
            long started = System.nanoTime();
            engine.monteCarloPrice(input, OptionType.CALL, pathCount, seed);
            elapsed[i] = System.nanoTime() - started;
        }
        return elapsed;
    }

    private static long median(long[] values) {
        Arrays.sort(values);
        return values[values.length / 2];
    }
}
