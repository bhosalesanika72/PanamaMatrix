package com.panamamatrix.nativeinterop;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.pricing.OptionType;
import com.panamamatrix.service.PricingService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativePricingEngineTest {

    private static NativePricingEngine nativeEngine;
    private static NativePricingEngine javaFallback;

    @BeforeAll
    static void loadNativeLibraryAndCreateFallback() {
        nativeEngine = new NativePricingEngine(NativeLibraryLoader.defaultLibraryPath());
        javaFallback = new NativePricingEngine(
                Path.of("target", "missing-panamamatrix-pricing.dll").toAbsolutePath());
        assertTrue(nativeEngine.isNativeAvailable());
        assertFalse(javaFallback.isNativeAvailable());
    }

    @Test
    void matchesStandardNormalDistributionValuesAndJavaFallback() {
        assertEquals(0.3989422804014327, nativeEngine.normalPdf(0.0), 1e-14);
        assertEquals(0.5, nativeEngine.normalCdf(0.0), 1e-9);
        assertEquals(0.841344746, nativeEngine.normalCdf(1.0), 8e-8);
        assertEquals(javaFallback.normalCdf(-1.25), nativeEngine.normalCdf(-1.25), 1e-14);
        assertEquals(javaFallback.normalPdf(2.0), nativeEngine.normalPdf(2.0), 1e-14);
    }

    @Test
    void pricesCallsAndPutsWithBlackScholesAndHandlesExpiryBoundaries() {
        PricingInput standard = new PricingInput(100.0, 100.0, 0.2, 0.05, 1.0);
        assertEquals(10.45058357,
                nativeEngine.blackScholes(standard, OptionType.CALL), 2e-5);
        assertEquals(5.57352602,
                nativeEngine.blackScholes(standard, OptionType.PUT), 2e-5);
        assertEquals(javaFallback.blackScholes(standard, OptionType.CALL),
                nativeEngine.blackScholes(standard, OptionType.CALL), 1e-12);
        assertEquals(0.0, nativeEngine.blackScholes(
                new PricingInput(90.0, 100.0, 0.2, 0.05, 0.0), OptionType.CALL));
        assertEquals(0.0, nativeEngine.blackScholes(
                new PricingInput(100.0, 100.0, 0.0, 0.05, 1.0), OptionType.PUT));
    }

    @Test
    void matchesSeededMonteCarloWithJavaFallbackAndBlackScholesWithinSamplingError() {
        PricingInput input = new PricingInput(100.0, 105.0, 0.25, 0.04, 1.5);
        long paths = 250_000;
        long seed = 73_112L;
        double nativePrice = nativeEngine.monteCarloPrice(input, OptionType.CALL, paths, seed);
        double fallbackPrice = javaFallback.monteCarloPrice(input, OptionType.CALL, paths, seed);

        assertEquals(fallbackPrice, nativePrice, 1e-10);
        assertEquals(nativeEngine.blackScholes(input, OptionType.CALL), nativePrice, 0.15);
        assertEquals(nativePrice,
                nativeEngine.monteCarloPrice(input, OptionType.CALL, paths, seed), 0.0);
    }

    @Test
    void rejectsInvalidPricingArgumentsAndNonFiniteDistributionInputs() {
        PricingInput valid = new PricingInput(100.0, 100.0, 0.2, 0.05, 1.0);
        assertThrows(IllegalArgumentException.class,
                () -> nativeEngine.blackScholes(null, OptionType.CALL));
        assertThrows(IllegalArgumentException.class,
                () -> nativeEngine.blackScholes(valid, null));
        assertThrows(IllegalArgumentException.class,
                () -> nativeEngine.monteCarloPrice(valid, OptionType.PUT, 0, 1L));
        assertThrows(IllegalArgumentException.class, () -> nativeEngine.normalCdf(Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new PricingInput(100.0, 100.0, 0.2, Double.POSITIVE_INFINITY, 1.0));
        PricingInput unrepresentablePrice =
                new PricingInput(1.0, 1e300, 0.0, -1000.0, 1.0);
        assertThrows(ArithmeticException.class,
                () -> nativeEngine.blackScholes(unrepresentablePrice, OptionType.PUT));
        assertThrows(ArithmeticException.class,
                () -> javaFallback.blackScholes(unrepresentablePrice, OptionType.PUT));
    }

    @Test
    void pricingServiceUsesTheConfiguredPanamaBackendAndReleasesCallMemory() {
        PricingService service = new PricingService(nativeEngine);
        PricingInput input = new PricingInput(100.0, 100.0, 0.2, 0.05, 1.0);

        assertEquals(nativeEngine.blackScholes(input, OptionType.CALL),
                service.priceBlackScholes(input, OptionType.CALL).getPrice());
        assertEquals(5.57352602,
                service.priceBlackScholes(input, OptionType.PUT).getPrice(), 2e-5);
        assertTrue(service.priceBlackScholes(input, OptionType.CALL)
                .getModelName().contains("CALL"));
        assertTrue(service.getStatus().contains("native C"));

        for (int i = 0; i < 100; i++) {
            assertEquals(10.45058357,
                    service.priceBlackScholes(input, OptionType.CALL).getPrice(), 2e-5);
        }
    }

    @Test
    void usesJavaFallbackWhenNativeLibraryIsUnavailable() {
        assertTrue(javaFallback.getBackendDescription().contains("Java fallback"));
        assertEquals(javaFallback.blackScholes(
                        new PricingInput(100.0, 100.0, 0.2, 0.05, 1.0), OptionType.CALL),
                new PricingService(javaFallback)
                        .priceBlackScholes(
                                new PricingInput(100.0, 100.0, 0.2, 0.05, 1.0),
                                OptionType.CALL)
                        .getPrice());
    }

    @Test
    void satisfiesPutCallParityAcrossMarketScenarios() {
        PricingInput[] scenarios = {
                new PricingInput(100.0, 100.0, 0.20, 0.05, 1.0),
                new PricingInput(120.0, 95.0, 0.35, 0.03, 0.5),
                new PricingInput(85.0, 110.0, 0.15, 0.07, 2.0),
                new PricingInput(100.0, 100.0, 0.25, 0.0, 1.0)
        };
        for (PricingInput input : scenarios) {
            double expectedDiff = input.getUnderlyingPrice()
                    - input.getStrikePrice() * Math.exp(-input.getRiskFreeRate() * input.getTimeToExpiryYears());

            double nativeCall = nativeEngine.blackScholes(input, OptionType.CALL);
            double nativePut = nativeEngine.blackScholes(input, OptionType.PUT);
            assertEquals(expectedDiff, nativeCall - nativePut, 1e-6);

            double javaCall = javaFallback.blackScholes(input, OptionType.CALL);
            double javaPut = javaFallback.blackScholes(input, OptionType.PUT);
            assertEquals(expectedDiff, javaCall - javaPut, 1e-6);
        }
    }
}
