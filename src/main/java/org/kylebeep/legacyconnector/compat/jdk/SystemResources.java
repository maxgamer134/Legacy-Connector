package org.kylebeep.legacyconnector.compat.jdk;

import java.io.InputStream;
import java.net.URL;

/** Files a mod up to 1.16.5 asks the system class loader for: that loader first, then the mod's own (the loader's {@code SystemResources1165Pass}). */
public final class SystemResources {
    private SystemResources() {}

    public static InputStream stream(ClassLoader loader, String name, Class<?> asking) {
        InputStream found = loader.getResourceAsStream(name);
        return found == null && own(loader, asking) ? asking.getClassLoader().getResourceAsStream(name) : found;
    }

    public static InputStream stream(String name, Class<?> asking) {
        return stream(ClassLoader.getSystemClassLoader(), name, asking);
    }

    public static URL url(ClassLoader loader, String name, Class<?> asking) {
        URL found = loader.getResource(name);
        return found == null && own(loader, asking) ? asking.getClassLoader().getResource(name) : found;
    }

    public static URL url(String name, Class<?> asking) {
        return url(ClassLoader.getSystemClassLoader(), name, asking);
    }

    private static boolean own(ClassLoader asked, Class<?> asking) {
        return asked == ClassLoader.getSystemClassLoader() && asking.getClassLoader() != null;
    }
}
