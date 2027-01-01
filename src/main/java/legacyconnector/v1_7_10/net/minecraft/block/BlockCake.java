package legacyconnector.v1_7_10.net.minecraft.block;

/** Cake: eaten slice by slice (metadata 0-6 slices gone). */
public class BlockCake extends Block {
    public BlockCake(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public BlockCake() {
        super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.cake);
        setTickRandomly(true);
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
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canBlockStay(world, x, y, z);
    }

    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        mcc$eat(world, x, y, z, player);
        return true;
    }

    /** A left click eats a slice too. */
    @Override
    public void onBlockClicked(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        mcc$eat(world, x, y, z, player);
    }

    private static void mcc$eat(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (!player.canEat(false)) return;
        player.getFoodStats().addStats(2, 0.1F);
        int meta = world.getBlockMetadata(x, y, z) + 1;
        if (meta >= 6) world.setBlockToAir(x, y, z);
        else world.setBlockMetadataWithNotify(x, y, z, meta, 2);
    }

    // ------------------------------------------------------------------ what a mod's cake inherits; the game's cake is asked in its modern block

    /** Half a block high, one pixel in from the sides, and two pixels less from the west for each slice gone. */
    @Override
    public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (mcc$gamesOutline(world)) super.setBlockBoundsBasedOnState(world, x, y, z);
        else setBlockBounds((1 + world.getBlockMetadata(x, y, z) * 2) / 16.0F, 0.0F, 0.0625F, 0.9375F, 0.5F, 0.9375F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        if (mcc$vanilla != null) super.setBlockBoundsForItemRender();
        else setBlockBounds(0.0625F, 0.0F, 0.0625F, 0.9375F, 0.5F, 0.9375F);
    }

    /** One pixel lower than it looks. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getCollisionBoundingBoxFromPool(world, x, y, z) : mcc$box(world, x, y, z, 0.4375F);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getSelectedBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getSelectedBoundingBoxFromPool(world, x, y, z) : mcc$box(world, x, y, z, 0.5F);
    }

    private static legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mcc$box(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, float height) {
        return legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x + (1 + world.getBlockMetadata(x, y, z) * 2) / 16.0F, y, z + 0.0625F, x + 1 - 0.0625F, y + height, z + 1 - 0.0625F);
    }

    @Override
    public boolean canBlockStay(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return world.getBlock(x, y - 1, z).getMaterial().isSolid();
    }

    /** Gone without solid ground, and nothing drops. */
    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) super.onNeighborBlockChange(world, x, y, z, neighbor);
        else if (!canBlockStay(world, x, y, z)) world.setBlockToAir(x, y, z);
    }

    @Override
    public int quantityDropped(java.util.Random random) {
        return 0;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return null;
    }

    /** What a middle click on it picks. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getItem(world, x, y, z) : legacyconnector.v1_7_10.net.minecraft.init.Items.cake;
    }

    private legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$top, mcc$bottom, mcc$inner;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerBlockIcons(register);
            return;
        }
        blockIcon = register.registerIcon(getTextureName() + "_side");
        mcc$inner = register.registerIcon(getTextureName() + "_inner");
        mcc$top = register.registerIcon(getTextureName() + "_top");
        mcc$bottom = register.registerIcon(getTextureName() + "_bottom");
    }

    /** The cut side shows the inside once a slice is gone. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$vanilla != null || mcc$top == null) return super.getIcon(side, meta);
        return side == 1 ? mcc$top : side == 0 ? mcc$bottom : meta > 0 && side == 4 ? mcc$inner : blockIcon;
    }
}
