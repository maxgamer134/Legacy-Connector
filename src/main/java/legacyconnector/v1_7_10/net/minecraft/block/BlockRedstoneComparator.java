package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * 1.7.10's comparator: metadata bit 4 subtract mode, bit 8 lit; its strength is kept in the tile entity. The game's own answers for the modern block.
 */
public class BlockRedstoneComparator extends legacyconnector.v1_7_10.net.minecraft.block.BlockRedstoneDiode
        implements legacyconnector.v1_7_10.net.minecraft.block.ITileEntityProvider {
    public BlockRedstoneComparator(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockRedstoneComparator(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    public BlockRedstoneComparator(boolean p0) {
        super(p0);
        this.isBlockContainer = true;
    }

    /** Whether the comparator is in subtract mode. */
    public boolean func_149969_d(int meta) {
        return (meta & 4) == 4;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$games() ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.init.Items.comparator;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$games() ? super.getItem(world, x, y, z) : legacyconnector.v1_7_10.net.minecraft.init.Items.comparator;
    }

    @Override
    protected int func_149901_b(int meta) {
        return 2;
    }

    @Override
    protected BlockRedstoneDiode getBlockPowered() {
        return legacyconnector.v1_7_10.net.minecraft.init.Blocks.powered_comparator;
    }

    @Override
    protected BlockRedstoneDiode getBlockUnpowered() {
        return legacyconnector.v1_7_10.net.minecraft.init.Blocks.unpowered_comparator;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$games()) return super.getIcon(side, meta);
        boolean lit = isRepeaterPowered || (meta & 8) != 0;
        if (side == 0) return (lit ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_torch : legacyconnector.v1_7_10.net.minecraft.init.Blocks.unlit_redstone_torch).getBlockTextureFromSide(side);
        if (side != 1) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.double_stone_slab.getBlockTextureFromSide(1);
        return lit ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.powered_comparator.getBlockTextureFromSide(1) : blockIcon;
    }

    @Override
    protected boolean func_149905_c(int meta) {
        return isRepeaterPowered || (meta & 8) != 0;
    }

    @Override
    protected int func_149904_f(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int meta) {
        return getTileEntityComparator(world, x, y, z).getOutputSignal();
    }

    private int mcc$output(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta) {
        int input = getInputStrength(world, x, y, z, meta);
        return func_149969_d(meta) ? Math.max(input - func_149902_h(world, x, y, z, meta), 0) : input;
    }

    @Override
    protected boolean isGettingInput(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta) {
        int input = getInputStrength(world, x, y, z, meta);
        if (input >= 15) return true;
        if (input == 0) return false;
        int sides = func_149902_h(world, x, y, z, meta);
        return sides == 0 || input >= sides;
    }

    /** What the block behind it holds, also through one solid block. */
    @Override
    protected int getInputStrength(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta) {
        int power = super.getInputStrength(world, x, y, z, meta);
        int dir = getDirection(meta);
        int bx = x + legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetX[dir];
        int bz = z + legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetZ[dir];
        int from = legacyconnector.v1_7_10.net.minecraft.util.Direction.rotateOpposite[dir];
        Block behind = world.getBlock(bx, y, bz);
        if (behind.hasComparatorInputOverride()) return behind.getComparatorInputOverride(world, bx, y, bz, from);
        if (power >= 15 || !behind.isNormalCube()) return power;
        bx += legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetX[dir];
        bz += legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetZ[dir];
        behind = world.getBlock(bx, y, bz);
        return behind.hasComparatorInputOverride() ? behind.getComparatorInputOverride(world, bx, y, bz, from) : power;
    }

    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator getTileEntityComparator(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator) world.getTileEntity(x, y, z);
    }

    /** Between comparing and subtracting. */
    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side,
            float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        int meta = world.getBlockMetadata(x, y, z);
        boolean lit = isRepeaterPowered || (meta & 8) != 0;
        boolean subtract = !func_149969_d(meta);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 0.3F, subtract ? 0.55F : 0.5F);
        world.setBlockMetadataWithNotify(x, y, z, (subtract ? 4 : 0) | (lit ? 8 : 0) | meta & 3, 2);
        mcc$refresh(world, x, y, z);
        return true;
    }

    @Override
    protected void func_149897_b(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block neighbor) {
        if (world.isBlockTickScheduledThisTick(x, y, z, this)) return;
        int meta = world.getBlockMetadata(x, y, z);
        int output = mcc$output(world, x, y, z, meta);
        if (output == getTileEntityComparator(world, x, y, z).getOutputSignal() && func_149905_c(meta) == isGettingInput(world, x, y, z, meta)) return;
        world.scheduleBlockUpdateWithPriority(x, y, z, this, func_149901_b(0), func_149912_i(world, x, y, z, meta) ? -1 : 0);
    }

    /** Keeps the new strength, lights or puts out, and tells the front. */
    private void mcc$refresh(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int output = mcc$output(world, x, y, z, meta);
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator tile = getTileEntityComparator(world, x, y, z);
        int before = tile.getOutputSignal();
        tile.setOutputSignal(output);
        if (before == output && func_149969_d(meta)) return;
        boolean input = isGettingInput(world, x, y, z, meta);
        boolean lit = isRepeaterPowered || (meta & 8) != 0;
        if (lit && !input) world.setBlockMetadataWithNotify(x, y, z, meta & -9, 2);
        else if (!lit && input) world.setBlockMetadataWithNotify(x, y, z, meta | 8, 2);
        func_149911_e(world, x, y, z);
    }

    @Override
    public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$games()) {
            super.updateTick(world, x, y, z, random);
            return;
        }
        if (isRepeaterPowered) world.setBlock(x, y, z, getBlockUnpowered(), world.getBlockMetadata(x, y, z) | 8, 4);
        mcc$refresh(world, x, y, z);
    }

    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!mcc$games()) world.setTileEntity(x, y, z, createNewTileEntity(world, 0));
    }

    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        if (mcc$games()) return;
        world.removeTileEntity(x, y, z);
        func_149911_e(world, x, y, z);
    }

    @Override
    public boolean onBlockEventReceived(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int id, int param) {
        if (mcc$games()) return super.onBlockEventReceived(world, x, y, z, id, param);
        super.onBlockEventReceived(world, x, y, z, id, param);
        var tile = world.getTileEntity(x, y, z);
        return tile != null && tile.receiveClientEvent(id, param);
    }

    /** A container's contents changed beside it, or behind the block it reads through. */
    @Override
    public void onNeighborChange(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int tileX, int tileY, int tileZ) {
        if (mcc$games()) super.onNeighborChange(world, x, y, z, tileX, tileY, tileZ);
        else if (y == tileY && world instanceof legacyconnector.v1_7_10.net.minecraft.world.World real) onNeighborBlockChange(real, x, y, z, world.getBlock(tileX, tileY, tileZ));
    }

    @Override
    public boolean getWeakChanges(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return !mcc$games() || super.getWeakChanges(world, x, y, z);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
        return new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator();
    }
}
