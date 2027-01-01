package org.kylebeep.legacyconnector.compat.jdk;

import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Forge's {@code modjar://<mod id>/<path>} addresses of 1.13.2 to 1.16.5, for the classes that name them (loader: {@code ModJarUrls1165Pass}). Such a class
 * sees the old scheme and mod id on an address into a jar; the address itself stays today's, which the JDK can open.
 */
public final class ModJarUrls {
    private static final String MODJAR = "modjar";

    private ModJarUrls() {}

    public static String protocol(URL url) {
        return asOnce(url.getProtocol());
    }

    public static String scheme(URI uri) {
        return asOnce(uri.getScheme());
    }

    private static String asOnce(String scheme) {
        return "jar".equals(scheme) || "union".equals(scheme) ? MODJAR : scheme;
    }

    /** The mod id where the old address had it; the plain answer when the jar is no legacy mod's. */
    public static String host(URL url) {
        if (!MODJAR.equals(protocol(url))) return url.getHost();
        String jar = ResourceCompat.legacy(url).toString();
        int entry = jar.indexOf("!/");
        if (!jar.startsWith("jar:file:") || entry < 0) return url.getHost();
        Path file;
        try {
            file = Path.of(URI.create(jar.substring("jar:".length(), entry))).normalize();
        } catch (RuntimeException e) {
            return url.getHost();
        }
        for (var mod : LegacyMods.all()) {
            try {
                if (file.equals(mod.originalFile().normalize()) || mod.sourceFile() != null && file.equals(mod.sourceFile().normalize())) return mod.modernId;
            } catch (RuntimeException ignored) {
                // a record without a container
            }
        }
        return url.getHost();
    }

    /**
     * The address behind one a mod wrote itself ({@code new URL("modjar://futurepack/futurepack/common/research/research.json")}); any other address, and one
     * whose file is not there, comes back as it is.
     */
    public static String address(String spec, Class<?> user) {
        if (spec == null || !spec.startsWith(MODJAR + "://")) return spec;
        int path = spec.indexOf('/', MODJAR.length() + 3);
        URL found = path < 0 ? null : ResourceCompat.getResource(user, spec.substring(path));
        return found == null ? spec : found.toString();
    }
}
