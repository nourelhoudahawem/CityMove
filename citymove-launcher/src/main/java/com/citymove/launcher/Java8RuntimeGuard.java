package com.citymove.launcher;

import java.io.IOException;

/** Runtime guard for the JDK 8 CORBA stack used by CityMove. */
final class Java8RuntimeGuard {
    private Java8RuntimeGuard() { }

    static boolean isCompatible(String version) {
        return version != null && version.startsWith("1.8.");
    }

    static String errorMessage(String version) {
        return "CityMove Launcher requires Java 8 (1.8.x); detected Java "
                + (version == null || version.trim().isEmpty() ? "unknown" : version)
                + ". No services were started.";
    }

    static void requireCompatible(String version) throws IOException {
        if (!isCompatible(version)) throw new IOException(errorMessage(version));
    }
}
