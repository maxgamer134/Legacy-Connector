package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.WaitingBlockReach;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** A block that waits for land further away keeps everything that belongs to its position with it: tile data, metadata, later writes, updates. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class WaitingBlockDataTest {
    private static final String LOOT = "minecraft:chests/simple_dungeon";
    /** In the middle of chunk 4, 5: what is right beside it is in the chunk itself. */
    private static final BlockPos POS = new BlockPos(72, 64, 88);

    private ChunkInTheMaking chunks;
    private BlocksLevel level;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    void land() throws Exception {
        chunks = land(4, 5);
        level = chunks.level;
    }

    @AfterEach
    void forget() throws Exception {
        var forget = WaitingBlockReach.class.getDeclaredMethod("forget");
        forget.setAccessible(true);
        forget.invoke(null);
    }

    /** A level of which only one chunk is loaded. */
    private static ChunkInTheMaking land(int x, int z) throws Exception {
        var made = ChunkInTheMaking.of(Biomes.PLAINS);
        made.level.writable();
        made.level.madeTiles = new HashMap<>();
        made.done(x, z);
        return made;
    }

    /** What happens when a block of the kind is placed the first time and looks for its controller two chunks away. */
    private void looksFar(Block block) {
        WaitingBlockReach.placing(level, block, 72, 88, () -> WaitingBlockReach.missing(level, 6, 5));
        assertEquals(32, WaitingBlockReach.of(block));
    }

    private static void tick(ServerLevel level) throws Exception {
        var f = net.minecraft.util.thread.BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        f.setAccessible(true);
        var tasks = (java.util.Queue<?>) f.get(level.getServer());
        for (int left = tasks.size(); left > 0; left--) ((Runnable) tasks.remove()).run();
        assertEquals(0, tasks.size(), "nothing asks for a look again and again");
    }

    private static Object call(String method, Class<?>[] types, Object... arguments) throws Exception {
        var m = DeferredGenWrites.class.getDeclaredMethod(method, types);
        m.setAccessible(true);
        return m.invoke(null, arguments);
    }

    /** All the land around is loaded, chunk by chunk as the game does it. */
    private static void everythingArrives(ChunkInTheMaking chunks) throws Exception {
        for (int x = 1; x <= 7; x++) {
            for (int z = 2; z <= 8; z++) {
                chunks.done(x, z);
                call("arrived", new Class<?>[] {ServerLevel.class, long.class}, chunks.level, ChunkPos.pack(x, z));
                tick(chunks.level);
            }
        }
    }

    private static void chest(ServerLevel level, BlockPos pos) {
        var loot = new CompoundTag();
        loot.putString("LootTable", LOOT);
        DeferredGenWrites.block(level, pos, Blocks.CHEST.defaultBlockState());
        assertEquals("stand-in", DeferredGenWrites.tile(level, pos, s -> "stand-in", be -> be.loadCustomOnly(loot, level.registryAccess()), s -> loot));
    }

    private static String loot(BlocksLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ChestBlockEntity chest && chest.getLootTable() != null ? chest.getLootTable().identifier().toString() : null;
    }

    @Test
    void theTileDataComesWithTheBlock() throws Exception {
        looksFar(Blocks.CHEST);
        chest(level, POS);
        tick(level);
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock(), "the land it looks at is not there");
        assertEquals("stand-in", DeferredGenWrites.standIn(level, POS));
        everythingArrives(chunks);
        assertSame(Blocks.CHEST, level.getBlockState(POS).getBlock());
        assertEquals(LOOT, loot(level, POS));
        assertNull(DeferredGenWrites.standIn(level, POS));
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
    }

    /** Placing the first of its kind is what shows that it looks far: its tile must not stay empty for that. */
    @Test
    void theFirstOfItsKindIsFilledAtOnce() throws Exception {
        chest(level, POS);
        Allocated.set(level, BlocksLevel.class, "blocks", new HashMap<BlockPos, BlockState>() {
            @Override
            public BlockState put(BlockPos p, BlockState state) {
                if (state.is(Blocks.CHEST)) WaitingBlockReach.missing(level, 6, 5); // while it is placed, before its data is put in
                return super.put(p, state);
            }
        });
        tick(level);
        assertEquals(32, WaitingBlockReach.of(Blocks.CHEST));
        assertEquals(LOOT, loot(level, POS));
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
    }

    /** Writes over a Beta block wait one by one, in order. */
    @SuppressWarnings("unchecked")
    private void waitingOneByOne() throws Exception {
        var f = DeferredGenWrites.class.getDeclaredField("STATES");
        f.setAccessible(true);
        ((Map<ServerLevel, Map<BlockPos, BlockState>>) f.get(null)).computeIfAbsent(level, l -> new java.util.concurrent.ConcurrentHashMap<>())
                .put(POS, Blocks.DIRT.defaultBlockState());
    }

    @Test
    void aMetadataChangeWaitsForItsBlock() throws Exception {
        waitingOneByOne();
        looksFar(Blocks.FURNACE);
        DeferredGenWrites.block(level, POS, Blocks.FURNACE.defaultBlockState());
        DeferredGenWrites.meta(level, POS, 5);
        tick(level);
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock());
        everythingArrives(chunks);
        assertSame(Blocks.FURNACE, level.getBlockState(POS).getBlock());
        assertEquals(Direction.EAST, level.getBlockState(POS).getValue(HorizontalDirectionalBlock.FACING));
    }

    @Test
    void theLastOfTwoWritesStaysTheLast() throws Exception {
        waitingOneByOne();
        looksFar(Blocks.CHEST);
        DeferredGenWrites.block(level, POS, Blocks.CHEST.defaultBlockState());
        DeferredGenWrites.block(level, POS, Blocks.BRICKS.defaultBlockState());
        tick(level);
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock(), "the bricks come after the chest");
        everythingArrives(chunks);
        assertSame(Blocks.BRICKS, level.getBlockState(POS).getBlock());
    }

    @Test
    void theUpdatesOfAWaitingBlockWaitToo() throws Exception {
        looksFar(Blocks.REDSTONE_LAMP);
        DeferredGenWrites.block(level, POS, Blocks.REDSTONE_LAMP.defaultBlockState());
        DeferredGenWrites.updateRedstoneWhenLoaded(level, POS, Blocks.REDSTONE_LAMP.defaultBlockState());
        DeferredGenWrites.updateWhenLoaded(level, POS, Blocks.STONE.defaultBlockState());
        tick(level);
        assertEquals(1, ((long[]) call("redstoneUpdates", new Class<?>[] {ServerLevel.class}, level)).length);
        everythingArrives(chunks);
        assertSame(Blocks.REDSTONE_LAMP, level.getBlockState(POS).getBlock());
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
    }

    /** A chunk in which something waits for far land takes new blocks as any loaded chunk does. */
    @Test
    void aNewWriteDoesNotWaitBehindIt() throws Exception {
        looksFar(Blocks.CHEST);
        chest(level, POS);
        tick(level);
        DeferredGenWrites.block(level, POS.above(), Blocks.BRICKS.defaultBlockState());
        tick(level);
        assertSame(Blocks.BRICKS, level.getBlockState(POS.above()).getBlock());
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock());
        everythingArrives(chunks);
        assertEquals(LOOT, loot(level, POS));
    }

    /** Beta's writes keep a saved record each, which goes when they are placed. */
    private static org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData records(ServerLevel level, org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData data) throws Exception {
        var f = org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.class.getDeclaredField("LIVE");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        var live = (Map<ServerLevel, org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData>) f.get(null);
        live.put(level, data);
        return data;
    }

    @Test
    void betaPlacementLearnsWhatItsBlockReads() throws Exception {
        var records = records(level, new org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData());
        Allocated.set(level, BlocksLevel.class, "blocks", new HashMap<BlockPos, BlockState>() {
            @Override
            public BlockState put(BlockPos p, BlockState state) {
                if (state.is(Blocks.BRICKS)) WaitingBlockReach.missing(level, 6, 5);
                return super.put(p, state);
            }
        });
        DeferredGenWrites.interceptedBlock(level, POS, Blocks.BRICKS.defaultBlockState());
        tick(level);
        assertSame(Blocks.BRICKS, level.getBlockState(POS).getBlock());
        assertEquals(32, WaitingBlockReach.of(Blocks.BRICKS));
        assertEquals(0, records.entries().size());

        DeferredGenWrites.interceptedBlock(level, POS.above(), Blocks.BRICKS.defaultBlockState());
        tick(level);
        assertSame(Blocks.AIR, level.getBlockState(POS.above()).getBlock());
        everythingArrives(chunks);
        assertSame(Blocks.BRICKS, level.getBlockState(POS.above()).getBlock());
    }

    @Test
    void aBetaBlockWaitsWithItsTile() throws Exception {
        var records = records(level, new org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData());
        looksFar(Blocks.CHEST);
        var loot = new CompoundTag();
        loot.putString("LootTable", LOOT);
        DeferredGenWrites.interceptedBlock(level, POS, Blocks.CHEST.defaultBlockState());
        assertEquals("stand-in", DeferredGenWrites.interceptedTile(level, POS, s -> "stand-in", be -> be.loadCustomOnly(loot, level.registryAccess())));
        tick(level);
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock());
        assertEquals(2, records.entries().size(), "both records stay in the save");
        everythingArrives(chunks);
        assertSame(Blocks.CHEST, level.getBlockState(POS).getBlock());
        assertEquals(LOOT, loot(level, POS));
        assertEquals(0, records.entries().size());
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
        assertNull(DeferredGenWrites.standIn(level, POS));
    }

    @Test
    void betaWritesToOnePlaceKeepTheirOrder() throws Exception {
        var records = records(level, new org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData());
        looksFar(Blocks.CHEST);
        DeferredGenWrites.interceptedBlock(level, POS, Blocks.CHEST.defaultBlockState());
        DeferredGenWrites.interceptedBlock(level, POS, Blocks.BRICKS.defaultBlockState());
        DeferredGenWrites.interceptedBlock(level, POS.above(), Blocks.CHEST.defaultBlockState());
        DeferredGenWrites.block(level, POS.above(), Blocks.BRICKS.defaultBlockState());
        DeferredGenWrites.interceptedBlock(level, POS.below(), Blocks.STONE.defaultBlockState());
        tick(level);
        assertSame(Blocks.STONE, level.getBlockState(POS.below()).getBlock(), "nothing holds this one");
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock());
        assertSame(Blocks.AIR, level.getBlockState(POS.above()).getBlock());
        assertEquals(3, records.entries().size());
        everythingArrives(chunks);
        assertSame(Blocks.BRICKS, level.getBlockState(POS).getBlock());
        assertSame(Blocks.BRICKS, level.getBlockState(POS.above()).getBlock());
        assertEquals(0, records.entries().size());
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
    }

    @Test
    void aBetaBlockThatWaitsIsPlacedAfterARestart() throws Exception {
        var records = records(level, new org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData());
        looksFar(Blocks.CHEST);
        DeferredGenWrites.interceptedBlock(level, POS, Blocks.CHEST.defaultBlockState());
        tick(level);
        var after = land(4, 5);
        var saved = records(after.level, org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.load(records.save(new CompoundTag(), null), null));
        for (var e : saved.entries()) DeferredGenWrites.restoreIntercepted(after.level, e.sequence(), e.position(), e.state(), e.attachment(), saved.tile(e.position()));
        tick(after.level);
        assertSame(Blocks.AIR, after.level.getBlockState(POS).getBlock());
        everythingArrives(after);
        assertSame(Blocks.CHEST, after.level.getBlockState(POS).getBlock());
        assertEquals(0, saved.entries().size());
    }

    @Test
    void whatIsHeldBackIsCounted() throws Exception {
        String before = DeferredGenWrites.stats();
        looksFar(Blocks.CHEST);
        DeferredGenWrites.block(level, POS, Blocks.CHEST.defaultBlockState());
        DeferredGenWrites.block(level, POS.offset(64, 0, 0), Blocks.CHEST.defaultBlockState()); // its own chunk is not there
        tick(level);
        assertEquals(held(before) + 1, held(DeferredGenWrites.stats()));
        everythingArrives(chunks);
        assertEquals(held(before), held(DeferredGenWrites.stats()));
    }

    private static int held(String stats) {
        var m = java.util.regex.Pattern.compile(" held=(\\d+) ").matcher(stats);
        assertEquals(true, m.find(), stats);
        return Integer.parseInt(m.group(1));
    }

    static class Part extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        Part() {
            super(Material.rock);
        }

        @Override
        public void onBlockAdded(World world, int x, int y, int z) {
            if (world.isAirBlock(x, y - 1, z)) world.setBlockToAir(x, y, z);
        }
    }

    private static BlockState part() {
        var block = new Part();
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        BlockState state = BlockBridge.toModern(block, 0);
        if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        return state;
    }

    /** The second part takes itself away when the first, which was to stand before it, is still missing. */
    @Test
    void partsThatLookForEachOtherWaitTogether() throws Exception {
        BlockState first = part(), second = part();
        looksFar(first.getBlock());
        DeferredGenWrites.block(level, POS, first);
        DeferredGenWrites.block(level, POS.above(), second);
        DeferredGenWrites.block(level, POS.below(), Blocks.BRICKS.defaultBlockState());
        tick(level);
        assertSame(Blocks.BRICKS, level.getBlockState(POS.below()).getBlock());
        assertSame(Blocks.AIR, level.getBlockState(POS).getBlock());
        assertSame(Blocks.AIR, level.getBlockState(POS.above()).getBlock());
        everythingArrives(chunks);
        assertSame(first, level.getBlockState(POS));
        assertSame(second, level.getBlockState(POS.above()));
    }

    /** The land never came before the server stopped: the block and its contents are placed after the restart. */
    @Test
    void aSaveWhileItWaitsKeepsBoth(@TempDir Path saves) throws Exception {
        looksFar(Blocks.CHEST);
        chest(level, POS);
        tick(level);
        try (var access = LevelStorageSource.createDefault(saves).createAccess("world")) {
            Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access);
            DeferredGenWrites.save(level);
            var after = land(4, 5);
            Allocated.set(after.level.getServer(), MinecraftServer.class, "storageSource", access);
            call("restore", new Class<?>[] {ServerLevel.class}, after.level);
            tick(after.level);
            assertSame(Blocks.AIR, after.level.getBlockState(POS).getBlock());
            everythingArrives(after);
            assertSame(Blocks.CHEST, after.level.getBlockState(POS).getBlock());
            assertEquals(LOOT, loot(after.level, POS));
        }
    }
}
