package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/** A machine that swaps its own block while its chunk goes (a furnace that goes out) and puts its tile entity back keeps what it holds. */
@ExtendWith(NumberTablesReset.class)
class TilesSwappedAtUnloadTest {
    private static final BlockPos IN = new BlockPos(3, 70, 5);
    private static BlockState LIT, OUT;

    private BlocksLevel level;
    private LevelChunk going;
    private ChestBlockEntity tile;
    /** For each block set at {@link #IN}: whether the one that goes keeps quiet. */
    private final List<Boolean> quiet = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        LIT = Blocks.CHEST.defaultBlockState();
        OUT = Blocks.TRAPPED_CHEST.defaultBlockState();
    }

    @BeforeEach
    void aChunkWithAChest() throws ReflectiveOperationException {
        level = newLevel();
        going = Allocated.of(LevelChunk.class);
        var sections = new LevelChunkSection[24];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = Allocated.of(LevelChunkSection.class);
            Allocated.set(sections[i], LevelChunkSection.class, "states",
                    new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES));
        }
        tile = new ChestBlockEntity(IN, LIT);
        Allocated.set(going, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        Allocated.set(going, ChunkAccess.class, "sections", sections);
        Allocated.set(going, ChunkAccess.class, "levelHeightAccessor", level);
        Allocated.set(going, ChunkAccess.class, "blockEntities", new HashMap<>(Map.of(IN, tile)));
        Allocated.set(going, ChunkAccess.class, "pendingBlockEntities", new HashMap<>());
        Allocated.set(going, LevelChunk.class, "level", level);
        going.getSection(going.getSectionIndex(70)).setBlockState(3, 70 & 15, 5, LIT);
        level.madeTiles.put(IN, tile);
    }

    private BlocksLevel newLevel() throws ReflectiveOperationException {
        var made = BlocksLevel.of(Map.of(IN, LIT)).withServer().writable();
        made.madeTiles = new HashMap<>();
        made.whenSet = (pos, state) -> {
            if (pos.equals(IN)) quiet.add(UnloadingChunk.swaps(made, pos));
            made.madeTiles.remove(pos); // another block, another block entity
        };
        return made;
    }

    private void leaving(Runnable callback) {
        UnloadingChunk.tiles(level, going, () -> UnloadingChunk.leaving(callback));
    }

    private static ResourceKey<LootTable> table(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.withDefaultNamespace(name));
    }

    private static void load(ServerLevel level) throws ReflectiveOperationException {
        var place = DeferredGenWrites.class.getDeclaredMethod("place", ServerLevel.class, long.class);
        place.setAccessible(true);
        place.invoke(null, level, ChunkPos.asLong(0, 0));
    }

    private static ListTag saved(ServerLevel level) throws ReflectiveOperationException {
        var of = DeferredGenWrites.class.getDeclaredMethod("tileContents", ServerLevel.class);
        of.setAccessible(true);
        return (ListTag) of.invoke(null, level);
    }

    private void holds(BlocksLevel in, String table) {
        assertSame(OUT, in.getBlockState(IN));
        BlockEntity now = in.getBlockEntity(IN);
        assertEquals(table(table), ((ChestBlockEntity) now).getLootTable());
    }

    @Test
    void whatTheMachineHoldsGoesOnInTheOtherBlock() throws Exception {
        leaving(() -> {
            NeighbourUpdates.setBlock(level, IN, OUT, 3);
            UnloadingChunk.tileSet(level, IN);
            tile.setLootTable(table("changed_after"));
        });
        load(level);
        holds(level, "changed_after");
        assertEquals(List.of(true), quiet, "the block that goes drops nothing");
        assertEquals(false, UnloadingChunk.swaps(level, IN), "a block that is broken later drops as ever");
    }

    @Test
    void itIsKeptOverASave() throws Exception {
        leaving(() -> {
            tile.setLootTable(table("held"));
            NeighbourUpdates.setBlock(level, IN, OUT, 3);
            UnloadingChunk.tileSet(level, IN);
        });
        var saved = saved(level);
        assertEquals(1, saved.size());
        var next = newLevel();
        DeferredGenWrites.whenLoadedAgain(next, IN, OUT);
        var restore = DeferredGenWrites.class.getDeclaredMethod("restoreTiles", ServerLevel.class, ListTag.class, HolderLookup.Provider.class);
        restore.setAccessible(true);
        assertEquals(1, restore.invoke(null, next, saved, next.registryAccess()));
        assertEquals(saved, saved(next), "a second restart keeps it too");
        load(next);
        holds(next, "held");
        assertEquals(List.of(true), quiet);
    }

    /** A machine that takes its block away and leaves no tile entity is broken: its contents drop. */
    @Test
    void withoutATileEntityPutBackTheBlockBreaks() throws Exception {
        leaving(() -> NeighbourUpdates.setBlock(level, IN, OUT, 3));
        load(level);
        assertSame(OUT, level.getBlockState(IN));
        assertEquals(List.of(false), quiet);
    }

    @Test
    void anotherBlockWrittenLaterEndsIt() throws Exception {
        leaving(() -> {
            NeighbourUpdates.setBlock(level, IN, OUT, 3);
            UnloadingChunk.tileSet(level, IN);
        });
        DeferredGenWrites.whenLoadedAgain(level, IN, Blocks.STONE.defaultBlockState());
        assertEquals(0, saved(level).size());
        load(level);
        assertSame(Blocks.STONE.defaultBlockState(), level.getBlockState(IN));
        assertEquals(List.of(false), quiet);
    }

    private static BlockState out(net.minecraft.core.Direction front) {
        return OUT.setValue(net.minecraft.world.level.block.ChestBlock.FACING, front);
    }

    /** The block at {@link #IN} turns south as soon as it stands there, as {@code onBlockAdded} of an old furnace does. */
    private void turnsWhenAdded() throws ReflectiveOperationException {
        var turned = new boolean[1];
        var before = level.whenSet;
        level.whenSet = (pos, state) -> {
            before.accept(pos, state);
            if (pos.equals(IN)) turned[0] = !turned[0] && state.is(OUT.getBlock());
        };
        level.afterSet = (pos, state) -> {
            if (pos.equals(IN) && turned[0]) level.put(IN, out(net.minecraft.core.Direction.SOUTH));
        };
    }

    private legacyconnector.v1_7_10.net.minecraft.world.World world1710() {
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
    }

    /** The mod's {@code setBlock}; what it reads there next is the chunk that goes, as in the game. */
    private void swapsToNorth() {
        NeighbourUpdates.setBlock(level, IN, out(net.minecraft.core.Direction.NORTH), 3);
        assertSame(out(net.minecraft.core.Direction.NORTH), going.getBlockState(IN));
        level.put(IN, going.getBlockState(IN));
    }

    /** The chunk comes back as it was saved, with the block from before the swap. */
    private void loadAsSaved(BlockState block) throws ReflectiveOperationException {
        level.put(IN, block);
        load(level);
    }

    /** 1.7.10: {@code setBlock}, whose {@code onBlockAdded} picks a direction, then {@code setBlockMetadataWithNotify}, then the tile entity. */
    @Test
    void theMetadataWrittenAfterTheBlockCounts() throws Exception {
        turnsWhenAdded();
        leaving(() -> {
            swapsToNorth();
            world1710().setBlockMetadataWithNotify(3, 70, 5, 4, 2);
            UnloadingChunk.tileSet(level, IN);
            tile.setLootTable(table("held"));
        });
        loadAsSaved(LIT);
        assertSame(out(net.minecraft.core.Direction.WEST), level.getBlockState(IN));
        assertEquals(table("held"), ((ChestBlockEntity) level.getBlockEntity(IN)).getLootTable());
    }

    /** The metadata is the one the block was written with already: the old game wrote it all the same, because {@code onBlockAdded} had turned the block. */
    @Test
    void theSameMetadataWrittenAgainCounts() throws Exception {
        turnsWhenAdded();
        leaving(() -> {
            swapsToNorth();
            world1710().setBlockMetadataWithNotify(3, 70, 5, 2, 2);
        });
        loadAsSaved(LIT);
        assertSame(out(net.minecraft.core.Direction.NORTH), level.getBlockState(IN));
    }

    @Test
    void aTileEntityPutBackBeforeTheMetadataStays() throws Exception {
        turnsWhenAdded();
        leaving(() -> {
            tile.setLootTable(table("held"));
            swapsToNorth();
            UnloadingChunk.tileSet(level, IN);
            world1710().setBlockMetadataWithNotify(3, 70, 5, 4, 2);
        });
        loadAsSaved(LIT);
        assertSame(out(net.minecraft.core.Direction.WEST), level.getBlockState(IN));
        assertEquals(table("held"), ((ChestBlockEntity) level.getBlockEntity(IN)).getLootTable());
    }

    /** Without a swap the block that stands there is only turned. */
    @Test
    void theMetadataOfABlockThatStaysIsKept() throws Exception {
        leaving(() -> world1710().setBlockMetadataWithNotify(3, 70, 5, 4, 2));
        load(level);
        assertSame(LIT.setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.WEST), level.getBlockState(IN));
    }

    /** What the block alone is written with gives way to its {@code onBlockAdded}, as ever. */
    @Test
    void withoutAMetadataWriteTheBlockTurnsItself() throws Exception {
        turnsWhenAdded();
        leaving(() -> NeighbourUpdates.setBlock(level, IN, out(net.minecraft.core.Direction.NORTH), 3));
        load(level);
        assertSame(out(net.minecraft.core.Direction.SOUTH), level.getBlockState(IN));
    }

    /** 1.12.2's {@code BlockFurnace.setState}: the same state twice, the second time over what {@code onBlockAdded} made of it. */
    @Test
    void a1122StateWrittenTwiceCounts() throws Exception {
        var block = new legacyconnector.v1_12_2.net.minecraft.block.Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK) {};
        block.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("swapped", "turning"));
        var modern = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock(block, BlockBehaviour.Properties.of());
        block.mcc$modern = modern;
        var meta = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block.META;
        for (BlockState state : modern.getStateDefinition().getPossibleStates()) if (Block.getId(state) <= 0) Block.BLOCK_STATE_REGISTRY.add(state);
        BlockState written = modern.defaultBlockState().setValue(meta, 2), turned = modern.defaultBlockState().setValue(meta, 3);
        for (int times = 1; times <= 2; times++) {
            level = newLevel();
            going.getSection(going.getSectionIndex(70)).setBlockState(3, 70 & 15, 5, LIT);
            Allocated.set(going, LevelChunk.class, "level", level);
            level.madeTiles.put(IN, tile);
            var first = new boolean[] {true};
            level.afterSet = (pos, state) -> {
                if (pos.equals(IN) && first[0]) level.put(IN, turned);
                first[0] = false;
            };
            int writes = times;
            leaving(() -> {
                for (int i = 0; i < writes; i++) NeighbourUpdates.setBlock(level, IN, written, 3);
            });
            first[0] = true;
            loadAsSaved(LIT);
            assertSame(times == 1 ? turned : written, level.getBlockState(IN));
        }
    }

    @Test
    void the1710WorldTellsOfIt() throws Exception {
        tile.setItem(4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 3)); // a loot table would be rolled for the view
        leaving(() -> {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            var held = world.getTileEntity(3, 70, 5);
            NeighbourUpdates.setBlock(level, IN, OUT, 3);
            world.setTileEntity(3, 70, 5, held);
        });
        load(level);
        assertSame(OUT, level.getBlockState(IN));
        var held = ((ChestBlockEntity) level.getBlockEntity(IN)).getItem(4);
        assertSame(net.minecraft.world.item.Items.STICK, held.getItem());
        assertEquals(3, held.getCount());
    }

    @Test
    void the1122WorldTellsOfIt() throws Exception {
        tile.setLootTable(table("held"));
        leaving(() -> {
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
            var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 70, 5);
            var held = world.getTileEntity(at);
            NeighbourUpdates.setBlock(level, IN, OUT, 3);
            world.setTileEntity(at, held);
        });
        load(level);
        holds(level, "held");
    }

    @Test
    void a1710BlockThatIsSwappedDoesNotBreak() {
        var broke = new ArrayList<String>();
        var block = new legacyconnector.v1_7_10.net.minecraft.block.Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {
            @Override
            public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block old, int meta) {
                broke.add("broke");
            }
        };
        block.mcc$modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(block).block();
        breaksOnlyWhenNotSwapped(((Block) block.mcc$modern).defaultBlockState(), broke);
    }

    @Test
    void a1122BlockThatIsSwappedDoesNotBreak() {
        var broke = new ArrayList<String>();
        var block = new legacyconnector.v1_12_2.net.minecraft.block.Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK) {
            @Override
            public void breakBlock(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                    legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
                broke.add("broke");
            }
        };
        block.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("swapped", "machine"));
        var modern = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock(block, BlockBehaviour.Properties.of());
        block.mcc$modern = modern;
        breaksOnlyWhenNotSwapped(modern.defaultBlockState(), broke);
    }

    private void breaksOnlyWhenNotSwapped(BlockState state, List<String> broke) {
        UnloadingChunk.swapping(IN, () -> {
            state.onRemove(level, IN, OUT, false);
            assertEquals(List.of(), broke);
            state.onRemove(level, IN.above(), OUT, false);
            assertEquals(List.of("broke"), broke, "one beside it breaks");
            return true;
        });
        state.onRemove(level, IN, OUT, false);
        assertEquals(List.of("broke", "broke"), broke);
    }

    /** The chunk comes back from its file: the old block and a new tile entity with what was saved before the unload. */
    private ChestBlockEntity comesBack(BlocksLevel in, String onDisk) throws ReflectiveOperationException {
        return (ChestBlockEntity) comesBack(in, onDisk, LIT);
    }

    private net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity comesBack(BlocksLevel in, String onDisk, BlockState with) throws ReflectiveOperationException {
        var again = with.is(Blocks.CHEST) ? new ChestBlockEntity(IN, with) : new net.minecraft.world.level.block.entity.BarrelBlockEntity(IN, with);
        again.setLootTable(table(onDisk));
        going.getSection(going.getSectionIndex(70)).setBlockState(3, 70 & 15, 5, with);
        in.put(IN, with);
        Allocated.set(going, ChunkAccess.class, "blockEntities", new HashMap<>(Map.of(IN, again)));
        Allocated.set(going, LevelChunk.class, "level", in);
        in.madeTiles.put(IN, again);
        try {
            var handOver = DeferredGenWrites.class.getDeclaredMethod("handOver", ServerLevel.class, LevelChunk.class);
            handOver.setAccessible(true);
            handOver.invoke(null, in, going);
        } catch (NoSuchMethodException withoutTheRepair) {
            // nothing hears of the chunk's load: the assertions say what that costs
        }
        return again;
    }

    private void swapsHolding(String table) {
        leaving(() -> {
            tile.setLootTable(table(table));
            NeighbourUpdates.setBlock(level, IN, OUT, 3);
            UnloadingChunk.tileSet(level, IN);
        });
    }

    @Test
    void whatIsDoneWhileTheSwapWaitsStays() throws Exception {
        swapsHolding("held");
        var back = comesBack(level, "on_disk");
        assertEquals(table("held"), back.getLootTable(), "the tile entity that stands there has it at once");
        back.setLootTable(table("used"));
        load(level);
        holds(level, "used");
        assertEquals(List.of(true), quiet);
    }

    @Test
    void aBlockBrokenWhileTheSwapWaitsIsNotBuiltAgain() throws Exception {
        swapsHolding("held");
        comesBack(level, "on_disk");
        level.madeTiles.remove(IN);
        level.put(IN, Blocks.AIR.defaultBlockState());
        load(level);
        assertSame(Blocks.AIR.defaultBlockState(), level.getBlockState(IN));
    }

    @Test
    void afterARestartTheContentsAreNotHandedOverTwice() throws Exception {
        swapsHolding("held");
        comesBack(level, "on_disk");
        var saved = saved(level);
        assertEquals(1, saved.size());
        var next = newLevel();
        DeferredGenWrites.whenLoadedAgain(next, IN, OUT);
        var restore = DeferredGenWrites.class.getDeclaredMethod("restoreTiles", ServerLevel.class, ListTag.class, HolderLookup.Provider.class);
        restore.setAccessible(true);
        restore.invoke(null, next, saved, next.registryAccess());
        var back = comesBack(next, "used"); // the chunk was saved with what was done before the restart
        assertEquals(table("used"), back.getLootTable());
        load(next);
        holds(next, "used");
    }

    /** Another block with a block entity of its own. */
    private static BlockState otherChest() {
        return Blocks.BARREL.defaultBlockState();
    }

    private void staysAsItIs(BlocksLevel in, BlockEntity chest, String holds) throws Exception {
        assertEquals(table(holds), ((net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) chest).getLootTable(), "nothing is handed to it");
        load(in);
        assertSame(otherChest(), in.getBlockState(IN));
        assertSame(chest, in.getBlockEntity(IN));
        assertEquals(List.of(), quiet, "it is not replaced");
        assertEquals(false, DeferredGenWrites.waits(in, IN));
        assertEquals(0, saved(in).size());
    }

    @Test
    void anotherChestPutThereSinceStaysWhenTheChunkLoadsAgain() throws Exception {
        swapsHolding("held");
        comesBack(level, "on_disk");
        staysAsItIs(level, comesBack(level, "others", otherChest()), "others");
    }

    @Test
    void anotherChestPutThereSinceStaysAfterARestart() throws Exception {
        swapsHolding("held");
        comesBack(level, "on_disk");
        var saved = saved(level);
        var next = newLevel();
        DeferredGenWrites.whenLoadedAgain(next, IN, OUT);
        var restore = DeferredGenWrites.class.getDeclaredMethod("restoreTiles", ServerLevel.class, ListTag.class, HolderLookup.Provider.class);
        restore.setAccessible(true);
        restore.invoke(null, next, saved, next.registryAccess());
        staysAsItIs(next, comesBack(next, "others", otherChest()), "others");
    }

    /** A machine that was turned or switched on since is still that machine. */
    @Test
    void theSameBlockInAnotherStateGoesOn() throws Exception {
        BlockState turned = LIT.setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.SOUTH);
        assertTrue(turned != LIT);
        swapsHolding("held");
        var back = comesBack(level, "on_disk", turned);
        assertEquals(table("held"), back.getLootTable());
        back.setLootTable(table("used"));
        load(level);
        holds(level, "used");
        assertEquals(List.of(true), quiet);
    }

    /** Before the contents were handed over at all. */
    @Test
    void anotherChestThereAtTheFirstLoadStays() throws Exception {
        swapsHolding("held");
        staysAsItIs(level, comesBack(level, "others", otherChest()), "others");
    }
}
