package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.NeighbourUpdates;

/** An old mod tells a block whose wall would be in a chunk that is not loaded: nobody waits for that chunk, and the block looks when it is there. */
class SupportAtTheEdgeTest {
    /** The last block of chunk 4, 5 towards the east. */
    private static final BlockPos EDGE = new BlockPos(79, 64, 88);
    private static BlockState oneSide;

    private ChunkInTheMaking chunks;
    private BlocksLevel level;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        oneSide = Blocks.VINE.defaultBlockState().setValue(VineBlock.NORTH, true);
    }

    @BeforeEach
    void land() throws Exception {
        chunks = ChunkInTheMaking.of(Biomes.PLAINS);
        level = chunks.level;
        level.writable();
        chunks.done(4, 5);
        // the server thread would stand still at such a read
        Allocated.set(level, BlocksLevel.class, "blocks", new HashMap<BlockPos, BlockState>() {
            @Override
            public BlockState getOrDefault(Object key, BlockState other) {
                var pos = (BlockPos) key;
                if (chunks.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) throw new AssertionError("read in a chunk that is not loaded: " + pos);
                return super.getOrDefault(key, other);
            }
        });
    }

    private static void tick(ServerLevel level) throws Exception {
        var f = net.minecraft.util.thread.BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        f.setAccessible(true);
        var tasks = (java.util.Queue<?>) f.get(level.getServer());
        for (int left = tasks.size(); left > 0; left--) ((Runnable) tasks.remove()).run();
        assertEquals(0, tasks.size(), "nothing asks for a look again and again");
    }

    private void everythingArrives() throws Exception {
        var arrived = DeferredGenWrites.class.getDeclaredMethod("arrived", ServerLevel.class, long.class);
        arrived.setAccessible(true);
        for (int x = 3; x <= 5; x++) {
            for (int z = 4; z <= 6; z++) {
                chunks.done(x, z);
                arrived.invoke(null, level, ChunkPos.asLong(x, z));
                tick(level);
            }
        }
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length, "nothing waits any more");
    }

    @Test
    void aVineLosesTheSideWhenItsWallIsMissingThere() throws Exception {
        level.put(EDGE.north(), Blocks.STONE.defaultBlockState());
        var both = oneSide.setValue(VineBlock.EAST, true);
        level.put(EDGE, both);
        NeighbourUpdates.dropIfUnsupported(level, EDGE);
        tick(level);
        assertEquals(both, level.getBlockState(EDGE), "nobody knows yet");
        assertEquals(1, DeferredGenWrites.pendingChunks(level).length);
        everythingArrives();
        assertEquals(oneSide, level.getBlockState(EDGE));
    }

    @Test
    void aTorchStaysAndSoItDoesOnTheWallThatArrives() throws Exception {
        var torch = Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.WEST);
        level.put(EDGE, torch);
        level.put(EDGE.east(), Blocks.STONE.defaultBlockState());
        NeighbourUpdates.dropUnsupported(level, EDGE.west(), null);
        tick(level);
        assertEquals(torch, level.getBlockState(EDGE));
        everythingArrives();
        assertEquals(torch, level.getBlockState(EDGE));
    }

    /** What waits for the chunk of {@link #EDGE}, in order: a look or the block an update tells of. */
    @SuppressWarnings("unchecked")
    private java.util.Map<DeferredGenWrites.Telling, BlockState> waiting() throws Exception {
        var f = DeferredGenWrites.class.getDeclaredField("PENDING");
        f.setAccessible(true);
        var byChunk = (java.util.Map<?, ?>) ((java.util.Map<?, ?>) f.get(null)).get(level);
        var w = byChunk.get(ChunkPos.asLong(EDGE.getX() >> 4, EDGE.getZ() >> 4));
        var told = w.getClass().getDeclaredField("told");
        told.setAccessible(true);
        return (java.util.Map<DeferredGenWrites.Telling, BlockState>) told.get(w);
    }

    private List<String> inOrder() throws Exception {
        List<String> out = new ArrayList<>();
        waiting().forEach((t, source) -> out.add(t.look() ? "look" : source.getBlock().getDescriptionId()));
        return out;
    }

    /** The look of a block and the update of a block beside it wait both, in the order they came; the same one again waits once. */
    @Test
    void anUpdateDoesNotReplaceTheLook() throws Exception {
        level.put(EDGE.north(), Blocks.STONE.defaultBlockState());
        level.put(EDGE, oneSide.setValue(VineBlock.EAST, true));
        NeighbourUpdates.dropIfUnsupported(level, EDGE);
        DeferredGenWrites.updateWhenLoaded(level, EDGE, Blocks.STONE.defaultBlockState());
        assertEquals(List.of("look", "block.minecraft.stone"), inOrder());
        NeighbourUpdates.dropIfUnsupported(level, EDGE);
        DeferredGenWrites.updateWhenLoaded(level, EDGE, Blocks.DIRT.defaultBlockState());
        assertEquals(List.of("look", "block.minecraft.dirt"), inOrder());
        tick(level);
        assertEquals(List.of("look", "block.minecraft.dirt"), inOrder(), "both are held back again");
        everythingArrives();
        assertEquals(oneSide, level.getBlockState(EDGE));
    }

    /** The other order, and through the save: the same list of numbers as before, so an older world's reads as it did. */
    @Test
    void theLookDoesNotReplaceTheUpdateAndBothAreSaved() throws Exception {
        level.put(EDGE, oneSide);
        DeferredGenWrites.updateWhenLoaded(level, EDGE, Blocks.STONE.defaultBlockState());
        NeighbourUpdates.dropIfUnsupported(level, EDGE);
        assertEquals(List.of("block.minecraft.stone", "look"), inOrder());
        var palette = new java.util.LinkedHashMap<BlockState, Integer>();
        var saved = new it.unimi.dsi.fastutil.ints.IntArrayList();
        DeferredGenWrites.saveTold(waiting(), palette, saved);
        assertEquals(8, saved.size());
        List<BlockState> read = new ArrayList<>();
        DeferredGenWrites.eachTold(saved.toIntArray(), palette.keySet().toArray(BlockState[]::new), (pos, source) -> {
            assertEquals(EDGE, pos);
            read.add(source);
        });
        assertEquals(List.copyOf(waiting().values()), read);
        assertEquals(List.of(false, true), read.stream().map(NeighbourUpdates::isLook).toList());
        everythingArrives();
    }

    /** What needs no support, and what stands inside the chunk, does not wait. */
    @Test
    void theOthersDoNotWait() throws Exception {
        level.put(EDGE, Blocks.STONE.defaultBlockState());
        NeighbourUpdates.dropIfUnsupported(level, EDGE);
        var inside = EDGE.west();
        level.put(inside.north(), Blocks.STONE.defaultBlockState());
        level.put(inside, oneSide.setValue(VineBlock.SOUTH, true));
        NeighbourUpdates.dropIfUnsupported(level, inside);
        assertEquals(oneSide, level.getBlockState(inside));
        tick(level);
        assertTrue(DeferredGenWrites.pendingChunks(level).length == 0);
    }
}
