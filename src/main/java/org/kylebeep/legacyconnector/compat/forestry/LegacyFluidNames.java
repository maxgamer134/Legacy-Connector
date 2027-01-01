package org.kylebeep.legacyconnector.compat.forestry;

import java.util.Map;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge;

/**
 * Forestry 4's fluid names that Forestry CE changed: mods ask the fluid registry by them, and a tank of an old world is saved with them. The others
 * (biomass, honey, seedoil) are found by their path; mead and milk have no fluid in Forestry CE.
 */
final class LegacyFluidNames {
    static final Map<String, String> NAMES = Map.of(
            "bioethanol", "forestry:ethanol",
            "glass", "forestry:liquid_glass",
            "for.honey", "forestry:honey",
            "ice", "forestry:crushed_ice",
            "juice", "forestry:fruit_juice",
            "short.mead", "forestry:short_mead");

    private LegacyFluidNames() {}

    static void install() {
        FluidBridge.RENAMED.putAll(NAMES);
    }
}
