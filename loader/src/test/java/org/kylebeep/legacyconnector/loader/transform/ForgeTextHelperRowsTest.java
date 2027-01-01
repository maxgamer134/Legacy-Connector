package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Forge's text helper: mods of 1.13.2 to 1.16.1 get the one that writes exceptions as their Forge did, later ones Forge 1.20.1's. */
class ForgeTextHelperRowsTest {
    @Test
    void eachVersionHasItsHelper() {
        for (String old : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.1"}) {
            assertEquals("org/kylebeep/legacyconnector/v1_15_2/migrate/ForgeI18n1152", Forge1201Transformer.forgeClasses(old).get("net/minecraftforge/fml/ForgeI18n"), old);
        }
        assertEquals("net/minecraftforge/common/ForgeI18n", Forge1201Transformer.forgeClasses("1.16.5").get("net/minecraftforge/fml/ForgeI18n"));
        assertEquals("net/minecraftforge/common/ForgeI18n", Forge1201Transformer.forgeClasses("1.17.1").get("net/minecraftforge/fmllegacy/ForgeI18n"));
    }
}
