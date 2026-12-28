package org.kylebeep.legacyconnector.v1_20_1;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A side-by-side library copy ({@code cucumber_l1201} beside the native {@code cucumber}) is there for its classes; the native build owns the game
 * content. The copy's code still registers its entries under the native mod's namespace (its {@code MOD_ID} constant), and whichever comes first wins:
 * when the copy registers first, the native build's own registration fails with "Adding duplicate key" and the whole start stops. Entries a copy
 * registers in the namespace of its installed native build are left out (its holders then find the native build's entries under the same name).
 */
public final class SideBySideRegistry1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Registry");
    private static final String SUFFIX = "_l1201";
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private SideBySideRegistry1201() {}

    private static final StackWalker WALKER = StackWalker.getInstance();

    /**
     * Whether a side-by-side copy's own code (its classes are relocated under {@code legacyconnector_relocated.sbs_}) is calling, for content in the
     * namespace of an installed native build: events that do not say which mod answers them (entity attributes) are told apart by the caller.
     */
    public static boolean copyCallerLeavesOut(Identifier id) {
        if (id == null) return false;
        String ns = id.getNamespace();
        if (!ModList.get().isLoaded(ns + SUFFIX) || Forge1201Runtime.modIds().contains(ns)) return false;
        boolean copy = WALKER.walk(frames -> frames.limit(16).anyMatch(f -> f.getClassName().startsWith("legacyconnector_relocated.sbs_")));
        if (copy && LOGGED.add(ns + SUFFIX + "/caller")) {
            LOG.info("Legacy Connector: side-by-side copy {} answers for content of its native build ({} first); the native build's answer is kept", ns + SUFFIX, id);
        }
        return copy;
    }

    /** Whether the active mod is a side-by-side copy registering {@code id} in its native build's namespace. */
    public static boolean leaveOut(Identifier id) {
        if (id == null) return false;
        String copy;
        try {
            ModContainer c = ModLoadingContext.get().getActiveContainer();
            if (c == null) return false;
            copy = c.getModId();
        } catch (RuntimeException e) {
            return false;
        }
        if (!copy.endsWith(SUFFIX)) return false;
        String nativeId = copy.substring(0, copy.length() - SUFFIX.length());
        if (!id.getNamespace().equals(nativeId) || !ModList.get().isLoaded(nativeId) || Forge1201Runtime.modIds().contains(nativeId)) return false;
        if (LOGGED.add(copy)) {
            LOG.info("Legacy Connector: side-by-side copy {} registers entries of its native build's namespace ({} first); the native build's entries are kept",
                    copy, id);
        }
        return true;
    }
}
