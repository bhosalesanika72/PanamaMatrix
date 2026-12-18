package com.panamamatrix.model;

/** Represents the result returned by a pricing calculation. */
public class PricingResult {
    private final double price;
    private final String modelName;

    public PricingResult(double price, String modelName) {
        this.price = price;
        this.modelName = modelName;
    }

    public double getPrice() { return price; }
    public String getModelName() { return modelName; }
}
