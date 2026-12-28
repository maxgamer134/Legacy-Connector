package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A 1.19.2 atlas holder's own sprite list reaches its atlas (an item list's GUI atlas came out empty, pack client run 42). */
class LegacyAtlasSpritesTest {
    /** Stands in for TextureAtlasHolder: the search stops there. */
    static class Holder {}

    /** A 1.19.2 subclass listing its sprites. */
    static class LegacyHolder extends Holder {
        protected Stream<Identifier> getResourcesToLoad() {
            Identifier a = Identifier.fromNamespaceAndPath("mod", "gui/icons/a");
            return Stream.of(a, Identifier.fromNamespaceAndPath("mod", "gui/icons/b"), a);
        }
    }

    /** A subclass of the legacy one: the lister is inherited. */
    static class Derived extends LegacyHolder {}

    /** A 1.21.1 holder: no lister. */
    static class ModernHolder extends Holder {}

    @Test
    void aLegacyHolderListsItsSpritesOnceEachInOrder() {
        List<Identifier> ids = LegacyAtlasSprites.legacyIds(new Derived(), Holder.class);
        assertEquals(List.of(Identifier.fromNamespaceAndPath("mod", "gui/icons/a"), Identifier.fromNamespaceAndPath("mod", "gui/icons/b")), ids);
    }

    @Test
    void aModernHolderListsNothingAndLoadsAsBefore() {
        assertTrue(LegacyAtlasSprites.legacyIds(new ModernHolder(), Holder.class).isEmpty());
    }

    @Test
    void aListedSpriteIsReadWhere1192ReadIt() {
        // the holder's prefix ("gui") came through as the path of its atlas info location
        assertEquals(Identifier.fromNamespaceAndPath("mod", "textures/gui/slot.png"),
                LegacyAtlasSprites.textureFile(Identifier.fromNamespaceAndPath("mod", "slot"), Identifier.fromNamespaceAndPath("mod", "gui")));
        assertEquals(Identifier.fromNamespaceAndPath("mod", "textures/icons/a.png"),
                LegacyAtlasSprites.textureFile(Identifier.fromNamespaceAndPath("mod", "icons/a"), null));
    }
}
