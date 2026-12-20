package com.panamamatrix;

import com.panamamatrix.memory.OffHeapMemoryManager;
import com.panamamatrix.service.PricingService;

import java.util.Arrays;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        System.out.println("PanamaMatrix - Off-Heap Quantitative Pricing Engine");

        PricingService pricingService = new PricingService();
        System.out.println(pricingService.getStatus());

        System.out.println("\n--- Module 1: Foreign Memory Manager Demo ---");

        // try-with-resources guarantees both Scanner and OffHeapMemoryManager
        // are closed automatically, even if an error occurs.
        OffHeapMemoryManager memoryRef = null;
        try (Scanner scanner = new Scanner(System.in);
             OffHeapMemoryManager memory = new OffHeapMemoryManager()) {

            memoryRef = memory;

            // 1. Ask user how many float values to allocate dynamically off-heap.
            int count = readPositiveInt(scanner, "Enter number of float values to allocate off-heap: ");
            memory.allocate(count);
            System.out.println("Allocated: " + memory.getElementCount()
                    + " floats (" + memory.getByteSize() + " bytes off-heap)");

            // 2. Collect multiple float values from the user and store them in one batch.
            float[] inputValues = new float[count];
            for (int i = 0; i < count; i++) {
                inputValues[i] = readFloat(scanner, "Enter float value for index " + i + ": ");
            }
            memory.writeFloats(inputValues);

            System.out.println("Stored values in off-heap memory: "
                    + Arrays.toString(memory.readAllFloats()));

            // 3. Demonstrate updating a value in place based on user input.
            int updateIndex = readInt(scanner,
                    "Enter an index to update (0 to " + (count - 1) + "): ");
            float newValue = readFloat(scanner, "Enter new float value: ");

            try {
                memory.updateFloat(updateIndex, newValue);
                System.out.println("Updated value at index " + updateIndex
                        + " = " + memory.readFloat(updateIndex));
            } catch (IndexOutOfBoundsException ex) {
                System.out.println("Handled invalid index safely: " + ex.getMessage());
            }

            // 4. Display allocation and usage statistics while memory is active.
            System.out.println("\n" + memory.getStatisticsReport());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            System.out.println("Error: " + ex.getMessage());
        }

        // 5. Confirm memory was released automatically when leaving try-with-resources.
        if (memoryRef != null) {
            System.out.println("\nAfter try-with-resources: allocated="
                    + memoryRef.isAllocated()
                    + ", segmentAlive=" + memoryRef.isSegmentAlive());

            try {
                memoryRef.readFloat(0);
            } catch (IllegalStateException ex) {
                System.out.println("Handled closed memory access safely: " + ex.getMessage());
            }
        }
    }

    private static int readPositiveInt(Scanner scanner, String prompt) {
        while (true) {
            int value = readInt(scanner, prompt);
            if (value > 0) {
                return value;
            }
            System.out.println("Please enter a positive integer greater than 0.");
        }
    }

    private static int readInt(Scanner scanner, String prompt) {
        while (true) {
            System.out.print(prompt);
            if (!scanner.hasNextLine()) {
                throw new IllegalStateException("No input available.");
            }
            String line = scanner.nextLine().trim();
            try {
                return Integer.parseInt(line);
            } catch (NumberFormatException ex) {
                System.out.println("Invalid integer '" + line + "'. Please try again.");
            }
        }
    }

    private static float readFloat(Scanner scanner, String prompt) {
        while (true) {
            System.out.print(prompt);
            if (!scanner.hasNextLine()) {
                throw new IllegalStateException("No input available.");
            }
            String line = scanner.nextLine().trim();
            try {
                return Float.parseFloat(line);
            } catch (NumberFormatException ex) {
                System.out.println("Invalid float '" + line + "'. Please try again.");
            }
        }
    }
}
