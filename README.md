# PanamaMatrix

**Off-Heap Quantitative Pricing Engine**

PanamaMatrix is a Java 25 Maven project exploring the Foreign Function & Memory API, the incubating Java Vector API, and native quantitative pricing.

## Implemented modules

1. **Foreign Memory Manager** — allocates float storage in a confined `Arena`, supports checked reads and writes, and releases native memory deterministically.
2. **SIMD Math Engine** — uses `FloatVector.SPECIES_256` for arithmetic and reductions, handles scalar tail elements, and includes scalar, financial, and off-heap processors plus a benchmark.
3. **Native C arithmetic** — builds a native DLL and calls float add, subtract, multiply, divide, and sum functions through the Java 25 FFM API.
4. **Native pricing integration** — calls C implementations of the normal PDF/CDF, Black–Scholes call/put pricing, and seeded Monte Carlo pricing. `NativePricingEngine` binds functions with `Linker`, `SymbolLookup`, `FunctionDescriptor`, and `MethodHandle`; call-scoped confined `Arena`s own result segments and close deterministically. `PricingService` selects configured `BlackScholesPricingModel` instances through the existing `PricingModel` contract and routes Monte Carlo requests through the same engine.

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

## Frontend dashboard

The React/Vite frontend is a separate application in `frontend`. It visualizes
the recorded Module 4 CSV benchmark data and provides a Black–Scholes input
form. The current Java project is a command-line application: it does **not**
expose HTTP endpoints, so the pricing form remains disabled until an HTTP API is
implemented and configured. The frontend does not invent pricing values or
benchmark data.

Requirements: Node.js 20.19+ (or 22.12+) and npm.

From PowerShell:

```powershell
Set-Location frontend
npm install
Copy-Item .env.example .env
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

### Pricing API integration status

No HTTP server, REST controller, or web framework exists in the Java backend.
Pricing is currently exposed only through `PricingService`; its
`PricingResult` contains a price and model name, and does not include Greeks.
The React calculator sends no request unless both frontend environment values
are set:

- `VITE_PRICING_API_URL`: backend base URL.
- `VITE_PRICING_ENDPOINT`: the actual pricing route implemented by the backend
  (leave blank until that route exists; the frontend does not assume a path).

After implementing the route, the frontend expects a JSON `POST` request with
`underlyingPrice`, `strikePrice`, `volatility`, `riskFreeRate`,
`timeToExpiryYears`, and `optionType` (`CALL` or `PUT`). Volatility and rate
are sent as decimal fractions. The response must include numeric `price` and
string `modelName`, matching the existing Java result model. Selecting
“Call + Put” sends one request per option type. Configure CORS for the Vite
origin (or use a same-origin reverse proxy) in the backend. Option Greeks need
an explicit backend result/API extension before they can be displayed.

Restart Vite after changing `.env` values.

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

One run on Windows 11 x64, JDK 25.0.5.1, for 1,000,000 paths reported:

| Implementation | Median time | Throughput |
| --- | ---: | ---: |
| Native C | 61.08 ms | 16.37 million paths/s |
| Java fallback | 45.53 ms | 21.96 million paths/s |

Prices agreed to 12 decimal places for the same seed. In this measurement, Java's optimized math routines were about 1.34x faster; native execution is not assumed to be faster for every workload. Results varied across repeated runs and depend on compiler, JVM warmup, and hardware.

Run the interactive Module 1 demo from PowerShell after building:

```powershell
java --enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.Main
```

## Module 4: Performance Optimization and Benchmarking

Module 4 provides a repeatable benchmark harness for comparable heap, off-heap,
scalar, SIMD, and native-C calculations. It uses the implementation classes from
Modules 1–3 rather than replacing them:

- `BenchmarkConfiguration` configures input sizes and benchmark iterations.
- `ComputationBenchmark` compares Heap + Scalar, Heap + SIMD,
  Off-Heap + Scalar, Off-Heap + SIMD, and batched Native C.
- `MemoryBenchmark` compares heap copying with arena-owned off-heap copy/write
  operations and reports GC/heap snapshots.
- `BenchmarkResult` records average, minimum, maximum, throughput, heap usage,
  GC count/time, and numerical agreement.
- `BenchmarkReportGenerator` produces a text report and CSV.
- `PerformanceBenchmark` coordinates all benchmark runs.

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

### Actual local benchmark

Run on Windows 11 x64, JDK 25.0.5.1, Java HotSpot(TM) 64-Bit Server VM,
with 3 warm-up and 5 measured iterations. The following values are actual
measurements from this project:

| Size | Implementation | Avg time | Throughput | Speedup vs Heap + Scalar |
| ---: | --- | ---: | ---: | ---: |
| 1,000 | Heap + Scalar | 0.057 ms | 17.66 million/s | 1.00x |
| 1,000 | Heap + SIMD | 0.671 ms | 1.49 million/s | 0.08x |
| 1,000 | Off-Heap + Scalar | 0.610 ms | 1.64 million/s | 0.09x |
| 1,000 | Off-Heap + SIMD | 0.744 ms | 1.34 million/s | 0.08x |
| 1,000 | Native C | 0.010 ms | 100.40 million/s | 5.69x |
| 10,000 | Heap + Scalar | 0.347 ms | 28.84 million/s | 1.00x |
| 10,000 | Heap + SIMD | 2.975 ms | 3.36 million/s | 0.12x |
| 10,000 | Off-Heap + Scalar | 3.896 ms | 2.57 million/s | 0.09x |
| 10,000 | Off-Heap + SIMD | 1.944 ms | 5.14 million/s | 0.18x |
| 10,000 | Native C | 0.025 ms | 397.77 million/s | 13.79x |
| 100,000 | Heap + Scalar | 1.064 ms | 93.98 million/s | 1.00x |
| 100,000 | Heap + SIMD | 4.409 ms | 22.68 million/s | 0.24x |
| 100,000 | Off-Heap + Scalar | 2.477 ms | 40.37 million/s | 0.43x |
| 100,000 | Off-Heap + SIMD | 5.918 ms | 16.90 million/s | 0.18x |
| 100,000 | Native C | 0.113 ms | 883.39 million/s | 9.40x |
| 1,000,000 | Heap + Scalar | 6.106 ms | 163.77 million/s | 1.00x |
| 1,000,000 | Heap + SIMD | 3.977 ms | 251.46 million/s | 1.54x |
| 1,000,000 | Off-Heap + Scalar | 1.372 ms | 728.88 million/s | 4.45x |
| 1,000,000 | Off-Heap + SIMD | 14.548 ms | 68.74 million/s | 0.42x |
| 1,000,000 | Native C | 1.447 ms | 691.22 million/s | 4.22x |

The generated CSV is `target/module4-results.csv`. Local GC observations in this
run included no measured collections for most sizes and 1–2 collections at
1,000,000 elements for heap workloads. These measurements depend on JIT state,
CPU, memory, and the benchmark runner and are not guarantees.

Known limitations: the harness is not JMH and may be affected by microbenchmark
effects, JVM warm-up, and coarse GC sampling. Native availability is required
for native C cases. Allocation and initialization are kept outside measured loops
where practical, but heap implementations allocate their result arrays inside the
calculation. The benchmark is a workload-specific comparison, not a complete
application or pricing performance profile.
