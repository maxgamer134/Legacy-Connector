package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyGuiComponent;

/** The menu background a 1.19.2/1.20.1 mod wrote; none while nobody changed the dirt tile. */
class MenuBackgrounds1201Test {
    @Test
    void writtenTileWinsAndTheDefaultMeansNone() {
        ResourceLocation before = LegacyGuiComponent.BACKGROUND_LOCATION;
        try {
            MenuBackgrounds1201.setMenuBackground(null);
            LegacyGuiComponent.BACKGROUND_LOCATION = LegacyGuiComponent.DEFAULT_BACKGROUND;
            assertNull(MenuBackgrounds1201.menuBackground());
            ResourceLocation tile = ResourceLocation.fromNamespaceAndPath("mod", "textures/gui/bg.png");
            LegacyGuiComponent.BACKGROUND_LOCATION = tile;
            assertEquals(tile, MenuBackgrounds1201.menuBackground());
            ResourceLocation other = ResourceLocation.fromNamespaceAndPath("mod", "textures/gui/other.png");
            MenuBackgrounds1201.setMenuBackground(other);
            assertEquals(other, MenuBackgrounds1201.menuBackground());
        } finally {
            MenuBackgrounds1201.setMenuBackground(null);
            LegacyGuiComponent.BACKGROUND_LOCATION = before;
        }
    }
}
