package com.panamamatrix.simd;

/**
 * Financial calculations built on the scalar and SIMD math engines.
 *
 * <p>Returns are represented as decimal fractions (for example, {@code 0.05}
 * means 5%). Percentage changes returned by this class are in percent units
 * (for example, {@code 5.0} means 5%).
 */
public class FinancialMathEngine {

    private final SimdMathEngine mathEngine;

    public FinancialMathEngine() {
        this(new SimdMathEngine());
    }

    public FinancialMathEngine(SimdMathEngine mathEngine) {
        if (mathEngine == null) {
            throw new IllegalArgumentException("SimdMathEngine must not be null.");
        }
        this.mathEngine = mathEngine;
    }

    /**
     * Calculates the portfolio return as the sum of each asset return times
     * its portfolio weight. The caller is responsible for ensuring weights
     * represent the intended portfolio allocation.
     */
    public float calculatePortfolioReturn(float[] assetReturns, float[] weights) {
        return mathEngine.sum(mathEngine.multiply(assetReturns, weights));
    }

    /**
     * Calculates each value's weighted contribution: {@code values[i] * weights[i]}.
     */
    public float[] calculateWeightedValues(float[] values, float[] weights) {
        return mathEngine.multiply(values, weights);
    }

    /**
     * Calculates element-wise price differences: {@code current - previous}.
     */
    public float[] calculatePriceDifferences(float[] currentPrices, float[] previousPrices) {
        return mathEngine.subtract(currentPrices, previousPrices);
    }

    /**
     * Calculates element-wise percentage change as
     * {@code ((current - previous) / previous) * 100}.
     *
     * @throws IllegalArgumentException if an input is null, lengths differ, or a previous price is zero
     */
    public float[] calculatePercentageChanges(float[] currentPrices, float[] previousPrices) {
        if (currentPrices == null || previousPrices == null) {
            throw new IllegalArgumentException("Price arrays must not be null.");
        }
        if (currentPrices.length != previousPrices.length) {
            throw new IllegalArgumentException("Price arrays must have the same length.");
        }
        for (int i = 0; i < previousPrices.length; i++) {
            if (previousPrices[i] == 0.0f) {
                throw new IllegalArgumentException("Previous price must not be zero at index " + i + ".");
            }
        }
        float[] differences = calculatePriceDifferences(currentPrices, previousPrices);
        float[] changes = mathEngine.divide(differences, previousPrices);
        float[] percentages = new float[changes.length];
        for (int i = 0; i < changes.length; i++) {
            percentages[i] = changes[i] * 100.0f;
        }
        return percentages;
    }
}
