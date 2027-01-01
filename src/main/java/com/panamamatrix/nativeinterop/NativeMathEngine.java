package com.panamamatrix.nativeinterop;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/**
 * Performs mathematical operations in the native PanamaMatrix C library.
 * Array data for {@link #sum(float[])} is copied into arena-owned native memory
 * and released deterministically after the downcall returns.
 */
public final class NativeMathEngine {

    private static final int STATUS_OK = 0;
    private static final int STATUS_INVALID_ARGUMENT = 1;
    private static final int STATUS_DIVISION_BY_ZERO = 2;

    private final NativeFunctionBindings bindings;

    public NativeMathEngine() {
        this(new NativeFunctionBindings());
    }

    public NativeMathEngine(Path libraryPath) {
        this(new NativeFunctionBindings(libraryPath));
    }

    NativeMathEngine(NativeFunctionBindings bindings) {
        if (bindings == null) {
            throw new IllegalArgumentException("Native function bindings must not be null.");
        }
        this.bindings = bindings;
    }

    public float add(float left, float right) {
        return invokeBinary("addition", bindings.add(), left, right);
    }

    public float subtract(float left, float right) {
        return invokeBinary("subtraction", bindings.subtract(), left, right);
    }

    public float multiply(float left, float right) {
        return invokeBinary("multiplication", bindings.multiply(), left, right);
    }

    public float divide(float left, float right) {
        return invokeBinary("division", bindings.divide(), left, right);
    }

    /**
     * Sums a Java float array in native C code.
     *
     * @throws IllegalArgumentException if {@code values} is null
     */
    public float sum(float[] values) {
        if (values == null) {
            throw new IllegalArgumentException("Values must not be null.");
        }

        try (Arena arena = Arena.ofConfined()) {
            MemorySegment input = values.length == 0
                    ? MemorySegment.NULL
                    : arena.allocate((long) values.length * Float.BYTES, Float.BYTES);
            if (values.length > 0) {
                MemorySegment.copy(values, 0, input, ValueLayout.JAVA_FLOAT, 0L, values.length);
            }
            MemorySegment output = arena.allocate(ValueLayout.JAVA_FLOAT);
            int status;
            try {
                status = (int) bindings.sum().invokeExact(input, (long) values.length, output);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException("Native array sum call failed.", error);
            }
            checkStatus("array sum", status);
            return output.get(ValueLayout.JAVA_FLOAT, 0);
        }
    }

    /**
     * Executes one batched native multiply-add operation and returns the sum of
     * the resulting values. The caller owns and reuses all supplied segments.
     */
    public float multiplyAdd(
            MemorySegment left,
            MemorySegment right,
            MemorySegment third,
            MemorySegment result,
            long length,
            MemorySegment resultSum
    ) {
        if (left == null || right == null || third == null || result == null || resultSum == null) {
            throw new IllegalArgumentException("Native memory segments must not be null.");
        }
        if (length < 0) {
            throw new IllegalArgumentException("Native array length must be non-negative.");
        }
        long requiredBytes = Math.multiplyExact(length, (long) Float.BYTES);
        if (resultSum.byteSize() < Float.BYTES) {
            throw new IllegalArgumentException(
                    "Result sum segment must hold at least " + Float.BYTES + " bytes.");
        }
        if (length > 0) {
            requireSegmentSize("left", left, requiredBytes);
            requireSegmentSize("right", right, requiredBytes);
            requireSegmentSize("third", third, requiredBytes);
            requireSegmentSize("result", result, requiredBytes);
        }
        int status;
        try {
            status = (int) bindings.multiplyAdd().invokeExact(
                    left, right, third, result, length, resultSum);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable error) {
            throw new IllegalStateException("Native multiply-add call failed.", error);
        }
        checkStatus("batched multiply-add", status);
        return resultSum.get(ValueLayout.JAVA_FLOAT, 0);
    }

    private float invokeBinary(String operation, MethodHandle function, float left, float right) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment output = arena.allocate(ValueLayout.JAVA_FLOAT);
            int status;
            try {
                status = (int) function.invokeExact(left, right, output);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException("Native " + operation + " call failed.", error);
            }
            checkStatus(operation, status);
            return output.get(ValueLayout.JAVA_FLOAT, 0);
        }
    }

    private void requireSegmentSize(String name, MemorySegment segment, long requiredBytes) {
        if (segment.byteSize() < requiredBytes) {
            throw new IllegalArgumentException(
                    "Native " + name + " segment is too small: expected at least "
                            + requiredBytes + " bytes, got " + segment.byteSize() + ".");
        }
    }

    private void checkStatus(String operation, int status) {
        if (status == STATUS_OK) {
            return;
        }
        if (status == STATUS_DIVISION_BY_ZERO) {
            throw new ArithmeticException("Native division by zero is not allowed.");
        }
        if (status == STATUS_INVALID_ARGUMENT) {
            throw new IllegalArgumentException("Native " + operation + " received an invalid pointer.");
        }
        throw new IllegalStateException(
                "Native " + operation + " failed with unknown status code " + status + ".");
    }
}
