package com.panamamatrix.simd;

/**
 * Provides standard scalar (one element at a time) float arithmetic operations.
 *
 * <p>This class serves as the readable correctness baseline and performance
 * comparison target for {@link SimdMathEngine}.
 */
public class ScalarMathEngine {

    /**
     * Adds two float arrays element by element: {@code result[i] = a[i] + b[i]}.
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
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
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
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
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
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
     * <p>Follows standard IEEE 754 floating-point semantics for division by zero:
     * {@code +x / 0.0f = +Infinity}, {@code -x / 0.0f = -Infinity}, and
     * {@code 0.0f / 0.0f = NaN}. This matches {@link SimdMathEngine#divide}.
     *
     * @throws IllegalArgumentException if either array is {@code null} or lengths differ
     */
    public float[] divide(float[] a, float[] b) {
        validateArrays(a, b);
        float[] result = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] / b[i];
        }
        return result;
    }

    /**
     * Sums the values in an array. The sum of an empty array is {@code 0.0f}.
     *
     * @throws IllegalArgumentException if {@code values} is {@code null}
     */
    public float sum(float[] values) {
        validateValues(values);
        double result = 0.0;
        for (float value : values) {
            result += value;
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
     * Returns the smallest value in the array.
     *
     * @throws IllegalArgumentException if {@code values} is null or empty
     */
    public float minimum(float[] values) {
        validateNonEmpty(values, "minimum");
        float result = values[0];
        for (int i = 1; i < values.length; i++) {
            result = Math.min(result, values[i]);
        }
        return result;
    }

    /**
     * Returns the largest value in the array.
     *
     * @throws IllegalArgumentException if {@code values} is null or empty
     */
    public float maximum(float[] values) {
        validateNonEmpty(values, "maximum");
        float result = values[0];
        for (int i = 1; i < values.length; i++) {
            result = Math.max(result, values[i]);
        }
        return result;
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
