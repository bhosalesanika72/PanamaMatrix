package com.panamamatrix.simd;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

/**
 * Manages the SIMD {@link VectorSpecies} configuration for float operations.
 *
 * <p>By default, this class configures a 256-bit vector species
 * ({@link FloatVector#SPECIES_256}), which holds 8 single-precision (32-bit)
 * {@code float} values per vector lane (256 / 32 = 8 floats).
 */
public class VectorConfiguration {

    /** Default 256-bit vector species for float operations. */
    public static final VectorSpecies<Float> DEFAULT_SPECIES = FloatVector.SPECIES_256;

    private final VectorSpecies<Float> species;

    /**
     * Creates a configuration using {@link FloatVector#SPECIES_256}.
     */
    public VectorConfiguration() {
        this(DEFAULT_SPECIES);
    }

    /**
     * Creates a configuration with a custom float vector species.
     *
     * @param species non-null vector species to use for SIMD operations
     * @throws IllegalArgumentException if {@code species} is {@code null}
     */
    public VectorConfiguration(VectorSpecies<Float> species) {
        if (species == null) {
            throw new IllegalArgumentException("VectorSpecies must not be null.");
        }
        this.species = species;
    }

    /**
     * Returns the configured {@link VectorSpecies} for {@code float} vectors.
     */
    public VectorSpecies<Float> getSpecies() {
        return species;
    }

    /**
     * Returns the number of {@code float} elements that fit in one vector (8 for 256-bit).
     */
    public int getLaneCount() {
        return species.length();
    }

    /**
     * Returns the total vector width in bits (256 for {@code SPECIES_256}).
     */
    public int getVectorBitSize() {
        return species.vectorBitSize();
    }

    /**
     * Returns the largest index divisible by the lane count that is {@code <= arrayLength}.
     * Elements from {@code loopBound} to {@code arrayLength - 1} are the tail elements
     * that must be handled separately when the array length is not a multiple of the vector size.
     *
     * @param arrayLength length of the input array (must be non-negative)
     * @throws IllegalArgumentException if {@code arrayLength < 0}
     */
    public int getLoopBound(int arrayLength) {
        if (arrayLength < 0) {
            throw new IllegalArgumentException("Array length must be non-negative, got: " + arrayLength);
        }
        return species.loopBound(arrayLength);
    }

    /**
     * Returns a short readable summary of this vector configuration.
     */
    public String describe() {
        return "VectorSpecies=" + species
                + " (" + getVectorBitSize() + "-bit, "
                + getLaneCount() + " floats per vector)";
    }
}
