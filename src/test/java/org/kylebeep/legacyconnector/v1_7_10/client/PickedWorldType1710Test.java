package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiCreateWorld;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that picks the world type of a new world through 1.7.10's create-world screen. */
class PickedWorldType1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void theOldPlacesStandForTodaysPresets() {
        assertEquals(ResourceLocation.withDefaultNamespace("normal"), OldWorldTypes1710.presetAt(0));
        assertEquals(ResourceLocation.withDefaultNamespace("flat"), OldWorldTypes1710.presetAt(1));
        assertEquals(ResourceLocation.withDefaultNamespace("large_biomes"), OldWorldTypes1710.presetAt(2));
        assertEquals(ResourceLocation.withDefaultNamespace("amplified"), OldWorldTypes1710.presetAt(3));
        assertNull(OldWorldTypes1710.presetAt(8), "1.1's terrain could not be created any more");
        assertNull(OldWorldTypes1710.presetAt(-1));
        assertNull(OldWorldTypes1710.presetAt(1000));
        for (int i = 0; i < 4; i++) assertEquals(i, OldWorldTypes1710.indexOf(OldWorldTypes1710.presetAt(i)));
        assertEquals(-1, OldWorldTypes1710.indexOf(ResourceLocation.withDefaultNamespace("single_biome_surface")));
    }

    @Test
    void theTypeButtonCountsAsItDid() {
        assertEquals(1, OldWorldTypes1710.after(0));
        assertEquals(2, OldWorldTypes1710.after(1));
        assertEquals(3, OldWorldTypes1710.after(2));
        assertNotEquals(8, OldWorldTypes1710.after(7)); // not one of those that can be created
        // a mod writes the place before the one it wants, from the last place on round to the first
        assertEquals(0, OldWorldTypes1710.after(legacyconnector.v1_7_10.net.minecraft.world.WorldType.worldTypes.length - 1));
    }

    static class WithValues extends GuiCreateWorld {
        WithValues() {
            super(null);
            field_146331_K = 1;
        }
    }

    static class WithADrawing extends GuiCreateWorld {
        WithADrawing() {
            super(null);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        }
    }

    @Test
    void oneWithValuesOnlyIsTheGamesScreen() {
        assertTrue(ModernViews1710.onlyValues(new WithValues()));
        assertFalse(ModernViews1710.onlyValues(new WithADrawing()));
        assertFalse(ModernViews1710.onlyValues(new GuiSelectWorld(null)));
        assertFalse(ModernViews1710.onlyValues(null));
    }
}
