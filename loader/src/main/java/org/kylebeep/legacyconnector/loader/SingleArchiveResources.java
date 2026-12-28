package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;
import net.neoforged.neoforgespi.locating.IModFile;

/** Resource namespaces of our translated archives, read from their file lists (a class-only translation: also the files it lists of the user's jar). */
public final class SingleArchiveResources {
    private static final String[] ROOTS = {"assets/", "legacyconnector_raw/assets/"};
    private static final Map<Object, Set<String>> ENTRIES = Collections.synchronizedMap(new IdentityHashMap<>());
    private SingleArchiveResources() {}

    static void record(IModFile file, Path path) {
        var reader = file.getDiscoveryAttributes().reader();
        // This reader takes the contents we hand over as they are.
        if (reader == null || !reader.getClass().getName().equals("net.neoforged.fml.loading.moddiscovery.readers.JarModsDotTomlModFileReader")) return;
        if (!Files.isRegularFile(path)) return;
        Set<String> namespaces = new HashSet<>();
        try (ZipFile zip = new ZipFile(path.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) collect(en.nextElement().getName(), namespaces);
            Map<String, OverlayJars.Listed> served = OverlayJars.served(zip);
            if (served != null) for (String name : served.keySet()) collect(name, namespaces);
        } catch (IOException | RuntimeException e) {
            return; // unread archives remain on the ordinary lookup path
        }
        ENTRIES.put(file, Set.copyOf(namespaces));
    }

    private static void collect(String name, Set<String> namespaces) {
        for (String root : ROOTS) {
            if (!name.startsWith(root)) continue;
            int end = name.indexOf('/', root.length());
            if (end > root.length()) namespaces.add(name.substring(root.length(), end));
        }
    }

    /** Files that were not recorded must always be probed by the caller. */
    public static boolean mayContain(Object file, String namespace) {
        Set<String> namespaces = ENTRIES.get(file);
        return namespaces == null || namespaces.contains(namespace);
    }
}
