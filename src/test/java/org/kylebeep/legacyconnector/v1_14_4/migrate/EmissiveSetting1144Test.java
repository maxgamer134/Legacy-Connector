package org.kylebeep.legacyconnector.v1_14_4.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Forge 28's {@code ForgeConfig.CLIENT.allowEmissiveItems}, which mods read before they draw an item model. */
class EmissiveSetting1144Test {
    @Test
    void readsAsForgesDefault() {
        assertTrue((Boolean) org.kylebeep.legacyconnector.v1_18_2.migrate.Misc1182.configGet(Leftovers1144.allowEmissiveItems(null)));
    }
}
