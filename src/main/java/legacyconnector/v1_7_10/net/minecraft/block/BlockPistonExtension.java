package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * The 1.7.10 class {@code net.minecraft.block.BlockPistonExtension} (hand-written: do not regenerate): type hierarchy for {@code instanceof}
 * checks and subclassing, legacy constructors, the head-texture override and the vanilla icons.
 */
public class BlockPistonExtension extends legacyconnector.v1_7_10.net.minecraft.block.Block {
    public BlockPistonExtension(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockPistonExtension(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setStepSound(soundTypePiston);
        setHardness(0.5F);
    }

    public BlockPistonExtension() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.piston);
    }

    /** The facing (0-5) of a piston head's metadata (bit 3 marks a sticky head). */
    public static int getDirectionMeta(int meta) {
        return Math.min(meta & 7, 5);
    }

    private legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$headTexture;

    /** {@code func_150086_a} (1.6.4: {@code setHeadTexture}): the icon of the head's face while a piston with a mod's head extends, until {@link #clearHeadTexture()}. */
    public void func_150086_a(legacyconnector.v1_7_10.net.minecraft.util.IIcon icon) {
        this.mcc$headTexture = icon;
    }

    /** Goes back to the vanilla head icons. */
    public void clearHeadTexture() {
        this.mcc$headTexture = null;
    }

    /**
     * As 1.7.10: the head's face (the override while one is set, else the sticky or normal piston top by bit 3), the plain piston top on the
     * back, the piston side elsewhere. A mod's own piston head that extends this class without icons of its own draws with these.
     */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        int facing = getDirectionMeta(meta);
        if (side == facing) {
            legacyconnector.v1_7_10.net.minecraft.util.IIcon override = mcc$headTexture;
            if (override != null) return override;
            return BlockPistonBase.getPistonBaseIcon((meta & 8) != 0 ? "piston_top_sticky" : "piston_top_normal");
        }
        return BlockPistonBase.getPistonBaseIcon(facing < 6 && side == (facing ^ 1) ? "piston_top_normal" : "piston_side");
    }

    // ------------------------------------------------------------------ what a mod's piston head inherits; the game's is asked in its modern block

    /** The plate and the arm of each facing, read from the 1.7.10 class (the arm of facing 4 too, which lies across the way it points). */
    private static final float[][] mcc$PLATE = {{0, 0, 0, 1, 0.25F, 1}, {0, 0.75F, 0, 1, 1, 1}, {0, 0, 0, 1, 1, 0.25F}, {0, 0, 0.75F, 1, 1, 1},
            {0, 0, 0, 0.25F, 1, 1}, {0.75F, 0, 0, 1, 1, 1}};
    private static final float[][] mcc$ARM = {{0.375F, 0.25F, 0.375F, 0.625F, 1, 0.625F}, {0.375F, 0, 0.375F, 0.625F, 0.75F, 0.625F},
            {0.25F, 0.375F, 0.25F, 0.75F, 0.625F, 1}, {0.25F, 0.375F, 0, 0.75F, 0.625F, 0.75F}, {0.375F, 0.25F, 0.25F, 0.625F, 0.75F, 1},
            {0, 0.375F, 0.25F, 0.75F, 0.625F, 0.75F}};

    private void mcc$bounds(float[] box) {
        setBlockBounds(box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    @Override
    public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (mcc$gamesOutline(world)) {
            super.setBlockBoundsBasedOnState(world, x, y, z);
            return;
        }
        mcc$bounds(mcc$PLATE[getDirectionMeta(world.getBlockMetadata(x, y, z))]);
    }

    @Override
    public void addCollisionBoxesToList(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mask, java.util.List list, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (mcc$vanilla != null) {
            super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
            return;
        }
        int facing = getDirectionMeta(world.getBlockMetadata(x, y, z));
        mcc$bounds(mcc$PLATE[facing]);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        mcc$bounds(mcc$ARM[facing]);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    private static boolean mcc$piston(Block block) {
        return block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.piston || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.sticky_piston;
    }

    /** Broken in creative it takes its piston with it, without a drop. */
    @Override
    public void onBlockHarvested(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$vanilla == null && legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
            int facing = getDirectionMeta(meta);
            int i = x - legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsXForSide[facing], j = y - legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsYForSide[facing], k = z - legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsZForSide[facing];
            if (mcc$piston(world.getBlock(i, j, k))) world.setBlockToAir(i, j, k);
        }
        super.onBlockHarvested(world, x, y, z, meta, player);
    }

    /** The extended piston behind it falls as an item. */
    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        if (mcc$vanilla != null) return;
        int back = legacyconnector.v1_7_10.net.minecraft.util.Facing.oppositeSide[getDirectionMeta(meta)];
        x += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsXForSide[back];
        y += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsYForSide[back];
        z += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsZForSide[back];
        Block base = world.getBlock(x, y, z);
        if (!mcc$piston(base)) return;
        int baseMeta = world.getBlockMetadata(x, y, z);
        if (!BlockPistonBase.isExtended(baseMeta)) return;
        base.dropBlockAsItem(world, x, y, z, baseMeta, 0);
        world.setBlockToAir(x, y, z);
    }

    /** Without a piston behind it it goes; else the piston hears of the change. */
    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        int facing = getDirectionMeta(world.getBlockMetadata(x, y, z));
        int i = x - legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsXForSide[facing], j = y - legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsYForSide[facing], k = z - legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsZForSide[facing];
        Block base = world.getBlock(i, j, k);
        if (mcc$piston(base)) base.onNeighborBlockChange(world, i, j, k, neighbor);
        else world.setBlockToAir(x, y, z);
    }

    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null && super.canPlaceBlockAt(world, x, y, z);
    }

    @Override
    public boolean canPlaceBlockOnSide(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side) {
        return mcc$vanilla != null && super.canPlaceBlockOnSide(world, x, y, z, side);
    }

    @Override
    public int quantityDropped(java.util.Random random) {
        return 0;
    }

    @Override
    public int getRenderType() {
        return 17;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** The icons are the piston's: none of its own are asked for. */
    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) super.registerBlockIcons(register);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.getItem(world, x, y, z);
        return legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock((world.getBlockMetadata(x, y, z) & 8) != 0 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.sticky_piston : legacyconnector.v1_7_10.net.minecraft.init.Blocks.piston);
    }
}
