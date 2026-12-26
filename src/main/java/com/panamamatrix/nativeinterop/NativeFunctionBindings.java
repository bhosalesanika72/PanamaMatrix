package com.panamamatrix.nativeinterop;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.NoSuchElementException;

/**
 * Resolves the exported C math functions using the Java 25 Foreign Function
 * &amp; Memory API.
 */
public final class NativeFunctionBindings {

    private static final Linker LINKER = Linker.nativeLinker();
    private static final FunctionDescriptor BINARY_OPERATION_DESCRIPTOR =
            FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_FLOAT, ValueLayout.JAVA_FLOAT, ValueLayout.ADDRESS);
    private static final FunctionDescriptor SUM_DESCRIPTOR =
            FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS, cLongLongLayout(), ValueLayout.ADDRESS);
    private static final FunctionDescriptor MULTIPLY_ADD_DESCRIPTOR =
            FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                    ValueLayout.ADDRESS, cLongLongLayout(), ValueLayout.ADDRESS);
    private static final FunctionDescriptor DOUBLE_OPERATION_DESCRIPTOR =
            FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS);
    private static final FunctionDescriptor BLACK_SCHOLES_DESCRIPTOR =
            FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS);
    private static final FunctionDescriptor MONTE_CARLO_DESCRIPTOR =
            FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_INT,
                    cLongLongLayout(), cLongLongLayout(), ValueLayout.ADDRESS);

    private final MethodHandle add;
    private final MethodHandle subtract;
    private final MethodHandle multiply;
    private final MethodHandle divide;
    private final MethodHandle sum;
    private final MethodHandle multiplyAdd;
    private final MethodHandle normalPdf;
    private final MethodHandle normalCdf;
    private final MethodHandle blackScholes;
    private final MethodHandle monteCarloPrice;

    /**
     * Loads the native DLL and binds every required exported symbol.
     */
    public NativeFunctionBindings() {
        this(NativeLibraryLoader.defaultLibraryPath());
    }

    /**
     * Loads the supplied DLL and binds every required exported symbol.
     */
    public NativeFunctionBindings(Path libraryPath) {
        NativeLibraryLoader.load(libraryPath);
        SymbolLookup lookup = SymbolLookup.loaderLookup();
        add = bind(lookup, "panama_add", BINARY_OPERATION_DESCRIPTOR);
        subtract = bind(lookup, "panama_subtract", BINARY_OPERATION_DESCRIPTOR);
        multiply = bind(lookup, "panama_multiply", BINARY_OPERATION_DESCRIPTOR);
        divide = bind(lookup, "panama_divide", BINARY_OPERATION_DESCRIPTOR);
        sum = bind(lookup, "panama_sum", SUM_DESCRIPTOR);
        multiplyAdd = bind(lookup, "panama_multiply_add", MULTIPLY_ADD_DESCRIPTOR);
        normalPdf = bind(lookup, "panama_normal_pdf", DOUBLE_OPERATION_DESCRIPTOR);
        normalCdf = bind(lookup, "panama_normal_cdf", DOUBLE_OPERATION_DESCRIPTOR);
        blackScholes = bind(lookup, "panama_black_scholes", BLACK_SCHOLES_DESCRIPTOR);
        monteCarloPrice = bind(lookup, "panama_monte_carlo_price", MONTE_CARLO_DESCRIPTOR);
    }

    MethodHandle add() {
        return add;
    }

    MethodHandle subtract() {
        return subtract;
    }

    MethodHandle multiply() {
        return multiply;
    }

    MethodHandle divide() {
        return divide;
    }

    MethodHandle sum() {
        return sum;
    }

    MethodHandle multiplyAdd() {
        return multiplyAdd;
    }

    MethodHandle normalPdf() {
        return normalPdf;
    }

    MethodHandle normalCdf() {
        return normalCdf;
    }

    MethodHandle blackScholes() {
        return blackScholes;
    }

    MethodHandle monteCarloPrice() {
        return monteCarloPrice;
    }

    private MethodHandle bind(
            SymbolLookup lookup,
            String symbolName,
            FunctionDescriptor descriptor
    ) {
        try {
            MemorySegment symbol = lookup.find(symbolName).orElseThrow(
                    () -> new NoSuchElementException("Missing native symbol " + symbolName));
            return LINKER.downcallHandle(symbol, descriptor);
        } catch (NoSuchElementException error) {
            throw new IllegalStateException(
                    "Native math DLL does not export required function " + symbolName + ".", error);
        }
    }

    private static MemoryLayout cLongLongLayout() {
        MemoryLayout layout = LINKER.canonicalLayouts().get("long long");
        if (!(layout instanceof ValueLayout.OfLong) || layout.byteSize() != Long.BYTES) {
            throw new ExceptionInInitializerError(
                    "The native linker does not provide a 64-bit C long long layout.");
        }
        return layout;
    }
}
