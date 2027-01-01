# PanamaMatrix

PanamaMatrix is a Java 25 quantitative pricing project that combines off-heap
memory, the incubating Java Vector API, native C calculations through the
Foreign Function & Memory (FFM) API, a Spring Boot pricing API, and a separate
React dashboard.

## Modules

1. **Off-heap memory** - `OffHeapMemoryManager` allocates float storage in a
   confined `Arena`, checks access bounds, reports allocation statistics, and
   deterministically releases native memory through `close()`.
2. **SIMD calculations** - scalar and Vector API implementations provide array
   math, reductions, and SIMD operations over memory owned by Module 1.
3. **Native calculations and pricing** - the C library provides arithmetic,
   normal PDF/CDF, Black-Scholes, and seeded Monte Carlo pricing. Java FFM
   bindings call the native functions. Pricing can use a Java fallback if the
   runtime cannot load the library; `NativeMathEngine` is native-only.
4. **Benchmarks** - Module 4 compares heap, off-heap, SIMD, and batched native
   calculations and produces text and CSV reports. It uses in-process timing;
   measured results depend on the machine and JVM and are not performance
   guarantees.

The React/Vite dashboard displays the checked-in Module 4 CSV snapshot and
offers live Black-Scholes pricing through the Spring Boot API.

## Requirements

- 64-bit Windows
- JDK 25
- Apache Maven 3.9 or newer
- MSYS2 UCRT64 GCC (the default compiler is
  `C:\msys64\ucrt64\bin\gcc.exe`)
- Node.js 20.19+ or 22.12+, and npm, for the frontend

The Maven build compiles `native\native_math.c` into
`target\native\panamamatrix.dll`; a C compiler is therefore required even when
using the Java pricing fallback. If GCC is installed elsewhere, override the
toolchain directory:

```powershell
mvn "-Dnative.toolchain.bin=C:/msys64/ucrt64/bin" clean test
```

## Build and test

From the repository root:

```powershell
mvn clean test
```

This compiles the Java and native code and runs the unit and native integration
tests. The build enables the incubating `jdk.incubator.vector` module and native
access for tests.

## Pricing API

Start the backend from the repository root:

```powershell
mvn spring-boot:run "-Dspring-boot.run.jvmArguments=--enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector"
```

The API listens on port `8081`.

- `GET http://localhost:8081/api/pricing/health` reports API and pricing-backend
  status.
- `POST http://localhost:8081/api/pricing/black-scholes` accepts JSON:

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

The API returns the calculated price and the selected model/backend. Inputs
must be finite; prices must be positive; volatility and time must be
non-negative. The pricing implementation uses a polynomial normal-CDF
approximation, so the result is an approximation rather than an exchange-grade
valuation.

## Frontend dashboard

In a second PowerShell window:

```powershell
Set-Location frontend
npm install
npm run dev
```

Open `http://localhost:5174`. Vite proxies `/api` requests to the Spring Boot
backend at `http://localhost:8081`; start the backend to use live pricing. The
dashboard can still show its recorded benchmark snapshot when the API is
offline.

Create a production bundle with:

```powershell
npm run build
```

The static bundle is written to `frontend\dist`. For a separately hosted
frontend, set `VITE_API_BASE_URL` to the backend base URL and configure
`panamamatrix.frontend-origin` in
`src\main\resources\application.properties` to the frontend's origin.

The dashboard's benchmark data is the checked-in
`frontend\public\data\module4-results.csv` snapshot. Refresh it only when you
want to publish a newly generated local report:

```powershell
Copy-Item ..\target\module4-results.csv .\public\data\module4-results.csv -Force
```

## Running benchmarks

Run the Module 4 benchmark suite after building:

```powershell
java --enable-native-access=ALL-UNNAMED `
  --add-modules jdk.incubator.vector `
  "-Dpanamamatrix.benchmark.warmup=3" `
  "-Dpanamamatrix.benchmark.iterations=5" `
  "-Dpanamamatrix.benchmark.sizes=1000,10000,100000,1000000" `
  -cp target/classes com.panamamatrix.benchmark.PerformanceBenchmark `
  target/module4-results.csv
```

The report checks calculation results against a scalar reference and writes
measurements to `target\module4-results.csv`. Configuration properties are
`panamamatrix.benchmark.warmup`, `panamamatrix.benchmark.iterations`, and
`panamamatrix.benchmark.sizes`. The checked-in snapshot is not updated
automatically.

Run the separate scalar/SIMD array benchmark:

```powershell
java --add-modules jdk.incubator.vector `
  -cp target/classes com.panamamatrix.simd.SimdBenchmark
```

Run the native-vs-Java Monte Carlo benchmark (optional path count; default is
1,000,000):

```powershell
java --enable-native-access=ALL-UNNAMED `
  --add-modules jdk.incubator.vector `
  -cp target/classes com.panamamatrix.nativeinterop.NativePricingBenchmark `
  1000000
```

Benchmark timings are observations from the current run and environment, not
portable performance claims. The Module 4 harness is not JMH and does not
provide forked runs or hardware-counter measurements.
