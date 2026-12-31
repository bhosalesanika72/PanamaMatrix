package com.panamamatrix.simd;

import com.panamamatrix.memory.OffHeapMemoryManager;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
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
 * <p>Off-heap overloads accepting {@link OffHeapMemoryManager} delegate to the
 * bounded {@link OffHeapSimdProcessor}.
 */
public class SimdMathEngine {

    private final VectorConfiguration configuration;
    private final VectorSpecies<Float> species;
    private final OffHeapSimdProcessor offHeapProcessor;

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
        this.offHeapProcessor = new OffHeapSimdProcessor(configuration);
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

    /**
     * Sums the values in an array using vector reduction and a scalar tail.
     * The sum of an empty array is {@code 0.0f}.
     *
     * @throws IllegalArgumentException if {@code values} is {@code null}
     */
    public float sum(float[] values) {
        validateValues(values);
        double result = 0.0;
        int upperBound = species.loopBound(values.length);
        int i = 0;
        for (; i < upperBound; i += species.length()) {
            result += FloatVector.fromArray(species, values, i).reduceLanes(VectorOperators.ADD);
        }
        for (; i < values.length; i++) {
            result += values[i];
        }
        return (float) result;
    }

    /**
     * Returns the arithmetic mean of the values.
     *
     * @throws IllegalArgumentException if {@code values} is null or empty
     */
    public float average(float[] values) {
        validateNonEmpty(values, "average");
        return sum(values) / values.length;
    }

    /**
     * Returns the smallest value using vector reduction and a scalar tail.
     *
     * @throws IllegalArgumentException if {@code values} is null or empty
     */
    public float minimum(float[] values) {
        validateNonEmpty(values, "minimum");
        int upperBound = species.loopBound(values.length);
        int i = 0;
        float result;
        if (upperBound == 0) {
            result = values[0];
            i = 1;
        } else {
            result = FloatVector.fromArray(species, values, 0).reduceLanes(VectorOperators.MIN);
            i = species.length();
        }
        for (; i < upperBound; i += species.length()) {
            result = Math.min(result,
                    FloatVector.fromArray(species, values, i).reduceLanes(VectorOperators.MIN));
        }
        for (; i < values.length; i++) {
            result = Math.min(result, values[i]);
        }
        return result;
    }

    /**
     * Returns the largest value using vector reduction and a scalar tail.
     *
     * @throws IllegalArgumentException if {@code values} is null or empty
     */
    public float maximum(float[] values) {
        validateNonEmpty(values, "maximum");
        int upperBound = species.loopBound(values.length);
        int i = 0;
        float result;
        if (upperBound == 0) {
            result = values[0];
            i = 1;
        } else {
            result = FloatVector.fromArray(species, values, 0).reduceLanes(VectorOperators.MAX);
            i = species.length();
        }
        for (; i < upperBound; i += species.length()) {
            result = Math.max(result,
                    FloatVector.fromArray(species, values, i).reduceLanes(VectorOperators.MAX));
        }
        for (; i < values.length; i++) {
            result = Math.max(result, values[i]);
        }
        return result;
    }

    // ---- Module 1 (OffHeapMemoryManager) integration ----

    /**
     * Adds two off-heap float arrays and writes the result to {@code result}.
     */
    public void add(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        offHeapProcessor.add(left, right, result);
    }

    /**
     * Subtracts two off-heap float arrays and writes the result to {@code result}.
     */
    public void subtract(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        offHeapProcessor.subtract(left, right, result);
    }

    /**
     * Multiplies two off-heap float arrays and writes the result to {@code result}.
     */
    public void multiply(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        offHeapProcessor.multiply(left, right, result);
    }

    /**
     * Divides two off-heap float arrays and writes the result to {@code result}.
     */
    public void divide(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        offHeapProcessor.divide(left, right, result);
    }

    private void validateValues(float[] values) {
        if (values == null) {
            throw new IllegalArgumentException("Input array must not be null.");
        }
    }

    private void validateNonEmpty(float[] values, String operation) {
        validateValues(values);
        if (values.length == 0) {
            throw new IllegalArgumentException("Cannot calculate " + operation + " of an empty array.");
        }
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
