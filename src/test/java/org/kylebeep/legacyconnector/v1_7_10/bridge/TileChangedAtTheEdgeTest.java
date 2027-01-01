package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * An old mod marks its tile entity as changed, or tells the comparators beside a block, while the chunk next to it is still being made: that chunk may be waiting
 * for this one, so nobody reads it. What stands there is told once, when it is there.
 */
class TileChangedAtTheEdgeTest {
    /** The last block of chunk 4, 5 towards the east. */
    private static final BlockPos EDGE = new BlockPos(79, 64, 88);

    private ChunkInTheMaking chunks;
    private BlocksLevel level;
    private final List<BlockPos> told = new ArrayList<>();

    /** Notes who changed beside it, as a comparator does. */
    private static final class Told extends Block {
        private List<BlockPos> by;
        private BlockPos at;

        private Told() {
            super(null);
        }

        @Override
        public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
            assertEquals(at, pos);
            by.add(neighbor.immutable());
        }

        @Override
        public boolean getWeakChanges(BlockState state, LevelReader level, BlockPos pos) {
            return true;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void land() throws Exception {
        chunks = ChunkInTheMaking.of(Biomes.PLAINS);
        level = chunks.level;
        level.hookedSignals = true;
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
        level.put(EDGE, Blocks.FURNACE.defaultBlockState());
        comparator(EDGE.east());
    }

    private void comparator(BlockPos pos) throws Exception {
        var block = Allocated.of(Told.class);
        block.by = told;
        block.at = pos;
        Allocated.set(block, BlockBehaviour.class, "properties", BlockBehaviour.Properties.of());
        level.put(pos, new BlockState(block, new it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap<>(), null));
    }

    private BlockEntity host(BlockPos pos) {
        var host = new BlockEntity(BlockEntityType.FURNACE, pos, Blocks.FURNACE.defaultBlockState()) {};
        host.setLevel(level);
        return host;
    }

    private void of1122(BlockPos pos) {
        var tile = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity() {};
        tile.mcc$host = host(pos);
        tile.markDirty();
    }

    private void tick() throws Exception {
        var f = net.minecraft.util.thread.BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        f.setAccessible(true);
        var tasks = (java.util.Queue<?>) f.get(level.getServer());
        for (int left = tasks.size(); left > 0; left--) ((Runnable) tasks.remove()).run();
    }

    private void everythingArrives() throws Exception {
        var arrived = DeferredGenWrites.class.getDeclaredMethod("arrived", ServerLevel.class, long.class);
        arrived.setAccessible(true);
        for (int x = 3; x <= 6; x++) {
            for (int z = 4; z <= 6; z++) {
                chunks.done(x, z);
                arrived.invoke(null, level, ChunkPos.asLong(x, z));
                tick();
            }
        }
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length, "nothing waits any more");
    }

    private void toldOnceOnArrival() throws Exception {
        assertEquals(List.of(), told);
        assertEquals(1, DeferredGenWrites.pendingChunks(level).length);
        assertEquals(0, chunks.waits);
        everythingArrives();
        assertEquals(List.of(EDGE), told);
        everythingArrives();
        assertEquals(List.of(EDGE), told);
    }

    @Test
    void a1710TileEntity() throws Exception {
        var tile = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity() {};
        tile.mcc$host = host(EDGE);
        tile.worldObj = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        tile.xCoord = EDGE.getX();
        tile.yCoord = EDGE.getY();
        tile.zCoord = EDGE.getZ();
        tile.markDirty();
        toldOnceOnArrival();
    }

    @Test
    void a1122TileEntity() throws Exception {
        of1122(EDGE);
        toldOnceOnArrival();
    }

    @Test
    void aBetaTileEntity() throws Exception {
        var tile = new legacyconnector.vb1_7_3.net.minecraft.block.entity.BlockEntity() {};
        tile.mcc$host = host(EDGE);
        tile.markDirty();
        toldOnceOnArrival();
    }

    private net.minecraft.world.level.block.entity.FurnaceBlockEntity furnace() {
        var furnace = new net.minecraft.world.level.block.entity.FurnaceBlockEntity(EDGE, Blocks.FURNACE.defaultBlockState());
        furnace.setLevel(level);
        return furnace;
    }

    /** The game's own furnace, of which a mod writes the times. */
    @Test
    void theGamesFurnaceIn1710() throws Exception {
        var tile = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace(furnace());
        tile.furnaceCookTime = 7;
        tile.mcc$flush();
        toldOnceOnArrival();
    }

    @Test
    void theGamesFurnaceIn1122() throws Exception {
        var tile = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace(furnace());
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setInteger("BurnTime", 0);
        tag.setInteger("CookTime", 7);
        tile.readFromNBT(tag);
        toldOnceOnArrival();
    }

    @Test
    void theGamesFurnaceInBeta() throws Exception {
        level.withWorldData();
        var tile = (legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity) org.kylebeep.legacyconnector.vb1_7_3.BlockEntityViewsB173.wrap(furnace());
        tile.cookTime = 7;
        org.kylebeep.legacyconnector.vb1_7_3.BlockEntityViewsB173.flush(tile);
        toldOnceOnArrival();
    }

    /** In Forge's load event the game's own methods mark block entities too (an item put into a chest); after it they are the game's again. */
    @Test
    void whatTheGameMarksWhileAChunkArrives() throws Exception {
        org.kylebeep.legacyconnector.core.NeighbourUpdates.arriving(level, () -> host(EDGE).setChanged());
        org.junit.jupiter.api.Assertions.assertFalse(org.kylebeep.legacyconnector.core.NeighbourUpdates.putOff(level, EDGE.east(), Blocks.FURNACE.defaultBlockState()));
        toldOnceOnArrival();
    }

    /** {@code World.updateComparatorOutputLevel}, which mods of 1.12.2 call themselves. */
    @Test
    void theWorldOf1122() throws Exception {
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) level).updateComparatorOutputLevel(
                new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(EDGE.getX(), EDGE.getY(), EDGE.getZ()),
                org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(Blocks.FURNACE.defaultBlockState()).getBlock());
        toldOnceOnArrival();
    }

    /** The original told the comparator behind a solid block as well; here both stand in the chunk that is not there. */
    @Test
    void behindASolidBlock() throws Exception {
        level.put(EDGE.east(), Blocks.STONE.defaultBlockState());
        comparator(EDGE.east(2));
        of1122(EDGE);
        toldOnceOnArrival();
    }

    /** Several marks before the chunk is there are one update. */
    @Test
    void marksAreNotCountedUp() throws Exception {
        for (int i = 0; i < 5; i++) of1122(EDGE);
        toldOnceOnArrival();
    }

    /** The world is closed before the chunk came: what is written to the save names the place and the block that changed. */
    @Test
    void whatStillWaitsIsSaved() throws Exception {
        of1122(EDGE);
        var f = DeferredGenWrites.class.getDeclaredField("PENDING");
        f.setAccessible(true);
        var waiting = ((java.util.Map<?, ?>) ((java.util.Map<?, ?>) f.get(null)).get(level)).get(ChunkPos.asLong(5, 5));
        var of = waiting.getClass().getDeclaredField("told");
        of.setAccessible(true);
        @SuppressWarnings("unchecked")
        var updates = (java.util.Map<DeferredGenWrites.Telling, BlockState>) of.get(waiting);
        var palette = new java.util.LinkedHashMap<BlockState, Integer>();
        var saved = new it.unimi.dsi.fastutil.ints.IntArrayList();
        DeferredGenWrites.saveTold(updates, palette, saved);
        var read = new HashMap<BlockPos, BlockState>();
        DeferredGenWrites.eachTold(saved.toIntArray(), palette.keySet().toArray(BlockState[]::new), read::put);
        assertEquals(java.util.Map.of(EDGE.east(), Blocks.FURNACE.defaultBlockState()), read);
        everythingArrives();
    }

    /** Away from the edge, and with every chunk there, nothing is put off. */
    @Test
    void nothingIsPutOffOtherwise() throws Exception {
        of1122(EDGE.west(5));
        for (int x = 3; x <= 5; x++) for (int z = 4; z <= 6; z++) chunks.done(x, z);
        of1122(EDGE);
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
    }
}
