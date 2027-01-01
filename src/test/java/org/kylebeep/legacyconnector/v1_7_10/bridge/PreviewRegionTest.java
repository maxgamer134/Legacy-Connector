package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard;
import org.kylebeep.legacyconnector.core.worldgen.RegionChunks;

/** Land another mod generates far away for its own picture of it: a region with chunks of its own over holders without any ({@link RegionChunks#preview}). */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class PreviewRegionTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        PopulationEvents1710Test.bootstrap();
        // the state ids are filled when the registries are baked, which a unit test never does
        for (var state : new BlockState[] {Blocks.BRICKS.defaultBlockState(), Blocks.FURNACE.defaultBlockState()}) {
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        }
    }

    private static class NoChunk extends GenerationChunkHolder {
        NoChunk(int x, int z) { super(new ChunkPos(x, z)); }
        @Override public int getTicketLevel() { return 0; }
        @Override public int getQueueLevel() { return 0; }
    }

    /** A preview around chunk 0, 0 with the terrain of the center only. */
    private static GenRegionForTests preview() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty();
        Allocated.set(region, WorldGenRegion.class, "cache", StaticCache2D.<GenerationChunkHolder>create(0, 0, 1, NoChunk::new));
        ((ProtoChunk) region.getChunk(0, 0)).setPersistedStatus(ChunkStatus.SURFACE);
        // its server only has to keep the task that looks whether the chunk is there
        Allocated.set(region.getLevel().getServer(), net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", new java.util.concurrent.ConcurrentLinkedQueue<>());
        return region;
    }

    @Test
    void itsChunksAreReadFromTheRegionItself() throws Exception {
        var region = preview();
        assertTrue(RegionChunks.preview(region));
        assertTrue(RegionChunks.readable(region, 0, 0));
        assertFalse(RegionChunks.readable(region, 1, 0), "a chunk without terrain yet");
        assertFalse(World.mcc$wrap(region).getChunkFromChunkCoords(0, 0) instanceof EmptyChunk);
        assertFalse(RegionChunks.preview(GenRegionForTests.empty()), "the holders have the chunks: the game's own generation");
        assertFalse(RegionChunks.preview(null));
    }

    @Test
    void whatItWritesPastItsRegionGoesWithIt() throws Exception {
        var region = preview();
        var level = region.getLevel();
        BlockPos far = new BlockPos(100, 70, 100);
        RegionChunks.previewing(region, () -> {
            assertTrue(RegionChunks.inPreview());
            DeferredGenWrites.block(level, far, Blocks.BRICKS.defaultBlockState());
            assertSame(Blocks.BRICKS, DeferredGenWrites.pendingState(level, far).getBlock(), "read back while it generates");
        });
        assertFalse(RegionChunks.inPreview());
        assertNull(DeferredGenWrites.pendingState(level, far));
    }

    @Test
    void theBlocksThatWaitForTheRealChunkGoOnWaiting() throws Exception {
        var region = preview();
        var level = region.getLevel();
        BlockPos pos = new BlockPos(5, 70, 6);
        DeferredGenWrites.block(level, pos, Blocks.BRICKS.defaultBlockState());
        DeferredGenWrites.applyDuringGeneration(region, 0, 0);
        assertSame(Blocks.BRICKS, region.getBlockState(pos).getBlock(), "the preview shows them");
        assertSame(Blocks.BRICKS, DeferredGenWrites.pendingState(level, pos).getBlock());
        // a preview that writes over one leaves it as it was
        RegionChunks.previewing(region, () -> DeferredGenWrites.block(level, pos, Blocks.FURNACE.defaultBlockState()));
        assertSame(Blocks.BRICKS, DeferredGenWrites.pendingState(level, pos).getBlock());
    }

    /** A boss of the picture is not one of the world: it is not waited for, not found by the next generator, and not put into the level past the picture. */
    @Test
    void anEntityOfThePictureStaysInIt() throws Exception {
        var region = preview();
        var inside = Allocated.of(net.minecraft.world.entity.decoration.ArmorStand.class);
        Allocated.set(inside, net.minecraft.world.entity.Entity.class, "blockPosition", new BlockPos(5, 70, 6));
        var past = Allocated.of(net.minecraft.world.entity.decoration.ArmorStand.class);
        Allocated.set(past, net.minecraft.world.entity.Entity.class, "blockPosition", new BlockPos(100, 70, 100));
        assertTrue(RegionChunks.spawnedInPreview(region, inside));
        assertTrue(RegionChunks.spawnedInPreview(region, past));
        assertEquals(java.util.List.of(inside), region.entities);

        var real = GenRegionForTests.empty();
        assertFalse(RegionChunks.spawnedInPreview(real, inside), "the game's own generation");
        assertEquals(java.util.List.of(), real.entities);
    }

    /** A mod's list of what it built must not name a building of the picture: the run ends at the block with a tile entity, before the mod notes it down. */
    @Test
    void aBuildingOfThePictureIsNotNotedDown() throws Exception {
        var region = preview();
        BlockPos wall = new BlockPos(5, 70, 6), core = new BlockPos(5, 71, 6);
        var noted = new java.util.ArrayList<BlockPos>();
        Runnable generator = () -> {
            assertTrue(InPlaceStructureGuard.allowWrite(region, wall, Blocks.BRICKS.defaultBlockState()));
            assertTrue(InPlaceStructureGuard.allowWrite(region, core, Blocks.FURNACE.defaultBlockState()));
            noted.add(core);
        };
        RegionChunks.previewing(region, () -> InPlaceStructureGuard.generating(new Object(), generator));
        assertEquals(java.util.List.of(), noted);
        RegionChunks.previewing(region, () -> InPlaceStructureGuard.generating(new Object(), () ->
                assertTrue(InPlaceStructureGuard.allowWrite(region, wall, Blocks.BRICKS.defaultBlockState()), "the next run starts afresh")));
        InPlaceStructureGuard.generating(new Object(), generator);
        assertEquals(java.util.List.of(core), noted, "the game's own generation");
    }

    private static class Lists { final java.util.Map<Long, Boolean> done = new java.util.HashMap<>(); }

    /** Immersive Engineering's ores: of a class with tile entities, and none has one. */
    @Test
    void anOreOfAClassWithTileEntitiesDoesNotEndThePicture() throws Exception {
        var ore = new legacyconnector.v1_7_10.net.minecraft.block.BlockContainer(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {
            @Override
            public boolean hasTileEntity(int metadata) {
                return metadata >= 8;
            }

            @Override
            public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(World world, int metadata) {
                return null;
            }
        };
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        ore.mcc$modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(ore).block();
        assertTrue(BlockBridge.toModern(ore, 0).hasBlockEntity(), "its class has tile entities");
        var region = preview();
        int[] ends = new int[16];
        for (int meta : new int[] {0, 8}) {
            RegionChunks.previewing(region, () -> InPlaceStructureGuard.generating(new Object(), () -> {
                InPlaceStructureGuard.allowWrite(region, new BlockPos(8, 5, 8), BlockBridge.toModern(ore, meta));
                ends[meta]++;
            }));
        }
        assertEquals(1, ends[0], "goes on after the ore");
        assertEquals(0, ends[8], "ends at the block with a tile entity");
    }

    /** A generator with a list of its own goes by it in the world later: it does not run for the picture at all. */
    @Test
    void aGeneratorThatKeepsAListIsLeftOutOfThePicture() throws Exception {
        var region = preview();
        int[] runs = new int[1];
        RegionChunks.previewing(region, () -> InPlaceStructureGuard.generating(new Lists(), () -> runs[0]++));
        assertEquals(0, runs[0]);
        InPlaceStructureGuard.generating(new Lists(), () -> runs[0]++);
        assertEquals(1, runs[0], "the game's own generation");
    }

    private static class Asked extends World {
        int columns;

        private Asked() { super(null); }

        @Override public BiomeGenBase getBiomeGenForCoordsBody(int x, int z) {
            columns++;
            return BiomeGenBase.desert;
        }
    }

    /** A generator that asks the biome of a chunk for each of its blocks: every question looked up all 256 columns. */
    @Test
    void theBiomeOfOneColumnIsOneLookup() throws Exception {
        var world = Allocated.of(Asked.class);
        var chunk = new EmptyChunk(world, 3, -2);
        world.columns = 0;
        assertSame(BiomeGenBase.desert, chunk.getBiomeGenForWorldCoords(4, 9, null));
        assertEquals(1, world.columns);
    }
}
