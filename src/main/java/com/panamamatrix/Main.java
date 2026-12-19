package com.panamamatrix;

import com.panamamatrix.memory.OffHeapMemoryManager;
import com.panamamatrix.service.PricingService;

public class Main {
    public static void main(String[] args) {
        System.out.println("PanamaMatrix - Off-Heap Quantitative Pricing Engine");

        PricingService pricingService = new PricingService();
        System.out.println(pricingService.getStatus());

        System.out.println("\n--- Module 1: Foreign Memory Manager Demo ---");

        // try-with-resources guarantees close() is called automatically
        // even if an exception occurs inside the block.
        OffHeapMemoryManager memoryRef;
        try (OffHeapMemoryManager memory = new OffHeapMemoryManager(3)) {
            memoryRef = memory;
            System.out.println("Allocated: " + memory.getElementCount()
                    + " floats (" + memory.getByteSize() + " bytes off-heap)");

            // Write sample float values (e.g., asset prices) into native memory.
            memory.writeFloat(0, 100.50f);
            memory.writeFloat(1, 205.75f);
            memory.writeFloat(2, 99.25f);

            System.out.println("Initial values:");
            for (int i = 0; i < memory.getElementCount(); i++) {
                System.out.println("  index " + i + " = " + memory.readFloat(i));
            }

            // Update an existing value in place.
            memory.updateFloat(1, 210.00f);
            System.out.println("Updated value at index 1 = " + memory.readFloat(1));
        }

        System.out.println("After try-with-resources: allocated="
                + memoryRef.isAllocated()
                + ", segmentAlive=" + memoryRef.isSegmentAlive());
    }
}
