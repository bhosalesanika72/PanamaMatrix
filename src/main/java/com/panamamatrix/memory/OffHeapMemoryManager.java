package com.panamamatrix.memory;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

/**
 * Module 1: Foreign Memory Manager using the Project Panama
 * Foreign Function & Memory (FFM) API (stable in JDK 22+).
 *
 * <p>This class allocates, writes, reads, updates, and safely releases float values
 * in off-heap (native) memory outside the JVM garbage-collected heap.
 *
 * <p>It implements {@link AutoCloseable} so it can be used with try-with-resources
 * to guarantee that native memory is freed automatically when no longer needed.
 */
public class OffHeapMemoryManager implements AutoCloseable {

    // ValueLayout.JAVA_FLOAT describes a standard 32-bit (4-byte) float in native memory.
    private static final ValueLayout.OfFloat FLOAT_LAYOUT = ValueLayout.JAVA_FLOAT;

    // Arena controls the lifetime of the native memory we allocate.
    // Arena.ofConfined() restricts access to the thread that created it
    // and allows deterministic release when arena.close() is called.
    private Arena arena;

    // MemorySegment is a safe, bounds-checked view over the allocated native memory block.
    private MemorySegment segment;

    // Number of float elements currently allocated in native memory.
    private int elementCount;

    /**
     * Creates a manager without allocating memory yet.
     * Call {@link #allocate(int)} before reading or writing values.
     */
    public OffHeapMemoryManager() {
        this.arena = null;
        this.segment = null;
        this.elementCount = 0;
    }

    /**
     * Creates a manager and immediately allocates native memory for the given
     * number of float elements.
     *
     * @param elementCount number of floats to store (must be greater than 0)
     * @throws IllegalArgumentException if elementCount is less than or equal to 0
     */
    public OffHeapMemoryManager(int elementCount) {
        this();
        allocate(elementCount);
    }

    /**
     * Allocates a contiguous block of off-heap memory capable of holding
     * {@code elementCount} float values.
     *
     * <p>Each float occupies 4 bytes ({@code ValueLayout.JAVA_FLOAT.byteSize()}),
     * so total native memory allocated is {@code elementCount * 4} bytes.
     *
     * @param elementCount number of float elements to allocate (must be &gt; 0)
     * @throws IllegalArgumentException if elementCount is non-positive
     * @throws IllegalStateException    if memory is already allocated and not yet released
     */
    public void allocate(int elementCount) {
        if (elementCount <= 0) {
            throw new IllegalArgumentException(
                    "Memory size (elementCount) must be greater than 0, got: " + elementCount);
        }
        if (isAllocated()) {
            throw new IllegalStateException(
                    "Native memory is already allocated. Release it before allocating again.");
        }

        // Compute total byte size safely using long arithmetic to avoid int overflow.
        long totalBytes = (long) elementCount * FLOAT_LAYOUT.byteSize();

        Arena newArena = Arena.ofConfined();
        try {
            // Allocate native memory initialized to zeros by default.
            // Both byteSize and byteAlignment come from ValueLayout.JAVA_FLOAT.
            MemorySegment newSegment = newArena.allocate(totalBytes, FLOAT_LAYOUT.byteAlignment());

            this.arena = newArena;
            this.segment = newSegment;
            this.elementCount = elementCount;
        } catch (RuntimeException | Error ex) {
            // If allocation fails, immediately close the arena so nothing leaks.
            newArena.close();
            throw ex;
        }
    }

    /**
     * Writes a float value into native memory at the given element index.
     *
     * @param index element position from {@code 0} to {@code elementCount - 1}
     * @param value float value to store
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if index is outside {@code [0, elementCount - 1]}
     */
    public void writeFloat(int index, float value) {
        validateAccess(index);
        // setAtIndex computes byte offset = index * 4 bytes and enforces bounds + alignment.
        segment.setAtIndex(FLOAT_LAYOUT, index, value);
    }

    /**
     * Reads a float value from native memory at the given element index.
     *
     * @param index element position from {@code 0} to {@code elementCount - 1}
     * @return the float value stored at that index
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if index is outside {@code [0, elementCount - 1]}
     */
    public float readFloat(int index) {
        validateAccess(index);
        // getAtIndex computes byte offset = index * 4 bytes and reads the 32-bit float.
        return segment.getAtIndex(FLOAT_LAYOUT, index);
    }

    /**
     * Updates an existing float value in place in native memory.
     * No new Java object is created on the heap; the 4-byte slot is overwritten directly.
     *
     * @param index    element position from {@code 0} to {@code elementCount - 1}
     * @param newValue new float value to write at that index
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if index is outside {@code [0, elementCount - 1]}
     */
    public void updateFloat(int index, float newValue) {
        validateAccess(index);
        segment.setAtIndex(FLOAT_LAYOUT, index, newValue);
    }

    /**
     * Safely releases the allocated native memory by closing its {@link Arena}.
     *
     * <p>Calling this method more than once is safe (it does nothing if memory
     * has already been released or was never allocated).
     */
    public void release() {
        if (arena != null && segment != null && segment.scope().isAlive()) {
            arena.close();
        }
        arena = null;
        elementCount = 0;
        // Note: We keep 'segment' assigned so callers or tests inspecting segment state
        // can confirm it is no longer alive (and isAllocated() returns false).
    }

    /**
     * Called automatically when exiting a try-with-resources block.
     * Delegates to {@link #release()}.
     */
    @Override
    public void close() {
        release();
    }

    /**
     * Returns {@code true} if native memory is currently allocated and usable.
     */
    public boolean isAllocated() {
        return arena != null && segment != null && segment.scope().isAlive();
    }

    /**
     * Returns the number of float elements allocated, or {@code 0} if not allocated.
     */
    public int getElementCount() {
        return elementCount;
    }

    /**
     * Returns the total allocated size in bytes, or {@code 0} if not allocated.
     */
    public long getByteSize() {
        return isAllocated() ? segment.byteSize() : 0L;
    }

    /**
     * Returns the underlying {@link MemorySegment} scope liveness status.
     * Useful for verifying that memory has been released after {@link #release()} or {@link #close()}.
     *
     * @return {@code true} if a segment exists and its Arena scope is still alive
     */
    public boolean isSegmentAlive() {
        return segment != null && segment.scope().isAlive();
    }

    /**
     * Returns a short status message describing this module.
     */
    public String getStatus() {
        if (isAllocated()) {
            return "Off-heap memory module: active ("
                    + elementCount + " floats, " + getByteSize() + " bytes allocated).";
        }
        return "Off-heap memory module: ready (no active native allocation).";
    }

    /**
     * Validates that native memory is currently allocated and that the requested
     * element index is within bounds.
     */
    private void validateAccess(int index) {
        if (!isAllocated()) {
            throw new IllegalStateException(
                    "Cannot access native memory: it has not been allocated or has already been released.");
        }
        if (index < 0 || index >= elementCount) {
            throw new IndexOutOfBoundsException(
                    "Index " + index + " is out of bounds for element count " + elementCount + ".");
        }
    }
}
