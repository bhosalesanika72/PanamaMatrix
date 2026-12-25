#include <stdint.h>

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

typedef int32_t panama_status;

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
