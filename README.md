# PanamaMatrix

**Off-Heap Quantitative Pricing Engine**

PanamaMatrix is a Java 25 Maven project exploring the Foreign Function & Memory API and the incubating Java Vector API.

## Implemented modules

1. **Foreign Memory Manager** — allocates float storage in a confined `Arena`, supports checked reads and writes, and releases native memory deterministically.
2. **SIMD Math Engine** — uses `FloatVector.SPECIES_256` for arithmetic and reductions, handles scalar tail elements, and includes scalar, financial, and off-heap processors plus a benchmark.
3. **Native C Interoperability** — builds `target/native/panamamatrix.dll` with MSYS2 UCRT64 GCC during Maven's `generate-resources` phase and calls its arithmetic functions through the Java 25 Foreign Function & Memory API.

The benchmark compares scalar and SIMD arithmetic at several array sizes and reports measured execution time, throughput, speedup, and result agreement. Timings are machine- and JVM-dependent.

## Requirements

- JDK 25
- Apache Maven 3.9+

The Maven compiler and test runner are configured with `--add-modules jdk.incubator.vector`.
Module 3's Maven build uses `C:\msys64\ucrt64\bin\gcc.exe` by default and adds its bin directory to the compiler process's `PATH` so GCC can find its runtime tools. Override the `native.toolchain.bin` Maven property if MSYS2 is installed elsewhere. The build compiles the C source to `target/native/native_math.o` and links that object into `target/native/panamamatrix.dll`.

## Build and test

From PowerShell in the project root:

```bash
mvn clean test
```

The build creates `target\native` automatically and shows GCC errors in Maven's output. To verify the DLL exports from PowerShell:

```powershell
$dll = '.\target\native\panamamatrix.dll'
$exports = & 'C:\msys64\ucrt64\bin\objdump.exe' -p $dll
if ($LASTEXITCODE -ne 0) { throw 'objdump could not inspect the DLL.' }
$exportText = $exports -join "`n"
'panama_add', 'panama_subtract', 'panama_multiply', 'panama_divide', 'panama_sum' |
    ForEach-Object {
        if ($exportText -notmatch [regex]::Escape($_)) { throw "Missing DLL export: $_" }
        Write-Output "Found export: $_"
    }
```

The native tests load the DLL and call all five C exports; they fail if the DLL is missing or incompatible. Set `-Dpanamamatrix.native.path=...` to load it from a different location.

Run the SIMD benchmark after compiling:

```bash
java --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.simd.SimdBenchmark
```

Run the interactive Module 1 demo from PowerShell after building:

```powershell
java --enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector --class-path target/classes com.panamamatrix.Main
```

The `Main` class demonstrates Module 1's interactive off-heap memory operations. Black-Scholes, Monte Carlo, and Disruptor implementations are not part of the current modules.
