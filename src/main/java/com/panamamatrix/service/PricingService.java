package com.panamamatrix.service;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.model.PricingResult;
import com.panamamatrix.nativeinterop.NativePricingEngine;
import com.panamamatrix.pricing.OptionType;

/** Coordinates pricing operations using the native engine when available. */
public class PricingService {

    private final NativePricingEngine pricingEngine;

    public PricingService() {
        this(new NativePricingEngine());
    }

    public PricingService(NativePricingEngine pricingEngine) {
        if (pricingEngine == null) {
            throw new IllegalArgumentException("NativePricingEngine must not be null.");
        }
        this.pricingEngine = pricingEngine;
    }

    public String getStatus() {
        return "Pricing service: active using " + pricingEngine.getBackendDescription() + ".";
    }

    public PricingResult priceBlackScholes(PricingInput input, OptionType optionType) {
        return new PricingResult(
                pricingEngine.blackScholes(input, optionType),
                "Black-Scholes (" + pricingEngine.getBackendDescription() + ")");
    }

    public PricingResult priceMonteCarlo(
            PricingInput input,
            OptionType optionType,
            long pathCount,
            long seed
    ) {
        return new PricingResult(
                pricingEngine.monteCarloPrice(input, optionType, pathCount, seed),
                "Monte Carlo (" + pricingEngine.getBackendDescription() + ")");
    }
}
