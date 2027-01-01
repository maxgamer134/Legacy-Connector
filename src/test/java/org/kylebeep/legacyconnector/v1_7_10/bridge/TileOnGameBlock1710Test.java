package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.GuestDispenser;
import org.kylebeep.legacyconnector.core.LeftHost;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;

/** {@code World.setTileEntity} with a mod's own furnace on the game's furnace block: 1.7.10's chunk took it, the world ticked it and it was saved under its own id. */
class TileOnGameBlock1710Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    public static class ModFurnace extends TileEntityFurnace {
        public int ticks, mark;

        @Override
        public void updateEntity() {
            ticks++;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            mark = tag.getInteger("Mark");
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("Mark", mark);
        }
    }

    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.LentDrops.reader("1.7.10", org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity::mcc$stack);
        TileEntityBridge.addMapping(ModFurnace.class, "legacytest:guest_furnace_1710");
        TileEntityBridge.addMapping(ModHead.class, "legacytest:guest_head_1710");
        TileEntityBridge.addMapping(ModDispenser.class, "legacytest:guest_dispenser_1710");
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, GuestTiles1710.blocks().toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        if (type != null) type.set(null, before);
    }

    private static BlocksLevel level() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.FURNACE.defaultBlockState()), false);
        level.recipes = new net.minecraft.world.item.crafting.RecipeManager(level.registryAccess());
        return level;
    }

    private static ModFurnace put(BlocksLevel level) {
        var tile = new ModFurnace();
        tile.mark = 9;
        tile.setInventorySlotContents(0, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.IRON_ORE, 5)));
        World.mcc$wrap((Level) level).setTileEntity(1, 64, 2, tile);
        return tile;
    }

    @Test
    void itStandsInTheBlockAndTicks() throws Exception {
        var level = level();
        var tile = put(level);
        assertSame(tile, World.mcc$wrap((Level) level).getTileEntity(1, 64, 2));
        assertInstanceOf(LegacyBlockEntity.class, level.getBlockEntity(AT)).tick();
        assertEquals(1, tile.ticks);
    }

    @Test
    void itIsSavedAndReadUnderItsOwnId() throws Exception {
        var level = level();
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        assertEquals("legacytest:guest_furnace_1710", saved.getCompound("legacy").getString("id"));
        var again = new LegacyBlockEntity(AT, Blocks.FURNACE.defaultBlockState());
        again.loadWithComponents(saved, level.registryAccess());
        again.setLevel(level);
        var tile = assertInstanceOf(ModFurnace.class, again.legacy());
        assertEquals(9, tile.mark);
        assertEquals(5, tile.getStackInSlot(0).mcc$count());
    }

    private static World world(BlocksLevel level) {
        return World.mcc$wrap((Level) level);
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack ore(int count) {
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.IRON_ORE, count));
    }

    /** The game's furnace with the player's ore in it. */
    private static FurnaceBlockEntity filled(BlocksLevel level, int count) {
        var game = assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        game.setItem(0, new ItemStack(Items.IRON_ORE, count));
        return game;
    }

    @Test
    void whatTheGamesFurnaceHeldDoesNotGoOverByItself() throws Exception {
        var level = level();
        filled(level, 7);
        var tile = new ModFurnace();
        world(level).setTileEntity(1, 64, 2, tile);
        assertSame(tile, world(level).getTileEntity(1, 64, 2));
        for (int slot = 0; slot < 3; slot++) assertNull(tile.getStackInSlot(slot)); // a mod that dropped the contents has them twice otherwise
    }

    /** The mod reads the old one first and writes the same slots after it has set its own: nothing is there twice. */
    @Test
    void aModThatMovesTheContentsItselfHasThemOnce() throws Exception {
        var level = level();
        filled(level, 7);
        var old = assertInstanceOf(TileEntityFurnace.class, world(level).getTileEntity(1, 64, 2));
        var held = old.getStackInSlot(0);
        world(level).setTileEntity(1, 64, 2, new ModFurnace());
        var now = assertInstanceOf(ModFurnace.class, world(level).getTileEntity(1, 64, 2));
        now.setInventorySlotContents(0, held);
        assertEquals(7, now.getStackInSlot(0).mcc$count());
        assertNull(now.getStackInSlot(1));
        assertNull(now.getStackInSlot(2));
    }

    @Test
    void oneThatHoldsSomethingKeepsItsOwnContents() throws Exception {
        var level = level();
        filled(level, 7);
        assertEquals(5, put(level).getStackInSlot(0).mcc$count());
    }

    /** The mod takes its furnace out again by setting one of the game's class: the game's block entity is back, and what is written later reaches it. */
    @Test
    void theGamesOwnClassBringsTheGamesBlockEntityBack() throws Exception {
        var level = level();
        var guest = put(level);
        var held = guest.getStackInSlot(0); // the mod moves the contents itself
        var plain = new TileEntityFurnace();
        world(level).setTileEntity(1, 64, 2, plain);
        var game = assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        assertTrue(guest.isInvalid());
        assertTrue(game.getItem(0).isEmpty(), "nothing goes over by itself");
        plain.setInventorySlotContents(0, held);
        assertEquals(5, game.getItem(0).getCount());
        assertSame(plain, world(level).getTileEntity(1, 64, 2));
        plain.setInventorySlotContents(0, ore(3));
        assertEquals(3, game.getItem(0).getCount());
    }

    /** The mod is taken out of the pack: the ore is still in the furnace, and it is saved as one of the game's. */
    @Test
    void withoutTheModTheContentsStay() throws Exception {
        var level = level();
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        saved.getCompound("legacy").putString("id", "legacytest:taken_out");
        var again = new LegacyBlockEntity(AT, Blocks.FURNACE.defaultBlockState());
        again.loadWithComponents(saved, level.registryAccess());
        again.setLevel(level);
        assertSame(TileEntityFurnace.class, again.legacy().getClass());
        assertEquals(5, ((TileEntityFurnace) again.legacy()).getStackInSlot(0).mcc$count());
        assertEquals("Furnace", again.saveWithoutMetadata(level.registryAccess()).getCompound("legacy").getString("id"));
    }

    public static class ModHead extends TileEntitySkull {}

    @Test
    void aModsHeadIsTheBlockItNames() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.SKELETON_SKULL.defaultBlockState()), false);
        var head = new ModHead();
        head.func_152107_a(2);
        world(level).setTileEntity(1, 64, 2, head);
        assertTrue(level.getBlockState(AT).is(Blocks.ZOMBIE_HEAD));
        assertSame(head, world(level).getTileEntity(1, 64, 2));
        head.func_152107_a(4);
        assertTrue(level.getBlockState(AT).is(Blocks.CREEPER_HEAD));
        assertSame(head, world(level).getTileEntity(1, 64, 2));
        assertFalse(head.isInvalid());
        assertInstanceOf(SkullBlockEntity.class, GuestTiles1710.shown(level.getBlockEntity(AT)));
        head.func_152106_a(new com.mojang.authlib.GameProfile(new java.util.UUID(1, 2), "Somebody"));
        assertTrue(level.getBlockState(AT).is(Blocks.PLAYER_HEAD));
        var shown = assertInstanceOf(SkullBlockEntity.class, GuestTiles1710.shown(level.getBlockEntity(AT)));
        assertEquals("Somebody", shown.getOwnerProfile().gameProfile().getName());
        assertSame(head, world(level).getTileEntity(1, 64, 2)); // what is shown stands nowhere
    }

    @Test
    void aBlockWithoutATileEntityTakesNone() throws Exception {
        for (BlockState state : new BlockState[] {Blocks.STONE.defaultBlockState(), Blocks.RED_BED.defaultBlockState()}) {
            var level = BlocksLevel.withTiles(Map.of(AT, state), false);
            world(level).setTileEntity(1, 64, 2, new ModFurnace());
            assertFalse(level.getBlockEntity(AT) instanceof LegacyBlockEntity, state.toString());
        }
    }

    private static void generated(net.minecraft.server.level.WorldGenRegion region, BlockState state) throws Exception {
        region.setBlock(AT, state, 2);
        var ensure = World.class.getDeclaredMethod("ensureGeneratedBlockEntity", net.minecraft.server.level.WorldGenRegion.class, BlockPos.class, BlockState.class);
        ensure.setAccessible(true);
        ensure.invoke(null, region, AT, state);
    }

    /** A generator puts a chest where a mod's machine stood in the chunk it is making: the chest has its own tile entity, the furnace set again keeps the mod's. */
    @Test
    void aChestGeneratedOverAHostIsAChest() throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.empty().withTiles();
        generated(region, Blocks.FURNACE.defaultBlockState());
        var chunk = region.getChunk(AT);
        assertInstanceOf(FurnaceBlockEntity.class, chunk.getBlockEntity(AT));
        var host = new LegacyBlockEntity(AT, Blocks.FURNACE.defaultBlockState());
        chunk.setBlockEntity(host);
        generated(region, Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.LIT, true));
        assertSame(host, chunk.getBlockEntity(AT));
        generated(region, Blocks.CHEST.defaultBlockState());
        assertInstanceOf(net.minecraft.world.level.block.entity.ChestBlockEntity.class, chunk.getBlockEntity(AT));
    }

    /** A machine with one kind of tile entity for each metadata. */
    public static class Machine extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
        public Machine() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(World world, int meta) {
            return meta == 0 ? new ModFurnace() : new ModDispenser();
        }
    }

    private static int machines;

    private static Machine machine() {
        var block = new Machine();
        // under a mod's name: a block without one counts as the game's (minecraft:air)
        block.mcc$modern = net.minecraft.core.Registry.register(BuiltInRegistries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("machines", "machine" + machines++),
                org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(block).block());
        return block;
    }

    /** {@code Chunk.func_150807_a}: a mod's block set over another one of a mod's has its own tile entity; set again with another metadata, the one of that. */
    @Test
    void aMachineGeneratedOverAnotherOneHasItsOwnTile() throws Exception {
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        Machine first = machine(), second = machine();
        var hosting = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, first.mcc$modern, second.mcc$modern).build(null));
        try {
            var region = org.kylebeep.legacyconnector.GenRegionForTests.empty().withTiles();
            var world = World.mcc$wrap(region);
            world.setBlock(1, 64, 2, first, 0, 2);
            var old = assertInstanceOf(ModFurnace.class, world.getTileEntity(1, 64, 2));
            old.mark = 9;
            world.setBlock(1, 64, 2, second, 0, 2);
            var now = assertInstanceOf(ModFurnace.class, world.getTileEntity(1, 64, 2));
            org.junit.jupiter.api.Assertions.assertNotSame(old, now);
            assertEquals(0, now.mark);
            assertSame(second, now.getBlockType());
            world.setBlock(1, 64, 2, second, 0, 2); // stands there already
            assertSame(now, world.getTileEntity(1, 64, 2));
            world.setBlock(1, 64, 2, second, 1, 2);
            assertInstanceOf(ModDispenser.class, world.getTileEntity(1, 64, 2));
        } finally {
            type.set(null, hosting);
        }
    }

    @Test
    void aModsBlockTakesTheHostOfAnotherOneOnlyInARunningLevel() {
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        var host = new LegacyBlockEntity(AT, Blocks.FURNACE.defaultBlockState());
        var mine = machine().mcc$modern.defaultBlockState();
        assertTrue(LeftHost.replaced(host, mine));
        assertFalse(LeftHost.left(host, mine), "its onRemove sees to that");
    }

    /** {@code BlockChest.getComparatorInputOverride} read the whole double chest, whichever half the comparator stands at. */
    @Test
    void aComparatorReadsBothHalves() throws Exception {
        var chest = Blocks.CHEST.defaultBlockState();
        BlockState left = chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT);
        BlockPos beside = AT.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left));
        BlockState right = chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT);
        var level = BlocksLevel.withTiles(Map.of(AT, left, beside, right), false);
        assertEquals(-1, GuestTiles1710.signal(left, level, AT), "the game's own affair");
        var tile = new ModChest();
        for (int slot = 0; slot < 27; slot++) tile.setInventorySlotContents(slot, ore(64));
        world(level).setTileEntity(beside.getX(), beside.getY(), beside.getZ(), tile);
        assertEquals(8, GuestTiles1710.signal(right, level, beside));
        assertEquals(8, GuestTiles1710.signal(left, level, AT));
    }

    public static class ModChest extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest {}

    @Test
    void aHostCountsOnlyInItsOwnBlock() {
        var host = new LegacyBlockEntity(AT, Blocks.FURNACE.defaultBlockState());
        assertFalse(LeftHost.left(host, Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.LIT, true)));
        assertTrue(LeftHost.left(host, Blocks.CHEST.defaultBlockState()));
        assertFalse(LeftHost.left(new FurnaceBlockEntity(AT, Blocks.FURNACE.defaultBlockState()), Blocks.CHEST.defaultBlockState()), "the game asks its type");
        assertFalse(LeftHost.left(new LegacyBlockEntity(AT, Blocks.SKELETON_SKULL.defaultBlockState()), Blocks.ZOMBIE_HEAD.defaultBlockState()), "one block in 1.7.10");
    }

    /** A mod replaces a whole section: a chest where a host stood has a chest's block entity at the end of the tick, a furnace left alone keeps its host. */
    @Test
    void aChestInAWholeNewSectionIsAChest() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var biomes = new net.minecraft.core.MappedRegistry<net.minecraft.world.level.biome.Biome>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        biomes.register(net.minecraft.world.level.biome.Biomes.PLAINS, Allocated.of(net.minecraft.world.level.biome.Biome.class), net.minecraft.core.RegistrationInfo.BUILT_IN);
        var all = new java.util.ArrayList<net.minecraft.core.Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        all.add(biomes.freeze());
        Allocated.set(level, BlocksLevel.class, "registries", new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(all));
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        for (String list : new String[] {"freshBlockEntities", "pendingFreshBlockEntities"}) Allocated.set(level, net.minecraft.world.level.Level.class, list, new java.util.ArrayList<>());
        var chunk = new net.minecraft.world.level.chunk.LevelChunk(level, new net.minecraft.world.level.ChunkPos(0, 0));
        var furnace = Blocks.FURNACE.defaultBlockState();
        var section = chunk.getSection(chunk.getSectionIndex(64));
        BlockPos other = new BlockPos(3, 70, 5);
        section.setBlockState(1, 0, 2, furnace, false);
        section.setBlockState(3, 6, 5, furnace, false);
        var hosts = Map.of(AT, new LegacyBlockEntity(AT, furnace), other, new LegacyBlockEntity(other, furnace));
        chunk.getBlockEntities().putAll(hosts);
        chunk.loaded = true;
        try {
            RawStorageWrites.writeSection(level, chunk, 64, i -> i == (2 << 4 | 1) ? Blocks.CHEST.defaultBlockState()
                    : i == (6 << 8 | 5 << 4 | 3) ? furnace.setValue(net.minecraft.world.level.block.FurnaceBlock.LIT, true) : Blocks.AIR.defaultBlockState());
            var flush = RawStorageWrites.class.getDeclaredMethod("flushBlockEntities");
            flush.setAccessible(true);
            flush.invoke(null);
            assertInstanceOf(net.minecraft.world.level.block.entity.ChestBlockEntity.class, chunk.getBlockEntities().get(AT));
            assertSame(hosts.get(other), chunk.getBlockEntities().get(other));
        } finally {
            for (String name : new String[] {"LIGHT", "CHANGES", "BLOCK_ENTITIES", "SKY"}) {
                var field = RawStorageWrites.class.getDeclaredField(name);
                field.setAccessible(true);
                if (field.get(null) instanceof Map<?, ?> map) map.clear();
                else ((java.util.Collection<?>) field.get(null)).clear();
            }
        }
    }

    public static class ModDispenser extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser {
        @Override
        public int func_146017_i() {
            return getStackInSlot(4) == null ? -1 : 4; // the mod's own order
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack old(net.minecraft.world.item.Item item) {
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(item));
    }

    @Test
    void theGamesDispenserDispensesFromTheModsOne() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.DISPENSER.defaultBlockState()), false);
        var tile = new ModDispenser();
        world(level).setTileEntity(1, 64, 2, tile);
        var found = GuestDispenser.in(java.util.Optional.empty(), level, AT, BlockEntityType.DISPENSER).orElseThrow();
        assertEquals(-1, found.getRandomSlot(level.random));
        tile.setInventorySlotContents(0, old(Items.ARROW));
        tile.setInventorySlotContents(4, old(Items.WATER_BUCKET));
        assertEquals(4, found.getRandomSlot(level.random));
        assertSame(Items.WATER_BUCKET, found.getItem(4).getItem());
        assertTrue(found.insertItem(new ItemStack(Items.BUCKET)).isEmpty());
        assertSame(Items.BUCKET, tile.getStackInSlot(1).mcc$modern().getItem());
        found.setItem(4, ItemStack.EMPTY);
        assertNull(tile.getStackInSlot(4));
        for (int slot = 0; slot < 9; slot++) if (tile.getStackInSlot(slot) == null) tile.setInventorySlotContents(slot, old(Items.ARROW));
        assertEquals(1, found.insertItem(new ItemStack(Items.BUCKET)).getCount(), "no free slot");
    }

    @Test
    void onlyAModsDispenserIsDispensedFrom() throws Exception {
        var level = level();
        put(level);
        assertTrue(GuestDispenser.in(java.util.Optional.empty(), level, AT, BlockEntityType.DISPENSER).isEmpty());
    }

    @Test
    void itIsReadByAComparatorAndSpillsWhenTheBlockGoes() throws Exception {
        var level = level().withWorldData();
        var tile = put(level);
        var state = level.getBlockState(AT);
        assertEquals(1, GuestTiles1710.signal(state, level, AT));
        GuestTiles1710.broken(state, level, AT, tile);
        int ore = 0;
        for (var e : level.added) if (e instanceof net.minecraft.world.entity.item.ItemEntity item && item.getItem().is(Items.IRON_ORE)) ore += item.getItem().getCount();
        assertEquals(5, ore);
    }

    /** With a slot past the game's three. */
    public static class RoomyFurnace extends ModFurnace {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack tenth;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            var items = tag.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                if (items.getCompoundTagAt(i).getByte("Slot") == 10) tenth = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(items.getCompoundTagAt(i));
            }
        }
    }

    private static LegacyBlockEntity read(BlocksLevel level, net.minecraft.nbt.CompoundTag saved) {
        var host = new LegacyBlockEntity(AT, Blocks.FURNACE.defaultBlockState());
        host.loadWithComponents(saved, level.registryAccess());
        level.setBlockEntity(host);
        host.setLevel(level);
        return host;
    }

    /** The game's furnace for a mod's that is away, which had five ore in its first slot and seven gold in its tenth. */
    private static LegacyBlockEntity away(BlocksLevel level, String id) {
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        var gold = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.GOLD_INGOT, 7));
        var stack = gold.writeToNBT(new NBTTagCompound()).mcc$modern();
        stack.putByte("Slot", (byte) 10);
        saved.getCompound("legacy").getList("Items", 10).add(stack);
        saved.getCompound("legacy").putString("id", id);
        var host = read(level, saved);
        assertSame(TileEntityFurnace.class, host.legacy().getClass());
        return host;
    }

    private static void nextTick(BlocksLevel level) throws Exception {
        var tasks = net.minecraft.util.thread.BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        tasks.setAccessible(true);
        var queue = (java.util.Queue<?>) tasks.get(level.getServer());
        for (Object task = queue.poll(); task != null; task = queue.poll()) ((Runnable) task).run();
    }

    private static int lying(BlocksLevel level, net.minecraft.world.item.Item kind) {
        int count = 0;
        for (var e : level.added) if (e instanceof net.minecraft.world.entity.item.ItemEntity item && item.getItem().is(kind)) count += item.getItem().getCount();
        return count;
    }

    @Test
    void theModGetsBackWhatTheGamesFurnaceNeverShowed() throws Exception {
        var level = level().withWorldData();
        var host = away(level, "legacytest:away_back_1710");
        var games = (TileEntityFurnace) host.legacy();
        games.setInventorySlotContents(0, ore(2)); // three were taken
        games.setInventorySlotContents(1, old(Items.COAL));
        var used = host.saveWithoutMetadata(level.registryAccess());

        TileEntityBridge.addMapping(RoomyFurnace.class, "legacytest:away_back_1710");
        host = read(level, used);
        var tile = assertInstanceOf(RoomyFurnace.class, host.legacy());
        assertEquals(2, tile.getStackInSlot(0).mcc$count());
        assertNull(tile.getStackInSlot(1), "its data had none there");
        assertEquals(7, tile.tenth.mcc$count());
        assertEquals(9, tile.mark);
        var saved = host.saveWithoutMetadata(level.registryAccess());
        assertFalse(saved.contains("mcc$unknown"));
        assertTrue(saved.contains("mcc$left"), "the coal waits for the next tick, also over a save");

        host.onLoad();
        host.onLoad();
        nextTick(level);
        assertEquals(1, lying(level, Items.COAL), "once");
        assertEquals(0, lying(level, Items.IRON_ORE) + lying(level, Items.GOLD_INGOT));
        assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$left"));
    }

    @Test
    void itFallsOutWhenTheBlockGoesBeforeTheModIsBack() throws Exception {
        var level = level().withWorldData();
        var host = away(level, "legacytest:away_broken_1710");
        ((TileEntityFurnace) host.legacy()).setInventorySlotContents(0, ore(2));
        GuestTiles1710.broken(level.getBlockState(AT), level, AT, host.legacy());
        assertEquals(2, lying(level, Items.IRON_ORE));
        assertEquals(7, lying(level, Items.GOLD_INGOT));
        assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$unknown"));
        GuestTiles1710.broken(level.getBlockState(AT), level, AT, host.legacy());
        assertEquals(7, lying(level, Items.GOLD_INGOT), "once");
    }
}
