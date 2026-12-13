package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.JsonObject;
import java.util.Map;

/**
 * MOD-SPECIFIC: what a source mod adds to its own tool material beyond the material's data, carried over to the Tetra material made
 * from it. Each entry translates behavior the named mod implements for its material, keyed by that mod and the material's name.
 *
 * <ul>
 * <li>ChromatiCraft, Chromastone: its handler for held Tinkers tools repairs a Chromastone tool while held and not mining (one point per
 * Chromastone part, a quarter of the ticks) and gives it maxed Lapis (Fortune III). Here: Regenerating per part and Prosperous 3.</li>
 * </ul>
 */
final class SourceSpecials {
    private SourceSpecials() {}

    static void apply(String name, Map<String, String> traits, JsonObject effects) {
        String source = traits == null ? null : traits.get("source");
        if ("Chromastone".equalsIgnoreCase(source) && present("ChromatiCraft")) {
            effects.addProperty(TetraTraits.REGENERATING, 1);
            effects.addProperty(TetraTraits.PROSPEROUS, 3);
        }
    }

    private static boolean present(String legacyId) {
        try {
            for (var mod : org.kylepitcock.legacyconnector.core.LegacyMods.all()) if (legacyId.equalsIgnoreCase(mod.legacyId)) return true;
        } catch (RuntimeException | LinkageError ignored) {
            // no legacy mod list
        }
        return false;
    }
}
