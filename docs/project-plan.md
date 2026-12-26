# Project Plan

## Objective
Build a Java 25 quantitative pricing engine that explores off-heap memory, SIMD calculations, and native financial pricing.

## Implemented modules
1. **Foreign Memory Manager** — allocate and manage off-heap float data with deterministic `Arena` cleanup.
2. **SIMD Math Engine** — perform scalar, vectorized, and off-heap float calculations using the Java Vector API.
3. **Native C arithmetic** — expose native float arithmetic and reduction functions through the Panama Linker API.
4. **Native pricing integration** — expose normal PDF/CDF, Black-Scholes call/put pricing, and seeded Monte Carlo pricing in C; access them through Java FFM with Java fallback calculations.
5. **Performance optimization and benchmarking** — compare heap/off-heap memory and scalar/SIMD/native batched calculations, report average/min/max time and throughput, and expose configurable sizes and GC/heap observations.

## Build and validation
- JDK 25 and Maven.
- On Windows x64, MSYS2 UCRT64 GCC builds the native DLL during Maven's `generate-resources` phase.
- `mvn clean test` validates all modules, native calls, fallback pricing, and Java/native calculation agreement.
- `NativePricingBenchmark` compares native and Java Monte Carlo throughput; performance is measured on the host and is not guaranteed to favor native execution.
- `PerformanceBenchmark` runs Module 4 and writes `target/module4-results.csv`; native and Java results are validated before benchmark reporting.
