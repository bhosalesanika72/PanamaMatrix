package com.panamamatrix.nativeinterop;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads and validates the Windows x64 PanamaMatrix native math DLL.
 */
public final class NativeLibraryLoader {

    public static final String LIBRARY_PATH_PROPERTY = "panamamatrix.native.path";
    private static final String DEFAULT_LIBRARY_PATH = "target/native/panamamatrix.dll";
    private static final int AMD64_PE_MACHINE = 0x8664;
    private static Path loadedLibrary;

    private NativeLibraryLoader() {
    }

    /**
     * Returns the library path from {@value #LIBRARY_PATH_PROPERTY}, or the
     * project-relative default {@value #DEFAULT_LIBRARY_PATH}.
     */
    public static Path defaultLibraryPath() {
        String configuredPath = System.getProperty(LIBRARY_PATH_PROPERTY);
        return Path.of(configuredPath == null || configuredPath.isBlank()
                ? DEFAULT_LIBRARY_PATH
                : configuredPath).toAbsolutePath().normalize();
    }

    /**
     * Loads a Windows x64 DLL once and verifies that it matches the current JVM.
     *
     * @throws IllegalStateException if the file is absent, the JVM is not Windows x64,
     *                                or the DLL cannot be loaded
     * @throws IllegalArgumentException if the file is not a valid AMD64 PE image
     */
    public static synchronized void load(Path libraryPath) {
        if (libraryPath == null) {
            throw new IllegalArgumentException("Native library path must not be null.");
        }
        Path absolutePath = libraryPath.toAbsolutePath().normalize();
        if (!Files.isRegularFile(absolutePath)) {
            throw new IllegalStateException(
                    "Native math DLL not found: " + absolutePath
                            + ". Build it with the MSYS2 UCRT64 GCC command in README.md.");
        }
        requireWindows64BitJvm();
        verifyAmd64Pe(absolutePath);

        if (loadedLibrary != null) {
            if (loadedLibrary.equals(absolutePath)) {
                return;
            }
            throw new IllegalStateException(
                    "A different native math DLL is already loaded: " + loadedLibrary);
        }

        try {
            System.load(absolutePath.toString());
            loadedLibrary = absolutePath;
        } catch (UnsatisfiedLinkError error) {
            throw new IllegalStateException(
                    "Could not load native math DLL " + absolutePath
                            + ". Verify it was built for Windows x64 and its runtime dependencies are available.",
                    error);
        }
    }

    private static void requireWindows64BitJvm() {
        String osName = System.getProperty("os.name", "");
        String architecture = System.getProperty("os.arch", "");
        if (!osName.startsWith("Windows")
                || !(architecture.equalsIgnoreCase("amd64") || architecture.equalsIgnoreCase("x86_64"))
                || !"64".equals(System.getProperty("sun.arch.data.model"))) {
            throw new IllegalStateException(
                    "PanamaMatrix native math requires a 64-bit Windows JVM; detected "
                            + osName + " " + architecture + ".");
        }
    }

    private static void verifyAmd64Pe(Path libraryPath) {
        try (RandomAccessFile file = new RandomAccessFile(libraryPath.toFile(), "r")) {
            if (file.length() < 64 || file.readUnsignedByte() != 'M' || file.readUnsignedByte() != 'Z') {
                throw invalidPe(libraryPath);
            }
            file.seek(0x3c);
            int peOffset = Integer.reverseBytes(file.readInt());
            if (peOffset < 64 || peOffset > file.length() - 6) {
                throw invalidPe(libraryPath);
            }
            file.seek(peOffset);
            if (Integer.reverseBytes(file.readInt()) != 0x00004550) {
                throw invalidPe(libraryPath);
            }
            int machine = Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
            if (machine != AMD64_PE_MACHINE) {
                throw new IllegalArgumentException(
                        "Native math DLL must be AMD64 (x64), but " + libraryPath
                                + " has PE machine type 0x" + Integer.toHexString(machine) + ".");
            }
        } catch (IOException error) {
            throw new IllegalArgumentException(
                    "Could not inspect native math DLL architecture: " + libraryPath, error);
        }
    }

    private static IllegalArgumentException invalidPe(Path libraryPath) {
        return new IllegalArgumentException(
                "Native math library is not a valid Windows PE DLL: " + libraryPath);
    }
}
