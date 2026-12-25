package com.panamamatrix.model;

/**
 * Holds the input values required by a pricing calculation.
 * Add fields only after confirming the required pricing model.
 */
public class PricingInput {
    private final double underlyingPrice;
    private final double strikePrice;
    private final double volatility;
    private final double riskFreeRate;
    private final double timeToExpiryYears;

    public PricingInput(double underlyingPrice, double strikePrice,
                        double volatility, double riskFreeRate,
                        double timeToExpiryYears) {
        if (!Double.isFinite(underlyingPrice) || !Double.isFinite(strikePrice)
                || !Double.isFinite(volatility) || !Double.isFinite(riskFreeRate)
                || !Double.isFinite(timeToExpiryYears)) {
            throw new IllegalArgumentException("Pricing inputs must be finite.");
        }
        if (underlyingPrice <= 0 || strikePrice <= 0) {
            throw new IllegalArgumentException("Prices must be positive.");
        }
        if (volatility < 0 || timeToExpiryYears < 0) {
            throw new IllegalArgumentException("Volatility and time must not be negative.");
        }

        this.underlyingPrice = underlyingPrice;
        this.strikePrice = strikePrice;
        this.volatility = volatility;
        this.riskFreeRate = riskFreeRate;
        this.timeToExpiryYears = timeToExpiryYears;
    }

    public double getUnderlyingPrice() { return underlyingPrice; }
    public double getStrikePrice() { return strikePrice; }
    public double getVolatility() { return volatility; }
    public double getRiskFreeRate() { return riskFreeRate; }
    public double getTimeToExpiryYears() { return timeToExpiryYears; }
}
