package org.kylebeep.legacyconnector.v1_12_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenStructure;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;

/** The same as {@code SearchBesideChunk1710Test} for a 1.12.2 generator, whose passes and searches are its own monitor's. */
class SearchBesideChunk1122Test {
    private ChunkInTheMaking chunks;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void aWorldInTheMaking() throws Exception {
        chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        world = new World(chunks.level) {};
    }

    private class Looking extends MapGenStructure {
        final Function<World, Object> look;
        Object seen;

        Looking(Function<World, Object> look) {
            this.look = look;
        }

        @Override
        public String getStructureName() {
            return "Looking";
        }

        /** Nothing is saved here. */
        @Override
        public void initializeStructureData(World worldIn) {}

        @Override
        public boolean canSpawnStructureAtCoords(int x, int z) {
            if (chunks.level.getServer().isSameThread()) seen = look.apply(world);
            return false;
        }

        @Override
        public StructureStart getStructureStart(int x, int z) {
            throw new AssertionError("nothing starts here");
        }
    }

    private Object seenBySearch(Function<World, Object> look) throws Exception {
        var generator = new Looking(look);
        chunks.work = () -> generator.mcc$startAt(world, 3, 4);
        chunks.onServerThread(() -> generator.getNearestStructurePos(world, new BlockPos(8, 64, 8), false));
        assertNotNull(generator.seen);
        return generator.seen;
    }

    @Test
    void theSurfaceIsThatOfAnUnloadedChunk() throws Exception {
        assertEquals(0, seenBySearch(w -> w.getHeight(40, 40)));
        assertEquals(0, chunks.waits);
    }

    @Test
    void theGroundIsNotLoaded() throws Exception {
        assertEquals(0, seenBySearch(w -> w.getTopSolidOrLiquidBlock(new BlockPos(40, 64, 40)).getY()));
        assertEquals(0, chunks.waits);
    }

    @Test
    void theBiomeIsTheGenerators() throws Exception {
        var expected = org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(Biomes.OCEAN.identifier());
        assertSame(expected, seenBySearch(w -> w.getBiome(new BlockPos(40, 64, 40))));
        assertEquals(0, chunks.waits);
    }

    /** The biome of a place at the edge of a chunk that is ready is now and then that of a cell in the next chunk. */
    @Test
    void theBiomeAtTheEdgeOfAReadyChunkDoesNotWaitForTheNext() throws Exception {
        chunks.done(0, 0);
        org.kylebeep.legacyconnector.Allocated.set(chunks.level, net.minecraft.world.level.Level.class, "biomeManager",
                new net.minecraft.world.level.biome.BiomeManager(chunks.level, 42L));
        assertEquals(256, seenBySearch(w -> {
            int read = 0;
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (w.getBiome(new BlockPos(x, 64, z)) != null) read++;
            return read;
        }));
        assertEquals(0, chunks.waits);
    }

    @Test
    void outsideASearchTheChunkIsWaitedFor() throws Exception {
        chunks.work = () -> {};
        chunks.level.put(new net.minecraft.core.BlockPos(40, 99, 40), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var ground = new Object[1];
        chunks.onServerThread(() -> ground[0] = world.getTopSolidOrLiquidBlock(new BlockPos(40, 64, 40)).getY());
        assertEquals(100, ground[0]);
        assertEquals(1, chunks.waits);
    }
}
