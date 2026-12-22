package com.panamamatrix.simd;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

/**
 * Manages the SIMD {@link VectorSpecies} configuration for float operations.
 *
 * <p>By default, this class configures a 256-bit vector species
 * ({@link FloatVector#SPECIES_256}), which processes 8 single-precision (32-bit)
 * {@code float} values per vector instruction (256 / 32 = 8 floats).
 *
 * <p>It also provides safe helpers to inspect the current CPU's preferred vector
 * width and fall back cleanly when needed.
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
     * Creates a configuration explicitly targeting 256-bit vectors.
     *
     * <p>Even on CPUs without 256-bit hardware registers (such as AVX2),
     * the Java Vector API executes safely by emulating or splitting the operation.
     */
    public static VectorConfiguration forSpecies256() {
        return new VectorConfiguration(FloatVector.SPECIES_256);
    }

    /**
     * Creates a configuration using the CPU's preferred float vector species
     * ({@link FloatVector#SPECIES_PREFERRED}), falling back safely to
     * {@link FloatVector#SPECIES_128} if the preferred species cannot be resolved.
     */
    public static VectorConfiguration forPreferredSpecies() {
        try {
            VectorSpecies<Float> preferred = FloatVector.SPECIES_PREFERRED;
            return new VectorConfiguration(preferred != null ? preferred : FloatVector.SPECIES_128);
        } catch (RuntimeException | Error ex) {
            return new VectorConfiguration(FloatVector.SPECIES_128);
        }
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
     * Returns the preferred float vector bit size reported by the JVM for the current CPU.
     */
    public int getHardwarePreferredBitSize() {
        return FloatVector.SPECIES_PREFERRED.vectorBitSize();
    }

    /**
     * Returns {@code true} if the configured vector width fits natively within the
     * current CPU's preferred vector register size (no register splitting required).
     */
    public boolean isSupportedNativelyByHardware() {
        return getVectorBitSize() <= getHardwarePreferredBitSize();
    }

    /**
     * Returns the largest index divisible by the lane count that is {@code <= arrayLength}.
     * Elements from {@code loopBound} to {@code arrayLength - 1} are the remaining tail
     * elements processed after the main vector loop.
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
     * Returns a short readable summary of this vector configuration and hardware support.
     */
    public String describe() {
        String hwNote = isSupportedNativelyByHardware()
                ? "fits natively on CPU"
                : "exceeds CPU preferred width; JVM will split/emulate safely";
        return "VectorSpecies=" + species
                + " (" + getVectorBitSize() + "-bit, "
                + getLaneCount() + " floats per vector, "
                + "CPU preferred=" + getHardwarePreferredBitSize() + "-bit - " + hwNote + ")";
    }
}
