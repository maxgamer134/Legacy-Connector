package org.kylebeep.legacyconnector.v1_20_1.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** An add-on's name for a library's sheet that the 1.21.1 build moved. */
class MovedTextures1201Test {
    private static final ResourceLocation OLD = ResourceLocation.fromNamespaceAndPath("curios", "textures/gui/inventory.png");
    private static final ResourceLocation NEW = ResourceLocation.fromNamespaceAndPath("curios", "textures/gui/curios/inventory.png");

    @Test
    void theOldNameShowsTheMovedSheet() {
        assertEquals(NEW, MovedTextures1201.source(OLD, Set.of(NEW)::contains));
    }

    @Test
    void aFileUnderTheOldNameWins() {
        assertEquals(OLD, MovedTextures1201.source(OLD, Set.of(OLD, NEW)::contains));
    }

    @Test
    void nothingIsInventedWithoutTheLibrary() {
        assertNull(MovedTextures1201.source(OLD, name -> false));
        ResourceLocation other = ResourceLocation.fromNamespaceAndPath("curios", "textures/gui/other.png");
        assertNull(MovedTextures1201.source(other, Set.of(NEW)::contains));
    }
}
