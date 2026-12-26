package com.panamamatrix.nativeinterop;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.pricing.OptionType;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/**
 * Uses the native pricing library when available and falls back to equivalent
 * Java calculations when the library cannot be loaded.
 */
public final class NativePricingEngine {

    private static final int STATUS_OK = 0;
    private static final int STATUS_INVALID_ARGUMENT = 1;

    private final NativeFunctionBindings bindings;
    private final String fallbackReason;

    public NativePricingEngine() {
        this(NativeLibraryLoader.defaultLibraryPath());
    }

    public NativePricingEngine(Path libraryPath) {
        if (libraryPath == null) {
            throw new IllegalArgumentException("Native library path must not be null.");
        }

        NativeFunctionBindings loadedBindings = null;
        String loadFailure = null;
        try {
            loadedBindings = new NativeFunctionBindings(libraryPath);
        } catch (IllegalStateException | IllegalArgumentException | IllegalCallerException
                 | UnsupportedOperationException | SecurityException | LinkageError error) {
            loadFailure = error.getMessage() == null
                    ? error.getClass().getSimpleName()
                    : error.getMessage();
        }
        bindings = loadedBindings;
        fallbackReason = loadFailure;
    }

    public boolean isNativeAvailable() {
        return bindings != null;
    }

    public String getBackendDescription() {
        return isNativeAvailable()
                ? "native C (Project Panama)"
                : "Java fallback (native library unavailable: " + fallbackReason + ")";
    }

    public double normalPdf(double value) {
        validateFinite(value, "Value");
        return bindings == null ? javaNormalPdf(value)
                : invokeUnary("normal PDF", bindings.normalPdf(), value);
    }

    public double normalCdf(double value) {
        validateFinite(value, "Value");
        return bindings == null ? javaNormalCdf(value)
                : invokeUnary("normal CDF", bindings.normalCdf(), value);
    }

    public double blackScholes(PricingInput input, OptionType optionType) {
        validatePricingArguments(input, optionType);
        if (bindings == null) {
            return requireFinitePrice("Black-Scholes", javaBlackScholes(input, optionType));
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment output = arena.allocate(ValueLayout.JAVA_DOUBLE);
            int status;
            try {
                status = (int) bindings.blackScholes().invokeExact(
                        input.getUnderlyingPrice(),
                        input.getStrikePrice(),
                        input.getRiskFreeRate(),
                        input.getVolatility(),
                        input.getTimeToExpiryYears(),
                        optionType.getNativeCode(),
                        output);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException("Native Black-Scholes call failed.", error);
            }
            checkStatus("Black-Scholes", status);
            return requireFinitePrice("Black-Scholes", output.get(ValueLayout.JAVA_DOUBLE, 0));
        }
    }

    /**
     * Estimates the discounted option payoff using a deterministic random
     * stream, making native and Java results comparable for the same seed.
     *
     * @param pathCount number of simulated paths; must be positive
     * @param seed seed for the repeatable random stream
     */
    public double monteCarloPrice(
            PricingInput input,
            OptionType optionType,
            long pathCount,
            long seed
    ) {
        validatePricingArguments(input, optionType);
        if (pathCount <= 0) {
            throw new IllegalArgumentException("Monte Carlo path count must be positive.");
        }
        if (bindings == null) {
            return requireFinitePrice(
                    "Monte Carlo", javaMonteCarloPrice(input, optionType, pathCount, seed));
        }

        try (Arena arena = Arena.ofConfined()) {
            MemorySegment output = arena.allocate(ValueLayout.JAVA_DOUBLE);
            int status;
            try {
                status = (int) bindings.monteCarloPrice().invokeExact(
                        input.getUnderlyingPrice(),
                        input.getStrikePrice(),
                        input.getRiskFreeRate(),
                        input.getVolatility(),
                        input.getTimeToExpiryYears(),
                        optionType.getNativeCode(),
                        pathCount,
                        seed,
                        output);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException("Native Monte Carlo pricing call failed.", error);
            }
            checkStatus("Monte Carlo pricing", status);
            return requireFinitePrice("Monte Carlo", output.get(ValueLayout.JAVA_DOUBLE, 0));
        }
    }

    private double invokeUnary(String operation, MethodHandle function, double value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment output = arena.allocate(ValueLayout.JAVA_DOUBLE);
            int status;
            try {
                status = (int) function.invokeExact(value, output);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException("Native " + operation + " call failed.", error);
            }
            checkStatus(operation, status);
            return output.get(ValueLayout.JAVA_DOUBLE, 0);
        }
    }

    private void checkStatus(String operation, int status) {
        if (status == STATUS_OK) {
            return;
        }
        if (status == STATUS_INVALID_ARGUMENT) {
            throw new IllegalArgumentException(
                    "Native " + operation + " function rejected its arguments.");
        }
        throw new IllegalStateException(
                "Native " + operation + " failed with unknown status code " + status + ".");
    }

    private static double requireFinitePrice(String model, double price) {
        if (!Double.isFinite(price)) {
            throw new ArithmeticException(model + " calculation produced a non-finite price.");
        }
        return price;
    }

    private static void validatePricingArguments(PricingInput input, OptionType optionType) {
        if (input == null) {
            throw new IllegalArgumentException("Pricing input must not be null.");
        }
        if (optionType == null) {
            throw new IllegalArgumentException("Option type must not be null.");
        }
    }

    private static void validateFinite(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite.");
        }
    }

    private static double javaNormalPdf(double value) {
        return Math.exp(-0.5 * value * value) / Math.sqrt(2.0 * Math.PI);
    }

    private static double javaNormalCdf(double value) {
        double absoluteValue = Math.abs(value);
        double t = 1.0 / (1.0 + 0.2316419 * absoluteValue);
        double polynomial = t * (0.319381530 + t * (-0.356563782
                + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
        double tail = javaNormalPdf(absoluteValue) * polynomial;
        return value >= 0.0 ? 1.0 - tail : tail;
    }

    private static double javaBlackScholes(PricingInput input, OptionType optionType) {
        double spot = input.getUnderlyingPrice();
        double strike = input.getStrikePrice();
        double rate = input.getRiskFreeRate();
        double volatility = input.getVolatility();
        double time = input.getTimeToExpiryYears();
        double discountedStrike = strike * Math.exp(-rate * time);
        if (time == 0.0 || volatility == 0.0) {
            double forwardIntrinsic = spot - discountedStrike;
            return optionType == OptionType.CALL
                    ? Math.max(forwardIntrinsic, 0.0)
                    : Math.max(-forwardIntrinsic, 0.0);
        }

        double volatilityTime = volatility * Math.sqrt(time);
        double d1 = (Math.log(spot) - Math.log(strike)
                + (rate + 0.5 * volatility * volatility) * time) / volatilityTime;
        double d2 = d1 - volatilityTime;
        if (optionType == OptionType.CALL) {
            return spot * javaNormalCdf(d1) - discountedStrike * javaNormalCdf(d2);
        }
        return discountedStrike * javaNormalCdf(-d2) - spot * javaNormalCdf(-d1);
    }

    private static double javaMonteCarloPrice(
            PricingInput input,
            OptionType optionType,
            long pathCount,
            long seed
    ) {
        long state = seed == 0L ? 0x9e3779b97f4a7c15L : seed;
        double spot = input.getUnderlyingPrice();
        double strike = input.getStrikePrice();
        double drift = (input.getRiskFreeRate()
                - 0.5 * input.getVolatility() * input.getVolatility())
                * input.getTimeToExpiryYears();
        double diffusion = input.getVolatility() * Math.sqrt(input.getTimeToExpiryYears());
        double discount = Math.exp(-input.getRiskFreeRate() * input.getTimeToExpiryYears());
        double payoffTotal = 0.0;

        for (long i = 0; i < pathCount;) {
            state = nextRandomState(state);
            double firstUniform = nextUniform(state);
            double radius = Math.sqrt(-2.0 * Math.log(firstUniform));
            state = nextRandomState(state);
            double angleUniform = nextUniform(state);
            double angle = 6.28318530717958647693 * angleUniform;
            double firstNormal = radius * Math.cos(angle);
            double secondNormal = radius * Math.sin(angle);
            double firstTerminal = spot * Math.exp(drift + diffusion * firstNormal);
            payoffTotal += payoff(firstTerminal, strike, optionType);

            if (i + 1 < pathCount) {
                double secondTerminal = spot * Math.exp(drift + diffusion * secondNormal);
                payoffTotal += payoff(secondTerminal, strike, optionType);
                i += 2;
            } else {
                i++;
            }
        }
        return discount * payoffTotal / pathCount;
    }

    private static double payoff(double terminalPrice, double strike, OptionType optionType) {
        return optionType == OptionType.CALL
                ? Math.max(terminalPrice - strike, 0.0)
                : Math.max(strike - terminalPrice, 0.0);
    }

    private static long nextRandomState(long state) {
        state ^= state >>> 12;
        state ^= state << 25;
        state ^= state >>> 27;
        return state;
    }

    private static double nextUniform(long state) {
        long randomValue = state * 2685821657736338717L;
        return ((randomValue >>> 11) + 1) * 0x1.0p-53;
    }
}
