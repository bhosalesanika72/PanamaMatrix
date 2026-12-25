package com.panamamatrix.pricing;

/** Identifies the payoff side for an option pricing calculation. */
public enum OptionType {
    CALL(0),
    PUT(1);

    private final int nativeCode;

    OptionType(int nativeCode) {
        this.nativeCode = nativeCode;
    }

    public int getNativeCode() {
        return nativeCode;
    }
}
