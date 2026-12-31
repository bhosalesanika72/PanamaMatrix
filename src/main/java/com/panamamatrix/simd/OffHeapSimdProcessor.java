package com.panamamatrix.simd;

import com.panamamatrix.memory.OffHeapMemoryManager;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;

/**
 * Performs element-wise SIMD arithmetic directly on Module 1 native memory.
 *
 * <p>All segments are borrowed from their managers. Their Arena ownership,
 * bounds, lifetime, and confined-thread access remain with Module 1.
 */
public class OffHeapSimdProcessor {

    private static final ValueLayout.OfFloat FLOAT_LAYOUT = ValueLayout.JAVA_FLOAT;

    private final VectorConfiguration configuration;
    private final VectorSpecies<Float> species;

    public OffHeapSimdProcessor() {
        this(VectorConfiguration.forSpecies256());
    }

    public OffHeapSimdProcessor(VectorConfiguration configuration) {
        if (configuration == null) {
            throw new IllegalArgumentException("VectorConfiguration must not be null.");
        }
        this.configuration = configuration;
        this.species = configuration.getSpecies();
    }

    public VectorConfiguration getConfiguration() {
        return configuration;
    }

    private enum Operation {
        ADD(VectorOperators.ADD),
        SUBTRACT(VectorOperators.SUB),
        MULTIPLY(VectorOperators.MUL),
        DIVIDE(VectorOperators.DIV);

        private final VectorOperators.Binary vectorOperator;

        Operation(VectorOperators.Binary vectorOperator) {
            this.vectorOperator = vectorOperator;
        }
    }

    public void add(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        process(left, right, result, Operation.ADD);
    }

    public void subtract(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        process(left, right, result, Operation.SUBTRACT);
    }

    public void multiply(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        process(left, right, result, Operation.MULTIPLY);
    }

    public void divide(OffHeapMemoryManager left, OffHeapMemoryManager right, OffHeapMemoryManager result) {
        process(left, right, result, Operation.DIVIDE);
    }

    private void process(
            OffHeapMemoryManager left,
            OffHeapMemoryManager right,
            OffHeapMemoryManager result,
            Operation operator
    ) {
        if (left == null || right == null || result == null) {
            throw new IllegalArgumentException("Off-heap memory managers must not be null.");
        }

        MemorySegment leftSegment = left.getMemorySegment();
        MemorySegment rightSegment = right.getMemorySegment();
        MemorySegment resultSegment = result.getMemorySegment();
        int length = left.getElementCount();
        if (right.getElementCount() != length || result.getElementCount() != length) {
            throw new IllegalArgumentException(
                    "Off-heap memory managers must have the same element count.");
        }

        int upperBound = species.loopBound(length);
        int i = 0;
        for (; i < upperBound; i += species.length()) {
            long byteOffset = (long) i * Float.BYTES;
            FloatVector leftVector =
                    FloatVector.fromMemorySegment(species, leftSegment, byteOffset, ByteOrder.nativeOrder());
            FloatVector rightVector =
                    FloatVector.fromMemorySegment(species, rightSegment, byteOffset, ByteOrder.nativeOrder());
            leftVector.lanewise(operator.vectorOperator, rightVector)
                    .intoMemorySegment(resultSegment, byteOffset, ByteOrder.nativeOrder());
        }
        for (; i < length; i++) {
            float leftValue = leftSegment.getAtIndex(FLOAT_LAYOUT, i);
            float rightValue = rightSegment.getAtIndex(FLOAT_LAYOUT, i);
            float value = switch (operator) {
                case ADD -> leftValue + rightValue;
                case SUBTRACT -> leftValue - rightValue;
                case MULTIPLY -> leftValue * rightValue;
                case DIVIDE -> leftValue / rightValue;
            };
            resultSegment.setAtIndex(FLOAT_LAYOUT, i, value);
        }
    }
}
