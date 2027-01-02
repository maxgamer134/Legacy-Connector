package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;

/** The shim declares older shapes of hooks for older jars; a mod of another version that has one overrides nothing (gap recorder). */
class OtherVersionFormsTest {
    private static final String P = "Llegacyconnector/v1_12_2/net/minecraft/";
    private static final String USE_18 = "onItemRightClick(" + P + "item/ItemStack;" + P + "world/World;" + P + "entity/player/EntityPlayer;)" + P + "item/ItemStack;";

    private static Hierarchy hierarchy() {
        return new Hierarchy(new ShimIndex(Map.of()), null, Map.of(), LegacyVersion.V1_12_2);
    }

    @Test
    void the18UseHookIsAHookOnlyInA189Jar() {
        assertFalse(BridgeMethods.formsOfOtherVersions(LegacyVersion.V1_8_9, hierarchy()).contains(USE_18));
        assertTrue(BridgeMethods.formsOfOtherVersions(LegacyVersion.V1_9_4, hierarchy()).contains(USE_18));
        assertTrue(BridgeMethods.formsOfOtherVersions(LegacyVersion.V1_12_2, hierarchy()).contains(USE_18));
    }

    @Test
    void theOldNameOfJeisSubtypeInterpreterIsBridged() {
        assertTrue(BridgeMethods.rules(LegacyVersion.V1_10_2, hierarchy()).stream().anyMatch(r -> r.oldName().equals("getSubtypeInfo")
                && r.newName().equals("apply") && r.owner().endsWith("mezz/jei/api/ISubtypeRegistry$ISubtypeInterpreter")));
    }
}
