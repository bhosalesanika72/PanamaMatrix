package com.panamamatrix.memory;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

/**
 * Module 1: Foreign Memory Manager using the Project Panama
 * Foreign Function & Memory (FFM) API (stable in JDK 22+, running on Java 25).
 *
 * <p>This class allocates, stores, reads, updates, and safely releases one or more
 * {@code float} values in off-heap (native) memory outside the JVM heap.
 *
 * <p>Key design choices:
 * <ul>
 *   <li>Uses {@link Arena#ofConfined()} for deterministic, single-threaded lifetime management.</li>
 *   <li>Uses {@link MemorySegment} and {@link ValueLayout#JAVA_FLOAT} for bounds-checked,
 *       aligned native memory access.</li>
 *   <li>Tracks O(1) scalar allocation and usage statistics without allocating extra heap arrays.</li>
 *   <li>Implements {@link AutoCloseable} for safe cleanup with try-with-resources.</li>
 * </ul>
 */
public class OffHeapMemoryManager implements AutoCloseable {

    /** Layout describing a standard 32-bit (4-byte) float in native memory. */
    private static final ValueLayout.OfFloat FLOAT_LAYOUT = ValueLayout.JAVA_FLOAT;

    // Arena controls the lifetime of our native memory allocation.
    // Arena.ofConfined() allows access only from the thread that created it
    // and frees all allocated native memory deterministically when closed.
    private Arena arena;

    // MemorySegment is a safe, bounds-checked handle to the off-heap memory block.
    private MemorySegment segment;

    // Number of float elements currently allocated in native memory (0 when closed).
    private int elementCount;

    // O(1) allocation and usage statistics (kept as simple counters on the manager).
    private int allocationCount;
    private int releaseCount;
    private long totalBytesAllocated;
    private long peakBytesAllocated;
    private long readCount;
    private long writeCount;
    private long updateCount;

    /**
     * Immutable snapshot of native memory allocation and usage statistics.
     *
     * @param allocated           whether native memory is currently active and usable
     * @param currentElements     number of float slots currently allocated (0 when released)
     * @param currentBytes        number of bytes currently allocated (0 when released)
     * @param allocationCount     total number of successful allocations performed
     * @param releaseCount        total number of releases performed
     * @param totalBytesAllocated cumulative bytes allocated across all allocations
     * @param peakBytesAllocated  largest single allocation size in bytes
     * @param readCount           total number of float values read
     * @param writeCount          total number of float values written (single or batch)
     * @param updateCount         total number of in-place updates performed
     */
    public record MemoryStats(
            boolean allocated,
            int currentElements,
            long currentBytes,
            int allocationCount,
            int releaseCount,
            long totalBytesAllocated,
            long peakBytesAllocated,
            long readCount,
            long writeCount,
            long updateCount
    ) {
    }

    /**
     * Creates a manager without allocating memory yet.
     * Call {@link #allocate(int)} with a runtime/user-supplied size before storing values.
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
     * @throws IllegalArgumentException if {@code elementCount <= 0}
     */
    public OffHeapMemoryManager(int elementCount) {
        this();
        allocate(elementCount);
    }

    /**
     * Dynamically allocates a contiguous block of off-heap memory capable of holding
     * {@code elementCount} float values.
     *
     * <p>Each float occupies 4 bytes ({@code ValueLayout.JAVA_FLOAT.byteSize()}),
     * so total native memory requested is {@code elementCount * 4} bytes.
     *
     * @param elementCount number of float elements to allocate (must be &gt; 0)
     * @throws IllegalArgumentException if {@code elementCount <= 0}
     * @throws IllegalStateException    if memory is already allocated and not yet released
     */
    public void allocate(int elementCount) {
        validateAllocationSize(elementCount);

        if (isAllocated()) {
            throw new IllegalStateException(
                    "Native memory is already allocated (" + this.elementCount
                            + " floats). Call release() or reallocate(int) first.");
        }

        long totalBytes = computeByteSize(elementCount);
        Arena newArena = Arena.ofConfined();
        try {
            // Allocate zero-initialized off-heap memory aligned for 4-byte floats.
            MemorySegment newSegment = newArena.allocate(totalBytes, FLOAT_LAYOUT.byteAlignment());

            this.arena = newArena;
            this.segment = newSegment;
            this.elementCount = elementCount;
            recordAllocationStats(totalBytes);
        } catch (RuntimeException | Error ex) {
            // Guarantee no native memory leaks if allocation fails.
            newArena.close();
            throw ex;
        }
    }

    /**
     * Safely replaces the current native memory allocation with a new block sized
     * for {@code newElementCount} floats.
     *
     * <p>The new size is validated and allocated <em>before</em> the previous {@link Arena}
     * is closed, so existing data stays intact if the new size is invalid or allocation fails.
     * Note that previous values are not copied; the new block starts zero-initialized.
     *
     * @param newElementCount new number of float elements (must be &gt; 0)
     * @throws IllegalArgumentException if {@code newElementCount <= 0}
     */
    public void reallocate(int newElementCount) {
        validateAllocationSize(newElementCount);

        long totalBytes = computeByteSize(newElementCount);
        Arena newArena = Arena.ofConfined();
        MemorySegment newSegment;
        try {
            newSegment = newArena.allocate(totalBytes, FLOAT_LAYOUT.byteAlignment());
        } catch (RuntimeException | Error ex) {
            newArena.close();
            throw ex;
        }

        Arena oldArena = this.arena;
        MemorySegment oldSegment = this.segment;
        boolean hadActiveAllocation = oldArena != null && oldSegment != null && oldSegment.scope().isAlive();

        if (hadActiveAllocation) {
            try {
                oldArena.close();
            } catch (RuntimeException | Error ex) {
                try {
                    newArena.close();
                } catch (RuntimeException | Error cleanupError) {
                    ex.addSuppressed(cleanupError);
                }
                throw ex;
            }
            releaseCount++;
        }

        this.arena = newArena;
        this.segment = newSegment;
        this.elementCount = newElementCount;
        recordAllocationStats(totalBytes);
    }

    /**
     * Writes a single float value into native memory at the given element index.
     *
     * @param index element position from {@code 0} to {@code elementCount - 1}
     * @param value float value to store
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if {@code index} is outside {@code [0, elementCount - 1]}
     */
    public void writeFloat(int index, float value) {
        validateAccess(index);
        // setAtIndex computes byte offset = index * 4 and enforces bounds + alignment.
        segment.setAtIndex(FLOAT_LAYOUT, index, value);
        writeCount++;
    }

    /**
     * Writes multiple float values into native memory starting at index {@code 0}.
     *
     * <p>All boundary checks happen before writing begins so an invalid call never
     * leaves partially updated memory.
     *
     * @param values array of floats to store (must not be {@code null})
     * @throws IllegalArgumentException  if {@code values} is {@code null}
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if {@code values.length} exceeds allocated capacity
     */
    public void writeFloats(float[] values) {
        writeFloats(0, values);
    }

    /**
     * Writes multiple float values into native memory starting at {@code startIndex}.
     *
     * <p>All boundary checks happen before writing begins so an invalid call never
     * leaves partially updated memory.
     *
     * @param startIndex first element index to write
     * @param values     array of floats to store (must not be {@code null})
     * @throws IllegalArgumentException  if {@code values} is {@code null}
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if the range {@code [startIndex, startIndex + values.length)}
     *                                   exceeds allocated bounds
     */
    public void writeFloats(int startIndex, float[] values) {
        ensureAllocated();
        if (values == null) {
            throw new IllegalArgumentException("Values array must not be null.");
        }
        validateRange(startIndex, values.length);

        for (int i = 0; i < values.length; i++) {
            segment.setAtIndex(FLOAT_LAYOUT, (long) startIndex + i, values[i]);
        }
        writeCount += values.length;
    }

    /**
     * Reads a single float value from native memory at the given element index.
     *
     * @param index element position from {@code 0} to {@code elementCount - 1}
     * @return the float value stored at that index
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if {@code index} is outside {@code [0, elementCount - 1]}
     */
    public float readFloat(int index) {
        validateAccess(index);
        float value = segment.getAtIndex(FLOAT_LAYOUT, index);
        readCount++;
        return value;
    }

    /**
     * Reads a contiguous range of float values from native memory.
     *
     * @param startIndex first element index to read
     * @param count      number of float values to read (must be &gt;= 0)
     * @return a new {@code float[]} containing the requested values
     * @throws IllegalArgumentException  if {@code count < 0}
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if the range {@code [startIndex, startIndex + count)}
     *                                   exceeds allocated bounds
     */
    public float[] readFloats(int startIndex, int count) {
        ensureAllocated();
        if (count < 0) {
            throw new IllegalArgumentException("Read count must be non-negative, got: " + count);
        }
        validateRange(startIndex, count);

        float[] result = new float[count];
        for (int i = 0; i < count; i++) {
            result[i] = segment.getAtIndex(FLOAT_LAYOUT, (long) startIndex + i);
        }
        readCount += count;
        return result;
    }

    /**
     * Reads all float values currently stored in native memory and returns them as a snapshot array.
     *
     * <p>The primary data remains in off-heap native memory; this method creates a copy on the
     * heap only when the caller asks to inspect all values at once.
     *
     * @return a {@code float[]} containing all stored float values
     * @throws IllegalStateException if memory is not allocated or already released
     */
    public float[] readAllFloats() {
        ensureAllocated();
        return readFloats(0, elementCount);
    }

    /**
     * Updates an existing float value in place in native memory.
     * No new Java object is created on the heap; the 4-byte slot is overwritten directly.
     *
     * @param index    element position from {@code 0} to {@code elementCount - 1}
     * @param newValue new float value to store at that index
     * @throws IllegalStateException     if memory is not allocated or already released
     * @throws IndexOutOfBoundsException if {@code index} is outside {@code [0, elementCount - 1]}
     */
    public void updateFloat(int index, float newValue) {
        validateAccess(index);
        segment.setAtIndex(FLOAT_LAYOUT, index, newValue);
        updateCount++;
    }

    /**
     * Safely releases the allocated native memory by closing its {@link Arena}.
     *
     * <p>Calling this method more than once is safe (idempotent): it closes the arena
     * only if it is currently active and increments {@code releaseCount} only once per release.
     */
    public void release() {
        if (arena != null && segment != null && segment.scope().isAlive()) {
            arena.close();
            releaseCount++;
        }
        arena = null;
        elementCount = 0;
        // Keep 'segment' so isSegmentAlive() returns false and validateAccess()
        // can give a clear "already released (Arena is closed)" error message.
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
     * Returns the number of float elements currently allocated, or {@code 0} if not allocated.
     */
    public int getElementCount() {
        return elementCount;
    }

    /**
     * Returns the live native segment owned by this manager's Arena.
     *
     * <p>The returned segment is borrowed: callers must not close its scope and
     * must not use it after this manager is released or closed. Its bounds and
     * confined-thread ownership remain enforced by the Foreign Memory API.
     *
     * @throws IllegalStateException if memory is not allocated or has been released
     */
    public MemorySegment getMemorySegment() {
        ensureAllocated();
        return segment;
    }

    /**
     * Returns the total currently allocated size in bytes, or {@code 0} if not allocated.
     */
    public long getByteSize() {
        return isAllocated() ? segment.byteSize() : 0L;
    }

    /**
     * Returns the underlying {@link MemorySegment} scope liveness status.
     * Returns {@code false} before any allocation and after {@link #release()} or {@link #close()}.
     */
    public boolean isSegmentAlive() {
        return segment != null && segment.scope().isAlive();
    }

    /**
     * Returns an immutable snapshot of allocation and usage statistics.
     */
    public MemoryStats getStats() {
        return new MemoryStats(
                isAllocated(),
                elementCount,
                getByteSize(),
                allocationCount,
                releaseCount,
                totalBytesAllocated,
                peakBytesAllocated,
                readCount,
                writeCount,
                updateCount
        );
    }

    /**
     * Returns a beginner-friendly, multi-line summary of memory allocation and usage statistics.
     */
    public String getStatisticsReport() {
        MemoryStats stats = getStats();
        return """
                --- Off-Heap Memory Statistics ---
                Active Allocation    : %s
                Current Elements     : %d floats
                Current Size         : %d bytes
                Total Allocations    : %d
                Total Releases       : %d
                Cumulative Allocated : %d bytes
                Peak Allocation      : %d bytes
                Floats Written       : %d
                Floats Read          : %d
                In-Place Updates     : %d""".formatted(
                stats.allocated() ? "Yes" : "No (released/unallocated)",
                stats.currentElements(),
                stats.currentBytes(),
                stats.allocationCount(),
                stats.releaseCount(),
                stats.totalBytesAllocated(),
                stats.peakBytesAllocated(),
                stats.writeCount(),
                stats.readCount(),
                stats.updateCount()
        );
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

    private void validateAllocationSize(int requestedCount) {
        if (requestedCount <= 0) {
            throw new IllegalArgumentException(
                    "Memory size (elementCount) must be greater than 0, got: " + requestedCount);
        }
    }

    private long computeByteSize(int requestedCount) {
        // Use Math.multiplyExact on long to guard against overflow cleanly.
        return Math.multiplyExact((long) requestedCount, FLOAT_LAYOUT.byteSize());
    }

    private void recordAllocationStats(long totalBytes) {
        allocationCount++;
        totalBytesAllocated += totalBytes;
        if (totalBytes > peakBytesAllocated) {
            peakBytesAllocated = totalBytes;
        }
    }

    private void ensureAllocated() {
        if (segment == null) {
            throw new IllegalStateException(
                    "Cannot access native memory: no memory has been allocated yet.");
        }
        if (!segment.scope().isAlive() || arena == null) {
            throw new IllegalStateException(
                    "Cannot access native memory: memory has already been released (Arena is closed).");
        }
    }

    private void validateAccess(int index) {
        ensureAllocated();
        if (index < 0 || index >= elementCount) {
            throw new IndexOutOfBoundsException(
                    "Index " + index + " is out of bounds. Valid range: [0, " + (elementCount - 1) + "].");
        }
    }

    private void validateRange(int startIndex, int length) {
        // Use long addition so startIndex + length can never overflow an int.
        if (startIndex < 0 || startIndex > elementCount) {
            throw new IndexOutOfBoundsException(
                    "Start index " + startIndex + " is out of bounds for element count " + elementCount + ".");
        }
        long endExclusive = (long) startIndex + length;
        if (endExclusive > elementCount) {
            throw new IndexOutOfBoundsException(
                    "Range [" + startIndex + ", " + endExclusive + ") exceeds allocated capacity "
                            + elementCount + ".");
        }
    }
}
