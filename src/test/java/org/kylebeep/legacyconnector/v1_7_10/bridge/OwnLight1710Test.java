package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnWorld1710;

/** The light of a world a 1.7.10 mod makes itself: what a block takes from the places under it, and how light goes from place to place. */
class OwnLight1710Test {
    private static final EnumSkyBlock SKY = EnumSkyBlock.Sky, LAMP = EnumSkyBlock.Block;

    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** With the chunks around the middle one, which light needs to spread. */
    private static <W extends World> W land(W world) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) world.getChunkProvider().provideChunk(x, z);
        return world;
    }

    @Test
    void underARoofTheSkyComesInFromTheSides() {
        var world = land(new OwnWorld1710.Building());
        for (int x = 3; x <= 13; x++) for (int z = 3; z <= 13; z++) world.setBlock(x, 70, z, Blocks.stone, 0, 3);
        assertEquals(0, world.getSavedLightValue(SKY, 8, 70, 8), "in the stone");
        assertEquals(15, world.getSavedLightValue(SKY, 8, 71, 8));
        assertEquals(15, world.getSavedLightValue(SKY, 2, 69, 8));
        assertEquals(14, world.getSavedLightValue(SKY, 3, 69, 8));
        assertEquals(9, world.getSavedLightValue(SKY, 8, 69, 8), "six places from the open sky");
        assertEquals(9, world.getBlockLightValue(8, 69, 8));
        assertFalse(world.canBlockSeeTheSky(8, 69, 8));
        world.setBlock(8, 70, 8, Blocks.air, 0, 3);
        assertEquals(15, world.getSavedLightValue(SKY, 8, 69, 8), "the roof is open there");
        assertEquals(14, world.getSavedLightValue(SKY, 9, 69, 8));
    }

    @Test
    void aLampLightsWhatIsAroundAndGoesOut() {
        var world = land(new OwnWorld1710.Building());
        world.setBlock(8, 64, 8, Blocks.glowstone, 0, 3);
        assertEquals(15, world.getSavedLightValue(LAMP, 8, 64, 8));
        assertEquals(14, world.getSavedLightValue(LAMP, 9, 64, 8));
        assertEquals(10, world.getSavedLightValue(LAMP, 8, 64, 13));
        assertEquals(5, world.getSavedLightValue(LAMP, 18, 64, 8), "in the chunk beside it");
        assertEquals(10, world.getSavedLightValue(LAMP, 8, 59, 8), "in the section below it");
        world.setBlock(9, 64, 8, Blocks.stone, 0, 3);
        assertEquals(0, world.getSavedLightValue(LAMP, 9, 64, 8));
        assertEquals(11, world.getSavedLightValue(LAMP, 10, 64, 8), "around the stone");
        world.setBlock(8, 64, 8, Blocks.air, 0, 3);
        for (int x = -6; x <= 22; x++) assertEquals(0, world.getSavedLightValue(LAMP, x, 64, 8), "x " + x);
    }

    /** 1.7.10 asked for every chunk 17 blocks around first. */
    @Test
    void withoutTheChunksAroundNoneSpreads() {
        var world = new OwnWorld1710.Building();
        world.setBlock(8, 64, 8, Blocks.glowstone, 0, 3);
        assertEquals(0, world.getSavedLightValue(LAMP, 9, 64, 8));
        world.setBlock(5, 70, 5, Blocks.stone, 0, 3);
        assertEquals(0, world.getSavedLightValue(SKY, 5, 69, 5), "under the block, all the same");
        assertEquals(15, world.getSavedLightValue(SKY, 5, 71, 5));
        assertEquals(15, world.getSavedLightValue(SKY, 6, 69, 5));
    }

    /** What the worlds of preview windows do: the class answers the update itself. */
    @Test
    void aWorldThatRefusesTheUpdateHasDarkColumnsOnly() {
        var world = land(new OwnWorld1710.Unlit());
        world.setBlock(8, 64, 8, Blocks.glowstone, 0, 3);
        world.setBlock(5, 70, 5, Blocks.stone, 0, 3);
        assertTrue(world.asked > 0);
        assertEquals(0, world.getSavedLightValue(LAMP, 8, 64, 8));
        assertEquals(0, world.getSavedLightValue(SKY, 5, 69, 5));
        assertEquals(15, world.getSavedLightValue(SKY, 6, 69, 5));
    }

    @Test
    void aWorldWithoutASkyHasNone() {
        var world = land(new OwnWorld1710.Building());
        World.mcc$get$provider(world).hasNoSky = true;
        world.setBlock(8, 64, 8, Blocks.glowstone, 0, 3);
        assertEquals(0, world.getSavedLightValue(SKY, 8, 66, 8));
        assertEquals(13, world.getBlockLightValue(8, 66, 8));
        assertEquals(0, world.getBlockLightValue(8, 200, 8), "no section there");
    }

    /** A section's light is the chunk's own, read and written. */
    @Test
    void theSectionsShareTheLight() {
        var world = land(new OwnWorld1710.Building());
        world.setBlock(8, 64, 8, Blocks.glowstone, 0, 3);
        var chunk = world.getChunkFromChunkCoords(0, 0);
        var section = chunk.getBlockStorageArray()[4];
        assertEquals(14, section.getExtBlocklightValue(9, 0, 8));
        assertEquals(14, section.getBlocklightArray().get(9, 0, 8));
        section.setExtBlocklightValue(9, 0, 8, 3);
        section.getSkylightArray().set(9, 1, 8, 4);
        assertEquals(3, world.getSavedLightValue(LAMP, 9, 64, 8));
        assertEquals(4, world.getSavedLightValue(SKY, 9, 65, 8));
    }

    /** The places beside a changed column wait for the chunk's tick. */
    @Test
    void theTickLooksAtTheColumnsThatChanged() {
        var world = land(new OwnWorld1710.Building());
        var chunk = world.getChunkFromChunkCoords(0, 0);
        world.setBlock(8, 64, 8, Blocks.stone, 0, 3);
        world.setBlock(8, 70, 8, Blocks.stone, 0, 3);
        assertFalse(chunk.isGapLightingUpdated, "closed from above");
        world.setBlock(8, 66, 8, Blocks.stone, 0, 3);
        assertTrue(chunk.isGapLightingUpdated, "where there was light");
        world.setLightValue(SKY, 8, 68, 8, 0);
        chunk.func_150804_b(true);
        assertTrue(chunk.isGapLightingUpdated, "asked to leave it");
        chunk.func_150804_b(false);
        assertFalse(chunk.isGapLightingUpdated);
        assertEquals(14, world.getSavedLightValue(SKY, 8, 68, 8));
    }
}
