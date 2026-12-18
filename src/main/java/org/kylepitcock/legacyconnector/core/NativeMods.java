package org.kylepitcock.legacyconnector.core;

import net.neoforged.fml.ModList;

/**
 * Whether a modern mod is installed. {@link ModList#isLoaded} cannot tell: a hosted legacy mod keeps its own id (1.7.10 Forestry is
 * "forestry", 1.12.2 CraftTweaker "crafttweaker"), so an integration meant for the modern mod of that id would start against the
 * legacy one and link to classes that are not there. Translated jars carry {@code LegacyConnector-Legacy-Version} in their manifest.
 */
public final class NativeMods {
    private NativeMods() {}

    /** The mod is loaded, from a jar that is not a translated legacy one. */
    public static boolean isLoaded(String modId) {
        try {
            ModList list = ModList.get();
            if (list == null || !list.isLoaded(modId)) return false;
            var file = list.getModFileById(modId);
            if (file == null) return true;
            var manifest = file.getFile().getSecureJar().moduleDataProvider().getManifest();
            return manifest == null || manifest.getMainAttributes().getValue("LegacyConnector-Legacy-Version") == null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
    // --- ATM8 client gaps
    /**
     * Starts an optional integration with a modern mod when {@link #isLoaded} says it is there. The integration links to that mod's API; when
     * the loaded mod does not have it (an older build of the same id, or a hosted legacy jar this check took for a modern one: 1.19.2 Create
     * in pack client run 33 had no {@code BlockMovementChecks$MovementAllowedCheck}), the integration is left out and logged instead of failing
     * the layer's own construction, which took every mod down with it.
     *
     * @return whether the integration started
     */
    public static boolean startOptional(String modId, Runnable integration) {
        if (!isLoaded(modId)) return false;
        return startLinked(modId, integration);
    }

    static boolean startLinked(String modId, Runnable integration) {
        try {
            integration.run();
            return true;
        } catch (LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Compat")
                    .warn("Legacy Connector: integration with {} left out: the loaded {} lacks the API it links to ({})", modId, modId, e.toString());
            return false;
        }
    }
    // --- END ATM8 client gaps
}
