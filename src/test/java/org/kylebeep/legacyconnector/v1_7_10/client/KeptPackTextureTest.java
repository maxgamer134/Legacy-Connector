package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A texture read from a mod's pack stays bound to its location after the pack dropped the file (#151: suits of an add-on pack were purple in a world). */
class KeptPackTextureTest {
    private static final Identifier SERVED = Identifier.fromNamespaceAndPath("legacyconnector", "domain/keptpack/textures/suit.png");

    @Test
    void aLoadedTextureIsFoundAgainByANewLocation() {
        ClasspathTextures.mcc$loadedForTest("keptpack:textures/suit.png", SERVED, false);
        assertEquals(SERVED, ClasspathTextures.kept("keptpack:textures/suit.png"));
    }

    @Test
    void aTextureNeverLoadedIsNotAnswered() {
        assertNull(ClasspathTextures.kept("keptpack:textures/other.png"));
    }

    /** The reload at start: the game has the file through the mod's own pack; when a world starts the mod drops it (nightlies 736 to 767 lost the texture here). */
    @Test
    void aTextureTheGameHadThroughTheModsPackStaysWhenTheModDropsTheFile() {
        ClasspathTextures.mcc$loadedForTest("keptpack:textures/own.png", SERVED.withSuffix("x"), false);
        ClasspathTextures.reloaded();
        ClasspathTextures.mcc$loadedForTest("keptpack:textures/own.png", SERVED.withSuffix("x"), true); // asked after the reload
        assertEquals(SERVED.withSuffix("x"), ClasspathTextures.kept("keptpack:textures/own.png"));
    }

    @Test
    void aReloadReadsAResourcePacksOwnPicture() {
        String mods = org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks.CONTAINERS_ID;
        assertEquals(ClasspathTextures.Reread.FROM_PACK, ClasspathTextures.reread(true, null, true));
        assertEquals(ClasspathTextures.Reread.KEEP, ClasspathTextures.reread(false, null, false), "the file is gone, the texture is not");
        assertEquals(ClasspathTextures.Reread.KEEP, ClasspathTextures.reread(false, mods, true), "read from that pack a moment ago");
        assertEquals(ClasspathTextures.Reread.FROM_GAME, ClasspathTextures.reread(false, mods, false), "a pack switched off, or an edited file");
        assertEquals(ClasspathTextures.Reread.FROM_GAME, ClasspathTextures.reread(false, "file/override", true));
    }

    @Test
    void aResourceReloadAsksTheGameAgainAndKeepsTheTextureRead() {
        ClasspathTextures.mcc$loadedForTest("reloadpack:textures/own.png", SERVED.withSuffix("y"), true);
        int before = ClasspathTextures.generation();
        ClasspathTextures.reloaded();
        assertNull(ClasspathTextures.mcc$gameHas("reloadpack:textures/own.png"), "the resource packs may be others now");
        assertNotEquals(before, ClasspathTextures.generation(), "remembered modern locations are asked again");
        assertEquals(SERVED.withSuffix("y"), ClasspathTextures.kept("reloadpack:textures/own.png"), "what was read from a mod's pack is still there");
    }
}
