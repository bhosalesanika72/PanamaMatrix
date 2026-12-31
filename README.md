# PanamaMatrix

**Off-Heap Quantitative Pricing Engine**

PanamaMatrix is a Java 25 Maven project exploring the Foreign Function & Memory API, the incubating Java Vector API, and native quantitative pricing.

## Implemented modules

1. **Foreign Memory Manager** — allocates float storage in a confined `Arena`, supports checked scalar and batch reads/writes, in-place updates, safe reallocation, O(1) usage statistics, and deterministic cleanup via `try-with-resources`.
2. **SIMD Math Engine** — uses `FloatVector.SPECIES_256` (configurable via `VectorConfiguration`) for arithmetic and reductions, handles scalar tail elements, and includes scalar, financial, and off-heap processors (`OffHeapSimdProcessor` honors the configured `VectorConfiguration`) plus a benchmark.
3. **Native C arithmetic** — builds a native DLL and calls float add, subtract, multiply, divide, sum (via bulk `MemorySegment.copy`), and batched `multiplyAdd` (with pre-call segment byte-size validation) through the Java 25 FFM API.
4. **Native pricing integration & HTTP API** — calls C implementations of the normal PDF/CDF, Black–Scholes call/put pricing (verified against put-call parity), and seeded Monte Carlo pricing. `NativePricingEngine` binds functions with `Linker`, `SymbolLookup`, `FunctionDescriptor`, and `MethodHandle`; call-scoped confined `Arena`s own result segments and close deterministically. `PricingService` selects configured `BlackScholesPricingModel` instances through the existing `PricingModel` contract and routes Monte Carlo requests through the same engine. A Spring Boot REST controller (`PricingController`) exposes `POST /api/pricing/black-scholes` on port `8081`.

If the native pricing library cannot be loaded, `NativePricingEngine` uses equivalent Java implementations and includes the selected backend in its status/model description. `NativeMathEngine` remains the strict native-only arithmetic API. The normal CDF uses a polynomial approximation; the Java fallback uses the same approximation for consistent results. Pricing inputs reject non-finite values; pricing methods validate option type and Monte Carlo path count and report non-finite prices as arithmetic errors.

## Requirements and native build

- JDK 25
- Apache Maven 3.9+
- 64-bit Windows and MSYS2 UCRT64 GCC for the native-library build and native integration tests

The Maven compiler and test runner are configured with `--add-modules jdk.incubator.vector`. The native build uses `C:\msys64\ucrt64\bin\gcc.exe` by default and adds its bin directory to the compiler process's `PATH`. Override `native.toolchain.bin` if MSYS2 is installed elsewhere. Maven compiles `native\native_math.c` into `target\native\native_math.o` and links `target\native\panamamatrix.dll`.

Set `-Dpanamamatrix.native.path=...` to load the DLL from a different location at runtime. The native loader verifies that it is a Windows x64 PE library. The Java pricing fallback can operate when that library is absent or incompatible.

## Build and test

From PowerShell in the project root:

```powershell
mvn clean test
```

Latest verified test run (2026-12-31, Windows 11 x64, JDK 25.0.5.1, MSYS2 UCRT64 GCC): **73 tests run, 0 failures, 0 errors, 0 skipped** (`BUILD SUCCESS`).

## Spring Boot Pricing API

Start the backend API on port `8081` (configured in `src/main/resources/application.properties`):

```powershell
mvn spring-boot:run -Dspring-boot.run.jvmArguments="--enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector"
```

Endpoint: `POST http://localhost:8081/api/pricing/black-scholes`

```json
{
  "underlyingPrice": 100.0,
  "strikePrice": 105.0,
  "volatility": 0.24,
  "riskFreeRate": 0.045,
  "timeToExpiryYears": 0.75,
  "optionType": "CALL"
}
```

Note: `panamamatrix.frontend-origin` is set to `http://localhost:5174` in `application.properties`; adjust it if running Vite on its default port `http://localhost:5173` and connecting a live UI client.

## Frontend dashboard

The React/Vite frontend is a separate application in `frontend`. Its dashboard
summarizes the Java pricing, SIMD, off-heap memory, and native C modules; the
benchmark and memory pages display only values from the recorded Module 4 CSV
snapshot (including timing distributions, throughput, and bandwidth). The
Spring Boot backend exposes `POST /api/pricing/black-scholes` via
`PricingController`, while this static dashboard remains read-only and does not
invoke the live API or display sample financial prices.

Requirements: Node.js 20.19+ (or 22.12+) and npm.

From PowerShell:

```powershell
Set-Location frontend
npm install
npm run dev
```

Open the local URL printed by Vite (normally `http://localhost:5173`).
`npm run build` creates the production bundle in `frontend/dist`.

The dashboard loads the checked-in frontend snapshot at
`frontend/public/data/module4-results.csv`, copied from the actual
`target/module4-results.csv` report. To refresh it after running
`PerformanceBenchmark`, copy the newly generated CSV:

```powershell
Copy-Item ..\target\module4-results.csv .\public\data\module4-results.csv -Force
```

The frontend does not require the Java project to be running. Use `npm run
build` to create the production bundle in `frontend/dist`.

The native tests verify DLL loading, all arithmetic and pricing downcalls, Java/native result agreement, invalid inputs, Java fallback, deterministic Monte Carlo results, and repeated calls with scoped native-memory cleanup.

To inspect the built DLL's exports from PowerShell:

```powershell
$dll = '.\target\native\panamamatrix.dll'
$exports = & 'C:\msys64\ucrt64\bin\objdump.exe' -p $dll
if ($LASTEXITCODE -ne 0) { throw 'objdump could not inspect the DLL.' }
$exportText = $exports -join "`n"
'panama_add', 'panama_subtract', 'panama_multiply', 'panama_divide', 'panama_sum',
'panama_normal_pdf', 'panama_normal_cdf', 'panama_black_scholes',
'panama_monte_carlo_price' |
    ForEach-Object {
        if ($exportText -notmatch [regex]::Escape($_)) { throw "Missing DLL export: $_" }
        Write-Output "Found export: $_"
    }
```

## Benchmarks

Run the existing scalar/SIMD array benchmark:

```powershell
java --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.simd.SimdBenchmark
```

Run the Module 4 native-vs-Java Monte Carlo benchmark (optional argument: path count; default `1,000,000`):

```powershell
java --enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.nativeinterop.NativePricingBenchmark 1000000
```

One run on Windows 11 x64, JDK 25.0.5.1 (2026-12-31), for 1,000,000 paths reported:

| Implementation | Median time | Throughput |
| --- | ---: | ---: |
| Native C | 81.20 ms | 12.32 million paths/s |
| Java fallback | 59.54 ms | 16.80 million paths/s |

Prices agreed exactly to 12 decimal places (`12.625429861100 vs 12.625429861100`) for the same seed. In this measurement, Java's optimized math routines were faster (`0.73x` native speedup); native execution is not assumed to be faster for every workload. Results vary across runs and depend on compiler, JVM warm-up, and hardware.

Run the interactive Module 1 demo from PowerShell after building:

```powershell
java --enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.Main
```

## Module 4: Performance Optimization and Benchmarking

Module 4 provides a repeatable benchmark harness for comparable heap, off-heap,
scalar, SIMD, and native-C calculations. It uses the implementation classes from
Modules 1–3 rather than replacing them:

- `BenchmarkConfiguration` configures input sizes, warm-up runs, and measurement iterations (with defensive copying and validation).
- `BenchmarkSupport` centralizes warm-up, nanosecond sampling, percentile (`Median`, `P95`), standard deviation, throughput, bandwidth, and coarse GC/heap observations.
- `ComputationBenchmark` compares Heap + Scalar, Heap + SIMD,
  Off-Heap + Scalar, Off-Heap + SIMD, and batched Native C using a single fused
  multiply-add-reduce pass with pre-allocated buffers (verifying sum and element
  spot-checks against the scalar reference).
- `MemoryBenchmark` compares Heap allocation+clone, Heap reuse (`System.arraycopy`),
  Off-heap checked copy (`writeFloats`), and Off-heap bulk copy (`MemorySegment.copy`),
  handling empty sizes safely and verifying copied data.
- `BenchmarkResult` records average, minimum, maximum, median, P95, standard deviation,
  throughput (ops/s), effective bandwidth (MB/s), heap delta, GC count/time, and
  numerical agreement (preserving the backwards-compatible 10-arg constructor).
- `BenchmarkReportGenerator` prints separated Computation, Memory Copy, and
  Scalar-vs-SIMD / Java-vs-Native summary tables, plus backwards-compatible CSV export
  with appended statistical columns (`Median_ns,P95_ns,StdDev_ns,Bandwidth_MB_s`).
- `PerformanceBenchmark` coordinates all benchmark runs and defaults CSV output to
  `target/module4-results.csv`.

The benchmark calculation is `result[i] = left[i] * right[i] + third[i]`, followed
by a sum of the result values. All implementations receive identical deterministic
input and are checked against the scalar reference. Native C uses one batched
downcall through the Panama Linker API; data is reused by a confined arena.

### Run Module 4

```powershell
mvn clean test

java --enable-native-access=ALL-UNNAMED `
  --add-modules jdk.incubator.vector `
  -D"panamamatrix.benchmark.warmup=3" `
  -D"panamamatrix.benchmark.iterations=5" `
  -D"panamamatrix.benchmark.sizes=1000,10000,100000,1000000" `
  -cp target/classes com.panamamatrix.benchmark.PerformanceBenchmark `
  target/module4-results.csv
```

Default input sizes are 1,000, 10,000, 100,000, and 1,000,000 elements.
System properties change the configuration without source changes:

- `panamamatrix.benchmark.warmup`
- `panamamatrix.benchmark.iterations`
- `panamamatrix.benchmark.sizes`

### Optimization and memory safety

- Scalar processing is retained as the correctness baseline.
- SIMD processing uses the existing 256-bit vector species and scalar tail cleanup.
- Off-heap inputs and results are allocated once per benchmark size and reused.
- Confined arenas are closed with try-with-resources; native segments are never
  closed or used after manager release.
- Native array work is batched in `panama_multiply_add`, avoiding one Java-to-C
  downcall for every array element.
- Warm-up iterations precede measurement. Minimum, maximum, and average elapsed
  times are reported, and volatile sinks prevent dead-code elimination.
- Heap and GC values are observations from `Runtime` and
  `ManagementFactory`; off-heap memory does not remove JVM or GC overhead.

### Interpreting results

Throughput is operations per second, with one array element treated as one
operation. Relative speedup is baseline execution time divided by implementation
execution time. A value above `1.0x` is faster than the baseline; below `1.0x`
is slower. Different machines, JVM configurations, JIT warmup, and native compiler
flags can change results. This harness does not guarantee a particular speedup.

### Actual local benchmark (2026-12-30)

Run on Windows 11 x64, JDK 25.0.5.1, Java HotSpot(TM) 64-Bit Server VM (12 cores, 256-bit vector species),
with **5 warm-up** and **10 measured** iterations. All implementations matched the scalar reference (`Match = YES`).

#### Computation (`result[i] = left[i] * right[i] + third[i] + sum`, baseline: `Heap + Scalar`)

| Size | Implementation | Avg ms | Med ms | P95 ms | M ops/s | BW GB/s | Speedup | GC #/ms |
| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1,000 | Heap + Scalar | 0.080 | 0.073 | 0.123 | 12.53 | 0.19 | 1.00x | 0/0 |
| 1,000 | Heap + SIMD | 0.612 | 0.535 | 1.168 | 1.63 | 0.02 | 0.13x | 0/0 |
| 1,000 | Off-Heap + Scalar | 0.857 | 0.704 | 1.814 | 1.17 | 0.02 | 0.09x | 0/0 |
| 1,000 | Off-Heap + SIMD | 1.229 | 0.578 | 4.441 | 0.81 | 0.01 | 0.06x | 0/0 |
| 1,000 | Native C | 0.020 | 0.015 | 0.051 | 50.74 | 0.76 | 4.05x | 0/0 |
| 10,000 | Heap + Scalar | 0.110 | 0.091 | 0.251 | 91.08 | 1.36 | 1.00x | 0/0 |
| 10,000 | Heap + SIMD | 1.891 | 0.805 | 10.773 | 5.29 | 0.08 | 0.06x | 0/0 |
| 10,000 | Off-Heap + Scalar | 4.894 | 4.781 | 6.216 | 2.04 | 0.03 | 0.02x | 0/0 |
| 10,000 | Off-Heap + SIMD | 1.155 | 0.995 | 1.938 | 8.66 | 0.13 | 0.10x | 0/0 |
| 10,000 | Native C | 0.054 | 0.037 | 0.159 | 185.43 | 2.76 | 2.04x | 0/0 |
| 100,000 | Heap + Scalar | 0.365 | 0.352 | 0.413 | 273.91 | 4.08 | 1.00x | 0/0 |
| 100,000 | Heap + SIMD | 6.676 | 5.095 | 22.738 | 14.98 | 0.22 | 0.05x | 0/0 |
| 100,000 | Off-Heap + Scalar | 1.549 | 0.213 | 5.005 | 64.55 | 0.96 | 0.24x | 0/0 |
| 100,000 | Off-Heap + SIMD | 8.814 | 7.748 | 13.401 | 11.35 | 0.17 | 0.04x | 1/4 |
| 100,000 | Native C | 0.293 | 0.274 | 0.423 | 340.77 | 5.08 | 1.24x | 0/0 |
| 1,000,000 | Heap + Scalar | 2.450 | 2.424 | 2.715 | 408.10 | 6.08 | 1.00x | 0/0 |
| 1,000,000 | Heap + SIMD | 4.952 | 4.621 | 8.250 | 201.92 | 3.01 | 0.49x | 1/4 |
| 1,000,000 | Off-Heap + Scalar | 2.535 | 2.470 | 2.788 | 394.46 | 5.88 | 0.97x | 0/0 |
| 1,000,000 | Off-Heap + SIMD | 12.752 | 9.938 | 42.586 | 78.42 | 1.17 | 0.19x | 1/4 |
| 1,000,000 | Native C | 2.727 | 2.703 | 2.978 | 366.76 | 5.47 | 0.90x | 0/0 |

#### Memory Copy at 1,000,000 elements (baseline: `Heap memory copy`)

| Implementation | Avg ms | Med ms | P95 ms | M ops/s | BW GB/s | Speedup | GC #/ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Heap memory copy (alloc + clone) | 2.606 | 2.139 | 7.123 | 383.66 | 2.86 | 1.00x | 1/5 |
| Heap array copy (reuse) | 1.177 | 1.165 | 1.425 | 849.53 | 6.33 | 2.21x | 0/0 |
| Off-heap memory copy (`writeFloats`) | 1.351 | 1.319 | 1.670 | 740.31 | 5.52 | 1.93x | 0/0 |
| Off-heap bulk copy (`MemorySegment.copy`) | 1.301 | 1.317 | 1.612 | 768.89 | 5.73 | 2.00x | 0/0 |

The generated CSV is `target/module4-results.csv` (copied to `frontend/public/data/module4-results.csv`).

Known limitations: the harness uses in-process `System.nanoTime()` loops rather than JMH, so Vector API box-elimination/JIT warm-up variance is visible in the SIMD rows (high P95/StdDev and occasional GC events), and GC/heap deltas are coarse JVM snapshots rather than full allocation profiling. At 1,000,000 elements (16 MB touched per iteration), `Heap + Scalar`, `Off-Heap + Scalar`, and `Native C` converge around ~5.5–6.1 GB/s because the workload is memory-bandwidth bound. Native availability is required for native C cases.
