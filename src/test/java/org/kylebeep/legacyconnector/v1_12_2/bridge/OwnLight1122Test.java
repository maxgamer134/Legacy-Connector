package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnWorld1122;

/** The light of a world a 1.12.2 mod makes itself: what a block takes from the places under it, and how light goes from place to place. */
class OwnLight1122Test {
    private static final EnumSkyBlock SKY = EnumSkyBlock.SKY, LAMP = EnumSkyBlock.BLOCK;

    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    /** With the chunks around the middle one, which light needs to spread. */
    private static <W extends World> W land(W world) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) world.getChunkProvider().provideChunk(x, z);
        return world;
    }

    @Test
    void underARoofTheSkyComesInFromTheSides() {
        var world = land(new OwnWorld1122.Building());
        for (int x = 3; x <= 13; x++) for (int z = 3; z <= 13; z++) world.setBlockState(at(x, 70, z), Blocks.STONE.getDefaultState(), 3);
        assertEquals(0, world.getLightFor(SKY, at(8, 70, 8)), "in the stone");
        assertEquals(15, world.getLightFor(SKY, at(8, 71, 8)));
        assertEquals(15, world.getLightFor(SKY, at(2, 69, 8)));
        assertEquals(14, world.getLightFor(SKY, at(3, 69, 8)));
        assertEquals(9, world.getLightFor(SKY, at(8, 69, 8)), "six places from the open sky");
        assertEquals(9, world.getLight(at(8, 69, 8)));
        assertFalse(world.canSeeSky(at(8, 69, 8)));
        world.setBlockState(at(8, 70, 8), Blocks.AIR.getDefaultState(), 3);
        assertEquals(15, world.getLightFor(SKY, at(8, 69, 8)), "the roof is open there");
        assertEquals(14, world.getLightFor(SKY, at(9, 69, 8)));
    }

    @Test
    void aLampLightsWhatIsAroundAndGoesOut() {
        var world = land(new OwnWorld1122.Building());
        world.setBlockState(at(8, 64, 8), Blocks.GLOWSTONE.getDefaultState(), 3);
        assertEquals(15, world.getLightFor(LAMP, at(8, 64, 8)));
        assertEquals(14, world.getLightFor(LAMP, at(9, 64, 8)));
        assertEquals(10, world.getLightFor(LAMP, at(8, 64, 13)));
        assertEquals(5, world.getLightFor(LAMP, at(18, 64, 8)), "in the chunk beside it");
        assertEquals(10, world.getLightFor(LAMP, at(8, 59, 8)), "in the section below it");
        world.setBlockState(at(9, 64, 8), Blocks.STONE.getDefaultState(), 3);
        assertEquals(0, world.getLightFor(LAMP, at(9, 64, 8)));
        assertEquals(11, world.getLightFor(LAMP, at(10, 64, 8)), "around the stone");
        world.setBlockState(at(8, 64, 8), Blocks.AIR.getDefaultState(), 3);
        for (int x = -6; x <= 22; x++) assertEquals(0, world.getLightFor(LAMP, at(x, 64, 8)), "x " + x);
    }

    /** 1.12.2 asked for every chunk 16 blocks around first. */
    @Test
    void withoutTheChunksAroundNoneSpreads() {
        var world = new OwnWorld1122.Building();
        world.setBlockState(at(8, 64, 8), Blocks.GLOWSTONE.getDefaultState(), 3);
        assertEquals(0, world.getLightFor(LAMP, at(9, 64, 8)));
        world.setBlockState(at(5, 70, 5), Blocks.STONE.getDefaultState(), 3);
        assertEquals(0, world.getLightFor(SKY, at(5, 69, 5)), "under the block, all the same");
        assertEquals(15, world.getLightFor(SKY, at(5, 71, 5)));
        assertEquals(15, world.getLightFor(SKY, at(6, 69, 5)));
    }

    /** What the worlds of preview windows do: the class answers the update itself. */
    @Test
    void aWorldThatRefusesTheUpdateHasDarkColumnsOnly() {
        var world = land(new OwnWorld1122.Unlit());
        world.setBlockState(at(8, 64, 8), Blocks.GLOWSTONE.getDefaultState(), 3);
        world.setBlockState(at(5, 70, 5), Blocks.STONE.getDefaultState(), 3);
        assertTrue(world.asked > 0);
        assertEquals(0, world.getLightFor(LAMP, at(8, 64, 8)));
        assertEquals(0, world.getLightFor(SKY, at(5, 69, 5)));
        assertEquals(15, world.getLightFor(SKY, at(6, 69, 5)));
    }

    @Test
    void aWorldWithoutASkyHasNone() throws Exception {
        var world = land(new OwnWorld1122.Building());
        org.kylebeep.legacyconnector.Allocated.set(World.mcc$get$provider(world), legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.class, "hasSkyLight", false);
        world.setBlockState(at(8, 64, 8), Blocks.GLOWSTONE.getDefaultState(), 3);
        assertEquals(0, world.getLightFor(SKY, at(8, 66, 8)));
        assertEquals(13, world.getLight(at(8, 66, 8)));
        assertEquals(0, world.getLight(at(8, 200, 8)), "no section there");
    }

    /** A section's light is the chunk's own, read and written. */
    @Test
    void theSectionsShareTheLight() {
        var world = land(new OwnWorld1122.Building());
        world.setBlockState(at(8, 64, 8), Blocks.GLOWSTONE.getDefaultState(), 3);
        var chunk = world.getChunk(0, 0);
        var section = chunk.getBlockStorageArray()[4];
        assertEquals(14, section.getBlockLight(9, 0, 8));
        assertEquals(14, section.getBlockLight().get(9, 0, 8));
        section.setBlockLight(9, 0, 8, 3);
        section.getSkyLight().set(9, 1, 8, 4);
        assertEquals(3, world.getLightFor(LAMP, at(9, 64, 8)));
        assertEquals(4, world.getLightFor(SKY, at(9, 65, 8)));
    }

    /** The places beside a changed column wait for the chunk's tick. */
    @Test
    void theTickLooksAtTheColumnsThatChanged() {
        var world = land(new OwnWorld1122.Building());
        var chunk = world.getChunk(0, 0);
        world.setBlockState(at(8, 64, 8), Blocks.STONE.getDefaultState(), 3);
        world.setBlockState(at(8, 70, 8), Blocks.STONE.getDefaultState(), 3);
        world.setBlockState(at(8, 66, 8), Blocks.STONE.getDefaultState(), 3);
        world.setLightFor(SKY, at(8, 68, 8), 0);
        chunk.onTick(true);
        assertEquals(0, world.getLightFor(SKY, at(8, 68, 8)), "asked to leave it");
        chunk.onTick(false);
        assertEquals(14, world.getLightFor(SKY, at(8, 68, 8)));
    }

    /** At night the sky is darker to those who ask for what is seen, not in the light that is kept. */
    @Test
    void theNightTakesFromTheSkyOnly() {
        var world = land(new OwnWorld1122.Building());
        world.setBlockState(at(8, 64, 8), Blocks.GLOWSTONE.getDefaultState(), 3);
        world.setSkylightSubtracted(11);
        assertEquals(15, world.getLight(at(0, 70, 0)));
        assertEquals(4, world.getLight(at(0, 70, 0), false));
        assertEquals(4, world.getLight(at(0, 200, 0), false), "no section there");
        assertEquals(14, world.getLight(at(9, 64, 8), false), "beside the lamp");
        assertEquals(15, world.getLightFor(SKY, at(0, 70, 0)));
    }

    /** A section a mod filled itself brings its light along. */
    @Test
    void aSectionOfTheModsOwnKeepsItsLight() {
        var world = land(new OwnWorld1122.Building());
        var own = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage(64, true);
        own.set(0, 0, 0, Blocks.STONE.getDefaultState());
        own.setBlockLight(1, 2, 3, 7);
        own.setSkyLight(1, 2, 3, 6);
        var sections = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[16];
        sections[4] = own;
        world.getChunk(0, 0).setStorageArrays(sections);
        assertSame(Blocks.STONE, world.getBlockState(at(0, 64, 0)).getBlock());
        assertEquals(7, world.getLightFor(LAMP, at(1, 66, 3)));
        assertEquals(6, world.getLightFor(SKY, at(1, 66, 3)));
    }
}
