package com.panamamatrix.api;

import com.panamamatrix.nativeinterop.NativePricingEngine;
import com.panamamatrix.pricing.OptionType;
import com.panamamatrix.service.PricingService;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricingControllerTest {
    private final PricingController controller = new PricingController(
            new PricingService(new NativePricingEngine(Path.of("target", "missing-pricing-library.dll"))));

    @Test
    void pricesCallAndPutUsingTheExistingPricingService() {
        var call = controller.priceBlackScholes(
                new PricingController.PricingRequest(100.0, 105.0, 0.24, 0.045, 0.75, "CALL"));
        var put = controller.priceBlackScholes(
                new PricingController.PricingRequest(100.0, 105.0, 0.24, 0.045, 0.75, "PUT"));

        assertTrue(Double.isFinite(call.getPrice()));
        assertTrue(Double.isFinite(put.getPrice()));
        assertNotEquals(call.getPrice(), put.getPrice());
        assertTrue(call.getModelName().contains(OptionType.CALL.toString()));
        assertTrue(put.getModelName().contains(OptionType.PUT.toString()));
    }

    @Test
    void reportsMissingPricingFieldsAndUnsupportedOptionTypes() {
        var missingInput = new PricingController.PricingRequest(null, 105.0, 0.24, 0.045, 0.75, "CALL");
        var invalidOption = new PricingController.PricingRequest(100.0, 105.0, 0.24, 0.045, 0.75, "BOTH");

        assertEquals("underlyingPrice is required.",
                assertThrows(IllegalArgumentException.class,
                        () -> controller.priceBlackScholes(missingInput)).getMessage());
        assertEquals("optionType must be CALL or PUT.",
                assertThrows(IllegalArgumentException.class,
                        () -> controller.priceBlackScholes(invalidOption)).getMessage());
    }
}
