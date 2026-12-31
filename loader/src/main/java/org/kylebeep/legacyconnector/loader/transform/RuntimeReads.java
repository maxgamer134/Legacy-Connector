package org.kylebeep.legacyconnector.loader.transform;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The runtime's class files a translation looked at. Translation sees the runtime through the shim index (classes, members,
 * hierarchy), which is part of the cache key, and nowhere else, except that legacy coremods run against the runtime's shim classes
 * ({@code LegacyCoreModTransformers.ShimLoader}: FML/Forge classes their plugins extend and call, class files their frame computation
 * reads). Those entries are recorded here; a development run keys its cache on their content instead of on every runtime file, so a
 * rebuilt runtime whose index and coremod-visible classes are unchanged keeps its translations.
 */
public final class RuntimeReads {
    /** Entries relative to the runtime root; existence checks are prefixed with {@code ?}. */
    private static final Set<String> ENTRIES = ConcurrentHashMap.newKeySet();

    private RuntimeReads() {}

    static void read(String entry) {
        ENTRIES.add(entry);
    }

    static void probe(String entry) {
        ENTRIES.add("?" + entry);
    }

    /** What this launch's translations read (empty when no coremod ran). */
    public static Set<String> entries() {
        return Collections.unmodifiableSet(ENTRIES);
    }
}
