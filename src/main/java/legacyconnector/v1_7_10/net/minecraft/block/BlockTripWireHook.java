package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * Generated shell of the 1.7.10 class {@code net.minecraft.block.BlockTripWireHook}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour. Vanilla-specific logic is not ported yet.
 * Regenerate with tools/gen_vanilla_shims.py; replace with a hand-written class to add behaviour.
 */
public class BlockTripWireHook extends legacyconnector.v1_7_10.net.minecraft.block.Block {
    public BlockTripWireHook(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockTripWireHook(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabRedstone);
        setTickRandomly(true);
    }

    public BlockTripWireHook() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits);
    }

    /** 1.7.10: the hook hangs on the wall behind the clicked side when that block is a normal cube (0 south, 1 west, 2 north, 3 east). */
    @Override
    public int onBlockPlaced(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        int result = 0;
        if (side == 2 && world.getBlock(x, y, z + 1).isNormalCube()) result = 2;
        if (side == 3 && world.getBlock(x, y, z - 1).isNormalCube()) result = 0;
        if (side == 4 && world.getBlock(x + 1, y, z).isNormalCube()) result = 1;
        if (side == 5 && world.getBlock(x - 1, y, z).isNormalCube()) result = 3;
        return result;
    }

    /** Works out the line from the hook at the position: whether it is whole (bit 4) and set off (bit 8), for the hook, its counterpart and the wire. */
    public void func_150136_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, boolean broken, int meta, boolean tell, int changedAt, int changedMeta) {
        int facing = meta & 3;
        boolean wasWhole = (meta & 4) == 4, wasOn = (meta & 8) == 8;
        boolean whole = !broken, on = false;
        boolean hangs = !world.isSideSolid(x, y - 1, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP);
        int dx = legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetX[facing], dz = legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetZ[facing];
        int length = 0;
        int[] line = new int[42];
        for (int i = 1; i < 42; ++i) {
            int wx = x + dx * i, wz = z + dz * i;
            Block block = world.getBlock(wx, y, wz);
            if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.tripwire_hook) {
                if ((world.getBlockMetadata(wx, y, wz) & 3) == legacyconnector.v1_7_10.net.minecraft.util.Direction.rotateOpposite[facing]) length = i;
                break;
            }
            if (block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.tripwire && i != changedAt) {
                line[i] = -1;
                whole = false;
                continue;
            }
            int wire = i == changedAt ? changedMeta : world.getBlockMetadata(wx, y, wz);
            boolean armed = (wire & 8) != 8, pressed = (wire & 1) == 1;
            on |= armed && pressed;
            line[i] = wire;
            if (i == changedAt) {
                world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
                whole &= armed && (wire & 2) == 2 == hangs; // the game's own wire no longer keeps that bit
            }
        }
        whole &= length > 1;
        on &= whole;
        int bits = (whole ? 4 : 0) | (on ? 8 : 0);
        meta = facing | bits;
        if (length > 0) {
            int ox = x + dx * length, oz = z + dz * length;
            int opposite = legacyconnector.v1_7_10.net.minecraft.util.Direction.rotateOpposite[facing];
            world.setBlockMetadataWithNotify(ox, y, oz, opposite | bits, 3);
            func_150134_a(world, ox, y, oz, opposite);
            func_150135_a(world, ox, y, oz, whole, on, wasWhole, wasOn);
        }
        func_150135_a(world, x, y, z, whole, on, wasWhole, wasOn);
        if (!broken) {
            world.setBlockMetadataWithNotify(x, y, z, meta, 3);
            if (tell) func_150134_a(world, x, y, z, facing);
        }
        if (wasWhole != whole) {
            for (int i = 1; i < length; ++i) {
                if (line[i] >= 0) world.setBlockMetadataWithNotify(x + dx * i, y, z + dz * i, whole ? line[i] | 4 : line[i] & -5, 3);
            }
        }
    }

    private void func_150135_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, boolean whole, boolean on, boolean wasWhole, boolean wasOn) {
        if (on && !wasOn) world.playSoundEffect(x + 0.5D, y + 0.1D, z + 0.5D, "random.click", 0.4F, 0.6F);
        else if (!on && wasOn) world.playSoundEffect(x + 0.5D, y + 0.1D, z + 0.5D, "random.click", 0.4F, 0.5F);
        else if (whole && !wasWhole) world.playSoundEffect(x + 0.5D, y + 0.1D, z + 0.5D, "random.click", 0.4F, 0.7F);
        else if (!whole && wasWhole) world.playSoundEffect(x + 0.5D, y + 0.1D, z + 0.5D, "random.bowhit", 0.4F, 1.2F / (world.rand.nextFloat() * 0.2F + 0.9F));
    }

    /** Tells the blocks around the hook and around the one it hangs on. */
    private void func_150134_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int facing) {
        world.notifyBlocksOfNeighborChange(x, y, z, this);
        mcc$tellWall(world, x, y, z, facing);
    }

    private void mcc$tellWall(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int facing) {
        world.notifyBlocksOfNeighborChange(x - legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetX[facing], y, z - legacyconnector.v1_7_10.net.minecraft.util.Direction.offsetZ[facing], this);
    }

    // ------------------------------------------------------------------ what a mod's hook inherits; the game's is asked in its modern block

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getCollisionBoundingBoxFromPool(world, x, y, z) : null;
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
        return 29;
    }

    @Override
    public int tickRate(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        return 10;
    }

    @Override
    public boolean canPlaceBlockOnSide(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side) {
        if (mcc$vanilla != null) return super.canPlaceBlockOnSide(world, x, y, z, side);
        return side == 2 && world.isSideSolid(x, y, z + 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.NORTH) || side == 3 && world.isSideSolid(x, y, z - 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.SOUTH)
                || side == 4 && world.isSideSolid(x + 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.WEST) || side == 5 && world.isSideSolid(x - 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.EAST);
    }

    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.canPlaceBlockAt(world, x, y, z);
        return world.isSideSolid(x - 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.EAST) || world.isSideSolid(x + 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.WEST)
                || world.isSideSolid(x, y, z - 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.SOUTH) || world.isSideSolid(x, y, z + 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.NORTH);
    }

    @Override
    public void onPostBlockPlaced(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta) {
        if (mcc$vanilla != null) super.onPostBlockPlaced(world, x, y, z, meta);
        else func_150136_a(world, x, y, z, false, meta, false, -1, 0);
    }

    /** Falls with the wall it hangs on. */
    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        if (neighbor == this) return;
        int meta = world.getBlockMetadata(x, y, z);
        if (!canPlaceBlockAt(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, meta, 0);
            world.setBlockToAir(x, y, z);
            return;
        }
        boolean loose = switch (meta & 3) {
            case 3 -> !world.isSideSolid(x - 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.EAST);
            case 1 -> !world.isSideSolid(x + 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.WEST);
            case 0 -> !world.isSideSolid(x, y, z - 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.SOUTH);
            default -> !world.isSideSolid(x, y, z + 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.NORTH);
        };
        if (loose) {
            dropBlockAsItem(world, x, y, z, meta, 0);
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$vanilla != null) super.updateTick(world, x, y, z, random);
        else func_150136_a(world, x, y, z, false, world.getBlockMetadata(x, y, z), true, -1, 0);
    }

    @Override
    public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (mcc$gamesOutline(world)) {
            super.setBlockBoundsBasedOnState(world, x, y, z);
            return;
        }
        float half = 0.1875F;
        switch (world.getBlockMetadata(x, y, z) & 3) {
            case 3 -> setBlockBounds(0.0F, 0.2F, 0.5F - half, half * 2.0F, 0.8F, 0.5F + half);
            case 1 -> setBlockBounds(1.0F - half * 2.0F, 0.2F, 0.5F - half, 1.0F, 0.8F, 0.5F + half);
            case 0 -> setBlockBounds(0.5F - half, 0.2F, 0.0F, 0.5F + half, 0.8F, half * 2.0F);
            default -> setBlockBounds(0.5F - half, 0.2F, 1.0F - half * 2.0F, 0.5F + half, 0.8F, 1.0F);
        }
    }

    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        if (mcc$vanilla == null) {
            boolean whole = (meta & 4) == 4, on = (meta & 8) == 8;
            if (whole || on) func_150136_a(world, x, y, z, true, meta, false, -1, 0);
            if (on) func_150134_a(world, x, y, z, meta & 3);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public int isProvidingWeakPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla != null) return super.isProvidingWeakPower(world, x, y, z, side);
        return (world.getBlockMetadata(x, y, z) & 8) == 8 ? 15 : 0;
    }

    /** Into the block it hangs on. */
    @Override
    public int isProvidingStrongPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla != null) return super.isProvidingStrongPower(world, x, y, z, side);
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) != 8) return 0;
        int facing = meta & 3;
        return facing == 2 && side == 2 || facing == 0 && side == 3 || facing == 1 && side == 4 || facing == 3 && side == 5 ? 15 : 0;
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }
}
