package com.panamamatrix.simd;

import com.panamamatrix.memory.OffHeapMemoryManager;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

/**
 * Module 2: SIMD Math Engine using the Java Vector API
 * ({@code jdk.incubator.vector}, Java 25).
 *
 * <p>Performs element-wise float arithmetic ({@code add}, {@code subtract},
 * {@code multiply}, {@code divide}) in parallel using SIMD vectors
 * ({@link FloatVector#SPECIES_256} by default: 8 floats per vector instruction).
 *
 * <p>When an array length is not evenly divisible by the vector lane count,
 * the remaining tail elements are processed safely with a scalar cleanup loop.
 *
 * <p>Off-heap overloads accepting {@link OffHeapMemoryManager} are kept as
 * placeholder hooks for future Module 1 + Module 2 integration.
 */
public class SimdMathEngine {

    private final VectorConfiguration configuration;
    private final VectorSpecies<Float> species;

    /**
     * Creates a SIMD math engine using the default 256-bit float vector configuration
     * ({@link FloatVector#SPECIES_256}).
     */
    public SimdMathEngine() {
        this(new VectorConfiguration());
    }

    /**
     * Creates a SIMD math engine with the provided {@link VectorConfiguration}.
     *
     * @param configuration non-null vector configuration
     * @throws IllegalArgumentException if {@code configuration} is {@code null}
     */
    public SimdMathEngine(VectorConfiguration configuration) {
        if (configuration == null) {
            throw new IllegalArgumentException("VectorConfiguration must not be null.");
        }
        this.configuration = configuration;
        this.species = configuration.getSpecies();
    }

    /**
     * Returns the {@link VectorConfiguration} used by this engine.
     */
    public VectorConfiguration getConfiguration() {
        return configuration;
    }

    /**
     * Returns the active {@link VectorSpecies} for {@code float} vectors.
     */
    public VectorSpecies<Float> getSpecies() {
        return species;
    }

    /**
     * Returns a short status message describing Module 2.
     */
    public String getStatus() {
        return "SIMD math engine: active (" + configuration.describe() + ").";
    }

    // ---- Array-based SIMD operations ----

    /**
     * Computes element-wise addition using SIMD vectors: {@code result[i] = a[i] + b[i]}.
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
     */
    public float[] add(float[] a, float[] b) {
        validateArrays(a, b);
        int length = a.length;
        float[] result = new float[length];
        int laneCount = species.length();
        // Largest index divisible by laneCount so every vector load stays in bounds.
        int upperBound = species.loopBound(length);

        int i = 0;
        // Main SIMD loop: loads 8 floats (for SPECIES_256) from each array and adds them in one step.
        for (; i < upperBound; i += laneCount) {
            FloatVector va = FloatVector.fromArray(species, a, i);
            FloatVector vb = FloatVector.fromArray(species, b, i);
            va.add(vb).intoArray(result, i);
        }

        // Scalar tail loop: handles leftover elements when length is not a multiple of laneCount.
        for (; i < length; i++) {
            result[i] = a[i] + b[i];
        }
        return result;
    }

    /**
     * Computes element-wise subtraction using SIMD vectors: {@code result[i] = a[i] - b[i]}.
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
     */
    public float[] subtract(float[] a, float[] b) {
        validateArrays(a, b);
        int length = a.length;
        float[] result = new float[length];
        int laneCount = species.length();
        int upperBound = species.loopBound(length);

        int i = 0;
        for (; i < upperBound; i += laneCount) {
            FloatVector va = FloatVector.fromArray(species, a, i);
            FloatVector vb = FloatVector.fromArray(species, b, i);
            va.sub(vb).intoArray(result, i);
        }

        for (; i < length; i++) {
            result[i] = a[i] - b[i];
        }
        return result;
    }

    /**
     * Computes element-wise multiplication using SIMD vectors: {@code result[i] = a[i] * b[i]}.
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
     */
    public float[] multiply(float[] a, float[] b) {
        validateArrays(a, b);
        int length = a.length;
        float[] result = new float[length];
        int laneCount = species.length();
        int upperBound = species.loopBound(length);

        int i = 0;
        for (; i < upperBound; i += laneCount) {
            FloatVector va = FloatVector.fromArray(species, a, i);
            FloatVector vb = FloatVector.fromArray(species, b, i);
            va.mul(vb).intoArray(result, i);
        }

        for (; i < length; i++) {
            result[i] = a[i] * b[i];
        }
        return result;
    }

    /**
     * Computes element-wise division using SIMD vectors: {@code result[i] = a[i] / b[i]}.
     *
     * <p>Follows standard IEEE 754 floating-point semantics for division by zero:
     * {@code +x / 0.0f = +Infinity}, {@code -x / 0.0f = -Infinity}, and
     * {@code 0.0f / 0.0f = NaN}. This avoids branching inside the vector loop and
     * produces results identical to {@link ScalarMathEngine#divide}.
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
     */
    public float[] divide(float[] a, float[] b) {
        validateArrays(a, b);
        int length = a.length;
        float[] result = new float[length];
        int laneCount = species.length();
        int upperBound = species.loopBound(length);

        int i = 0;
        for (; i < upperBound; i += laneCount) {
            FloatVector va = FloatVector.fromArray(species, a, i);
            FloatVector vb = FloatVector.fromArray(species, b, i);
            va.div(vb).intoArray(result, i);
        }

        for (; i < length; i++) {
            result[i] = a[i] / b[i];
        }
        return result;
    }

    // ---- Future integration hooks with Module 1 (OffHeapMemoryManager) ----

    /**
     * Planned off-heap SIMD addition reading directly from Module 1 native memory segments.
     */
    public void add(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        throw new UnsupportedOperationException("Off-heap SIMD add is not implemented yet (future Module 1+2 integration).");
    }

    /**
     * Planned off-heap SIMD subtraction reading directly from Module 1 native memory segments.
     */
    public void subtract(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        throw new UnsupportedOperationException("Off-heap SIMD subtract is not implemented yet (future Module 1+2 integration).");
    }

    /**
     * Planned off-heap SIMD multiplication reading directly from Module 1 native memory segments.
     */
    public void multiply(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        throw new UnsupportedOperationException("Off-heap SIMD multiply is not implemented yet (future Module 1+2 integration).");
    }

    /**
     * Planned off-heap SIMD division reading directly from Module 1 native memory segments.
     */
    public void divide(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        throw new UnsupportedOperationException("Off-heap SIMD divide is not implemented yet (future Module 1+2 integration).");
    }

    private void validateArrays(float[] a, float[] b) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("Input arrays must not be null.");
        }
        if (a.length != b.length) {
            throw new IllegalArgumentException(
                    "Input arrays must have the same length: got " + a.length + " and " + b.length + ".");
        }
    }
}
