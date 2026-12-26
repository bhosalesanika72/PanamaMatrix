#include <stdint.h>
#include <math.h>

#if !defined(_WIN32) || !defined(_WIN64)
#error "Build this native library with a 64-bit Windows compiler such as MSYS2 UCRT64 GCC."
#endif

#if defined(_WIN32)
#define PANAMA_EXPORT __declspec(dllexport)
#endif

enum {
    PANAMA_MATH_OK = 0,
    PANAMA_MATH_INVALID_ARGUMENT = 1,
    PANAMA_MATH_DIVISION_BY_ZERO = 2
};

enum {
    PANAMA_OPTION_CALL = 0,
    PANAMA_OPTION_PUT = 1
};

typedef int32_t panama_status;

static double normal_pdf(double value) {
    static const double inverse_sqrt_two_pi = 0.39894228040143267794;
    return inverse_sqrt_two_pi * exp(-0.5 * value * value);
}

static double normal_cdf(double value) {
    const double absolute_value = fabs(value);
    const double t = 1.0 / (1.0 + 0.2316419 * absolute_value);
    const double polynomial = t * (0.319381530 + t * (-0.356563782
            + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
    const double tail = normal_pdf(absolute_value) * polynomial;
    return value >= 0.0 ? 1.0 - tail : tail;
}

static int valid_option_inputs(
        double spot,
        double strike,
        double rate,
        double volatility,
        double time,
        int32_t option_type
) {
    return isfinite(spot) && spot > 0.0
            && isfinite(strike) && strike > 0.0
            && isfinite(rate)
            && isfinite(volatility) && volatility >= 0.0
            && isfinite(time) && time >= 0.0
            && (option_type == PANAMA_OPTION_CALL || option_type == PANAMA_OPTION_PUT);
}

static double black_scholes_price(
        double spot,
        double strike,
        double rate,
        double volatility,
        double time,
        int32_t option_type
) {
    const double discounted_strike = strike * exp(-rate * time);
    if (time == 0.0 || volatility == 0.0) {
        const double forward_intrinsic = spot - discounted_strike;
        return option_type == PANAMA_OPTION_CALL
                ? fmax(forward_intrinsic, 0.0)
                : fmax(-forward_intrinsic, 0.0);
    }

    const double volatility_time = volatility * sqrt(time);
    const double d1 = (log(spot) - log(strike)
            + (rate + 0.5 * volatility * volatility) * time) / volatility_time;
    const double d2 = d1 - volatility_time;
    if (option_type == PANAMA_OPTION_CALL) {
        return spot * normal_cdf(d1) - discounted_strike * normal_cdf(d2);
    }
    return discounted_strike * normal_cdf(-d2) - spot * normal_cdf(-d1);
}

static uint64_t next_random(uint64_t *state) {
    uint64_t value = *state;
    value ^= value >> 12;
    value ^= value << 25;
    value ^= value >> 27;
    *state = value;
    return value * UINT64_C(2685821657736338717);
}

static double next_uniform(uint64_t *state) {
    return (double)((next_random(state) >> 11) + 1) * 0x1.0p-53;
}

PANAMA_EXPORT panama_status panama_add(float left, float right, float *result) {
    if (result == 0) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    *result = left + right;
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_subtract(float left, float right, float *result) {
    if (result == 0) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    *result = left - right;
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_multiply(float left, float right, float *result) {
    if (result == 0) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    *result = left * right;
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_divide(float left, float right, float *result) {
    if (result == 0) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    if (right == 0.0f) {
        return PANAMA_MATH_DIVISION_BY_ZERO;
    }
    *result = left / right;
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_sum(
        const float *values,
        uint64_t length,
        float *result
) {
    if (result == 0 || (length > 0 && values == 0)) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }

    double total = 0.0;
    for (uint64_t i = 0; i < length; i++) {
        total += values[i];
    }
    *result = (float) total;
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_multiply_add(
        const float *left,
        const float *right,
        const float *third,
        float *result,
        uint64_t length,
        float *result_sum
) {
    if (result_sum == 0 || result == 0
            || (length > 0 && (left == 0 || right == 0 || third == 0))) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }

    double total = 0.0;
    for (uint64_t i = 0; i < length; i++) {
        const float value = left[i] * right[i] + third[i];
        result[i] = value;
        total += value;
    }
    *result_sum = (float) total;
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_normal_pdf(double value, double *result) {
    if (result == 0 || !isfinite(value)) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    *result = normal_pdf(value);
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_normal_cdf(double value, double *result) {
    if (result == 0 || !isfinite(value)) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    *result = normal_cdf(value);
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_black_scholes(
        double spot,
        double strike,
        double rate,
        double volatility,
        double time,
        int32_t option_type,
        double *result
) {
    if (result == 0 || !valid_option_inputs(
            spot, strike, rate, volatility, time, option_type)) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }
    *result = black_scholes_price(
            spot, strike, rate, volatility, time, option_type);
    return PANAMA_MATH_OK;
}

PANAMA_EXPORT panama_status panama_monte_carlo_price(
        double spot,
        double strike,
        double rate,
        double volatility,
        double time,
        int32_t option_type,
        int64_t path_count,
        int64_t seed,
        double *result
) {
    if (result == 0 || !valid_option_inputs(
            spot, strike, rate, volatility, time, option_type) || path_count <= 0) {
        return PANAMA_MATH_INVALID_ARGUMENT;
    }

    uint64_t state = (uint64_t)seed;
    if (state == 0) {
        state = UINT64_C(0x9e3779b97f4a7c15);
    }
    const double drift = (rate - 0.5 * volatility * volatility) * time;
    const double diffusion = volatility * sqrt(time);
    const double discount = exp(-rate * time);
    double payoff_total = 0.0;

    for (int64_t i = 0; i < path_count;) {
        const double radius = sqrt(-2.0 * log(next_uniform(&state)));
        const double angle = 6.28318530717958647693 * next_uniform(&state);
        const double first_normal = radius * cos(angle);
        const double second_normal = radius * sin(angle);

        const double first_terminal = spot * exp(drift + diffusion * first_normal);
        const double first_payoff = option_type == PANAMA_OPTION_CALL
                ? fmax(first_terminal - strike, 0.0)
                : fmax(strike - first_terminal, 0.0);
        payoff_total += first_payoff;

        if (i + 1 < path_count) {
            const double second_terminal = spot * exp(drift + diffusion * second_normal);
            const double second_payoff = option_type == PANAMA_OPTION_CALL
                    ? fmax(second_terminal - strike, 0.0)
                    : fmax(strike - second_terminal, 0.0);
            payoff_total += second_payoff;
            i += 2;
        } else {
            i++;
        }
    }

    *result = discount * payoff_total / (double)path_count;
    return PANAMA_MATH_OK;
}
