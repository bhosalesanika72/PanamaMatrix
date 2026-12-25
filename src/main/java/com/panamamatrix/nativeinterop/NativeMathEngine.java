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
            for (int i = 0; i < values.length; i++) {
                input.setAtIndex(ValueLayout.JAVA_FLOAT, i, values[i]);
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
