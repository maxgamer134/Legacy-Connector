package legacyconnector.v1_12_2.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnchantmentTable;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityShulkerBox;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What a mod's own block gets from the game's class it extends: chests in pairs, chorus, detector rails, ender chests, shulker boxes. */
class OwnBlocks1122Test {
    private static final BlockPos AT = new BlockPos(3, 68, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static final class Field extends World {
        final Map<BlockPos, IBlockState> blocks = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final List<String> told = new ArrayList<>();
        final List<Object> carts = new ArrayList<>();

        Field() {
            super((LevelAccessor) null);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, pos.getY() < 64 ? Blocks.END_STONE.getDefaultState() : Blocks.AIR.getDefaultState());
        }

        @Override
        public boolean setBlockState(BlockPos pos, IBlockState state, int flags) {
            blocks.put(pos, state);
            return true;
        }

        @Override
        public boolean isAirBlock(BlockPos pos) {
            return getBlockState(pos).getBlock() == Blocks.AIR;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return tiles.get(pos);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public List getEntitiesWithinAABB(Class kind, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box) {
            return carts.stream().filter(kind::isInstance).toList();
        }

        @Override
        public void playEvent(int type, BlockPos pos, int data) {
            told.add("event " + type);
        }

        @Override
        public void notifyNeighborsOfStateChange(BlockPos pos, Block block, boolean observers) {}

        @Override
        public void scheduleUpdate(BlockPos pos, Block block, int delay) {
            told.add("again in " + delay);
        }

        @Override
        public void updateComparatorOutputLevel(BlockPos pos, Block block) {}

        @Override
        public void markBlockRangeForRenderUpdate(BlockPos from, BlockPos to) {}
    }

    /** Says yes to every chance and keeps the numbers asked. */
    private static final class Asked extends Random {
        final List<Integer> bounds = new ArrayList<>();

        @Override
        public int nextInt(int bound) {
            bounds.add(bound);
            return 0;
        }
    }

    private static final class Flower extends BlockChorusFlower {
        @Override
        public boolean canSurvive(World world, BlockPos pos) {
            return true;
        }
    }

    @Test
    void aChorusFlowerGrowsUpAndThenToTheSides() {
        var field = new Field();
        var flower = new Flower();
        BlockPos ground = new BlockPos(3, 64, 5);
        var chance = new Asked();
        flower.updateTick(field, ground, flower.getDefaultState(), chance);
        assertSame(Blocks.CHORUS_PLANT, field.getBlockState(ground).getBlock());
        assertSame(flower, field.getBlockState(ground.up()).getBlock());
        assertEquals(0, (int) field.getBlockState(ground.up()).getValue(BlockChorusFlower.AGE), "upwards it does not get older");
        assertEquals(List.of(1), chance.bounds, "on end stone it needs no luck");
        assertEquals(List.of("event 1033"), field.told);

        field = new Field();
        for (int i = 1; i <= 4; i++) field.blocks.put(AT.down(i), Blocks.CHORUS_PLANT.getDefaultState());
        chance = new Asked();
        flower.updateTick(field, AT, flower.getDefaultState().withProperty(BlockChorusFlower.AGE, 2), chance);
        assertEquals(List.of(1, 5, 4, 4), chance.bounds, "a stem of four on end stone: 5 chances to go on, 4 tries and one more, 4 sides");
        assertTrue(field.isAirBlock(AT.up()));
        assertSame(Blocks.CHORUS_PLANT, field.getBlockState(AT).getBlock());
        assertEquals(3, (int) field.getBlockState(AT.north()).getValue(BlockChorusFlower.AGE));

        field.blocks.put(AT, flower.getDefaultState().withProperty(BlockChorusFlower.AGE, 4));
        flower.updateTick(field, AT, field.getBlockState(AT), new Asked());
        assertEquals(5, (int) field.getBlockState(AT).getValue(BlockChorusFlower.AGE), "dead");
        assertEquals("event 1034", field.told.get(field.told.size() - 1));
    }

    private static final class Box extends BlockChest {
        Box() {
            super(Type.BASIC);
        }
    }

    public static class Builder extends EntityCreature {
        EnumFacing looks;

        public Builder(World world) {
            super(world);
        }

        @Override
        public EnumFacing getHorizontalFacing() {
            return looks;
        }
    }

    @Test
    void aChestTurnsItsNeighbourOnlyWhenBothThenFaceTheSameWay() throws ReflectiveOperationException {
        var chest = new Box();
        var builder = Allocated.of(Builder.class);
        var old = chest.getDefaultState().withProperty(BlockChest.FACING, EnumFacing.EAST);
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
            for (EnumFacing looks : EnumFacing.Plane.HORIZONTAL) {
                var field = new Field();
                field.blocks.put(AT.offset(side), old);
                field.blocks.put(AT, chest.getDefaultState());
                builder.looks = looks;
                chest.onBlockPlacedBy(field, AT, chest.getDefaultState(), builder, ItemStack.EMPTY);
                boolean beside = looks.getAxis() != side.getAxis();
                assertEquals(beside ? looks.getOpposite() : EnumFacing.EAST, field.getBlockState(AT.offset(side)).getValue(BlockChest.FACING));
                assertEquals(beside ? looks.getOpposite() : EnumFacing.NORTH, field.getBlockState(AT).getValue(BlockChest.FACING));
            }
        }
        var alone = new Field();
        builder.looks = EnumFacing.WEST;
        chest.onBlockPlacedBy(alone, AT, chest.getDefaultState(), builder, ItemStack.EMPTY);
        assertEquals(EnumFacing.EAST, alone.getBlockState(AT).getValue(BlockChest.FACING));
    }

    private static final class Detector extends BlockRailDetector {
        final List<BlockPos> heard = new ArrayList<>();

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            heard.add(pos);
        }
    }

    @Test
    void aDetectorRailTellsTheRailsItIsJoinedTo() {
        var field = new Field();
        var rail = new Detector();
        var slope = rail.getDefaultState().withProperty(BlockRailDetector.SHAPE, BlockRailBase.EnumRailDirection.ASCENDING_EAST);
        field.blocks.put(AT, slope);
        field.blocks.put(AT.west(), rail.getDefaultState());
        field.blocks.put(AT.east().up(), rail.getDefaultState());
        rail.updateConnectedRails(field, AT, slope, true);
        assertEquals(List.of(AT.west(), AT.east().up()), rail.heard);
    }

    /** A mod's own command cart: the comparator behind the rail reads how often its last command worked. */
    @Test
    void aDetectorRailReadsAModsCommandCart() {
        var field = new Field();
        var cart = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartCommandBlock((World) null) {};
        cart.getCommandBlockLogic().setSuccessCount(7);
        field.carts.add(cart);
        var rail = new BlockRailDetector() {};
        assertEquals(0, rail.getComparatorInputOverride(rail.getDefaultState(), field, AT));
        assertEquals(7, rail.getComparatorInputOverride(rail.getDefaultState().withProperty(BlockRailDetector.POWERED, true), field, AT));
    }

    @Test
    void anEnderChestIsSmallerThanABlockAndDropsObsidian() {
        var chest = new BlockEnderChest() {};
        assertEquals(0.875D, chest.getBoundingBox(chest.getDefaultState(), new Field(), AT).maxY);
        assertEquals(0.0625D, chest.getBoundingBox(chest.getDefaultState(), new Field(), AT).minX);
        assertSame(Item.getItemFromBlock(Blocks.OBSIDIAN), chest.getItemDropped(chest.getDefaultState(), new Random(), 0));
        assertEquals(8, chest.quantityDropped(new Random()));
        assertTrue(chest.canSilkHarvest());
    }

    @Test
    void anEnchantingTableHasItsTile() {
        assertSame(TileEntityEnchantmentTable.class, new BlockEnchantmentTable() {}.createNewTileEntity(null, 0).getClass());
    }

    @Test
    void aShutShulkerBoxIsSolidAndDropsNothingByItself() {
        var box = new BlockShulkerBox(EnumDyeColor.RED) {};
        var field = new Field();
        field.tiles.put(AT, new TileEntityShulkerBox());
        var up = box.getDefaultState();
        for (EnumFacing side : EnumFacing.values()) assertEquals(BlockFaceShape.SOLID, box.getBlockFaceShape(field, up, AT, side));
        assertEquals(1.0D, box.getBoundingBox(up, field, AT).maxY);
        box.dropBlockAsItemWithChance(field, AT, up, 1.0F, 0);
        assertFalse(box.isFullCube(up));
        assertTrue(box.causesSuffocation(up));
    }
}
