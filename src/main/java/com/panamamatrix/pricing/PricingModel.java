package com.panamamatrix.pricing;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.model.PricingResult;

/** Contract for pricing models such as Black-Scholes. */
public interface PricingModel {
    PricingResult calculate(PricingInput input);
}
