package legacyconnector.v1_12_2.net.minecraft.block;

import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 lily pad: floats on still water (or ice), breaks boats that hit it. */
public class BlockLilyPad extends BlockBush {
    protected static final AxisAlignedBB LILY_PAD_AABB = new AxisAlignedBB(0.0625D, 0.0D, 0.0625D, 0.9375D, 0.09375D, 0.9375D);

    protected BlockLilyPad() {
        setCreativeTab(CreativeTabs.DECORATIONS);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return LILY_PAD_AABB;
    }

    @Override
    protected boolean canSustainBush(IBlockState state) {
        return state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER || state.getMaterial() == Material.ICE;
    }

    @Override
    public boolean canBlockStay(World worldIn, BlockPos pos, IBlockState state) {
        if (pos.getY() < worldIn.mcc$buildBottom() || pos.getY() >= worldIn.mcc$buildTop()) return false;
        IBlockState below = worldIn.getBlockState(pos.down());
        Material m = below.getMaterial();
        return m == Material.WATER && below.getPropertyKeys().contains(BlockLiquid.LEVEL) && below.getValue(BlockLiquid.LEVEL) == 0 || m == Material.ICE;
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return 0;
    }

    /** 1.8, client only: the pad's own green. */
    @Override
    public int getBlockColor() {
        return 7455580;
    }

    /** A boat is not held up by it... */
    @Override
    public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox, java.util.List<AxisAlignedBB> collidingBoxes,
            Entity entityIn, boolean isActualState) {
        if (!(entityIn instanceof EntityBoat)) addCollisionBoxToList(pos, entityBox, collidingBoxes, LILY_PAD_AABB);
    }

    /** ... and breaks it. */
    @Override
    public void onEntityCollision(World worldIn, BlockPos pos, IBlockState state, Entity entityIn) {
        super.onEntityCollision(worldIn, pos, state, entityIn);
        if (entityIn instanceof EntityBoat) worldIn.destroyBlock(new BlockPos(pos), true);
    }

    // 1.8, client only: the class tinted itself, so a mod's subclass needs no colour of its own (from 1.9 on only the game's own blocks had a handler)

    @Override
    public int getRenderColor(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return 7455580;
    }

    @Override
    public int colorMultiplier(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int renderPass) {
        return 2129968;
    }
}
