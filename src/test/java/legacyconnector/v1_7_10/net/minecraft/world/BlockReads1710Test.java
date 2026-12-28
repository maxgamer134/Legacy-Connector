package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

/** The one chunk lookup of a 1.7.10 block read on the server thread: the answers of a level's own read, never those of a chunk or a world that is gone. */
class BlockReads1710Test {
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
            throw new AssertionError("a block read waited for chunk " + x + ", " + z);
        }
    }

    private static final class Full extends LevelChunk {
        BlockState block;

        private Full() {
            super(null, null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.getY() >= 0 && pos.getY() <= 100 ? block : Blocks.AIR.defaultBlockState();
        }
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

    private static BlockState at(World world, int x, int y, int z) throws ReflectiveOperationException {
        var read = World.class.getDeclaredMethod("mcc$plainState", int.class, int.class, int.class);
        read.setAccessible(true);
        return (BlockState) read.invoke(world, x, y, z);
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
        assertTrue(at(world, -1, 5000, 32).is(Blocks.VOID_AIR), "above the world, as the level answers");
        assertNull(at(world, -1, -5000, 32), "below it the floor's rules apply");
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

}
