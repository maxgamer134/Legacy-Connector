package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Asked by the code a coremod put at the start or the returns of a Minecraft method and the loader copied into the shim's method (the loader's
 * {@code CoremodMethodEnds}): whether it runs there. Not when a place of {@link CoremodSites} calls its hook, or the modern game does what the hook was for.
 * Only methods with such code call this; the answer is worked out once for each.
 */
public final class CoremodShimPlaces {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/CoreMods");
    private static final Map<String, Boolean> OPEN = new ConcurrentHashMap<>();
    /** The hooks the shim's methods run, as {@link #key} (for the start report). */
    private static final Set<String> SHOWN = ConcurrentHashMap.newKeySet();
    private static final Map<String, Integer> FAILED = new ConcurrentHashMap<>();

    private CoremodShimPlaces() {}

    /** {@code spec}: the hooks the code calls, lines of place, owner, name and descriptor, in Base64. */
    public static boolean open(String spec) {
        Boolean known = OPEN.get(spec);
        if (known != null) return known;
        boolean open = true;
        String[] lines = read(spec).split("\n");
        for (String line : lines) {
            String[] p = line.split("\t");
            // code without a hook the list names still waits for the mods: its classes are theirs
            Boolean taken = p.length < 4 ? CoremodSites.taken("", "", "", "") : CoremodSites.taken(p[0], p[1], p[2], p[3]);
            if (taken == null) return false;
            open &= !taken;
        }
        if (open) for (String line : lines) SHOWN.add(line);
        OPEN.put(spec, open);
        return open;
    }

    /** Whether the shim's method has been seen to run this hook. */
    static boolean has(String site, String owner, String name, String desc) {
        return SHOWN.contains(String.join("\t", site, owner, name, desc));
    }

    /** The code threw: the shim's method goes on as it is. */
    public static void failed(String spec, Throwable error) {
        if (FAILED.merge(spec, 1, (a, b) -> Math.min(a + b, 100)) <= 3) LOG.warn("Code a coremod added to a Minecraft method failed ({})", read(spec).replace('\t', ' '), error);
    }

    private static String read(String spec) {
        return new String(Base64.getDecoder().decode(spec), StandardCharsets.UTF_8);
    }
}
