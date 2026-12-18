package com.panamamatrix;

import com.panamamatrix.model.PricingInput;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PricingInputTest {
    @Test
    void acceptsValidPricingInput() {
        PricingInput input = new PricingInput(100.0, 95.0, 0.20, 0.05, 1.0);
        assertEquals(100.0, input.getUnderlyingPrice());
    }

    @Test
    void rejectsNonPositiveUnderlyingPrice() {
        assertThrows(IllegalArgumentException.class,
                () -> new PricingInput(0.0, 95.0, 0.20, 0.05, 1.0));
    }
}
