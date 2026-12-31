package legacyconnector.v1_12_2.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 dragon egg: falls like sand, by itself and not as a {@link BlockFalling}, and jumps to a free spot nearby when it is clicked. */
public class BlockDragonEgg extends Block {
    protected static final AxisAlignedBB DRAGON_EGG_AABB = new AxisAlignedBB(0.0625D, 0.0D, 0.0625D, 0.9375D, 1.0D, 0.9375D);

    public BlockDragonEgg() {
        super(Material.DRAGON_EGG, legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.BLACK);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return DRAGON_EGG_AABB;
    }

    @Override
    public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
        worldIn.scheduleUpdate(pos, this, tickRate(worldIn));
    }

    @Override
    public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
        if (mcc$tellGame(worldIn, pos, blockIn, fromPos)) return;
        worldIn.scheduleUpdate(pos, this, tickRate(worldIn));
    }

    @Override
    public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand) {
        checkFall(worldIn, pos);
    }

    private void checkFall(World worldIn, BlockPos pos) {
        int bottom = worldIn.mcc$access().getMinBuildHeight(); // 0 in 1.12.2
        if (!falls(worldIn, pos.down()) || pos.getY() < bottom) return;
        if (!BlockFalling.mcc$get$fallInstantly() && worldIn.isAreaLoaded(pos.add(-32, -32, -32), pos.add(32, 32, 32))) {
            worldIn.spawnEntity(new EntityFallingBlock(worldIn, pos.getX() + 0.5F, pos.getY(), pos.getZ() + 0.5F, getDefaultState()));
            return;
        }
        worldIn.setBlockToAir(pos);
        BlockPos target = pos;
        while (falls(worldIn, target) && target.getY() > bottom) target = target.down();
        if (target.getY() > bottom) worldIn.setBlockState(target, getDefaultState(), 2);
    }

    private static boolean falls(World worldIn, BlockPos pos) {
        return worldIn.isAirBlock(pos) && BlockFalling.canFallThrough(worldIn.getBlockState(pos));
    }

    @Override
    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
            float hitX, float hitY, float hitZ) {
        teleport(worldIn, pos);
        return true;
    }

    @Override
    public void onBlockClicked(World worldIn, BlockPos pos, EntityPlayer playerIn) {
        teleport(worldIn, pos);
    }

    private void teleport(World worldIn, BlockPos pos) {
        IBlockState state = worldIn.getBlockState(pos);
        if (state.getBlock() != this) return;
        Random rand = worldIn.rand;
        for (int i = 0; i < 1000; ++i) {
            BlockPos target = pos.add(rand.nextInt(16) - rand.nextInt(16), rand.nextInt(8) - rand.nextInt(8), rand.nextInt(16) - rand.nextInt(16));
            if (worldIn.isAirBlock(target)) {
                if (worldIn.isRemote) {
                    for (int j = 0; j < 128; ++j) {
                        double along = rand.nextDouble();
                        float xSpeed = (rand.nextFloat() - 0.5F) * 0.2F;
                        float ySpeed = (rand.nextFloat() - 0.5F) * 0.2F;
                        float zSpeed = (rand.nextFloat() - 0.5F) * 0.2F;
                        double x = target.getX() + (pos.getX() - target.getX()) * along + (rand.nextDouble() - 0.5D) + 0.5D;
                        double y = target.getY() + (pos.getY() - target.getY()) * along + rand.nextDouble() - 0.5D;
                        double z = target.getZ() + (pos.getZ() - target.getZ()) * along + (rand.nextDouble() - 0.5D) + 0.5D;
                        worldIn.spawnParticle(EnumParticleTypes.PORTAL, x, y, z, xSpeed, ySpeed, zSpeed);
                    }
                } else {
                    worldIn.setBlockState(target, state, 2);
                    worldIn.setBlockToAir(pos);
                }
                return;
            }
        }
    }

    @Override
    public int tickRate(World worldIn) {
        return 5;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean shouldSideBeRendered(IBlockState blockState, IBlockAccess blockAccess, BlockPos pos, EnumFacing side) {
        return true;
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess worldIn, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }
}
