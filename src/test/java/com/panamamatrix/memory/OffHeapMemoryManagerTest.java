package com.panamamatrix.memory;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Module 1: {@link OffHeapMemoryManager}.
 * Verifies dynamic allocation, single & batch float operations, boundary validation,
 * exception handling, Arena lifecycle management, and usage statistics.
 */
class OffHeapMemoryManagerTest {

    // ---- Existing core tests (preserved) ----

    @Test
    void allocatesNativeMemorySuccessfully() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(5)) {
            assertTrue(manager.isAllocated());
            assertTrue(manager.isSegmentAlive());
            assertEquals(5, manager.getElementCount());
            // Each float occupies 4 bytes: 5 * 4 = 20 bytes.
            assertEquals(20L, manager.getByteSize());
            // Newly allocated native memory is zero-initialized.
            assertEquals(0.0f, manager.readFloat(0));
            assertEquals(0.0f, manager.readFloat(4));
        }
    }

    @Test
    void allocatesViaExplicitAllocateMethod() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager()) {
            assertFalse(manager.isAllocated());
            assertEquals(0, manager.getElementCount());
            assertEquals(0L, manager.getByteSize());

            manager.allocate(3);

            assertTrue(manager.isAllocated());
            assertEquals(3, manager.getElementCount());
            assertEquals(12L, manager.getByteSize());
        }
    }

    @Test
    void rejectsZeroOrNegativeAllocationSize() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager()) {
            assertThrows(IllegalArgumentException.class, () -> manager.allocate(0));
            assertThrows(IllegalArgumentException.class, () -> manager.allocate(-4));
            assertFalse(manager.isAllocated());
            assertEquals(0, manager.getStats().allocationCount());
        }

        assertThrows(IllegalArgumentException.class, () -> new OffHeapMemoryManager(0));
        assertThrows(IllegalArgumentException.class, () -> new OffHeapMemoryManager(-1));
    }

    @Test
    void rejectsDoubleAllocationWithoutReleasingFirst() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(4)) {
            assertThrows(IllegalStateException.class, () -> manager.allocate(8));
            assertEquals(4, manager.getElementCount());
            assertEquals(1, manager.getStats().allocationCount());
        }
    }

    @Test
    void writesAndReadsFloatValuesCorrectly() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(4)) {
            manager.writeFloat(0, 100.5f);
            manager.writeFloat(1, -42.25f);
            manager.writeFloat(2, 0.0f);
            manager.writeFloat(3, 3.14159f);

            assertEquals(100.5f, manager.readFloat(0));
            assertEquals(-42.25f, manager.readFloat(1));
            assertEquals(0.0f, manager.readFloat(2));
            assertEquals(3.14159f, manager.readFloat(3));
        }
    }

    @Test
    void updatesExistingFloatValueInPlace() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(3)) {
            manager.writeFloat(0, 10.0f);
            manager.writeFloat(1, 20.0f);
            manager.writeFloat(2, 30.0f);

            manager.updateFloat(1, 99.75f);

            // Only index 1 changes; neighboring values remain intact.
            assertEquals(10.0f, manager.readFloat(0));
            assertEquals(99.75f, manager.readFloat(1));
            assertEquals(30.0f, manager.readFloat(2));
        }
    }

    @Test
    void rejectsOutOfBoundsAccess() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(3)) {
            assertThrows(IndexOutOfBoundsException.class, () -> manager.writeFloat(-1, 1.0f));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.writeFloat(3, 1.0f));

            assertThrows(IndexOutOfBoundsException.class, () -> manager.readFloat(-1));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.readFloat(3));

            assertThrows(IndexOutOfBoundsException.class, () -> manager.updateFloat(-1, 2.0f));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.updateFloat(3, 2.0f));
        }
    }

    @Test
    void rejectsAccessBeforeAllocation() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager()) {
            assertThrows(IllegalStateException.class, () -> manager.writeFloat(0, 1.0f));
            assertThrows(IllegalStateException.class, () -> manager.readFloat(0));
            assertThrows(IllegalStateException.class, () -> manager.updateFloat(0, 2.0f));
        }
    }

    @Test
    void releasesMemorySafelyAndPreventsUseAfterRelease() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(2)) {
            manager.writeFloat(0, 50.0f);
            assertTrue(manager.isAllocated());
            assertTrue(manager.isSegmentAlive());

            manager.release();

            assertFalse(manager.isAllocated());
            assertFalse(manager.isSegmentAlive());
            assertEquals(0, manager.getElementCount());
            assertEquals(0L, manager.getByteSize());

            // Double release must be safe and not throw an exception.
            assertDoesNotThrow(manager::release);

            // Accessing memory after release must fail safely.
            assertThrows(IllegalStateException.class, () -> manager.readFloat(0));
            assertThrows(IllegalStateException.class, () -> manager.writeFloat(0, 1.0f));
            assertThrows(IllegalStateException.class, () -> manager.updateFloat(0, 2.0f));
        }
    }

    @Test
    void tryWithResourcesReleasesMemoryAutomatically() {
        OffHeapMemoryManager managerRef;

        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(2)) {
            managerRef = manager;
            manager.writeFloat(0, 12.5f);
            assertTrue(manager.isAllocated());
            assertTrue(manager.isSegmentAlive());
        }

        // After leaving the try-with-resources block, close() has released the Arena.
        assertFalse(managerRef.isAllocated());
        assertFalse(managerRef.isSegmentAlive());
        assertThrows(IllegalStateException.class, () -> managerRef.readFloat(0));
        managerRef.close();
    }

    @Test
    void allowsReallocationAfterRelease() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(2)) {
            manager.writeFloat(0, 1.5f);
            manager.release();

            manager.allocate(4);
            assertTrue(manager.isAllocated());
            assertEquals(4, manager.getElementCount());
            assertEquals(16L, manager.getByteSize());
            assertEquals(0.0f, manager.readFloat(0));
        }
    }

    // ---- New tests for Module 1 improvements ----

    @Test
    void writesAndReadsMultipleFloatsInBatch() {
        float[] input = {101.25f, 202.5f, 303.75f, 404.0f};
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(input.length)) {
            manager.writeFloats(input);

            assertArrayEquals(input, manager.readAllFloats());
            assertArrayEquals(new float[]{202.5f, 303.75f}, manager.readFloats(1, 2));
        }
    }

    @Test
    void partialBatchWritePreservesNeighboringValues() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(5)) {
            manager.writeFloats(new float[]{1.0f, 2.0f, 3.0f, 4.0f, 5.0f});

            manager.writeFloats(1, new float[]{20.0f, 30.0f});

            assertArrayEquals(new float[]{1.0f, 20.0f, 30.0f, 4.0f, 5.0f}, manager.readAllFloats());
        }
    }

    @Test
    void supportsZeroLengthBatchOperationsAtValidBoundaries() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(3)) {
            manager.writeFloats(new float[]{10.0f, 20.0f, 30.0f});

            assertDoesNotThrow(() -> manager.writeFloats(3, new float[0]));
            assertArrayEquals(new float[0], manager.readFloats(0, 0));
            assertArrayEquals(new float[0], manager.readFloats(3, 0));
            assertArrayEquals(new float[]{10.0f, 20.0f, 30.0f}, manager.readAllFloats());
        }
    }

    @Test
    void rejectsInvalidBatchWritesWithoutModifyingExistingMemory() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(3)) {
            float[] initial = {5.0f, 6.0f, 7.0f};
            manager.writeFloats(initial);

            assertThrows(IllegalArgumentException.class, () -> manager.writeFloats(null));
            assertThrows(IllegalArgumentException.class, () -> manager.writeFloats(0, null));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.writeFloats(-1, new float[]{1.0f}));
            assertThrows(IndexOutOfBoundsException.class,
                    () -> manager.writeFloats(new float[]{1.0f, 2.0f, 3.0f, 4.0f}));
            assertThrows(IndexOutOfBoundsException.class,
                    () -> manager.writeFloats(2, new float[]{8.0f, 9.0f}));
            // Overflow check: startIndex + values.length must not wrap around int.
            assertThrows(IndexOutOfBoundsException.class,
                    () -> manager.writeFloats(Integer.MAX_VALUE, new float[]{1.0f, 2.0f}));

            // Original values must be completely untouched.
            assertArrayEquals(initial, manager.readAllFloats());
        }
    }

    @Test
    void rejectsInvalidBatchReadsAndNegativeCounts() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(3)) {
            assertThrows(IllegalArgumentException.class, () -> manager.readFloats(0, -1));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.readFloats(-1, 1));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.readFloats(4, 0));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.readFloats(2, 2));
            // Overflow check: startIndex + count must not wrap around int.
            assertThrows(IndexOutOfBoundsException.class,
                    () -> manager.readFloats(Integer.MAX_VALUE, 2));
        }
    }

    @Test
    void rejectsBatchOperationsOnUnallocatedAndClosedMemoryWithClearMessages() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager()) {
            IllegalStateException beforeAlloc = assertThrows(
                    IllegalStateException.class, () -> manager.readFloat(0));
            assertTrue(beforeAlloc.getMessage().toLowerCase().contains("no memory has been allocated"));
            assertThrows(IllegalStateException.class, () -> manager.writeFloats(new float[]{1.0f}));
            assertThrows(IllegalStateException.class, () -> manager.readAllFloats());
            assertThrows(IllegalStateException.class, () -> manager.readFloats(0, 1));

            manager.allocate(2);
            manager.release();

            IllegalStateException afterClose = assertThrows(
                    IllegalStateException.class, () -> manager.readFloat(0));
            assertTrue(afterClose.getMessage().toLowerCase().contains("already been released"));
            assertThrows(IllegalStateException.class, () -> manager.writeFloats(new float[]{1.0f}));
            assertThrows(IllegalStateException.class, () -> manager.readAllFloats());
            assertThrows(IllegalStateException.class, () -> manager.readFloats(0, 1));
        }
    }

    @Test
    void reallocatesSafelyAndPreservesExistingDataOnInvalidSize() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(2)) {
            manager.writeFloats(new float[]{11.0f, 22.0f});

            // Invalid reallocation must leave the existing memory intact.
            assertThrows(IllegalArgumentException.class, () -> manager.reallocate(0));
            assertThrows(IllegalArgumentException.class, () -> manager.reallocate(-5));
            assertTrue(manager.isAllocated());
            assertArrayEquals(new float[]{11.0f, 22.0f}, manager.readAllFloats());

            // Valid reallocation frees the old arena and opens a new zero-initialized block.
            manager.reallocate(5);
            assertTrue(manager.isAllocated());
            assertEquals(5, manager.getElementCount());
            assertEquals(20L, manager.getByteSize());
            assertArrayEquals(new float[]{0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, manager.readAllFloats());

            OffHeapMemoryManager.MemoryStats stats = manager.getStats();
            assertEquals(2, stats.allocationCount());
            assertEquals(1, stats.releaseCount());
            assertEquals(28L, stats.totalBytesAllocated());
            assertEquals(20L, stats.peakBytesAllocated());
        }
    }

    @Test
    void failedReallocationFromNonOwnerThreadPreservesExistingMemory() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(2)) {
            float[] original = {11.0f, 22.0f};
            manager.writeFloats(original);

            FutureTask<Void> reallocation = new FutureTask<>(() -> {
                manager.reallocate(4);
                return null;
            });
            new Thread(reallocation).start();

            ExecutionException error = assertThrows(ExecutionException.class, reallocation::get);
            assertInstanceOf(java.lang.WrongThreadException.class, error.getCause());
            assertEquals(2, manager.getElementCount());
            assertArrayEquals(original, manager.readAllFloats());
            assertEquals(1, manager.getStats().allocationCount());
            assertEquals(0, manager.getStats().releaseCount());
        }
    }

    @Test
    void tracksAllocationAndUsageStatisticsAccurately() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager()) {
            OffHeapMemoryManager.MemoryStats initial = manager.getStats();
            assertFalse(initial.allocated());
            assertEquals(0, initial.allocationCount());
            assertEquals(0, initial.releaseCount());
            assertEquals(0L, initial.totalBytesAllocated());
            assertEquals(0L, initial.readCount());
            assertEquals(0L, initial.writeCount());
            assertEquals(0L, initial.updateCount());

            manager.allocate(4); // 16 bytes
            manager.writeFloats(new float[]{1.0f, 2.0f, 3.0f, 4.0f}); // +4 writes
            manager.writeFloat(0, 10.0f);                               // +1 write (total 5)
            manager.updateFloat(1, 20.0f);                              // +1 update
            manager.readFloat(0);                                       // +1 read
            manager.readAllFloats();                                    // +4 reads (total 5)

            // Failed operations must not inflate counters.
            assertThrows(IndexOutOfBoundsException.class, () -> manager.readFloat(99));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.writeFloat(-1, 5.0f));
            assertThrows(IndexOutOfBoundsException.class, () -> manager.updateFloat(4, 5.0f));

            OffHeapMemoryManager.MemoryStats active = manager.getStats();
            assertTrue(active.allocated());
            assertEquals(4, active.currentElements());
            assertEquals(16L, active.currentBytes());
            assertEquals(1, active.allocationCount());
            assertEquals(0, active.releaseCount());
            assertEquals(16L, active.totalBytesAllocated());
            assertEquals(16L, active.peakBytesAllocated());
            assertEquals(5L, active.writeCount());
            assertEquals(5L, active.readCount());
            assertEquals(1L, active.updateCount());

            String report = manager.getStatisticsReport();
            assertTrue(report.contains("16 bytes"));
            assertTrue(report.contains("Floats Written"));
            assertTrue(report.contains("Floats Read"));
            assertTrue(report.contains("In-Place Updates"));

            manager.release();
            manager.release(); // idempotent: must not increment releaseCount again

            OffHeapMemoryManager.MemoryStats released = manager.getStats();
            assertFalse(released.allocated());
            assertEquals(0, released.currentElements());
            assertEquals(0L, released.currentBytes());
            assertEquals(1, released.allocationCount());
            assertEquals(1, released.releaseCount());
            assertEquals(16L, released.totalBytesAllocated());
            assertEquals(16L, released.peakBytesAllocated());
            assertEquals(5L, released.writeCount());
            assertEquals(5L, released.readCount());
            assertEquals(1L, released.updateCount());
        }
    }
}
