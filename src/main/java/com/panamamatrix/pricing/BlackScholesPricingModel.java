package com.panamamatrix.pricing;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.model.PricingResult;
import com.panamamatrix.nativeinterop.NativePricingEngine;

/** Black-Scholes pricing model for one configured option payoff type. */
public final class BlackScholesPricingModel implements PricingModel {

    private final NativePricingEngine pricingEngine;
    private final OptionType optionType;

    public BlackScholesPricingModel(NativePricingEngine pricingEngine, OptionType optionType) {
        if (pricingEngine == null) {
            throw new IllegalArgumentException("NativePricingEngine must not be null.");
        }
        if (optionType == null) {
            throw new IllegalArgumentException("Option type must not be null.");
        }
        this.pricingEngine = pricingEngine;
        this.optionType = optionType;
    }

    @Override
    public PricingResult calculate(PricingInput input) {
        return new PricingResult(
                pricingEngine.blackScholes(input, optionType),
                "Black-Scholes " + optionType + " (" + pricingEngine.getBackendDescription() + ")");
    }
}
