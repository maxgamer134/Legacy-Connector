package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.junit.jupiter.api.Test;

/** Forge up to 1.20.1 left the armour row's room after its armour overlay also with no armour worn. */
class BareArmorRowTest {
    @Test
    void theRowIsCountedAfterTheArmourLayerWithoutArmour() {
        BareArmorRow.newFrame();
        BareArmorRow.drawn(VanillaGuiLayers.PLAYER_HEALTH, true, 0);
        assertEquals(0, BareArmorRow.missing());
        BareArmorRow.drawn(VanillaGuiLayers.ARMOR_LEVEL, true, 0);
        assertEquals(10, BareArmorRow.missing());
        BareArmorRow.drawn(VanillaGuiLayers.FOOD_LEVEL, true, 0);
        assertEquals(10, BareArmorRow.missing());
        BareArmorRow.newFrame();
        assertEquals(0, BareArmorRow.missing());
    }

    @Test
    void wornArmourAndCreativeAddNothing() {
        BareArmorRow.newFrame();
        BareArmorRow.drawn(VanillaGuiLayers.ARMOR_LEVEL, true, 4);
        BareArmorRow.drawn(VanillaGuiLayers.ARMOR_LEVEL, false, 0);
        assertEquals(0, BareArmorRow.missing());
    }
}
