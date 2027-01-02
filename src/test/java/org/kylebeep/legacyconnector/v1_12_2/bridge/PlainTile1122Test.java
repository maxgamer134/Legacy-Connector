package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A modern block whose block entity is no container and offers nothing: an old mod that carries blocks asks the world for its tile entity. */
class PlainTile1122Test {
    private static final net.minecraft.core.BlockPos HIVE = new net.minecraft.core.BlockPos(1, 64, 2), LECTERN = new net.minecraft.core.BlockPos(5, 64, 2);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    private static BlocksLevel level(BlockState hive, BlockState lectern) throws Exception {
        return BlocksLevel.withTiles(Map.of(HIVE, hive, LECTERN, lectern), false).writable();
    }

    /** As they stand after a mod set the blocks anew with the metadata it carries. */
    private static BlocksLevel empty() throws Exception {
        return level(Blocks.BEEHIVE.defaultBlockState(), Blocks.LECTERN.defaultBlockState());
    }

    private static BlocksLevel full() throws Exception {
        var level = level(Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 3).setValue(BeehiveBlock.FACING, Direction.EAST),
                Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true).setValue(LecternBlock.POWERED, true));
        hive(level).storeBee(BeehiveBlockEntity.Occupant.create(7));
        hive(level).storeBee(BeehiveBlockEntity.Occupant.create(9));
        lectern(level).setBook(new ItemStack(Items.WRITABLE_BOOK));
        return level;
    }

    private static BeehiveBlockEntity hive(BlocksLevel level) {
        return assertInstanceOf(BeehiveBlockEntity.class, level.getBlockEntity(HIVE));
    }

    private static LecternBlockEntity lectern(BlocksLevel level) {
        return assertInstanceOf(LecternBlockEntity.class, level.getBlockEntity(LECTERN));
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(net.minecraft.core.BlockPos at) {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ());
    }

    private static TileEntity tile(BlocksLevel level, net.minecraft.core.BlockPos at) {
        TileEntity te = WorldBridge1122.wrap(level).getTileEntity(pos(at));
        assertNotNull(te, "the block says it has one");
        return te;
    }

    private static void put(BlocksLevel level, net.minecraft.core.BlockPos at, TileEntity te) {
        WorldBridge1122.wrap(level).setTileEntity(pos(at), te);
    }

    private static TileEntity made(NBTTagCompound tag) {
        return TileEntity.create((World) null, tag);
    }

    private static NBTTagCompound saved(BlocksLevel level, net.minecraft.core.BlockPos at) {
        return tile(level, at).writeToNBT(new NBTTagCompound());
    }

    private static void arrived(BlocksLevel to, Direction facing, String how) {
        assertEquals(2, hive(to).getOccupantCount(), how);
        assertSame(Items.WRITABLE_BOOK, lectern(to).getBook().getItem(), how);
        assertTrue(to.getBlockState(LECTERN).getValue(LecternBlock.HAS_BOOK), "the book is seen and can be taken, " + how);
        assertFalse(to.getBlockState(LECTERN).getValue(LecternBlock.POWERED), "a turned page's signal does not stay on, " + how);
        assertEquals(3, to.getBlockState(HIVE).getValue(BeehiveBlock.HONEY_LEVEL), how);
        assertEquals(facing, to.getBlockState(HIVE).getValue(BeehiveBlock.FACING), how);
    }

    /** A box takes what the tile entity writes and gives it back to the one that stands at the other place. */
    @Test
    void aBoxCarriesBeesHoneyAndBook() throws Exception {
        var from = full();
        var to = empty();
        tile(to, HIVE).readFromNBT(saved(from, HIVE));
        tile(to, LECTERN).readFromNBT(saved(from, LECTERN));
        arrived(to, Direction.EAST, "read there");
        tile(to, HIVE).readFromNBT(saved(from, HIVE));
        arrived(to, Direction.EAST, "read twice: once all the same");
    }

    /** A carrying tool makes a tile entity of the saved data and puts it there. */
    @Test
    void aTileEntityMadeOfTheDataCarriesThem() throws Exception {
        var from = full();
        var to = empty();
        put(to, HIVE, made(saved(from, HIVE)));
        put(to, LECTERN, made(saved(from, LECTERN)));
        arrived(to, Direction.EAST, "made of the data");
    }

    /** A frame takes the object itself out of the world and puts it down at the next place. */
    @Test
    void aFrameTakesTheObjectAlong() throws Exception {
        var from = full();
        var to = empty();
        TileEntity hive = tile(from, HIVE);
        put(to, HIVE, hive);
        put(to, LECTERN, tile(from, LECTERN));
        arrived(to, Direction.EAST, "the object itself");
        NBTTagCompound now = new NBTTagCompound();
        hive(to).storeBee(BeehiveBlockEntity.Occupant.create(1));
        hive.writeToNBT(now);
        assertEquals(3, now.mcc$modern().getCompound("legacyconnector:data").getList("bees", 10).size(), "it is the new place's from there on");
    }

    /** A mod that turned the block keeps its choice. */
    @Test
    void theWayAModTurnedItStays() throws Exception {
        var to = level(Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.SOUTH), Blocks.LECTERN.defaultBlockState());
        tile(to, HIVE).readFromNBT(saved(full(), HIVE));
        assertEquals(Direction.SOUTH, to.getBlockState(HIVE).getValue(BeehiveBlock.FACING));
        assertEquals(3, to.getBlockState(HIVE).getValue(BeehiveBlock.HONEY_LEVEL));
    }

    /** What a pipe, a cable, a frame and a block breaker ask about a block beside them. */
    @Test
    void pipesFramesAndBreakersMeetABareTileEntity() throws Exception {
        var level = full();
        TileEntity te = tile(level, HIVE);
        var state = StatesBridge1122.toLegacy(Blocks.BEEHIVE.defaultBlockState());
        assertTrue(state.getBlock().hasTileEntity(state), "a frame and a breaker ask the block first");
        assertFalse(te instanceof legacyconnector.v1_12_2.net.minecraft.inventory.IInventory, "an item pipe does not connect");
        for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
            assertFalse(te.hasCapability(legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side));
            assertFalse(te.hasCapability(legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side));
            assertFalse(te.hasCapability(legacyconnector.v1_12_2.net.minecraftforge.energy.CapabilityEnergy.ENERGY, side));
        }
        assertFalse(te instanceof legacyconnector.v1_12_2.net.minecraft.util.ITickable, "the old mod ticks nothing");
        assertFalse(te.isInvalid());
        assertEquals(2, hive(level).getOccupantCount(), "asking takes nothing");
    }
}
