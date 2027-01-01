package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.ChunkViewAnchor;

/** {@code Chunk.getTileEntityMap} held every tile entity of the chunk, the game's chests too: a mod that moves blocks takes them out before it clears the block. */
class ChunkTiles1122Test {
    private static final net.minecraft.core.BlockPos CHEST = new net.minecraft.core.BlockPos(1, 64, 2), FURNACE = new net.minecraft.core.BlockPos(3, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A chunk as the game has it with the mixin that is not applied here. */
    private static final class Anchored extends LevelChunk implements ChunkViewAnchor {
        private View view;

        private Anchored() {
            super(null, null);
        }

        @Override public View mcc$anchoredView(int version) { return version == V1_12_2 ? view : null; }
        @Override public void mcc$anchorView(int version, View view) { this.view = view; }
        @Override public ChunkAccess mcc$loadedAs() { return null; }
        @Override public void mcc$loadedAs(ChunkAccess loaded) {}
    }

    private final Map<net.minecraft.core.BlockPos, BlockEntity> tiles = new HashMap<>();
    private final Map<BlockPos, TileEntity> put = new HashMap<>();
    private final World world = new World((LevelAccessor) null) {
        @Override
        public void setTileEntity(BlockPos pos, TileEntity te) {
            put.put(pos.toImmutable(), te);
        }
    };

    private LevelChunk loaded(BlocksLevel level) throws Exception {
        return filled(Allocated.of(Anchored.class), level);
    }

    private LevelChunk filled(LevelChunk chunk, BlocksLevel level) throws Exception {
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new net.minecraft.world.level.ChunkPos(0, 0));
        Allocated.set(chunk, ChunkAccess.class, "blockEntities", tiles);
        Allocated.set(chunk, ChunkAccess.class, "pendingBlockEntities", new HashMap<>());
        Allocated.set(chunk, ChunkAccess.class, "sections", new net.minecraft.world.level.chunk.LevelChunkSection[0]);
        Allocated.set(chunk, LevelChunk.class, "level", level);
        Allocated.set(chunk, LevelChunk.class, "tickersInLevel", new HashMap<>());
        Allocated.set(chunk, LevelChunk.class, "auxLightManager", new net.neoforged.neoforge.common.world.LevelChunkAuxiliaryLightManager(chunk));
        chunk.loaded = true;
        return chunk;
    }

    private Map<BlockPos, TileEntity> map() throws Exception {
        var chest = new ChestBlockEntity(CHEST, Blocks.CHEST.defaultBlockState());
        chest.setItem(4, new ItemStack(Items.DIAMOND, 7));
        tiles.put(CHEST, chest);
        tiles.put(FURNACE, new FurnaceBlockEntity(FURNACE, Blocks.FURNACE.defaultBlockState()));
        return Chunk.mcc$of(world, loaded(BlocksLevel.of(Map.of()))).getTileEntityMap();
    }

    @Test
    void theGamesOwnAreInIt() throws Exception {
        var map = map();
        assertEquals(2, map.size());
        BlockPos at = new BlockPos(1, 64, 2);
        assertTrue(map.containsKey(at));
        assertEquals(7, ((IInventory) map.get(at)).getStackInSlot(4).getCount());
        assertSame(map.get(at), map.get(at));
        assertNull(map.get(new BlockPos(1, 65, 2)));
    }

    @Test
    void oneTakenOutIsGoneFromTheChunkAndKeepsItsItems() throws Exception {
        var map = map();
        BlockEntity chest = tiles.get(CHEST);
        TileEntity taken = map.remove(new BlockPos(1, 64, 2));
        assertEquals(java.util.Set.of(FURNACE), tiles.keySet());
        assertTrue(chest.isRemoved());
        assertEquals(7, ((IInventory) taken).getStackInSlot(4).getCount());
    }

    @Test
    void aWalkThroughItTakesOut() throws Exception {
        var map = map();
        int seen = 0;
        for (var it = map.entrySet().iterator(); it.hasNext(); seen++) {
            if (it.next().getValue() instanceof TileEntityChest) it.remove();
        }
        assertEquals(2, seen);
        assertEquals(java.util.Set.of(FURNACE), tiles.keySet());
        for (var it = map.values().iterator(); it.hasNext();) {
            it.next();
            it.remove();
        }
        assertTrue(tiles.isEmpty());
        assertTrue(map.isEmpty());
    }

    @Test
    void onePutInGoesToTheWorld() throws Exception {
        var map = map();
        TileEntity tile = new TileEntityChest();
        BlockPos at = new BlockPos(5, 64, 2);
        tile.setPos(at);
        map.put(at, tile);
        assertEquals(Map.of(at, tile), put);
        map.clear();
        assertTrue(tiles.isEmpty());
    }

    /** A tile entity that notes what it is told. */
    private static final class Told extends TileEntity implements legacyconnector.v1_12_2.net.minecraft.util.ITickable {
        private final java.util.List<String> told = new java.util.ArrayList<>();

        @Override public void update() { told.add("update"); }
        @Override public void onChunkUnload() { told.add("unload"); }
        @Override public void invalidate() { told.add("invalidate"); }
    }

    private org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host(Told tile) throws Exception {
        var host = Allocated.of(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.class);
        Allocated.set(host, org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.class, "legacy", tile);
        Allocated.set(host, BlockEntity.class, "worldPosition", FURNACE.above());
        tile.mcc$host = host;
        return host;
    }

    /** 1.12.2 only told them that the chunk unloads and stopped their ticking; the chests and what is in them stayed in the chunk. */
    @Test
    void thoseMarkedForRemovalStayInTheChunk() throws Exception {
        var level = BlocksLevel.of(Map.of(CHEST, Blocks.CHEST.defaultBlockState(), FURNACE, Blocks.FURNACE.defaultBlockState())).withServer();
        Allocated.set(level, net.minecraft.world.level.Level.class, "thread", Thread.currentThread());
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        World here = new World(level) {};
        map();
        var before = Map.copyOf(tiles);
        LevelChunk chunk = filled(level.getChunkSource().getChunkNow(0, 0), level); // the one the level finds them in
        for (var tile : tiles.values()) tile.setLevel(level);
        assertSame(tiles.get(CHEST), level.getBlockEntity(CHEST));
        try {
            here.markTileEntitiesInChunkForRemoval(Chunk.mcc$of(here, chunk));
            here.mcc$dropMarked();
        } finally {
            assertEquals(before, tiles, "what the chunk holds");
        }
        assertSame(before.get(CHEST), level.getBlockEntity(CHEST));
        assertEquals(false, tiles.get(CHEST).isRemoved());
        assertEquals(7, ((ChestBlockEntity) tiles.get(CHEST)).getItem(4).getCount());
    }

    @Test
    void oneMarkedForRemovalStopsTicking() throws Exception {
        World here = new World(BlocksLevel.of(Map.of())) {};
        var tile = new Told();
        host(tile);
        here.markTileEntityForRemoval(tile);
        assertEquals(java.util.List.of(), tile.told, "it goes after the tick");
        here.mcc$dropMarked();
        here.mcc$dropMarked();
        assertEquals(java.util.List.of("unload"), tile.told);
        assertTrue(tile.mcc$untickable && tile.mcc$unlisted);
        World.mcc$get$tickableTileEntities(world).add(tile); // any world's: this one's is made of a chunk map, which a test has not
        assertEquals(false, tile.mcc$untickable);
        World.mcc$get$tileEntitiesToBeRemoved(here).add(tile);
        here.mcc$dropMarked();
        assertEquals(java.util.List.of("unload", "unload"), tile.told);
        assertTrue(tile.mcc$untickable);
    }

    /** One that fails in onChunkUnload is dropped, and so is the next. */
    @Test
    void oneThatFailsKeepsNoOtherMarked() throws Exception {
        World here = new World(BlocksLevel.of(Map.of())) {};
        var failing = new TileEntity() {
            @Override public void onChunkUnload() { throw new IllegalStateException("test"); }
        };
        var next = new Told();
        here.markTileEntityForRemoval(failing);
        here.markTileEntityForRemoval(next);
        here.mcc$dropMarked();
        assertEquals(java.util.List.of("unload"), next.told);
        assertTrue(failing.mcc$unlisted && next.mcc$unlisted);
        assertTrue(World.mcc$get$tileEntitiesToBeRemoved(here).isEmpty());
    }

    /** A chunk that notes whose ticker is taken and given. */
    private static final class Tickers extends LevelChunk implements org.kylebeep.legacyconnector.mixin.LevelChunkTickerAccess {
        private java.util.List<String> done;

        private Tickers() {
            super(null, null);
        }

        @Override public void legacyconnector$removeBlockEntityTicker(net.minecraft.core.BlockPos pos) { done.add("taken " + pos.toShortString()); }
        @Override public <T extends BlockEntity> void updateBlockEntityTicker(T tile) { done.add("given " + tile.getBlockPos().toShortString()); }
    }

    private static final class OneTile extends net.minecraft.server.level.ServerLevel {
        private Tickers chunk;
        private BlockEntity tile;

        private OneTile() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override public long getSeed() { return 0; }
        @Override public boolean isLoaded(net.minecraft.core.BlockPos pos) { return true; }
        @Override public BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) { return tile; }
        @Override public LevelChunk getChunkAt(net.minecraft.core.BlockPos pos) { return chunk; }
    }

    /** The game's own furnace is ticked by its chunk: it stops when it is dropped, and burns again once a mod puts it back. */
    @Test
    void aFurnaceOfTheGameLosesItsTickerUntilItIsPutBack() throws Exception {
        var level = Allocated.of(OneTile.class);
        level.chunk = Allocated.of(Tickers.class);
        level.chunk.done = new java.util.ArrayList<>();
        var furnace = new FurnaceBlockEntity(FURNACE, Blocks.FURNACE.defaultBlockState());
        furnace.setLevel(level);
        level.tile = furnace;
        var tile = new Told();
        tile.setPos(new BlockPos(3, 64, 2));
        tile.mcc$host = furnace;
        world.markTileEntityForRemoval(tile);
        assertEquals(java.util.List.of(), level.chunk.done);
        world.mcc$dropMarked();
        assertEquals(java.util.List.of("taken 3, 64, 2"), level.chunk.done);
        world.addTileEntity(tile);
        assertEquals(java.util.List.of("taken 3, 64, 2", "given 3, 64, 2"), level.chunk.done);
        world.addTileEntity(tile);
        assertEquals(2, level.chunk.done.size(), "it was not dropped");
        world.markTileEntityForRemoval(tile);
        world.mcc$dropMarked();
        var ticked = World.mcc$get$tickableTileEntities(world);
        ticked.add(tile);
        ticked.add(tile);
        assertEquals(java.util.List.of("taken 3, 64, 2", "given 3, 64, 2"), level.chunk.done.subList(2, level.chunk.done.size()), "put back into the ticked ones only");
    }

    /** A mod's own world: marked while the mod walks through the list, out of it after that. */
    @Test
    void oneMarkedInAModsOwnWorldLeavesTheList() {
        var one = new Told();
        var two = new Told();
        var list = World.mcc$get$loadedTileEntityList(world);
        list.add(one);
        list.add(two);
        for (TileEntity t : list) if (t == one) world.markTileEntityForRemoval(t);
        world.mcc$dropMarked();
        assertEquals(java.util.List.of(two), World.mcc$get$loadedTileEntityList(world));
        assertEquals(java.util.List.of("unload"), one.told);
        assertEquals(java.util.List.of(), two.told);
    }

    /** The chunk of an event is the one the world answers. */
    @Test
    void aServersChunkIsOneObject() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        World here = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), other = new World(level) {};
        LevelChunk chunk = loaded(level);
        Chunk first = Chunk.mcc$of(here, chunk);
        assertSame(first, Chunk.mcc$of(here, chunk));
        assertSame(first.getTileEntityMap(), Chunk.mcc$of(here, chunk).getTileEntityMap());
        assertNotSame(first, Chunk.mcc$of(other, chunk));
        assertSame(other, Chunk.mcc$of(other, chunk).getWorld());
        assertSame(first, Chunk.mcc$of(here, chunk));
        assertNotSame(first, Chunk.mcc$of(here, loaded(level)));
        org.junit.jupiter.api.Assertions.assertNotEquals(first, Chunk.mcc$of(here, loaded(level)), "a chunk that is loaded again is another one");
    }
}
