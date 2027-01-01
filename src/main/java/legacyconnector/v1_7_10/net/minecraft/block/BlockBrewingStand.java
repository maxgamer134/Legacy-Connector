package legacyconnector.v1_7_10.net.minecraft.block;

/** The brewing stand: three bottle arms around a rod on a base plate; RenderBlocks draws it (render type 25). */
public class BlockBrewingStand extends BlockContainer {
    public java.util.Random rand = new java.util.Random();
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon iconBrewingStandBase;

    public BlockBrewingStand(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public BlockBrewingStand() {
        super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron);
    }

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        super.registerBlockIcons(register);
        iconBrewingStandBase = register.registerIcon(getTextureName() + "_base");
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        return mcc$ownIcon() != null ? blockIcon : mcc$vanillaIcon("brewing_stand");
    }

    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIconBrewingStandBase() {
        return iconBrewingStandBase != null ? iconBrewingStandBase : mcc$vanillaIcon("brewing_stand_base");
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 25;
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F);
    }

    /** Smoke over the rod. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$games()) {
            super.randomDisplayTick(world, x, y, z, random); // the game's own block shows its own
            return;
        }
        double px = x + 0.4F + random.nextFloat() * 0.2F;
        double py = y + 0.7F + random.nextFloat() * 0.3F;
        double pz = z + 0.4F + random.nextFloat() * 0.2F;
        world.spawnParticle("smoke", px, py, pz, 0.0D, 0.0D, 0.0D);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$games() ? own : new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand();
    }

    /** The rod, then the plate. */
    @Override
    public void addCollisionBoxesToList(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mask, java.util.List list,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (mcc$games()) {
            super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
            return;
        }
        setBlockBounds(0.4375F, 0.0F, 0.4375F, 0.5625F, 0.875F, 0.5625F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBoundsForItemRender();
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
    }

    /** Shows the brewing stand window over the tile entity. */
    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side,
            float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand tile) player.func_146098_a(tile);
        return true;
    }

    /** A renamed stand hands its name to the tile entity. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (!mcc$games() && stack != null && stack.hasDisplayName()
                && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand tile) tile.func_145937_a(stack.getDisplayName());
    }

    /** Spills the contents, in piles of 10 to 30. */
    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        if (!mcc$games() && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand tile) BlockHopper.mcc$spill(world, x, y, z, tile, rand);
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$games() ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.init.Items.brewing_stand;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$games() ? super.getItem(world, x, y, z) : legacyconnector.v1_7_10.net.minecraft.init.Items.brewing_stand;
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
}
