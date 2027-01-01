package com.panamamatrix.api;

import com.panamamatrix.nativeinterop.NativePricingEngine;
import com.panamamatrix.pricing.OptionType;
import com.panamamatrix.service.PricingService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricingControllerTest {
    private final PricingController controller = new PricingController(
            new PricingService(new NativePricingEngine(Path.of("target", "missing-pricing-library.dll"))));

    @Test
    void healthReportsActiveBackendDetails() {
        Map<String, Object> health = controller.health();
        assertEquals("UP", health.get("status"));
        assertFalse((Boolean) health.get("nativeAvailable"));
        assertTrue(String.valueOf(health.get("backend")).contains("Java fallback"));
    }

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

    @Test
    void mapsNonFinitePricingErrorsToUnprocessableEntity() {
        var response = controller.handleArithmeticError(
                new ArithmeticException("Black-Scholes calculation produced a non-finite price."));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
        Map<String, String> body = response.getBody();
        assertNotNull(body);
        assertEquals("Black-Scholes calculation produced a non-finite price.", body.get("message"));
    }
}
