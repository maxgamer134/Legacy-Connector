package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.BlockBush;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import legacyconnector.v1_12_2.net.minecraft.util.Mirror;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.Rotation;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType;
import legacyconnector.v1_12_2.net.minecraftforge.common.IShearable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.GameBlockCalls;
import org.kylebeep.legacyconnector.core.LaterBlocks;

/** A plant 1.12.2 never had: a {@code BlockBush} for old mods, and in everything else as its block in the game is. */
public class LaterPlant1122 extends BlockBush implements Vanilla1122.StandIn {
    private final Block plant;
    /** Answers what every block without a class of its own here answers. */
    private final Vanilla1122.VanillaBlock plain;

    LaterPlant1122(Block plant) {
        super(Vanilla1122.standInMaterial(plant));
        this.plant = plant;
        plain = new Vanilla1122.VanillaBlock(Vanilla1122.standInMaterial(plant));
        VanillaBlocks1122.bind(plain, plant);
    }

    /** The state at the place if the plant stands there, else the plant's usual one. */
    private BlockState at(World world, BlockPos pos) {
        BlockState there = world.mcc$stateAtLegacy(pos);
        return there.is(plant) ? there : plant.defaultBlockState();
    }

    private static net.minecraft.core.BlockPos modern(BlockPos pos) {
        return new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    // ------------------------------------------------------------------ state

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, Vanilla1122.VanillaBlock.META);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(Vanilla1122.VanillaBlock.META, meta & 15);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return plain == null ? 0 : plain.getMetaFromState(state);
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rot) {
        return plain.withRotation(state, rot);
    }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirror) {
        return plain.withMirror(state, mirror);
    }

    // ------------------------------------------------------------------ where it stands and grows

    @Override
    public boolean isReplaceable(IBlockAccess world, BlockPos pos) {
        return plain.isReplaceable(world, pos);
    }

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos pos) {
        return world == null || world.getBlockState(pos).getBlock().isReplaceable(world, pos) && stays(world, pos, plant.defaultBlockState());
    }

    @Override
    public boolean canBlockStay(World world, BlockPos pos, IBlockState state) {
        return world == null || stays(world, pos, at(world, pos));
    }

    private static boolean stays(World world, BlockPos pos, BlockState state) {
        return state.canSurvive(world.mcc$access(), modern(pos));
    }

    /** The game's own update: a plant grows, or falls when its soil is gone. */
    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
        var level = world == null ? null : world.mcc$liveLevel();
        if (GameBlockCalls.reachable(level) && level.getBlockState(modern(pos)).is(plant)) GameBlockCalls.tick(level, modern(pos));
    }

    @Override
    public EnumPlantType getPlantType(IBlockAccess world, BlockPos pos) {
        return EnumPlantType.getPlantType(LaterBlocks.plantType(plant));
    }

    // ------------------------------------------------------------------ shape and light

    private static AxisAlignedBB box(VoxelShape shape) {
        return shape.isEmpty() ? NULL_AABB : AxisAlignedBB.mcc$of(shape.bounds());
    }

    @Override
    public AxisAlignedBB mcc$staticBounds(IBlockState state) {
        AxisAlignedBB box = plant == null ? null : box(plant.defaultBlockState().getShape(EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
        return box == null ? BUSH_AABB : box;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return mcc$staticBounds(state);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return box(plant.defaultBlockState().getCollisionShape(EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
    }

    @Override
    public boolean canCollideCheck(IBlockState state, boolean hitIfLiquid) {
        return plain.canCollideCheck(state, hitIfLiquid);
    }

    @Override
    public int getLightValue(IBlockState state) {
        return plain == null ? super.getLightValue(state) : plain.getLightValue(state);
    }

    @Override
    public int getLightOpacity(IBlockState state) {
        return plain == null ? 0 : plain.getLightOpacity(state);
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return plain == null ? super.getRenderType(state) : plain.getRenderType(state);
    }

    @Override
    public float getExplosionResistance(Entity exploder) {
        return plain.getExplosionResistance(exploder);
    }

    // ------------------------------------------------------------------ drops

    /** What the game gives for it with that tool, null where its level may not be asked. */
    final List<ItemStack> drops(IBlockAccess access, BlockPos pos, net.minecraft.world.item.ItemStack tool) {
        if (!(access instanceof World world) || pos == null || !(world.mcc$liveLevel() instanceof ServerLevel level) || !GameBlockCalls.reachable(level)) return null;
        List<ItemStack> out = new java.util.ArrayList<>();
        for (var drop : Block.getDrops(at(world, pos), level, modern(pos), null, null, tool)) if (!drop.isEmpty()) out.add(Stacks1122.fromModern(drop));
        return out;
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        List<ItemStack> own = drops(world, pos, net.minecraft.world.item.ItemStack.EMPTY);
        if (own == null) super.getDrops(drops, world, pos, state, fortune);
        else drops.addAll(own);
    }

    /** One that shears take (seagrass), as they took tall grass. */
    static final class Sheared extends LaterPlant1122 implements IShearable {
        Sheared(Block plant) {
            super(plant);
        }

        @Override
        public boolean isShearable(ItemStack item, IBlockAccess world, BlockPos pos) {
            return true;
        }

        @Override
        public List<ItemStack> onSheared(ItemStack item, IBlockAccess world, BlockPos pos, int fortune) {
            List<ItemStack> own = drops(world, pos, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHEARS));
            return own != null ? own : List.of(new ItemStack(this));
        }
    }
}
