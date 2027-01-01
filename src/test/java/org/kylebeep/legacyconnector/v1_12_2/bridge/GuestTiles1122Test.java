package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFurnace;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.GuestDispenser;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/** {@code World.setTileEntity} with a mod's own furnace on the game's furnace block: 1.12.2 took it, ticked it and saved it under its own id. */
class GuestTiles1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(1, 64, 2);

    public static class ModFurnace extends TileEntityFurnace {
        public int ticks, mark;

        @Override
        public void update() {
            ticks++;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            mark = tag.getInteger("Mark");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            tag.setInteger("Mark", mark);
            return super.writeToNBT(tag);
        }
    }

    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        org.kylebeep.legacyconnector.core.data.LentDrops.reader("1.12.2", org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity::mcc$stack);
        GameRegistry.registerTileEntity(ModFurnace.class, "legacytest:guest_furnace");
        GameRegistry.registerTileEntity(ModHead.class, "legacytest:guest_head");
        GameRegistry.registerTileEntity(ModSign.class, "legacytest:guest_sign");
        GameRegistry.registerTileEntity(ModDispenser.class, "legacytest:guest_dispenser");
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        BlockEntityType<Legacy1122BlockEntity> host = BlockEntityType.Builder.of(Legacy1122BlockEntity::new).build(null);
        GuestTiles1122.letIn(host);
        type.set(null, host);
    }

    @AfterAll
    static void putBack() throws Exception {
        if (type != null) type.set(null, before);
    }

    private static BlockState furnace(boolean lit) {
        return Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, lit);
    }

    private static BlockPos at() {
        return new BlockPos(1, 64, 2);
    }

    /** A level whose furnace can ask for its recipe and whose block entities can be taken away. */
    private static BlocksLevel withRecipes() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        level.recipes = new net.minecraft.world.item.crafting.RecipeManager(level.registryAccess());
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder",
                new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        return level;
    }

    private static ModFurnace put(BlocksLevel level) {
        World world = WorldBridge1122.wrap((Level) level);
        var tile = new ModFurnace();
        tile.mark = 9;
        tile.setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.IRON_ORE, 5)));
        world.setTileEntity(at(), tile);
        return tile;
    }

    @Test
    void theModsTileStandsInTheGamesBlockAndIsRead() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        var tile = put(level);
        var host = assertInstanceOf(Legacy1122BlockEntity.class, level.getBlockEntity(AT));
        assertSame(tile, host.legacy());
        assertSame(tile, WorldBridge1122.wrap((Level) level).getTileEntity(at()));
        assertSame(tile, GuestTiles1122.in(furnace(false), level, AT));
        host.tick();
        assertEquals(1, tile.ticks);
        assertEquals(1, GuestTiles1122.signal(furnace(false), level, AT), "five of 64 in one of three slots");
    }

    @Test
    void itIsLitAndPutOutWithTheSameTile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        var tile = put(level);
        BlockFurnace.setState(true, WorldBridge1122.wrap((Level) level), at());
        assertTrue(level.getBlockState(AT).getValue(BlockStateProperties.LIT));
        ((Legacy1122BlockEntity) level.getBlockEntity(AT)).setBlockState(furnace(true));
        BlockFurnace.setState(false, WorldBridge1122.wrap((Level) level), at());
        assertSame(tile, ((Legacy1122BlockEntity) level.getBlockEntity(AT)).legacy());
        assertFalse(tile.isInvalid());
        assertEquals(5, tile.getStackInSlot(0).getCount());
    }

    public static class Burning extends TileEntityFurnace {}

    /** {@code TileEntityFurnace.update} puts the block out itself when the fire ends. */
    @Test
    void aFurnaceThatStopsBurningGoesDark() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(true)), false);
        var tile = new Burning();
        WorldBridge1122.wrap((Level) level).setTileEntity(at(), tile);
        tile.setField(0, 2);
        tile.update();
        assertTrue(level.getBlockState(AT).getValue(BlockStateProperties.LIT), "one tick left");
        tile.update();
        assertFalse(level.getBlockState(AT).getValue(BlockStateProperties.LIT));
        assertSame(tile, ((Legacy1122BlockEntity) level.getBlockEntity(AT)).legacy());
    }

    @Test
    void itComesBackFromTheSaveAsTheModsTile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        var again = new Legacy1122BlockEntity(AT, furnace(false));
        again.loadWithComponents(saved, level.registryAccess());
        again.setLevel(level);
        var tile = assertInstanceOf(ModFurnace.class, again.legacy());
        assertEquals(9, tile.mark);
        assertEquals(5, tile.getStackInSlot(0).getCount());
        assertSame(Items.IRON_ORE, Stacks1122.toModern(tile.getStackInSlot(0)).getItem());
    }

    /** The mod is away for a while: the game's furnace has what it held, which goes back to the mod only as long as nobody has taken anything of it. */
    @Test
    void theModsDataOutlastItsAbsence() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        saved.getCompound("legacy").putString("id", "legacytest:guest_away");
        var host = new Legacy1122BlockEntity(AT, furnace(false));
        host.loadWithComponents(saved, level.registryAccess());
        host.setLevel(level);
        var games = host.legacy();
        assertSame(TileEntityFurnace.class, games.getClass());
        assertEquals(5, ((TileEntityFurnace) games).getStackInSlot(0).getCount());
        var away = host.saveWithoutMetadata(level.registryAccess());
        ((TileEntityFurnace) games).setInventorySlotContents(0, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        var taken = host.saveWithoutMetadata(level.registryAccess());
        host.mcc$setLegacy(new TileEntityFurnace());
        assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$unknown"), "another tile entity stands there now");
        away.getCompound("legacy").putInt("BurnTime", 3); // it burned on, which takes nothing out of it

        var names = TileEntityBridge1122.class.getDeclaredField("BY_NAME");
        names.setAccessible(true);
        @SuppressWarnings("unchecked")
        var byName = (Map<String, Class<? extends TileEntity>>) names.get(null);
        byName.put("legacytest:guest_away", ModFurnace.class);
        try {
            host = new Legacy1122BlockEntity(AT, furnace(false));
            host.loadWithComponents(away, level.registryAccess());
            host.setLevel(level);
            var tile = assertInstanceOf(ModFurnace.class, host.legacy());
            assertEquals(9, tile.mark);
            assertEquals(5, tile.getStackInSlot(0).getCount());
            assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$unknown"));

            host = new Legacy1122BlockEntity(AT, furnace(false));
            host.loadWithComponents(taken, level.registryAccess());
            host.setLevel(level);
            tile = assertInstanceOf(ModFurnace.class, host.legacy());
            assertTrue(tile.getStackInSlot(0).isEmpty(), "the ore would be there twice");
            assertEquals(9, tile.mark, "what the game's furnace could not show");
            assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$unknown"));
        } finally {
            byName.remove("legacytest:guest_away");
        }
    }

    /** The game's own class goes into the game's block entity as before, and a block without one takes none. */
    @Test
    void onlyAModsClassInABlockThatHasATile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        World world = WorldBridge1122.wrap((Level) level);
        assertFalse(GuestTiles1122.put(world, level, AT, new TileEntityFurnace()));
        assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        var stone = BlocksLevel.withTiles(Map.of(AT, Blocks.STONE.defaultBlockState()), false);
        assertFalse(GuestTiles1122.put(WorldBridge1122.wrap((Level) stone), stone, AT, new ModFurnace()));
        assertNull(GuestTiles1122.in(furnace(false), level, AT), "the game's own is no guest");
    }

    /** As in 1.12.2: what the game's furnace held is gone unless the mod moves it. */
    @Test
    void whatTheGamesFurnaceHeldDoesNotGoOverByItself() throws Exception {
        var level = withRecipes();
        ((FurnaceBlockEntity) level.getBlockEntity(AT)).setItem(0, new ItemStack(Items.IRON_ORE, 7));
        var tile = new ModFurnace();
        WorldBridge1122.wrap((Level) level).setTileEntity(at(), tile);
        assertSame(tile, WorldBridge1122.wrap((Level) level).getTileEntity(at()));
        assertTrue(tile.isEmpty());
    }

    /** The mod takes its furnace out by setting one of the game's class: the game's block entity is back, and what is written later reaches it. */
    @Test
    void theGamesOwnClassBringsTheGamesBlockEntityBack() throws Exception {
        var level = withRecipes();
        var world = WorldBridge1122.wrap((Level) level);
        var guest = put(level);
        var held = guest.getStackInSlot(0);
        var plain = new TileEntityFurnace();
        world.setTileEntity(at(), plain);
        var game = assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        assertTrue(guest.isInvalid());
        assertTrue(game.getItem(0).isEmpty(), "nothing goes over by itself");
        assertSame(plain, world.getTileEntity(at()));
        plain.setInventorySlotContents(0, held);
        assertEquals(5, game.getItem(0).getCount());
    }

    public static class ModHead extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull {}

    @Test
    void aModsHeadIsTheBlockItNames() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.SKELETON_SKULL.defaultBlockState()), false);
        var world = WorldBridge1122.wrap((Level) level);
        var head = new ModHead();
        head.setType(2);
        world.setTileEntity(at(), head);
        assertTrue(level.getBlockState(AT).is(Blocks.ZOMBIE_HEAD));
        assertSame(head, world.getTileEntity(at()));
        head.setType(4);
        assertTrue(level.getBlockState(AT).is(Blocks.CREEPER_HEAD));
        assertSame(head, world.getTileEntity(at()));
        assertFalse(head.isInvalid());
        head.setPlayerProfile(new com.mojang.authlib.GameProfile(new java.util.UUID(1, 2), "Somebody"));
        assertTrue(level.getBlockState(AT).is(Blocks.PLAYER_HEAD));
        var shown = assertInstanceOf(net.minecraft.world.level.block.entity.SkullBlockEntity.class, GuestTiles1122.shown(level.getBlockEntity(AT)));
        assertEquals("Somebody", shown.getOwnerProfile().gameProfile().getName());
        assertSame(head, world.getTileEntity(at()), "what is shown stands nowhere");
    }

    public static class ModSign extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign {}

    /** Nothing opens over a mod's sign: the click goes on to the block and the item, and a client reads its text. */
    @Test
    void aClickOnWhatOpensNothingGoesOn() throws Exception {
        var sign = Blocks.OAK_SIGN.defaultBlockState();
        var level = BlocksLevel.withTiles(Map.of(AT, sign), false);
        var tile = new ModSign();
        tile.signText[1] = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("Open");
        WorldBridge1122.wrap((Level) level).setTileEntity(at(), tile);
        assertSame(tile, GuestTiles1122.in(sign, level, AT));
        assertFalse(GuestTiles1122.opened(sign, level, AT, null));
        var shown = assertInstanceOf(net.minecraft.world.level.block.entity.SignBlockEntity.class, GuestTiles1122.shown(level.getBlockEntity(AT)));
        assertEquals("Open", shown.getFrontText().getMessage(1, false).getString());
    }

    /** A barrel has no tile entity in 1.12.2. */
    @Test
    void aBlockOfLaterVersionsTakesNone() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        assertFalse(GuestTiles1122.put(WorldBridge1122.wrap((Level) level), level, AT, new ModFurnace()));
    }

    public static class ModDispenser extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDispenser {
        @Override
        public int getDispenseSlot() {
            return getStackInSlot(4).isEmpty() ? -1 : 4; // the mod's own order
        }
    }

    @Test
    void theGamesDispenserDispensesFromTheModsOne() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.DISPENSER.defaultBlockState()), false);
        var type = BlockEntityType.DISPENSER;
        var tile = new ModDispenser();
        WorldBridge1122.wrap((Level) level).setTileEntity(at(), tile);
        var found = GuestDispenser.in(java.util.Optional.empty(), level, AT, type).orElseThrow();
        assertEquals(-1, found.getRandomSlot(level.random));
        tile.setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.ARROW, 3)));
        tile.setInventorySlotContents(4, Stacks1122.fromModern(new ItemStack(Items.WATER_BUCKET)));
        assertEquals(4, found.getRandomSlot(level.random));
        assertSame(Items.WATER_BUCKET, found.getItem(4).getItem());
        assertTrue(found.insertItem(new ItemStack(Items.BUCKET)).isEmpty());
        assertSame(Items.BUCKET, Stacks1122.toModern(tile.getStackInSlot(1)).getItem());
        found.setItem(4, ItemStack.EMPTY);
        assertTrue(tile.getStackInSlot(4).isEmpty());
        for (int slot = 0; slot < 9; slot++) if (tile.getStackInSlot(slot).isEmpty()) tile.setInventorySlotContents(slot, Stacks1122.fromModern(new ItemStack(Items.ARROW)));
        assertEquals(1, found.insertItem(new ItemStack(Items.BUCKET)).getCount(), "no free slot");
    }

    @Test
    void onlyAModsDispenserIsDispensedFrom() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        put(level);
        assertTrue(GuestDispenser.in(java.util.Optional.empty(), level, AT, BlockEntityType.DISPENSER).isEmpty());
        var game = new net.minecraft.world.level.block.entity.DispenserBlockEntity(AT, Blocks.DISPENSER.defaultBlockState());
        assertSame(game, GuestDispenser.in(java.util.Optional.of(game), level, AT, BlockEntityType.DISPENSER).orElseThrow());
    }

    /** Forge's answer for a mod's class, which this package does not get: {@code TileEntity.shouldRefresh} goes by the name of the class. */
    public static class OtherPackageFurnace extends ModFurnace {
        @Override
        public boolean shouldRefresh(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState old, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState now) {
            return old != now;
        }
    }

    /** Two blocks in one id, as mods of 1.12.2 had them: the metadata names the machine. */
    public static class Machine extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        static final legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger KIND =
                legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.create("kind", 0, 3);
        final net.minecraft.world.level.block.Block host;

        Machine(String name) {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
            setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("legacytest", name));
            host = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityBlock(this, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
            mcc$modern = host;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this, KIND);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(KIND, meta & 3);
        }

        @Override
        public int getMetaFromState(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return state.getValue(KIND);
        }

        @Override
        public boolean hasTileEntity(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return true;
        }

        @Override
        public TileEntity createTileEntity(World world, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return state.getValue(KIND) < 2 ? new OtherPackageFurnace() : new ModDispenser();
        }
    }

    /** {@code Chunk.setBlockState} while a chunk is made: another block has its own tile entity, and so has another machine of the same block. */
    @Test
    void aMachineGeneratedOverAnotherOneHasItsOwnTile() throws Exception {
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        Machine first = new Machine("first"), second = new Machine("second");
        Object hosting = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, first.host, second.host).build(null));
        try {
            World world = WorldBridge1122.wrap(org.kylebeep.legacyconnector.GenRegionForTests.empty().withTiles());
            world.setBlockState(at(), first.getStateFromMeta(0), 2);
            var old = assertInstanceOf(ModFurnace.class, world.getTileEntity(at()));
            old.mark = 9;
            world.setBlockState(at(), second.getStateFromMeta(0), 2);
            var now = assertInstanceOf(ModFurnace.class, world.getTileEntity(at()));
            assertEquals(0, now.mark);
            assertSame(second, now.getBlockType());
            now.mark = 7;
            world.setBlockState(at(), second.getStateFromMeta(1), 2); // turned, or lit: the same machine
            assertSame(now, world.getTileEntity(at()));
            world.setBlockState(at(), second.getStateFromMeta(2), 2);
            assertInstanceOf(ModDispenser.class, world.getTileEntity(at()));
            assertTrue(now.isInvalid());
        } finally {
            type.set(null, hosting);
        }
    }

    /** {@code BlockChest.getComparatorInputOverride} read the whole double chest, whichever half the comparator stands at. */
    @Test
    void aComparatorReadsBothHalves() throws Exception {
        var chest = Blocks.CHEST.defaultBlockState();
        BlockState left = chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT);
        var beside = AT.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left));
        BlockState right = chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT);
        var level = BlocksLevel.withTiles(Map.of(AT, left, beside, right), false);
        assertEquals(-1, GuestTiles1122.signal(left, level, AT), "the game's own affair");
        var tile = new ModChest();
        for (int slot = 0; slot < 27; slot++) tile.setInventorySlotContents(slot, Stacks1122.fromModern(new ItemStack(Items.IRON_ORE, 64)));
        WorldBridge1122.wrap((Level) level).setTileEntity(BlockPos.mcc$of(beside), tile);
        assertEquals(8, GuestTiles1122.signal(right, level, beside));
        assertEquals(8, GuestTiles1122.signal(left, level, AT));
    }

    public static class ModChest extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest {}

    @Test
    void aHostCountsOnlyInItsOwnBlock() {
        var host = new Legacy1122BlockEntity(AT, furnace(false));
        assertFalse(org.kylebeep.legacyconnector.core.LeftHost.left(host, furnace(true)));
        assertTrue(org.kylebeep.legacyconnector.core.LeftHost.left(host, Blocks.CHEST.defaultBlockState()));
    }

    @Test
    void theContentsFallOutWhenTheBlockGoes() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false).withWorldData();
        var tile = put(level);
        GuestTiles1122.broken(level, AT, tile);
        int ore = 0;
        for (var e : level.added) if (e instanceof net.minecraft.world.entity.item.ItemEntity item && item.getItem().is(Items.IRON_ORE)) ore += item.getItem().getCount();
        assertEquals(5, ore);
        TileEntity left = tile;
        assertTrue(((TileEntityFurnace) left).isEmpty());
    }

    /** With a slot past the game's three. */
    public static class RoomyFurnace extends ModFurnace {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack tenth;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            var items = tag.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                if (items.getCompoundTagAt(i).getByte("Slot") == 10) tenth = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(items.getCompoundTagAt(i));
            }
        }
    }

    private static Legacy1122BlockEntity read(BlocksLevel level, net.minecraft.nbt.CompoundTag saved) {
        var host = new Legacy1122BlockEntity(AT, furnace(false));
        host.loadWithComponents(saved, level.registryAccess());
        level.setBlockEntity(host);
        host.setLevel(level);
        return host;
    }

    /** The game's furnace for a mod's that is away, which had five ore in its first slot and seven gold in its tenth. */
    private static Legacy1122BlockEntity away(BlocksLevel level, String id) {
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        var stack = Stacks1122.fromModern(new ItemStack(Items.GOLD_INGOT, 7)).writeToNBT(new NBTTagCompound()).mcc$modern();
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
        var level = withRecipes().withWorldData();
        var host = away(level, "legacytest:away_back");
        var games = (TileEntityFurnace) host.legacy();
        games.setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.IRON_ORE, 2))); // three were taken
        games.setInventorySlotContents(1, Stacks1122.fromModern(new ItemStack(Items.COAL)));
        var used = host.saveWithoutMetadata(level.registryAccess());

        var names = TileEntityBridge1122.class.getDeclaredField("BY_NAME");
        names.setAccessible(true);
        @SuppressWarnings("unchecked")
        var byName = (Map<String, Class<? extends TileEntity>>) names.get(null);
        byName.put("legacytest:away_back", RoomyFurnace.class);
        try {
            host = read(level, used);
            var tile = assertInstanceOf(RoomyFurnace.class, host.legacy());
            assertEquals(2, tile.getStackInSlot(0).getCount());
            assertTrue(tile.getStackInSlot(1).isEmpty(), "its data had none there");
            assertEquals(7, tile.tenth.getCount());
            assertEquals(9, tile.mark);
            var saved = host.saveWithoutMetadata(level.registryAccess());
            assertFalse(saved.contains("mcc$unknown"));
            assertTrue(saved.contains("mcc$left"), "the coal waits for the next tick, also over a save");

            host.onLoad();
            nextTick(level);
            assertEquals(1, lying(level, Items.COAL), "once");
            assertEquals(0, lying(level, Items.IRON_ORE) + lying(level, Items.GOLD_INGOT));
            assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$left"));
        } finally {
            byName.remove("legacytest:away_back");
        }
    }

    @Test
    void itFallsOutWhenTheBlockGoesBeforeTheModIsBack() throws Exception {
        var level = withRecipes().withWorldData();
        var host = away(level, "legacytest:away_broken");
        ((TileEntityFurnace) host.legacy()).setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.IRON_ORE, 2)));
        GuestTiles1122.broken(level, AT, host.legacy());
        assertEquals(2, lying(level, Items.IRON_ORE));
        assertEquals(7, lying(level, Items.GOLD_INGOT));
        assertFalse(host.saveWithoutMetadata(level.registryAccess()).contains("mcc$unknown"));
        GuestTiles1122.broken(level, AT, host.legacy());
        assertEquals(7, lying(level, Items.GOLD_INGOT), "once");
    }
}
