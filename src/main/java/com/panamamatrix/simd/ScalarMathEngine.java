package com.panamamatrix.simd;

/**
 * Provides standard scalar (one element at a time) float arithmetic operations.
 *
 * <p>This class serves as the correctness baseline and future performance comparison
 * target for {@link SimdMathEngine}.
 */
public class ScalarMathEngine {

    /**
     * Adds two float arrays element by element: {@code result[i] = a[i] + b[i]}.
     */
    public float[] add(float[] a, float[] b) {
        validateArrays(a, b);
        float[] result = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] + b[i];
        }
        return result;
    }

    /**
     * Subtracts two float arrays element by element: {@code result[i] = a[i] - b[i]}.
     */
    public float[] subtract(float[] a, float[] b) {
        validateArrays(a, b);
        float[] result = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] - b[i];
        }
        return result;
    }

    /**
     * Multiplies two float arrays element by element: {@code result[i] = a[i] * b[i]}.
     */
    public float[] multiply(float[] a, float[] b) {
        validateArrays(a, b);
        float[] result = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] * b[i];
        }
        return result;
    }

    /**
     * Divides two float arrays element by element: {@code result[i] = a[i] / b[i]}.
     *
     * <p>Note: Follows standard IEEE 754 floating-point division semantics.
     */
    public float[] divide(float[] a, float[] b) {
        validateArrays(a, b);
        float[] result = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] / b[i];
        }
        return result;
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
