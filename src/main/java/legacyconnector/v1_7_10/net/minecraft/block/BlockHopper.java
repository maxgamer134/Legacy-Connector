package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * The 1.7.10 class {@code net.minecraft.block.BlockHopper} (hand-written: do not regenerate). A mod's hopper that extends it lives by these methods: its
 * tile entity, the screen, the redstone lock, the contents it drops. The vanilla hopper itself is the modern block, so for that one they leave the answer to it.
 */
public class BlockHopper extends BlockContainer {
    private final Random field_149922_a = new Random();

    public BlockHopper(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockHopper(Material material) {
        super(material);
        setCreativeTab(CreativeTabs.tabRedstone);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    public BlockHopper() {
        this(Material.iron);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (mcc$games()) super.setBlockBoundsBasedOnState(world, x, y, z);
        else setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The bowl: a floor at 0.625 and four walls of 0.125. */
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
        if (mcc$games()) {
            super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
            return;
        }
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.625F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        float wall = 0.125F;
        setBlockBounds(0.0F, 0.0F, 0.0F, wall, 1.0F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, wall);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBounds(1.0F - wall, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBounds(0.0F, 0.0F, 1.0F - wall, 1.0F, 1.0F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** 1.7.10: the output faces away from the clicked side (never up). */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        int facing = Facing.oppositeSide[side];
        return facing == 1 ? 0 : facing;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return mcc$games() ? super.createNewTileEntity(world, meta) : new TileEntityHopper();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one passed the call on
        if (stack == null || !stack.hasDisplayName()) return;
        TileEntityHopper hopper = func_149920_e(world, x, y, z);
        if (hopper != null) hopper.func_145886_a(stack.getDisplayName());
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!mcc$games()) updateBlockData(world, x, y, z);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (world.isRemote) return true;
        TileEntityHopper hopper = func_149920_e(world, x, y, z);
        if (hopper != null) player.func_146093_a(hopper);
        return true;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$games()) super.onNeighborBlockChange(world, x, y, z, neighbor);
        else updateBlockData(world, x, y, z);
    }

    /** Locks the hopper (bit 3) while it is powered. */
    private void updateBlockData(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int facing = getDirectionFromMetadata(meta);
        boolean free = !world.isBlockIndirectlyGettingPowered(x, y, z);
        if (free != getActiveStateFromMetadata(meta)) world.setBlockMetadataWithNotify(x, y, z, facing | (free ? 0 : 8), 4);
    }

    /** Drops what the inventory of a broken block holds, in piles of 10 to 30 that fly apart. */
    public static void mcc$spill(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.inventory.IInventory inventory, Random random) {
        for (int slot = 0; slot < inventory.getSizeInventory(); ++slot) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null) continue;
            float dx = random.nextFloat() * 0.8F + 0.1F;
            float dy = random.nextFloat() * 0.8F + 0.1F;
            float dz = random.nextFloat() * 0.8F + 0.1F;
            while (stack.mcc$count() > 0) {
                int count = Math.min(random.nextInt(21) + 10, stack.mcc$count());
                stack.mcc$setCount(stack.mcc$count() - count);
                ItemStack pile = new ItemStack(stack.getItem(), count, stack.getItemDamage());
                if (stack.hasTagCompound()) pile.setTagCompound((NBTTagCompound) stack.getTagCompound().copy());
                EntityItem item = new EntityItem(world, x + dx, y + dy, z + dz, pile);
                Entity.mcc$set$motionX(item, (float) random.nextGaussian() * 0.05F);
                Entity.mcc$set$motionY(item, (float) random.nextGaussian() * 0.05F + 0.2F);
                Entity.mcc$set$motionZ(item, (float) random.nextGaussian() * 0.05F);
                world.spawnEntityInWorld(item);
            }
        }
    }

    /** Spills the contents, in piles of 10 to 30. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntityHopper hopper = mcc$games() ? null : func_149920_e(world, x, y, z);
        if (hopper != null) {
            mcc$spill(world, x, y, z, hopper, field_149922_a);
            world.func_147453_f(x, y, z, block);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return !mcc$games() || super.shouldSideBeRendered(world, x, y, z, side);
    }

    @Override
    public String getItemIconName() {
        return mcc$games() ? super.getItemIconName() : "hopper";
    }

    private IIcon mcc$outside, mcc$top;

    @Override
    public IIcon getIcon(int side, int meta) {
        if (mcc$games() || blockIndexInTexture >= 0) return super.getIcon(side, meta);
        return side == 1 ? mcc$top : mcc$outside;
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        if (mcc$games()) {
            super.registerBlockIcons(register);
            return;
        }
        mcc$outside = register.registerIcon("hopper_outside");
        mcc$top = register.registerIcon("hopper_top");
        register.registerIcon("hopper_inside"); // read through getHopperIcon
    }

    /** The facing of a hopper's output (0 down, 2-5 sides) from its metadata. */
    public static int getDirectionFromMetadata(int meta) {
        return meta & 7;
    }

    /** Whether the hopper is enabled (bit 3 is set while it is powered and locked). */
    public static boolean getActiveStateFromMetadata(int meta) {
        return (meta & 8) != 8;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return !mcc$games() || super.hasComparatorInputOverride();
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        if (mcc$games()) return super.getComparatorInputOverride(world, x, y, z, side);
        return Container.calcRedstoneFromInventory(func_149920_e(world, x, y, z));
    }

    /** The vanilla hopper textures by their 1.7.10 names: "hopper_outside", "hopper_inside" (null for others). */
    public static IIcon getHopperIcon(String name) {
        if ("hopper_outside".equals(name)) return mcc$vanillaIcon("hopper_outside");
        if ("hopper_inside".equals(name)) return mcc$vanillaIcon("hopper_inside");
        return null;
    }

    /** The hopper tile entity at the position, or null. */
    public static TileEntityHopper func_149920_e(IBlockAccess world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof TileEntityHopper h ? h : null;
    }
}
