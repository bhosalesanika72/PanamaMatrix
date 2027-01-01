package com.panamamatrix.service;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.model.PricingResult;
import com.panamamatrix.nativeinterop.NativePricingEngine;
import com.panamamatrix.pricing.BlackScholesPricingModel;
import com.panamamatrix.pricing.OptionType;
import com.panamamatrix.pricing.PricingModel;

/** Coordinates pricing operations using the native engine when available. */
public class PricingService {

    private final NativePricingEngine pricingEngine;
    private final PricingModel callModel;
    private final PricingModel putModel;

    public PricingService() {
        this(new NativePricingEngine());
    }

    public PricingService(NativePricingEngine pricingEngine) {
        if (pricingEngine == null) {
            throw new IllegalArgumentException("NativePricingEngine must not be null.");
        }
        this.pricingEngine = pricingEngine;
        callModel = new BlackScholesPricingModel(pricingEngine, OptionType.CALL);
        putModel = new BlackScholesPricingModel(pricingEngine, OptionType.PUT);
    }

    public String getStatus() {
        return "Pricing service: active using " + pricingEngine.getBackendDescription() + ".";
    }

    public boolean isNativeAvailable() {
        return pricingEngine.isNativeAvailable();
    }

    public String getBackendDescription() {
        return pricingEngine.getBackendDescription();
    }

    public PricingResult priceBlackScholes(PricingInput input, OptionType optionType) {
        if (optionType == null) {
            throw new IllegalArgumentException("Option type must not be null.");
        }
        return (optionType == OptionType.CALL ? callModel : putModel).calculate(input);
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
