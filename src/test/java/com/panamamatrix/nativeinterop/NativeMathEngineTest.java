package com.panamamatrix.nativeinterop;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeMathEngineTest {

    private static NativeMathEngine engine;

    @BeforeAll
    static void loadNativeLibraryAndBindCFunctions() {
        engine = new NativeMathEngine(NativeLibraryLoader.defaultLibraryPath());
    }

    @Test
    void callsNativeCForAllScalarOperations() {
        assertEquals(17.5f, engine.add(12.0f, 5.5f), 1e-6f);
        assertEquals(6.5f, engine.subtract(12.0f, 5.5f), 1e-6f);
        assertEquals(66.0f, engine.multiply(12.0f, 5.5f), 1e-6f);
        assertEquals(2.0f, engine.divide(11.0f, 5.5f), 1e-6f);
    }

    @Test
    void sumsNativeArrayIncludingEmptyAndSingleElementInputs() {
        assertEquals(10.0f, engine.sum(new float[]{1.0f, 2.0f, 3.0f, 4.0f}), 1e-6f);
        assertEquals(0.0f, engine.sum(new float[0]));
        assertEquals(-2.5f, engine.sum(new float[]{-2.5f}), 1e-6f);
    }

    @Test
    void rejectsNullSumInputAndDivisionByEitherSignedZero() {
        assertThrows(IllegalArgumentException.class, () -> engine.sum(null));
        assertThrows(ArithmeticException.class, () -> engine.divide(1.0f, 0.0f));
        assertThrows(ArithmeticException.class, () -> engine.divide(1.0f, -0.0f));
    }

    @Test
    void reportsMissingDllWithItsResolvedPath() {
        Path missing = Path.of("target", "missing-panamamatrix.dll").toAbsolutePath();
        IllegalStateException error = assertThrows(
                IllegalStateException.class, () -> NativeLibraryLoader.load(missing));
        assertTrue(error.getMessage().contains(missing.toString()));
    }

    @Test
    void rejectsUndersizedSegmentsBeforeNativeMultiplyAdd() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment valid = arena.allocate(16L, Float.BYTES);
            MemorySegment tooSmall = arena.allocate(8L, Float.BYTES);
            MemorySegment sumSegment = arena.allocate(ValueLayout.JAVA_FLOAT);
            MemorySegment tinySum = arena.allocate(2L, 1L);

            assertThrows(IllegalArgumentException.class,
                    () -> engine.multiplyAdd(tooSmall, valid, valid, valid, 4, sumSegment));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.multiplyAdd(valid, valid, valid, tooSmall, 4, sumSegment));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.multiplyAdd(valid, valid, tooSmall, valid, 4, sumSegment));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.multiplyAdd(valid, valid, valid, valid, 4, tinySum));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.multiplyAdd(valid, valid, valid, valid, -1, sumSegment));
        }
    }
}
