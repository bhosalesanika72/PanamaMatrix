package com.panamamatrix.simd;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FinancialMathEngineTest {

    private final FinancialMathEngine financial = new FinancialMathEngine();

    @Test
    void calculatesPortfolioReturnAndWeightedValues() {
        float[] returns = {0.10f, -0.05f, 0.02f};
        float[] weights = {0.5f, 0.3f, 0.2f};

        assertEquals(0.039f, financial.calculatePortfolioReturn(returns, weights), 1e-6f);
        assertArrayEquals(new float[]{50.0f, 30.0f, 4.0f},
                financial.calculateWeightedValues(new float[]{100.0f, 100.0f, 20.0f}, weights), 1e-5f);
    }

    @Test
    void calculatesPriceDifferencesAndPercentageChanges() {
        float[] previous = {100.0f, 50.0f, 80.0f};
        float[] current = {110.0f, 40.0f, 100.0f};

        assertArrayEquals(new float[]{10.0f, -10.0f, 20.0f},
                financial.calculatePriceDifferences(current, previous), 1e-6f);
        assertArrayEquals(new float[]{10.0f, -20.0f, 25.0f},
                financial.calculatePercentageChanges(current, previous), 1e-5f);
    }

    @Test
    void validatesInvalidFinancialInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> financial.calculatePortfolioReturn(null, new float[0]));
        assertThrows(IllegalArgumentException.class,
                () -> financial.calculateWeightedValues(new float[]{1.0f}, new float[0]));
        assertThrows(IllegalArgumentException.class,
                () -> financial.calculatePercentageChanges(new float[]{1.0f}, new float[]{0.0f}));
        assertThrows(IllegalArgumentException.class,
                () -> financial.calculatePercentageChanges(new float[]{1.0f}, null));
    }

    @Test
    void emptyFinancialArraysAreSupportedWhereTheOperationIsDefined() {
        assertEquals(0.0f, financial.calculatePortfolioReturn(new float[0], new float[0]));
        assertArrayEquals(new float[0],
                financial.calculatePercentageChanges(new float[0], new float[0]));
    }
}
