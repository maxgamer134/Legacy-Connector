package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/**
 * The furnace. 1.7.10 swapped {@code furnace} and {@code lit_furnace} while it burned; the modern furnace (and smoker, blast
 * furnace) has a {@code lit} property instead, which {@link #updateFurnaceBlockState} sets.
 */
public class BlockFurnace extends BlockContainer {
    /** {@code field_149932_b}: this is the burning furnace block. */
    protected final boolean isBurning;
    /** {@code field_149934_M}: set while the block is being swapped, so the tile entity is kept. */
    public static boolean field_149934_M;

    public BlockFurnace(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.isBurning = "minecraft:lit_furnace".equals(info.legacyName());
    }

    protected BlockFurnace(boolean burning) {
        super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        this.isBurning = burning;
    }

    /** Lights or puts out the furnace at the position, keeping its contents and facing. */
    public static void updateFurnaceBlockState(boolean burning, World world, int x, int y, int z) {
        var level = VanillaOps.live(world);
        if (level == null) return;
        var pos = VanillaOps.pos(x, y, z);
        var state = level.getBlockState(pos);
        var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        if (state.hasProperty(lit) && state.getValue(lit) != burning) level.setBlock(pos, state.setValue(lit, burning), 3);
    }

    /** Faces away from a solid neighbour (south without one), whatever metadata the block was written with. The game's own blocks: World.setBlock. */
    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world.isRemote || mcc$games()) return;
        var facing = org.kylebeep.legacyconnector.core.LegacyFrontFacing.fromWalls(side ->
                world.getBlock(x + side.getStepX(), y, z + side.getStepZ()).mcc$turnsFronts());
        world.setBlockMetadataWithNotify(x, y, z, facing.get3DDataValue(), 2);
    }

    /** Turns the front to the placer and hands a renamed item's name to the tile entity. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        world.setBlockMetadataWithNotify(x, y, z, new int[] {2, 5, 3, 4}[(int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer) * 4.0F / 360.0F + 0.5D) & 3], 2);
        if (stack != null && stack.hasDisplayName()
                && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace tile) tile.func_145951_a(stack.getDisplayName());
    }

    /** Smoke and flames in front of a burning furnace. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$games()) {
            super.randomDisplayTick(world, x, y, z, random); // the game's own block shows its own
            return;
        }
        if (!isBurning) return;
        int meta = world.getBlockMetadata(x, y, z);
        float px = x + 0.5F;
        float py = y + 0.0F + random.nextFloat() * 6.0F / 16.0F;
        float pz = z + 0.5F;
        float out = 0.52F;
        float along = random.nextFloat() * 0.6F - 0.3F;
        switch (meta) {
            case 4 -> {
                px -= out;
                pz += along;
            }
            case 5 -> {
                px += out;
                pz += along;
            }
            case 2 -> {
                px += along;
                pz -= out;
            }
            case 3 -> {
                px += along;
                pz += out;
            }
            default -> {
                return;
            }
        }
        world.spawnParticle("smoke", px, py, pz, 0.0D, 0.0D, 0.0D);
        world.spawnParticle("flame", px, py, pz, 0.0D, 0.0D, 0.0D);
    }

    private final java.util.Random mcc$random = new java.util.Random();
    /** {@code field_149935_N} and {@code field_149936_O}: top and bottom, and the front. */
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$top, mcc$front;

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$games() ? own : new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace();
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$games() ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$games() ? super.getItem(world, x, y, z) : legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace);
    }

    /** Shows the furnace window over the tile entity. */
    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side,
            float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace tile) player.func_146101_a(tile);
        return true;
    }

    /** Spills the contents, unless the block is only being swapped for its lit or unlit half. */
    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        if (!mcc$games() && !field_149934_M && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace tile) {
            BlockHopper.mcc$spill(world, x, y, z, tile, mcc$random);
            world.func_147453_f(x, y, z, block);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return !mcc$games() || super.hasComparatorInputOverride();
    }

    @Override
    public int getComparatorInputOverride(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side) {
        if (mcc$games()) return super.getComparatorInputOverride(world, x, y, z, side);
        return world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory inv
                ? legacyconnector.v1_7_10.net.minecraft.inventory.Container.calcRedstoneFromInventory(inv) : 0;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$games() || blockIndexInTexture >= 0 || mcc$top == null) return super.getIcon(side, meta);
        return side == 0 || side == 1 ? mcc$top : side == meta ? mcc$front : blockIcon;
    }

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$games()) {
            super.registerBlockIcons(register);
            return;
        }
        blockIcon = register.registerIcon("furnace_side");
        mcc$front = register.registerIcon(isBurning ? "furnace_front_on" : "furnace_front_off");
        mcc$top = register.registerIcon("furnace_top");
    }
}
