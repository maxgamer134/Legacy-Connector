package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * 1.7.10's redstone wire, written by hand: the view of the game's own wire, and the behaviour of a mod's wire that extends it.
 */
public class BlockRedstoneWire extends legacyconnector.v1_7_10.net.minecraft.block.Block {
    /**
     * Vanilla's first declared field ({@code field_150181_a}, 1.5.2 {@code wiresProvidePower}); RedLogic reads it as {@code getDeclaredFields()[0]} and asserts its
     * type. Keep it first.
     */
    @Deprecated private boolean canProvidePower;
    private boolean mcc$gives = true;

    /** The game's own dust is asked in its modern block, so its flag is that block's. */
    public static boolean mcc$get$canProvidePower(BlockRedstoneWire wire) {
        return wire.mcc$vanilla != null ? net.minecraft.world.level.block.Blocks.REDSTONE_WIRE instanceof net.minecraft.world.level.block.RedStoneWireBlock dust
                && dust.shouldSignal : wire.mcc$gives;
    }

    /** A mod that switches the flag off asks for the power around without that of the dust. */
    public static void mcc$set$canProvidePower(BlockRedstoneWire wire, boolean gives) {
        wire.mcc$gives = gives;
        if (wire.mcc$vanilla != null && net.minecraft.world.level.block.Blocks.REDSTONE_WIRE instanceof net.minecraft.world.level.block.RedStoneWireBlock dust) dust.shouldSignal = gives;
    }

    public BlockRedstoneWire(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockRedstoneWire(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    public BlockRedstoneWire() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.IIcon redstoneCrossIcon, redstoneLineIcon, redstoneCrossOverlayIcon, redstoneLineOverlayIcon;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        redstoneCrossIcon = register.registerIcon(getTextureName() + "_cross");
        redstoneLineIcon = register.registerIcon(getTextureName() + "_line");
        redstoneCrossOverlayIcon = register.registerIcon(getTextureName() + "_cross_overlay");
        redstoneLineOverlayIcon = register.registerIcon(getTextureName() + "_line_overlay");
        blockIcon = redstoneCrossIcon;
    }

    /** The wire's icons by part ("cross", "line", "cross_overlay", "line_overlay"), from the vanilla wire. */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon getRedstoneWireIcon(String part) {
        BlockRedstoneWire wire = legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_wire;
        legacyconnector.v1_7_10.net.minecraft.util.IIcon icon = switch (part) {
            case "cross" -> wire.redstoneCrossIcon;
            case "line" -> wire.redstoneLineIcon;
            case "cross_overlay" -> wire.redstoneCrossOverlayIcon;
            case "line_overlay" -> wire.redstoneLineOverlayIcon;
            default -> null;
        };
        if (icon != null) return icon;
        return switch (part) {
            case "cross", "line", "cross_overlay", "line_overlay" -> mcc$vanillaIcon("redstone_dust_" + part);
            default -> null;
        };
    }

    /** Whether the wire gives its power that way: whatever {@link #isPowerProviderOrWire} finds, and a powered repeater turned there. */
    public static boolean func_150176_g(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int direction) {
        return isPowerProviderOrWire(world, x, y, z, direction)
                || world.getBlock(x, y, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.powered_repeater && direction == (world.getBlockMetadata(x, y, z) & 3);
    }

    /** Whether the wire at a neighbour position connects to it: wire, a diode facing the wire, or any power source. */
    public static boolean isPowerProviderOrWire(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int direction) {
        Block block = world.getBlock(x, y, z);
        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_wire) return true;
        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.unpowered_repeater || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.powered_repeater) {
            int meta = world.getBlockMetadata(x, y, z);
            return direction == (meta & 3) || direction == legacyconnector.v1_7_10.net.minecraft.util.Direction.rotateOpposite[meta & 3];
        }
        return block.canConnectRedstone(world, x, y, z, direction);
    }

    /** Dust in the colour of the wire while it carries power. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$vanilla != null) {
            super.randomDisplayTick(world, x, y, z, random); // the game's own block shows its own
            return;
        }
        int power = world.getBlockMetadata(x, y, z);
        if (power <= 0) return;
        double px = x + 0.5D + (random.nextFloat() - 0.5D) * 0.2D;
        double py = y + 0.0625F;
        double pz = z + 0.5D + (random.nextFloat() - 0.5D) * 0.2D;
        float f = power / 15.0F;
        float red = f * 0.6F + 0.4F;
        float green = Math.max(0.0F, f * f * 0.7F - 0.5F);
        float blue = Math.max(0.0F, f * f * 0.6F - 0.7F);
        world.spawnParticle("reddust", px, py, pz, red, green, blue);
    }

    // ------------------------------------------------------------------ what a mod's wire inherits; the game's is asked in its modern block

    /** The places whose neighbours have to hear of a change of power. */
    private final java.util.Set<legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition> field_150179_b = new java.util.HashSet<>();

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getCollisionBoundingBoxFromPool(world, x, y, z) : null;
    }

    @Override
    public int colorMultiplier(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return 8388608;
    }

    /** On a solid top, or on glowstone. */
    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.canPlaceBlockAt(world, x, y, z);
        return legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) || world.getBlock(x, y - 1, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.glowstone;
    }

    /** Works the power out and tells the neighbours of every wire that changed. */
    private void func_150177_e(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        func_150175_a(world, x, y, z, x, y, z);
        var changed = new java.util.ArrayList<>(field_150179_b);
        field_150179_b.clear();
        for (legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition pos : changed) world.notifyBlocksOfNeighborChange(pos.chunkPosX, pos.chunkPosY, pos.chunkPosZ, this);
    }

    /** The power of the wire at the first position; the change came from the second one, which is not counted. */
    private void func_150175_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int fromX, int fromY, int fromZ) {
        int before = world.getBlockMetadata(x, y, z);
        int power = func_150178_a(world, fromX, fromY, fromZ, 0);
        mcc$gives = false;
        int given;
        try {
            given = world.getStrongestIndirectPower(x, y, z);
        } finally {
            mcc$gives = true;
        }
        if (given > 0 && given > power - 1) power = given;
        int wires = 0;
        for (int i = 0; i < 4; ++i) {
            int nx = x + (i == 0 ? -1 : i == 1 ? 1 : 0), nz = z + (i == 2 ? -1 : i == 3 ? 1 : 0);
            boolean other = nx != fromX || nz != fromZ;
            if (other) wires = func_150178_a(world, nx, y, nz, wires);
            if (world.getBlock(nx, y, nz).isNormalCube()) {
                if (!world.getBlock(x, y + 1, z).isNormalCube() && other && y >= fromY) wires = func_150178_a(world, nx, y + 1, nz, wires);
            } else if (other && y <= fromY) {
                wires = func_150178_a(world, nx, y - 1, nz, wires);
            }
        }
        if (wires > power) power = wires - 1;
        else if (power > 0) --power;
        else power = 0;
        if (given > power - 1) power = given;
        if (before == power) return;
        world.setBlockMetadataWithNotify(x, y, z, power, 2);
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x, y, z));
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x - 1, y, z));
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x + 1, y, z));
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x, y - 1, z));
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x, y + 1, z));
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x, y, z - 1));
        field_150179_b.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x, y, z + 1));
    }

    /** The larger of the power given and that of the wire at the position. */
    private int func_150178_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int power) {
        return world.getBlock(x, y, z) != this ? power : Math.max(world.getBlockMetadata(x, y, z), power);
    }

    /** A wire at the position tells the blocks around it. */
    private void func_150172_m(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) != this) return;
        world.notifyBlocksOfNeighborChange(x, y, z, this);
        world.notifyBlocksOfNeighborChange(x - 1, y, z, this);
        world.notifyBlocksOfNeighborChange(x + 1, y, z, this);
        world.notifyBlocksOfNeighborChange(x, y, z - 1, this);
        world.notifyBlocksOfNeighborChange(x, y, z + 1, this);
        world.notifyBlocksOfNeighborChange(x, y - 1, z, this);
        world.notifyBlocksOfNeighborChange(x, y + 1, z, this);
    }

    /** The wires beside the position, and those one step up or down beyond it. */
    private void mcc$tellWires(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        func_150172_m(world, x - 1, y, z);
        func_150172_m(world, x + 1, y, z);
        func_150172_m(world, x, y, z - 1);
        func_150172_m(world, x, y, z + 1);
        func_150172_m(world, x - 1, world.getBlock(x - 1, y, z).isNormalCube() ? y + 1 : y - 1, z);
        func_150172_m(world, x + 1, world.getBlock(x + 1, y, z).isNormalCube() ? y + 1 : y - 1, z);
        func_150172_m(world, x, world.getBlock(x, y, z - 1).isNormalCube() ? y + 1 : y - 1, z - 1);
        func_150172_m(world, x, world.getBlock(x, y, z + 1).isNormalCube() ? y + 1 : y - 1, z + 1);
    }

    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (mcc$vanilla != null || world.isRemote) return;
        func_150177_e(world, x, y, z);
        world.notifyBlocksOfNeighborChange(x, y + 1, z, this);
        world.notifyBlocksOfNeighborChange(x, y - 1, z, this);
        mcc$tellWires(world, x, y, z);
    }

    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        if (mcc$vanilla != null || world.isRemote) return;
        world.notifyBlocksOfNeighborChange(x, y + 1, z, this);
        world.notifyBlocksOfNeighborChange(x, y - 1, z, this);
        world.notifyBlocksOfNeighborChange(x + 1, y, z, this);
        world.notifyBlocksOfNeighborChange(x - 1, y, z, this);
        world.notifyBlocksOfNeighborChange(x, y, z + 1, this);
        world.notifyBlocksOfNeighborChange(x, y, z - 1, this);
        func_150177_e(world, x, y, z);
        mcc$tellWires(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla == null) {
            if (world.isRemote) return;
            if (canPlaceBlockAt(world, x, y, z)) {
                func_150177_e(world, x, y, z);
            } else {
                dropBlockAsItem(world, x, y, z, 0, 0);
                world.setBlockToAir(x, y, z);
            }
        }
        super.onNeighborBlockChange(world, x, y, z, neighbor);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$vanilla != null ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.init.Items.redstone;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getItem(world, x, y, z) : legacyconnector.v1_7_10.net.minecraft.init.Items.redstone;
    }

    @Override
    public boolean canProvidePower() {
        return mcc$get$canProvidePower(this);
    }

    @Override
    public int isProvidingStrongPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla != null) return super.isProvidingStrongPower(world, x, y, z, side);
        return mcc$gives ? isProvidingWeakPower(world, x, y, z, side) : 0;
    }

    /** Whether the wire runs on to that side: level, or down past a block that is not a full cube. */
    private static boolean mcc$runsTo(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int direction) {
        return func_150176_g(world, x, y, z, direction) || !world.getBlock(x, y, z).isNormalCube() && func_150176_g(world, x, y - 1, z, -1);
    }

    /** Down always, to the sides only where the wire leads. */
    @Override
    public int isProvidingWeakPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla != null) return super.isProvidingWeakPower(world, x, y, z, side);
        if (!mcc$gives) return 0;
        int power = world.getBlockMetadata(x, y, z);
        if (power == 0 || side == 1) return power;
        boolean west = mcc$runsTo(world, x - 1, y, z, 1), east = mcc$runsTo(world, x + 1, y, z, 3);
        boolean north = mcc$runsTo(world, x, y, z - 1, 2), south = mcc$runsTo(world, x, y, z + 1, 0);
        if (!world.getBlock(x, y + 1, z).isNormalCube()) {
            west |= world.getBlock(x - 1, y, z).isNormalCube() && func_150176_g(world, x - 1, y + 1, z, -1);
            east |= world.getBlock(x + 1, y, z).isNormalCube() && func_150176_g(world, x + 1, y + 1, z, -1);
            north |= world.getBlock(x, y, z - 1).isNormalCube() && func_150176_g(world, x, y + 1, z - 1, -1);
            south |= world.getBlock(x, y, z + 1).isNormalCube() && func_150176_g(world, x, y + 1, z + 1, -1);
        }
        boolean leads = switch (side) {
            case 2 -> north && !west && !east;
            case 3 -> south && !west && !east;
            case 4 -> west && !north && !south;
            case 5 -> east && !north && !south;
            default -> false;
        };
        return leads || side >= 2 && side <= 5 && !north && !east && !west && !south ? power : 0;
    }
}
