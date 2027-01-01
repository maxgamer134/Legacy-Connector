package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/**
 * A mod takes a tile entity of one of the game's own blocks, or one it made, and sets it on another block of that kind. In the old games the chunk kept
 * that object: it is the new block's from then on, what is written into it is there, and the block it came from is left alone.
 */
class MovedTileTest {
    private static final BlockPos A = new BlockPos(5, 64, 5), B = new BlockPos(8, 70, 9);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** What is read of the block at a place: one of the numbers that were written, or -1. */
    private interface Read {
        int of(LevelAccessor level, BlockPos pos);
    }

    /** {@code same}: whether the world hands the object itself out again (the blocks that are only a state have a view made for each question). */
    private record Case(String name, boolean of1710, Block block, Supplier<?> own, BiConsumer<Object, Integer> write, Read read, boolean same) {
        @Override
        public String toString() {
            return (of1710 ? "1.7.10 " : "1.12.2 ") + name;
        }
    }

    private static final Read ITEM = (level, pos) -> ((Container) level.getBlockEntity(pos)).getItem(1).getCount();
    private static final Read SIGN = (level, pos) -> number(((net.minecraft.world.level.block.entity.SignBlockEntity) level.getBlockEntity(pos)).getFrontText().getMessage(2, false).getString());
    private static final Read SIGNAL = (level, pos) -> ((net.minecraft.world.level.block.entity.ComparatorBlockEntity) level.getBlockEntity(pos)).getOutputSignal();
    private static final Read COMMAND = (level, pos) -> number(((net.minecraft.world.level.block.entity.CommandBlockEntity) level.getBlockEntity(pos)).getCommandBlock().getCommand());
    private static final Read NAME = (level, pos) -> {
        var name = ((net.minecraft.world.Nameable) level.getBlockEntity(pos)).getCustomName();
        return name == null ? -1 : number(name.getString());
    };
    private static final Read EFFECT = (level, pos) -> switch (saved(level, pos).getString("primary_effect")) {
        case "minecraft:haste" -> 2;
        case "minecraft:strength" -> 4;
        default -> -1;
    };
    private static final Read SPAWNS = (level, pos) -> switch (saved(level, pos).getCompound("SpawnData").getCompound("entity").getString("id")) {
        case "minecraft:zombie" -> 2;
        case "minecraft:creeper" -> 4;
        default -> -1;
    };
    private static final Read RECORD = (level, pos) -> {
        var item = ((net.minecraft.world.level.block.entity.JukeboxBlockEntity) level.getBlockEntity(pos)).getTheItem().getItem();
        return item == Items.STICK ? 2 : item == Items.APPLE ? 4 : -1;
    };
    private static final Read HEAD = (level, pos) -> level.getBlockState(pos).is(Blocks.ZOMBIE_HEAD) ? 2 : level.getBlockState(pos).is(Blocks.CREEPER_HEAD) ? 4 : -1;
    private static final Read PLANT = (level, pos) -> level.getBlockState(pos).is(Blocks.POTTED_ALLIUM) ? 2 : level.getBlockState(pos).is(Blocks.POTTED_RED_TULIP) ? 4 : -1;
    private static final Read NOTE = (level, pos) -> level.getBlockState(pos).getValue(net.minecraft.world.level.block.NoteBlock.NOTE);

    private static int number(String text) {
        return text.matches("n\\d") ? text.charAt(1) - '0' : -1;
    }

    private static CompoundTag saved(LevelAccessor level, BlockPos pos) {
        return level.getBlockEntity(pos).saveCustomOnly(level.registryAccess());
    }

    private static ItemStack disc(int n) {
        return new ItemStack(n == 2 ? Items.STICK : Items.APPLE);
    }

    private static String mob(int n) {
        return n == 2 ? "Zombie" : "Creeper";
    }

    @SuppressWarnings("unchecked")
    private static <T> Case old(String name, Block block, Supplier<T> own, BiConsumer<T, Integer> write, Read read) {
        return new Case(name, true, block, own, (BiConsumer<Object, Integer>) (BiConsumer<?, ?>) write, read, !name.equals("note block") && !name.equals("flower pot"));
    }

    @SuppressWarnings("unchecked")
    private static <T> Case next(String name, Block block, Supplier<T> own, BiConsumer<T, Integer> write, Read read) {
        return new Case(name, false, block, own, (BiConsumer<Object, Integer>) (BiConsumer<?, ?>) write, read, !name.equals("note block") && !name.equals("flower pot"));
    }

    private static Case oldBox(String name, Block block, Supplier<? extends legacyconnector.v1_7_10.net.minecraft.inventory.IInventory> own) {
        return MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.inventory.IInventory>old(name, block, own == null ? null : own::get,
                (t, n) -> t.setInventorySlotContents(1, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.APPLE, n))), ITEM);
    }

    private static Case nextBox(String name, Block block, Supplier<? extends legacyconnector.v1_12_2.net.minecraft.inventory.IInventory> own) {
        return MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.inventory.IInventory>next(name, block, own == null ? null : own::get,
                (t, n) -> t.setInventorySlotContents(1, stack1122(new ItemStack(Items.APPLE, n))), ITEM);
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack1122(ItemStack stack) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
    }

    /** What a mod reads back from data it changed. */
    private static void tag1710(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tile, java.util.function.Consumer<legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound> change) {
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tile.writeToNBT(tag);
        change.accept(tag);
        tile.readFromNBT(tag);
    }

    private static void tag1122(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity tile, java.util.function.Consumer<legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound> change) {
        var tag = tile.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        change.accept(tag);
        tile.readFromNBT(tag);
    }

    static Stream<Case> of1710() {
        return Stream.of(
                oldBox("chest", Blocks.CHEST, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest::new),
                oldBox("trapped chest", Blocks.TRAPPED_CHEST, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest::new),
                oldBox("hopper", Blocks.HOPPER, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper::new),
                oldBox("dispenser", Blocks.DISPENSER, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser::new),
                oldBox("dropper", Blocks.DROPPER, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper::new),
                oldBox("furnace", Blocks.FURNACE, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace::new),
                oldBox("brewing stand", Blocks.BREWING_STAND, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand::new),
                oldBox("barrel", Blocks.BARREL, null),
                oldBox("shulker box", Blocks.SHULKER_BOX, null),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign>old("sign", Blocks.OAK_SIGN, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign::new, (t, n) -> {
                    t.signText[2] = "n" + n;
                    t.markDirty();
                }, SIGN),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon>old("beacon", Blocks.BEACON, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon::new,
                        (t, n) -> tag1710(t, tag -> {
                            tag.setInteger("Levels", 4);
                            tag.setInteger("Primary", n == 2 ? 3 : 5);
                        }), EFFECT),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon>old("beacon name", Blocks.BEACON, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon::new,
                        (t, n) -> t.func_145999_a("n" + n), NAME),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator>old("comparator", Blocks.COMPARATOR,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator::new, (t, n) -> t.setOutputSignal(n), SIGNAL),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock>old("command block", Blocks.COMMAND_BLOCK,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock::new, (t, n) -> t.func_145993_a().setCommand("n" + n), COMMAND),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock>old("command block data", Blocks.COMMAND_BLOCK,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock::new, (t, n) -> tag1710(t, tag -> tag.setString("Command", "n" + n)), COMMAND),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable>old("enchanting table", Blocks.ENCHANTING_TABLE,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable::new, (t, n) -> t.func_145920_a("n" + n), NAME),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner>old("spawner", Blocks.SPAWNER,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner::new, (t, n) -> t.func_145881_a().setEntityName(mob(n)), SPAWNS),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.TileEntityJukebox>old("jukebox", Blocks.JUKEBOX,
                        legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.TileEntityJukebox::new, (t, n) -> tag1710(t, tag -> tag.setTag("RecordItem",
                                legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(disc(n)).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()))), RECORD),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull>old("head", Blocks.SKELETON_SKULL,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull::new, (t, n) -> t.func_152107_a(n), HEAD),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote>old("note block", Blocks.NOTE_BLOCK,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote::new, (t, n) -> legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$set$note(t, (byte) (int) n), NOTE),
                MovedTileTest.<legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot>old("flower pot", Blocks.FLOWER_POT,
                        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot::new, (t, n) -> t.func_145964_a(
                                (legacyconnector.v1_7_10.net.minecraft.item.Item) legacyconnector.v1_7_10.net.minecraft.item.Item.itemRegistry.getObject("red_flower"), n), PLANT));
    }

    static Stream<Case> of1122() {
        return Stream.of(
                nextBox("chest", Blocks.CHEST, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest::new),
                nextBox("shulker box", Blocks.SHULKER_BOX, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityShulkerBox::new),
                nextBox("hopper", Blocks.HOPPER, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper::new),
                nextBox("dispenser", Blocks.DISPENSER, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDispenser::new),
                nextBox("dropper", Blocks.DROPPER, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDropper::new),
                nextBox("furnace", Blocks.FURNACE, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace::new),
                nextBox("brewing stand", Blocks.BREWING_STAND, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBrewingStand::new),
                nextBox("barrel", Blocks.BARREL, null),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign>next("sign", Blocks.OAK_SIGN, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign::new, (t, n) -> {
                    t.signText[2] = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("n" + n);
                    t.markDirty();
                }, SIGN),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon>next("beacon", Blocks.BEACON, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon::new,
                        (t, n) -> tag1122(t, tag -> {
                            tag.setInteger("Levels", 4);
                            tag.setInteger("Primary", n == 2 ? 3 : 5);
                        }), EFFECT),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon>next("beacon name", Blocks.BEACON, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon::new,
                        (t, n) -> t.setName("n" + n), NAME),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityComparator>next("comparator", Blocks.COMPARATOR,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityComparator::new, (t, n) -> t.setOutputSignal(n), SIGNAL),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock>next("command block", Blocks.COMMAND_BLOCK,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock::new, (t, n) -> t.getCommandBlockLogic().setCommand("n" + n), COMMAND),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnchantmentTable>next("enchanting table", Blocks.ENCHANTING_TABLE,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnchantmentTable::new, (t, n) -> t.setCustomName("n" + n), NAME),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner>next("spawner", Blocks.SPAWNER,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner::new,
                        (t, n) -> t.getSpawnerBaseLogic().setEntityId(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(mob(n).toLowerCase(java.util.Locale.ROOT))), SPAWNS),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox.TileEntityJukebox>next("jukebox", Blocks.JUKEBOX,
                        legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox.TileEntityJukebox::new, (t, n) -> tag1122(t, tag -> tag.setTag("RecordItem",
                                stack1122(disc(n)).writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()))), RECORD),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityStructure>next("structure block", Blocks.STRUCTURE_BLOCK,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityStructure::new, (t, n) -> t.setMetadata("n" + n), (level, pos) -> number(saved(level, pos).getString("metadata"))),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndGateway>next("end gateway", Blocks.END_GATEWAY,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndGateway::new, (t, n) -> tag1122(t, tag -> tag.setTag("ExitPortal",
                                legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.createPosTag(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(n, 70, 0)))),
                        (level, pos) -> net.minecraft.nbt.NbtUtils.readBlockPos(saved(level, pos), "exit_portal").map(BlockPos::getX).orElse(-1)),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner>next("banner", Blocks.WHITE_BANNER,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner::new, (t, n) -> tag1122(t, tag -> tag.setInteger("Base", n)),
                        (level, pos) -> 15 - ((AbstractBannerBlock) level.getBlockState(pos).getBlock()).getColor().getId()),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBed>next("bed", Blocks.RED_BED, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBed::new,
                        (t, n) -> t.setColor(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byMetadata(n)), (level, pos) -> ((BedBlock) level.getBlockState(pos).getBlock()).getColor().getId()),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull>next("head", Blocks.SKELETON_SKULL,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull::new, (t, n) -> t.setType(n), HEAD),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote>next("note block", Blocks.NOTE_BLOCK, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote::new, (t, n) -> {
                    legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(t, (byte) (int) n);
                    t.markDirty();
                }, NOTE),
                MovedTileTest.<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot>next("flower pot", Blocks.FLOWER_POT,
                        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot::new, (t, n) -> t.setItemStack(
                                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:red_flower"), 1, n)), PLANT));
    }

    static Stream<Case> all() {
        return Stream.concat(of1710(), of1122());
    }

    static Stream<Case> thatAModCanMake() {
        return all().filter(c -> c.own() != null);
    }

    private static Function<BlockPos, Object> tiles(LevelAccessor level, boolean of1710) {
        if (of1710) return pos -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).getTileEntity(pos.getX(), pos.getY(), pos.getZ());
        var world = world1122(level);
        return pos -> world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ()));
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.World world1122(LevelAccessor level) {
        return level instanceof BlocksLevel blocks ? new legacyconnector.v1_12_2.net.minecraft.world.World(blocks) {} : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    private static void set(LevelAccessor level, BlockPos pos, Object tile) {
        if (tile instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity old) {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).setTileEntity(pos.getX(), pos.getY(), pos.getZ(), old);
        } else {
            world1122(level).setTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ()), (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity) tile);
        }
    }

    private static boolean invalid(Object tile) {
        return tile instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity old ? old.isInvalid() : ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity) tile).isInvalid();
    }

    private static BlocksLevel level(Case c) throws Exception {
        return BlocksLevel.withTiles(Map.of(A, c.block().defaultBlockState(), B, c.block().defaultBlockState()), false);
    }

    @ParameterizedTest
    @MethodSource("all")
    void aTileTakenFromAnotherBlock(Case c) throws Exception {
        var level = level(c);
        var tiles = tiles(level, c.of1710());
        Object tile = tiles.apply(A), before = tiles.apply(B);
        c.write().accept(tile, 2);
        assertEquals(2, c.read().of(level, A), "the block it shows");
        set(level, B, tile);
        assertEquals(2, c.read().of(level, B), "what it held");
        c.write().accept(tile, 4);
        assertEquals(4, c.read().of(level, B), "what is written afterwards");
        assertEquals(2, c.read().of(level, A), "the old block is left alone");
        assertFalse(invalid(tile));
        if (!c.same()) return;
        assertSame(tile, tiles.apply(B));
        assertNotSame(before, tile);
        assertNotSame(tile, tiles.apply(A));
        assertEquals(4, c.read().of(level, B));
        c.write().accept(tiles.apply(A), 4);
        c.write().accept(tile, 2);
        assertEquals(4, c.read().of(level, A), "the old block has a tile entity of its own");
        assertEquals(2, c.read().of(level, B));
    }

    @ParameterizedTest
    @MethodSource("thatAModCanMake")
    void aTileAModMade(Case c) throws Exception {
        var level = level(c);
        Object tile = c.own().get();
        c.write().accept(tile, 2);
        set(level, B, tile);
        assertEquals(2, c.read().of(level, B), "what it held");
        c.write().accept(tile, 4);
        assertEquals(4, c.read().of(level, B), "what is written afterwards");
        if (c.same()) assertSame(tile, tiles(level, c.of1710()).apply(B));
    }

    /** What a mod writes into the data of a tile entity it reads back is in the block. */
    @ParameterizedTest
    @MethodSource("thatAModCanMake")
    void itsDataSaysWhatTheBlockHas(Case c) throws Exception {
        if (c.name().equals("beacon name")) return; // in no data of the old games
        var level = level(c);
        var tiles = tiles(level, c.of1710());
        c.write().accept(tiles.apply(A), 2);
        if (tiles.apply(A) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity from) {
            var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
            from.writeToNBT(tag);
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity) tiles.apply(B)).readFromNBT(tag);
        } else {
            var tag = ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity) tiles.apply(A)).writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
            ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity) tiles.apply(B)).readFromNBT(tag);
        }
        assertEquals(2, c.read().of(level, B));
    }

    /** A view that keeps its block entity for good stays with the old block. */
    @ParameterizedTest
    @MethodSource("all")
    void noViewKeepsItsBlockForGood(Case c) throws Exception {
        for (Class<?> type = tiles(level(c), c.of1710()).apply(A).getClass(); type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !java.lang.reflect.Modifier.isFinal(field.getModifiers())) continue;
                for (var game : List.of(BlockEntity.class, Container.class, net.minecraft.world.level.BaseSpawner.class, net.minecraft.world.level.BaseCommandBlock.class)) {
                    assertFalse(game.isAssignableFrom(field.getType()), field.toString());
                }
            }
        }
    }

    /** A chunk that is generated: its block entities have no level. */
    private static GenRegionForTests region(net.minecraft.world.level.block.state.BlockState state) throws Exception {
        var region = GenRegionForTests.empty().withTiles(0, 0);
        org.kylebeep.legacyconnector.Allocated.set(region.getLevel(), net.minecraft.world.level.Level.class, "registryAccess",
                net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        org.kylebeep.legacyconnector.Allocated.set(region, net.minecraft.server.level.WorldGenRegion.class, "level", region.getLevel());
        region.setBlock(A, state, 2);
        region.setBlock(B, state, 2);
        if (state.hasBlockEntity()) assertNull(region.getBlockEntity(A).getLevel());
        return region;
    }

    /** A mod's generator fills the block it placed, and sets the tile entity on another one. */
    @ParameterizedTest
    @MethodSource("all")
    void aSetterWhileTheChunkIsGenerated(Case c) throws Exception {
        var region = region(c.block().defaultBlockState());
        var tiles = tiles(region, c.of1710());
        Object tile = tiles.apply(A);
        c.write().accept(tile, 2);
        assertEquals(2, c.read().of(region, A), "the block it shows");
        set(region, B, tile);
        assertEquals(2, c.read().of(region, B), "what it held");
        c.write().accept(tile, 4);
        assertEquals(4, c.read().of(region, B), "what is written afterwards");
        assertEquals(2, c.read().of(region, A), "the old block is left alone");
    }

    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos A1122 = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);

    private static void holds(LevelAccessor level, net.minecraft.world.item.Item disc) {
        assertSame(disc, ((net.minecraft.world.level.block.entity.JukeboxBlockEntity) level.getBlockEntity(A)).getTheItem().getItem());
        assertEquals(disc != Items.AIR, level.getBlockState(A).getValue(net.minecraft.world.level.block.JukeboxBlock.HAS_RECORD));
        assertEquals(level.getBlockState(A), level.getBlockEntity(A).getBlockState());
    }

    @Test
    void aDiscPutIntoAGeneratedJukebox1710() throws Exception {
        var region = region(Blocks.JUKEBOX.defaultBlockState());
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        var disc = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.MUSIC_DISC_13));
        var tile = (legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.TileEntityJukebox) world.getTileEntity(5, 64, 5);
        tile.func_145857_a(disc);
        holds(region, Items.MUSIC_DISC_13);
        tile.func_145857_a(null);
        holds(region, Items.AIR);
        legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.mcc$insert(world, 5, 64, 5, disc); // func_149926_b of the game's jukebox
        holds(region, Items.MUSIC_DISC_13);
        assertSame(Items.MUSIC_DISC_13, disc.mcc$modern().getItem(), "the mod keeps its stack");
    }

    @Test
    void aDiscPutIntoAGeneratedJukebox1122() throws Exception {
        var region = region(Blocks.JUKEBOX.defaultBlockState());
        var world = world1122(region);
        var disc = stack1122(new ItemStack(Items.MUSIC_DISC_13));
        var tile = (legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox.TileEntityJukebox) world.getTileEntity(A1122);
        tile.setRecord(disc);
        holds(region, Items.MUSIC_DISC_13);
        tile.setRecord(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        holds(region, Items.AIR);
        ((legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox) legacyconnector.v1_12_2.net.minecraft.init.Blocks.JUKEBOX).insertRecord(world, A1122, world.getBlockState(A1122), disc);
        holds(region, Items.MUSIC_DISC_13);
    }

    /** What is to be smelted asks the recipes in the modern game. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"true,furnace", "true,smoker", "true,blast_furnace", "false,furnace", "false,smoker", "false,blast_furnace"})
    void theThingToSmeltInAGeneratedFurnace(boolean of1710, String block) throws Exception {
        var region = region(BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(block)).defaultBlockState());
        Object tile = tiles(region, of1710).apply(A);
        if (of1710) ((legacyconnector.v1_7_10.net.minecraft.inventory.IInventory) tile).setInventorySlotContents(0, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.BEEF, 3)));
        else ((legacyconnector.v1_12_2.net.minecraft.inventory.IInventory) tile).setInventorySlotContents(0, stack1122(new ItemStack(Items.BEEF, 3)));
        var furnace = (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) region.getBlockEntity(A);
        assertSame(Items.BEEF, furnace.getItem(0).getItem());
        assertEquals(3, furnace.getItem(0).getCount());
        assertEquals(200, org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.getInt(furnace, net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.class, "cookingTotalTime", -1));
    }

    /** The loot goes along unrolled, and the old chest keeps its own. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void aGeneratedChestWhoseLootIsStillToBeRolled(boolean of1710) throws Exception {
        var region = region(Blocks.CHEST.defaultBlockState());
        var from = (net.minecraft.world.level.block.entity.ChestBlockEntity) region.getBlockEntity(A);
        var table = net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON;
        from.setLootTable(table, 7L);
        Object tile = tiles(region, of1710).apply(A);
        set(region, B, tile);
        var to = (net.minecraft.world.level.block.entity.ChestBlockEntity) region.getBlockEntity(B);
        for (var chest : List.of(from, to)) {
            assertEquals(table, chest.getLootTable());
            assertEquals(7L, chest.getLootTableSeed());
        }
        assertSame(tile, tiles(region, of1710).apply(B));
        assertEquals(table, to.getLootTable(), "asking for it rolls nothing");
        assertTrue(to.isEmpty());
    }

    @Test
    void aConditionalCommandBlockInAGeneratedChunk() throws Exception {
        var region = region(Blocks.COMMAND_BLOCK.defaultBlockState().setValue(net.minecraft.world.level.block.CommandBlock.CONDITIONAL, true)
                .setValue(net.minecraft.world.level.block.CommandBlock.FACING, net.minecraft.core.Direction.EAST));
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock) world1122(region).getTileEntity(A1122);
        assertTrue(tile.isConditional());
        assertFalse(tile.setConditionMet(), "nothing behind it");
        assertFalse(tile.isConditionMet());
        region.setBlock(A.west(), Blocks.COMMAND_BLOCK.defaultBlockState(), 2);
        ((net.minecraft.world.level.block.entity.CommandBlockEntity) region.getBlockEntity(A.west())).getCommandBlock().setSuccessCount(1);
        assertTrue(tile.setConditionMet());
        assertTrue(tile.isConditionMet());
    }

    /** A moving block that is taken on: the half way it has gone comes along, and the old place keeps its own. */
    @Test
    void aMovingPistonOf1710() {
        var registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var state = Blocks.MOVING_PISTON.defaultBlockState();
        var from = new net.minecraft.world.level.block.piston.PistonMovingBlockEntity(A, state, Blocks.STONE.defaultBlockState(), net.minecraft.core.Direction.EAST, true, false);
        var data = from.saveCustomOnly(registries);
        data.putFloat("progress", 0.5F);
        from.loadCustomOnly(data, registries);
        var tile = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityPiston(from);
        assertSame(from, tile.mcc$toModern(A, state, registries));
        var there = (net.minecraft.world.level.block.piston.PistonMovingBlockEntity) tile.mcc$toModern(B, state, registries);
        assertNotSame(from, there);
        assertEquals(B, there.getBlockPos());
        assertEquals(Blocks.STONE.defaultBlockState(), there.getMovedState());
        assertEquals(net.minecraft.core.Direction.EAST, there.getDirection());
        assertEquals(0.5F, there.saveCustomOnly(registries).getFloat("progress"));
    }
}
