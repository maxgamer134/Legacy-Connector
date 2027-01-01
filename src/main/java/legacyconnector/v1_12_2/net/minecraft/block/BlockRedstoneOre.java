package legacyconnector.v1_12_2.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;

/** 1.12.2's redstone ore: it sparkles when touched, walked on or lit; the game's own lights up. */
public class BlockRedstoneOre extends Block {
    private final boolean isOn;

    public BlockRedstoneOre(boolean isOn) {
        super(Material.ROCK);
        if (isOn) setTickRandomly(true);
        this.isOn = isOn;
    }

    @Override
    public int tickRate(World worldIn) {
        return 30;
    }

    @Override
    public void onBlockClicked(World worldIn, BlockPos pos, EntityPlayer playerIn) {
        activate(worldIn, pos);
        super.onBlockClicked(worldIn, pos, playerIn);
    }

    @Override
    public void onEntityWalk(World worldIn, BlockPos pos, Entity entityIn) {
        activate(worldIn, pos);
        super.onEntityWalk(worldIn, pos, entityIn);
    }

    @Override
    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing facing, float hitX,
            float hitY, float hitZ) {
        activate(worldIn, pos);
        return super.onBlockActivated(worldIn, pos, state, playerIn, hand, facing, hitX, hitY, hitZ);
    }

    private void activate(World worldIn, BlockPos pos) {
        spawnParticles(worldIn, pos);
        if (this == Blocks.REDSTONE_ORE) worldIn.setBlockState(pos, Blocks.LIT_REDSTONE_ORE.getDefaultState());
    }

    @Override
    public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand) {
        if (VanillaSwap1122.superToVanilla(this)) return; // a swapped vanilla block's super call
        if (this == Blocks.LIT_REDSTONE_ORE) worldIn.setBlockState(pos, Blocks.REDSTONE_ORE.getDefaultState());
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Items.REDSTONE;
    }

    @Override
    public int quantityDroppedWithBonus(int fortune, Random random) {
        return quantityDropped(random) + random.nextInt(fortune + 1);
    }

    @Override
    public int quantityDropped(Random random) {
        return 4 + random.nextInt(2);
    }

    @Override
    public int getExpDrop(IBlockState state, IBlockAccess world, BlockPos pos, int fortune) {
        return getItemDropped(state, RANDOM, fortune) != Item.getItemFromBlock(this) ? 1 + RANDOM.nextInt(5) : 0;
    }

    @Override
    public void randomDisplayTick(IBlockState stateIn, World worldIn, BlockPos pos, Random rand) {
        if (VanillaSwap1122.superToVanilla(this)) return; // a swapped vanilla block's super call
        if (isOn) spawnParticles(worldIn, pos);
    }

    /** Red dust just outside each open side. */
    private void spawnParticles(World worldIn, BlockPos pos) {
        Random random = worldIn.rand;
        double out = 0.0625D;
        for (int side = 0; side < 6; ++side) {
            double x = pos.getX() + random.nextFloat(), y = pos.getY() + random.nextFloat(), z = pos.getZ() + random.nextFloat();
            if (side == 0 && !worldIn.getBlockState(pos.up()).isOpaqueCube()) y = pos.getY() + out + 1.0D;
            if (side == 1 && !worldIn.getBlockState(pos.down()).isOpaqueCube()) y = pos.getY() - out;
            if (side == 2 && !worldIn.getBlockState(pos.south()).isOpaqueCube()) z = pos.getZ() + out + 1.0D;
            if (side == 3 && !worldIn.getBlockState(pos.north()).isOpaqueCube()) z = pos.getZ() - out;
            if (side == 4 && !worldIn.getBlockState(pos.east()).isOpaqueCube()) x = pos.getX() + out + 1.0D;
            if (side == 5 && !worldIn.getBlockState(pos.west()).isOpaqueCube()) x = pos.getX() - out;
            if (x < pos.getX() || x > pos.getX() + 1 || y < 0.0D || y > pos.getY() + 1 || z < pos.getZ() || z > pos.getZ() + 1) {
                worldIn.spawnParticle(EnumParticleTypes.REDSTONE, x, y, z, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    @Override
    protected ItemStack getSilkTouchDrop(IBlockState state) {
        return new ItemStack(Blocks.REDSTONE_ORE);
    }

    @Override
    public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state) {
        return mcc$picked(new ItemStack(Item.getItemFromBlock(Blocks.REDSTONE_ORE), 1, damageDropped(state)), worldIn, pos);
    }
}
