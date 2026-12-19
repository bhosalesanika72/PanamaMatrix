package com.panamamatrix.memory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Module 1: {@link OffHeapMemoryManager}.
 * Verifies native memory allocation, validation, read/write, update, and safe release.
 */
class OffHeapMemoryManagerTest {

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
        }

        assertThrows(IllegalArgumentException.class, () -> new OffHeapMemoryManager(0));
        assertThrows(IllegalArgumentException.class, () -> new OffHeapMemoryManager(-1));
    }

    @Test
    void rejectsDoubleAllocationWithoutReleasingFirst() {
        try (OffHeapMemoryManager manager = new OffHeapMemoryManager(4)) {
            assertThrows(IllegalStateException.class, () -> manager.allocate(8));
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
        OffHeapMemoryManager manager = new OffHeapMemoryManager(2);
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
}
