package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.ArrayList;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Direction;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * The 1.7.10 class {@code net.minecraft.block.BlockCocoa}: a pod in three stages (bits 2-3) on the side of a jungle log (bits 0-1). Mods' fruit pods extend it.
 * The vanilla pod itself is the modern block: what the game does with it (growth, shape, drops) stays there.
 */
public class BlockCocoa extends BlockDirectional implements IGrowable {
    public BlockCocoa() {
        super(Material.plants);
        setTickRandomly(true);
    }

    public BlockCocoa(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (mcc$vanilla != null) {
            super.updateTick(world, x, y, z, random);
        } else if (!canBlockStay(world, x, y, z)) {
            mcc$fall(world, x, y, z);
        } else if (world.rand.nextInt(5) == 0) {
            int meta = world.getBlockMetadata(x, y, z);
            int stage = func_149987_c(meta);
            if (stage < 2) world.setBlockMetadataWithNotify(x, y, z, stage + 1 << 2 | getDirection(meta), 2);
        }
    }

    private void mcc$fall(World world, int x, int y, int z) {
        dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
        world.setBlock(x, y, z, Blocks.air, 0, 2);
    }

    /** 1.7.10 asked only for a free spot here; its item looks for the jungle wood. */
    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return mcc$spotFree(world, x, y, z);
    }

    /** On jungle wood only. */
    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        int side = getDirection(world.getBlockMetadata(x, y, z));
        x += Direction.offsetX[side];
        z += Direction.offsetZ[side];
        return world.getBlock(x, y, z) == Blocks.log && BlockLog.func_150165_c(world.getBlockMetadata(x, y, z)) == 3;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        if (mcc$vanilla == null) setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        if (mcc$vanilla == null) setBlockBoundsBasedOnState(world, x, y, z);
        return super.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    /** The pod grows by two pixels a stage in width and height. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (mcc$gamesOutline(world)) {
            super.setBlockBoundsBasedOnState(world, x, y, z);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int stage = func_149987_c(meta);
        int width = 4 + stage * 2;
        int height = 5 + stage * 2;
        float half = width / 2.0F;
        float low = (8.0F - half) / 16.0F, high = (8.0F + half) / 16.0F, bottom = (12.0F - height) / 16.0F;
        switch (getDirection(meta)) {
            case 0 -> setBlockBounds(low, bottom, (15.0F - width) / 16.0F, high, 0.75F, 0.9375F);
            case 1 -> setBlockBounds(0.0625F, bottom, low, (1.0F + width) / 16.0F, 0.75F, high);
            case 2 -> setBlockBounds(low, bottom, 0.0625F, high, 0.75F, (1.0F + width) / 16.0F);
            case 3 -> setBlockBounds((15.0F - width) / 16.0F, bottom, low, 0.9375F, 0.75F, high);
            default -> { }
        }
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one
        int facing = MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer) * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, facing, 2);
    }

    /** 1.7.10: the pod faces the log it hangs on (top and bottom clicks count as the north side), as a Direction 0 south, 1 west, 2 north, 3 east. */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        if (side == 1 || side == 0) side = 2;
        return switch (side ^ 1) {
            case 2 -> 2;
            case 3 -> 0;
            case 4 -> 1;
            default -> 3;
        };
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) super.onNeighborBlockChange(world, x, y, z, neighbor);
        else if (!canBlockStay(world, x, y, z)) mcc$fall(world, x, y, z);
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return mcc$vanilla != null ? super.getItemDropped(meta, random, fortune) : null;
    }

    /** One cocoa bean, three from a ripe pod. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> drops = super.getDrops(world, x, y, z, meta, fortune);
        if (mcc$vanilla != null) return drops;
        int beans = func_149987_c(meta) >= 2 ? 3 : 1;
        for (int i = 0; i < beans; i++) drops.add(new ItemStack(Items.dye, 1, 3));
        return drops;
    }

    @Override
    public Item getItem(World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getItem(world, x, y, z) : Items.dye;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getDamageValue(world, x, y, z) : 3;
    }

    @Override
    public boolean canFertilize(World world, int x, int y, int z, boolean isClient) {
        return func_149987_c(world.getBlockMetadata(x, y, z)) < 2;
    }

    @Override
    public boolean shouldFertilize(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void fertilize(World world, Random random, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, func_149987_c(meta) + 1 << 2 | getDirection(meta), 2);
    }

    public static int func_149987_c(int meta) {
        return (meta & 12) >> 2;
    }

    /** The pod's icons by growth stage (field_149989_a). */
    public IIcon[] field_149989_a;

    @Override
    public IIcon getIcon(int side, int meta) {
        return mcc$vanilla != null || blockIndexInTexture >= 0 || field_149989_a == null ? super.getIcon(side, meta) : field_149989_a[2];
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        field_149989_a = new IIcon[3];
        for (int i = 0; i < field_149989_a.length; i++) field_149989_a[i] = register.registerIcon(getTextureName() + "_stage_" + i);
    }

    /** The pod's icon for a growth stage (0-2). */
    public IIcon getCocoaIcon(int stage) {
        int s = stage < 0 || stage >= 3 ? 2 : stage;
        if (field_149989_a != null && s < field_149989_a.length && field_149989_a[s] != null) return field_149989_a[s];
        return mcc$vanillaIcon("cocoa_stage_" + s);
    }
}
