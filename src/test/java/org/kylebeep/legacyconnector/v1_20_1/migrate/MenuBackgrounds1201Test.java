package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyGuiComponent;

/** The menu background a 1.19.2/1.20.1 mod wrote; none while nobody changed the dirt tile. */
class MenuBackgrounds1201Test {
    @Test
    void theEditionPictureIsTheGamesUntilAModWritesOne() {
        Identifier game = MenuBackgrounds1201.titleEdition(), own = Identifier.fromNamespaceAndPath("mod", "textures/gui/edition.png");
        try {
            assertNull(MenuBackgrounds1201.writtenEdition());
            MenuBackgrounds1201.setTitleEdition(own);
            assertEquals(own, MenuBackgrounds1201.titleEdition());
            assertEquals(own, MenuBackgrounds1201.writtenEdition());
            MenuBackgrounds1201.setTitleEdition(game);
            assertNull(MenuBackgrounds1201.writtenEdition());
        } finally {
            MenuBackgrounds1201.setTitleEdition(game);
        }
    }

    /** 1.21.1's menu picture is a see-through one: a mod that fills its screen or a panel with the dirt tile must get dirt. */
    @Test
    void theDirtTilesAreReadAsDirt() {
        MenuBackgrounds1201.setMenuBackground(null);
        MenuBackgrounds1201.lightDirtBackground(null);
        assertEquals(Identifier.withDefaultNamespace("textures/gui/options_background.png"), MenuBackgrounds1201.menuBackgroundLocation());
        assertEquals(Identifier.withDefaultNamespace("textures/gui/options_background.png"), Round15ClientCompat.screenBackground());
        assertEquals(Identifier.withDefaultNamespace("textures/gui/light_dirt_background.png"), MenuBackgrounds1201.lightDirtBackground());
        assertNull(MenuBackgrounds1201.menuBackground(), "reading it writes nothing");
        assertEquals(0.0F, MenuBackgrounds1201.dirtTop(0));
        assertEquals(64.0F, MenuBackgrounds1201.dirtTop(2), "the offset counted whole tiles");
    }

    @Test
    void writtenTileWinsAndTheDefaultMeansNone() {
        Identifier before = LegacyGuiComponent.BACKGROUND_LOCATION;
        try {
            MenuBackgrounds1201.setMenuBackground(null);
            LegacyGuiComponent.BACKGROUND_LOCATION = LegacyGuiComponent.DEFAULT_BACKGROUND;
            assertNull(MenuBackgrounds1201.menuBackground());
            Identifier tile = Identifier.fromNamespaceAndPath("mod", "textures/gui/bg.png");
            LegacyGuiComponent.BACKGROUND_LOCATION = tile;
            assertEquals(tile, MenuBackgrounds1201.menuBackground());
            Identifier other = Identifier.fromNamespaceAndPath("mod", "textures/gui/other.png");
            MenuBackgrounds1201.setMenuBackground(other);
            assertEquals(other, MenuBackgrounds1201.menuBackground());
        } finally {
            MenuBackgrounds1201.setMenuBackground(null);
            LegacyGuiComponent.BACKGROUND_LOCATION = before;
        }
    }
}
