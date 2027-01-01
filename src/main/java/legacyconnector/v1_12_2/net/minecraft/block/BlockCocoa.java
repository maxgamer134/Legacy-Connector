package legacyconnector.v1_12_2.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 cocoa pods: hang on jungle logs (the facing in bits 0-1), age 0-2 (bits 2-3); ripe they drop three beans. */
public class BlockCocoa extends BlockHorizontal implements IGrowable {
    public static final PropertyInteger AGE = PropertyInteger.create("age", 0, 2);

    public BlockCocoa() {
        super(Material.PLANTS);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(AGE, 0));
        setTickRandomly(true);
    }

    @Override
    public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand) {
        if (!canBlockStay(worldIn, pos, state) && !mcc$standsToday(worldIn, pos)) {
            dropBlock(worldIn, pos, state);
            return;
        }
        int age = state.getValue(AGE);
        if (age < 2 && legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onCropsGrowPre(worldIn, pos, state, rand.nextInt(5) == 0)) {
            worldIn.setBlockState(pos, state.withProperty(AGE, age + 1), 2);
            legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onCropsGrowPost(worldIn, pos, state, worldIn.getBlockState(pos));
        }
    }

    public boolean canBlockStay(World worldIn, BlockPos pos, IBlockState state) {
        IBlockState log = worldIn.getBlockState(pos.offset(state.getValue(FACING)));
        return log.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.LOG && log.getValue(BlockOldLog.VARIANT) == BlockPlanks.EnumType.JUNGLE;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public IBlockState getStateForPlacement(World worldIn, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta,
            EntityLivingBase placer) {
        if (!facing.getAxis().isHorizontal()) facing = EnumFacing.NORTH;
        return getDefaultState().withProperty(FACING, facing.getOpposite()).withProperty(AGE, 0);
    }

    @Override
    public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
        if (mcc$tellGame(worldIn, pos, blockIn, fromPos)) return;
        if (!canBlockStay(worldIn, pos, state)) dropBlock(worldIn, pos, state);
    }

    private void dropBlock(World worldIn, BlockPos pos, IBlockState state) {
        worldIn.setBlockState(pos, legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState(), 3);
        dropBlockAsItem(worldIn, pos, state, 0);
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        int count = state.getValue(AGE) >= 2 ? 3 : 1;
        for (int i = 0; i < count; ++i) drops.add(new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DYE, 1, EnumDyeColor.BROWN.getDyeDamage()));
    }

    @Override
    public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state) {
        return new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DYE, 1, EnumDyeColor.BROWN.getDyeDamage());
    }

    @Override
    public boolean canGrow(World worldIn, BlockPos pos, IBlockState state, boolean isClient) {
        return state.getValue(AGE) < 2;
    }

    @Override
    public boolean canUseBonemeal(World worldIn, Random rand, BlockPos pos, IBlockState state) {
        return true;
    }

    @Override
    public void grow(World worldIn, Random rand, BlockPos pos, IBlockState state) {
        worldIn.setBlockState(pos, state.withProperty(AGE, state.getValue(AGE) + 1), 2);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta)).withProperty(AGE, (meta & 15) >> 2);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | state.getValue(AGE) << 2;
    }

    /** 1.12's own rotation of the facing (structure pieces turn every state they place). */
    @Override
    public IBlockState withRotation(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.Rotation rot) {
        return state.withProperty(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public IBlockState withMirror(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.Mirror mirror) {
        return state.withRotation(mirror.toRotation(state.getValue(FACING)));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, AGE);
    }

    /** Nothing holds on to it: fences, walls and panes beside it stay apart. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape getBlockFaceShape(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing face) {
        return mcc$vanilla != null ? super.getBlockFaceShape(world, state, pos, face) : legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape.UNDEFINED;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer getRenderLayer() {
        return mcc$vanilla != null ? super.getRenderLayer() : legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.CUTOUT;
    }

    // the pod by its age, hanging on the south, north, west and east side of its place
    private static final double[][][] MCC_PODS = {
            {{0.375D, 0.4375D, 0.6875D, 0.625D, 0.75D, 0.9375D}, {0.3125D, 0.3125D, 0.5625D, 0.6875D, 0.75D, 0.9375D}, {0.25D, 0.1875D, 0.4375D, 0.75D, 0.75D, 0.9375D}},
            {{0.375D, 0.4375D, 0.0625D, 0.625D, 0.75D, 0.3125D}, {0.3125D, 0.3125D, 0.0625D, 0.6875D, 0.75D, 0.4375D}, {0.25D, 0.1875D, 0.0625D, 0.75D, 0.75D, 0.5625D}},
            {{0.0625D, 0.4375D, 0.375D, 0.3125D, 0.75D, 0.625D}, {0.0625D, 0.3125D, 0.3125D, 0.4375D, 0.75D, 0.6875D}, {0.0625D, 0.1875D, 0.25D, 0.5625D, 0.75D, 0.75D}},
            {{0.6875D, 0.4375D, 0.375D, 0.9375D, 0.75D, 0.625D}, {0.5625D, 0.3125D, 0.3125D, 0.9375D, 0.75D, 0.6875D}, {0.4375D, 0.1875D, 0.25D, 0.9375D, 0.75D, 0.75D}}};

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getBoundingBox(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (mcc$vanilla != null) return super.getBoundingBox(state, world, pos);
        double[] b = MCC_PODS[switch (state.getValue(FACING)) {
            case SOUTH -> 0;
            case WEST -> 2;
            case EAST -> 3;
            default -> 1;
        }][state.getValue(AGE)];
        return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    /** Hangs where its placer looks. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one: the game placed it its way
        world.setBlockState(pos, state.withProperty(FACING, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.fromAngle(legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer))), 2);
    }
}
