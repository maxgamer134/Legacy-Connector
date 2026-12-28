package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;

/** The one chunk lookup of a 1.12.2 block read (#749): the answers of a level's own read, never those of a chunk or a world that is gone. */
class BlockReads1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The chunks that are there, each full of one block between y 0 and 100. */
    private static final class Chunks extends ServerChunkCache {
        Map<Long, LevelChunk> loaded;

        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        void load(int x, int z, Block block) throws ReflectiveOperationException {
            var chunk = Allocated.of(Full.class);
            chunk.block = block.defaultBlockState();
            loaded.put(ChunkPos.pack(x, z), chunk);
        }

        @Override public LevelChunk getChunkNow(int x, int z) { return loaded.get(ChunkPos.pack(x, z)); }
        @Override public boolean hasChunk(int x, int z) { return getChunkNow(x, z) != null; }
        @Override public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long pos) { return null; }

        @Override
        public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean load) {
            if (status == net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES) return getChunkNow(x, z);
            throw new AssertionError("a block read waited for chunk " + x + ", " + z);
        }
    }

    private static final class Full extends LevelChunk {
        BlockState block;
        /** Biomes that take turns from cell to cell of four blocks. */
        List<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> biomes;

        private Full() {
            super(null, null);
        }

        @Override
        public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getNoiseBiome(int x, int y, int z) {
            return biomes.get(Math.floorMod(x * 3 + y * 5 + z, biomes.size()));
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.getY() >= 0 && pos.getY() <= 100 ? block : Blocks.AIR.defaultBlockState();
        }
    }

    /** The biome a read picks lies in a neighbouring cell now and then, in the next chunk too: the same as the level's own answer everywhere. */
    @Test
    void aBiomeReadWithTheChunkAtHandIsTheLevels() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var chunks = chunksOf(level);
        List<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> biomes = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) biomes.add(net.minecraft.core.Holder.direct(Allocated.of(net.minecraft.world.level.biome.Biome.class)));
        for (int x = -2; x <= 0; x++) {
            for (int z = -1; z <= 1; z++) {
                chunks.load(x, z, Blocks.STONE);
                ((Full) chunks.getChunkNow(x, z)).biomes = biomes;
            }
        }
        Allocated.set(level, net.minecraft.world.level.Level.class, "biomeManager", new net.minecraft.world.level.biome.BiomeManager(level, 42L));
        var seen = new java.util.HashSet<Object>();
        for (int x = -16; x < 0; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = -64; y < 100; y += 7) {
                    var p = new BlockPos(x, y, z);
                    var read = World.mcc$biomeIn(level, chunks.getChunkNow(-1, 0), p);
                    assertSame(level.getBiomeManager().getBiome(p), read, p.toString());
                    seen.add(read);
                }
            }
        }
        assertEquals(7, seen.size());
    }

    private static Chunks chunksOf(BlocksLevel level) throws ReflectiveOperationException {
        var chunks = Allocated.of(Chunks.class);
        chunks.loaded = new HashMap<>();
        level.withServer();
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
        return chunks;
    }

    private static World world(ServerLevel level) {
        return new World(level) {};
    }

    private static BlockState at(World world, int x, int y, int z) {
        return world.mcc$state(new BlockPos(x, y, z));
    }

    @Test
    void aLoadedChunkAnswersAndAnUnloadedOneIsAir() throws Exception {
        var level = BlocksLevel.of(Map.of());
        chunksOf(level).load(-1, 2, Blocks.STONE);
        var world = world(level);
        assertTrue(at(world, -1, 64, 32).is(Blocks.STONE));
        assertTrue(at(world, -16, 0, 47).is(Blocks.STONE));
        assertTrue(at(world, 0, 64, 32).isAir(), "the chunk beside it is not loaded");
        assertTrue(at(world, -1, 101, 32).isAir());
        assertTrue(at(world, -1, 5000, 32).isAir(), "above the world");
        assertTrue(at(world, -1, -5000, 32).isAir(), "below it");
    }

    @Test
    void anUnloadedOrReplacedChunkIsNotRemembered() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var chunks = chunksOf(level);
        var world = world(level);
        chunks.load(0, 0, Blocks.STONE);
        assertTrue(at(world, 1, 64, 1).is(Blocks.STONE));
        chunks.load(0, 0, Blocks.DIRT);
        assertTrue(at(world, 1, 64, 1).is(Blocks.DIRT), "the chunk was loaded again");
        chunks.loaded.clear();
        assertTrue(at(world, 1, 64, 1).isAir(), "the chunk was unloaded");
    }

    @Test
    void eachDimensionReadsItsOwnChunks() throws Exception {
        var one = BlocksLevel.of(Map.of());
        var other = BlocksLevel.of(Map.of());
        chunksOf(one).load(0, 0, Blocks.STONE);
        chunksOf(other).load(0, 0, Blocks.NETHERRACK);
        var first = world(one);
        var second = world(other);
        for (int i = 0; i < 2; i++) {
            assertTrue(at(first, 1, 64, 1).is(Blocks.STONE));
            assertTrue(at(second, 1, 64, 1).is(Blocks.NETHERRACK));
        }
    }

    @Test
    void anotherThreadReadsTheSameAndNeverWaits() throws Exception {
        var level = BlocksLevel.of(Map.of());
        chunksOf(level).load(0, 0, Blocks.STONE);
        var world = world(level);
        var read = new AtomicReference<Object>();
        var thread = new Thread(() -> {
            try {
                read.set(at(world, 1, 64, 1).is(Blocks.STONE) && at(world, 17, 64, 1).isAir());
            } catch (Throwable t) {
                read.set(t);
            }
        });
        thread.start();
        thread.join();
        assertEquals(true, read.get());
    }

    @Test
    void aGenerationRegionIsReadAndNotTheLevelBehindIt() throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.empty();
        region.blocks.put(new BlockPos(1, 64, 1), Blocks.OAK_LOG.defaultBlockState());
        var world = new World(region) {};
        assertTrue(at(world, 1, 64, 1).is(Blocks.OAK_LOG));
        assertTrue(at(world, 2, 64, 1).isAir());
    }

    @Test
    void theBorderViewFollowsTheLevelAndIsNotKept() throws Exception {
        var border = new net.minecraft.world.level.border.WorldBorder();
        var view = legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder.mcc$of(border);
        assertSame(view, legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder.mcc$of(border));
        assertNotSame(view, legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder.mcc$of(new net.minecraft.world.level.border.WorldBorder()));
        var gone = new java.lang.ref.WeakReference<>(border);
        border = null;
        view = null;
        for (int i = 0; i < 50 && gone.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertNull(gone.get(), "the border of a closed world stays in memory");
    }
}
