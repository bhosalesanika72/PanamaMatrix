# PanamaMatrix

**Off-Heap Quantitative Pricing Engine**

PanamaMatrix is a Java 25 Maven project exploring the Foreign Function & Memory API, the incubating Java Vector API, and native quantitative pricing.

## Implemented modules

1. **Foreign Memory Manager** — allocates float storage in a confined `Arena`, supports checked reads and writes, and releases native memory deterministically.
2. **SIMD Math Engine** — uses `FloatVector.SPECIES_256` for arithmetic and reductions, handles scalar tail elements, and includes scalar, financial, and off-heap processors plus a benchmark.
3. **Native C arithmetic** — builds a native DLL and calls float add, subtract, multiply, divide, and sum functions through the Java 25 FFM API.
4. **Native pricing integration** — calls C implementations of the normal PDF/CDF, Black–Scholes call/put pricing, and seeded Monte Carlo pricing. `NativePricingEngine` binds functions with `Linker`, `SymbolLookup`, `FunctionDescriptor`, and `MethodHandle`; call-scoped confined `Arena`s own result segments and close deterministically. `PricingService` routes pricing requests through this engine.

If the native pricing library cannot be loaded, `NativePricingEngine` uses equivalent Java implementations and includes the selected backend in its status/model description. `NativeMathEngine` remains the strict native-only arithmetic API. Pricing inputs reject non-finite values; pricing methods validate option type and Monte Carlo path count.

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
| Native C | 70.01 ms | 14.28 million paths/s |
| Java fallback | 37.33 ms | 26.79 million paths/s |

Prices agreed to 12 decimal places for the same seed. In this measurement, Java's optimized math routines were about 1.87x faster; native execution is not assumed to be faster for every workload. Results varied across repeated runs and depend on compiler, JVM warmup, and hardware.

Run the interactive Module 1 demo from PowerShell after building:

```powershell
java --enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.Main
```
