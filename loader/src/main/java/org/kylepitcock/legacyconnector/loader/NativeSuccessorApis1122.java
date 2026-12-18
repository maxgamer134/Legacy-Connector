package org.kylepitcock.legacyconnector.loader;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Native bridging of 1.12.2 APIs ({@code experimental.nativeApiLibraries} in {@code config/legacyconnector.properties}, on by default).
 * A 1.12.2 mod whose mod id a native NeoForge 1.21.1 mod of the pack already holds
 * (the same mod, ported) is not run: the native mod owns the id, its content and its lifecycle. The jar stays where it is (it is not moved
 * or changed) and serves the 1.12.2 add-ons as the native mod's API library ({@link LegacyApiLibraries1122#addInPlace}): they
 * link against the original classes, and the runtime fills the library's object holders with the native mod's blocks and items
 * ({@code v1_12_2/bridge/ApiLibraryHolders1122}); mod-specific adapters of such libraries (loader {@code transform/compat}) also run only then.
 *
 * <p>With {@code experimental.nativeApiLibraries = false}, both copies are left as they are and a warning names the clash. Jars a library bridge replaces (JEI, Baubles, ...) are
 * left to the bridge. {@code mods.nativeApi.exclude = id, id} keeps a jar running as a mod.
 */
public final class NativeSuccessorApis1122 {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    /** The config key of the switch (read by the loader at startup). */
    public static final String KEY = "experimental.nativeApiLibraries";
    private static volatile boolean enabled;

    private NativeSuccessorApis1122() {}

    /** Whether native bridging of 1.12.2 API libraries is on for this launch (set by {@link #apply}). */
    public static boolean enabled() {
        return enabled;
    }

    public static void apply(Path modsDir, List<LegacyJar> legacy, Set<String> modernIds, List<LibraryBridges.Bridge> bridges) {
        java.util.Properties config = LibraryBridges.readConfig(modsDir);
        enabled = !"false".equalsIgnoreCase(config.getProperty(KEY, "true").strip());
        if (modernIds == null || modernIds.isEmpty()) return;
        Set<String> natives = new java.util.HashSet<>();
        for (String m : modernIds) natives.add(m.toLowerCase(Locale.ROOT));
        Set<String> exclude = new java.util.TreeSet<>();
        for (String v : config.getProperty("mods.nativeApi.exclude", "").split(",")) {
            if (!v.isBlank()) exclude.add(v.strip().toLowerCase(Locale.ROOT));
        }
        Path apiDir = modsDir.resolve("1.12.2").resolve("api");
        for (LegacyJar jar : List.copyOf(legacy)) {
            if (jar.version != LegacyVersion.V1_12_2 || !jar.hasMods() || jar.path == null) continue;
            if (jar.path.getParent() != null && jar.path.getParent().equals(apiDir)) continue;
            if (LibraryBridges.replacing(jar, bridges) != null) continue;
            String id = jar.mods.getFirst().modernId().toLowerCase(Locale.ROOT);
            if (exclude.contains(id)) continue;
            // every mod of the jar is held natively: a jar that also holds a mod the pack has no native build of must still run
            if (!jar.mods.stream().allMatch(m -> natives.contains(LibraryBridges.alias(m.modernId()).toLowerCase(Locale.ROOT)))) continue;
            if (!enabled) {
                LOG.warn("Legacy Connector: {} (1.12.2) and a native mod both hold the mod id '{}'; remove one of them, or remove {} = false to run the "
                        + "1.12.2 jar as the native mod's API library for its 1.12.2 add-ons", jar.path.getFileName(), id, KEY);
                continue;
            }
            legacy.remove(jar);
            if (!java.nio.file.Files.exists(apiDir.resolve(jar.path.getFileName()))) LegacyApiLibraries1122.addInPlace(jar.path);
            LOG.info("Legacy Connector: {} (1.12.2) is not loaded because the native mod '{}' is installed; it serves its 1.12.2 add-ons as the API library",
                    jar.path.getFileName(), id);
        }
    }
}
