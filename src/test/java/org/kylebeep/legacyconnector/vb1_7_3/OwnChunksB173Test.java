package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import legacyconnector.vb1_7_3.net.minecraft.world.chunk.Chunk;
import legacyconnector.vb1_7_3.net.minecraft.world.chunk.ChunkSource;
import legacyconnector.vb1_7_3.net.minecraft.world.dimension.Dimension;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A Beta world a mod makes itself keeps its blocks in the chunk source its class answers; both of Beta's constructors a mod can reach ask for it. */
class OwnChunksB173Test {
    @BeforeAll static void boot() throws Exception { InteractionManagerB173Test.bootstrap(); VanillaB173.init(); }

    private static final class Chunks implements ChunkSource {
        final World world;
        final boolean arrays;
        final Map<List<Integer>, Chunk> made = new HashMap<>();
        Chunks(World world, boolean arrays) { this.world = world; this.arrays = arrays; }
        @Override public boolean isChunkLoaded(int x, int z) { return made.containsKey(List.of(x, z)); }
        @Override public Chunk getChunk(int x, int z) {
            return made.computeIfAbsent(List.of(x, z), at -> arrays ? new Chunk(world, new byte[32768], x, z) : new Chunk(world, x, z));
        }
        @Override public Chunk loadChunk(int x, int z) { return getChunk(x, z); }
        @Override public void decorate(ChunkSource source, int x, int z) {}
        @Override public boolean save(boolean force, legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.LoadingDisplay display) { return true; }
        @Override public boolean tick() { return false; }
        @Override public boolean canSave() { return false; }
        @Override public String getDebugInfo() { return "test"; }
    }

    private static class Grid extends World {
        List<String> asked;
        Grid() { super(null, "Grid", new Dimension(), 1L); }
        Grid(World from) { super(from, dimension()); }
        private static Dimension dimension() { var d = new Dimension(); d.id = 77; return d; }
        @Override public ChunkSource createChunkCache() {
            asked = new ArrayList<>(List.of("asked " + (dimension.world == this)));
            return new Chunks(this, true);
        }
    }

    private static void keeps(Grid world) {
        assertEquals(List.of("asked true"), world.asked);
        assertInstanceOf(Chunks.class, world.getChunkSource());
        assertFalse(world.isPosLoaded(-3, 70, 40));
        assertTrue(world.setBlock(-3, 70, 40, 35, 4));
        assertTrue(world.isPosLoaded(-3, 70, 40));
        assertEquals(35, world.getBlockId(-3, 70, 40));
        assertEquals(4, world.getBlockMeta(-3, 70, 40));
        assertEquals(35, world.getChunk(-1, 2).getBlockId(13, 70, 8));
        assertFalse(world.isAir(-3, 70, 40));
        assertFalse(world.setBlock(-3, 70, 40, 35), "the same block without metadata is no change");
        assertEquals(4, world.getBlockMeta(-3, 70, 40));
        world.setBlockMeta(-3, 70, 40, 7);
        assertEquals(7, world.getBlockMeta(-3, 70, 40));
        assertEquals(71, world.getTopY(-3, 40));
        assertFalse(world.setBlock(0, 128, 0, 1));
        assertEquals(0, world.getBlockId(0, -1, 0));
        assertTrue(world.setBlock(-3, 70, 40, 0));
        assertTrue(world.isAir(-3, 70, 40));
    }

    @Test void theStorageConstructorAsks() { keeps(new Grid()); }

    @Test void theConstructorOfAnotherDimensionAsks() { keeps(new Grid(new World(null, "From", new Dimension(), 2L))); }

    @Test void aSourceThatIsNullOrThrowsLeavesTheWorldEmpty() {
        var none = new World(null, "None", new Dimension(), 1L) {
            @Override public ChunkSource createChunkCache() { return null; }
        };
        var broken = new World(null, "Broken", new Dimension(), 1L) {
            @Override public ChunkSource createChunkCache() { throw new IllegalStateException("test"); }
        };
        for (World world : List.of(none, broken)) {
            assertEquals(0, world.getBlockId(0, 64, 0));
            assertFalse(world.setBlock(0, 64, 0, 1));
            assertNotNull(world.getChunkSource());
        }
    }

    /** Such a chunk reads the world, which must not ask the chunk again. */
    @Test void aChunkWithoutBlocksIsEmpty() {
        var world = new World(null, "Views", new Dimension(), 1L) {
            @Override public ChunkSource createChunkCache() { return new Chunks(this, false); }
        };
        assertEquals(0, world.getBlockId(0, 64, 0));
        assertFalse(world.setBlock(0, 64, 0, 1));
        assertNull(world.getBlockEntity(0, 64, 0));
    }
}
