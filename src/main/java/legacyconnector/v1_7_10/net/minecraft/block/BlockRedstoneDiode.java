package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.Direction;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10's repeaters and comparators: a plate that reads the signal behind it (metadata bits 0-1 the facing) and gives its own to the front. Lit and
 * unlit are two blocks, {@link #getBlockPowered} and {@link #getBlockUnpowered}. The game's own answer for the modern block; a mod's has this behaviour.
 */
public class BlockRedstoneDiode extends BlockDirectional {
    /** Whether this is the powered variant. */
    protected boolean isRepeaterPowered;

    public BlockRedstoneDiode(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        // powered_repeater and powered_comparator are 1.7.10's lit halves
        this.isRepeaterPowered = info.legacyName().contains("powered_") && !info.legacyName().contains("unpowered_");
    }

    protected BlockRedstoneDiode(Material material) {
        super(material);
    }

    protected BlockRedstoneDiode(boolean p0) {
        this(Material.circuits);
        this.isRepeaterPowered = p0;
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.canPlaceBlockAt(world, x, y, z);
        return World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) && super.canPlaceBlockAt(world, x, y, z);
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) && super.canBlockStay(world, x, y, z);
    }

    /** Switches over to what the input says; a lit one stays lit for its delay after a pulse that is already gone. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (mcc$vanilla != null) {
            super.updateTick(world, x, y, z, random);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (func_149910_g(world, x, y, z, meta)) return;
        boolean input = isGettingInput(world, x, y, z, meta);
        if (isRepeaterPowered && !input) {
            world.setBlock(x, y, z, getBlockUnpowered(), meta, 2);
        } else if (!isRepeaterPowered) {
            world.setBlock(x, y, z, getBlockPowered(), meta, 2);
            if (!input) world.scheduleBlockUpdateWithPriority(x, y, z, getBlockPowered(), func_149899_k(meta), -1);
        }
    }

    /** A torch below (its particles), the block's own icon on top, smooth stone around. */
    @Override
    public IIcon getIcon(int side, int meta) {
        if (mcc$vanilla != null) return super.getIcon(side, meta);
        if (side == 0) return (isRepeaterPowered ? Blocks.redstone_torch : Blocks.unlit_redstone_torch).getBlockTextureFromSide(side);
        return side == 1 ? blockIcon : Blocks.double_stone_slab.getBlockTextureFromSide(1);
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return mcc$vanilla != null ? super.shouldSideBeRendered(world, x, y, z, side) : side != 0 && side != 1;
    }

    /** {@code func_149905_c}: whether it gives a signal. */
    protected boolean func_149905_c(int meta) {
        return isRepeaterPowered;
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return mcc$vanilla != null ? super.isProvidingStrongPower(world, x, y, z, side) : isProvidingWeakPower(world, x, y, z, side);
    }

    /** Only out of its front. */
    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla != null) return super.isProvidingWeakPower(world, x, y, z, side);
        int meta = world.getBlockMetadata(x, y, z);
        if (!func_149905_c(meta)) return 0;
        int front = switch (getDirection(meta)) {
            case 0 -> 3;
            case 1 -> 4;
            case 2 -> 2;
            default -> 5;
        };
        return side == front ? func_149904_f(world, x, y, z, meta) : 0;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        if (canBlockStay(world, x, y, z)) {
            func_149897_b(world, x, y, z, neighbor);
            return;
        }
        dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
        world.setBlockToAir(x, y, z);
        mcc$notifyAround(world, x, y, z);
    }

    private void mcc$notifyAround(World world, int x, int y, int z) {
        world.notifyBlocksOfNeighborChange(x + 1, y, z, this);
        world.notifyBlocksOfNeighborChange(x - 1, y, z, this);
        world.notifyBlocksOfNeighborChange(x, y, z + 1, this);
        world.notifyBlocksOfNeighborChange(x, y, z - 1, this);
        world.notifyBlocksOfNeighborChange(x, y - 1, z, this);
        world.notifyBlocksOfNeighborChange(x, y + 1, z, this);
    }

    /** {@code func_149897_b}: schedules the switch when the input no longer fits; one that feeds another diode goes first. */
    protected void func_149897_b(World world, int x, int y, int z, Block neighbor) {
        int meta = world.getBlockMetadata(x, y, z);
        if (func_149910_g(world, x, y, z, meta)) return;
        if (isRepeaterPowered == isGettingInput(world, x, y, z, meta) || world.isBlockTickScheduledThisTick(x, y, z, this)) return;
        int priority = func_149912_i(world, x, y, z, meta) ? -3 : isRepeaterPowered ? -2 : -1;
        world.scheduleBlockUpdateWithPriority(x, y, z, this, func_149901_b(meta), priority);
    }

    /** {@code func_149910_g}: whether it is locked. */
    public boolean func_149910_g(IBlockAccess world, int x, int y, int z, int meta) {
        return false;
    }

    protected boolean isGettingInput(World world, int x, int y, int z, int meta) {
        return getInputStrength(world, x, y, z, meta) > 0;
    }

    /** The signal of the block behind it, a wire's own strength too. */
    protected int getInputStrength(World world, int x, int y, int z, int meta) {
        int dir = getDirection(meta);
        int bx = x + Direction.offsetX[dir];
        int bz = z + Direction.offsetZ[dir];
        int power = world.getIndirectPowerLevelTo(bx, y, bz, Direction.directionToFacing[dir]);
        if (power >= 15) return power;
        return Math.max(power, world.getBlock(bx, y, bz) == Blocks.redstone_wire ? world.getBlockMetadata(bx, y, bz) : 0);
    }

    /** The strongest redstone signal arriving at the two sides of the diode (1.7.10's getPowerOnSides). */
    protected int func_149902_h(IBlockAccess world, int x, int y, int z, int meta) {
        return switch (getDirection(meta)) {
            case 0, 2 -> Math.max(func_149913_i(world, x - 1, y, z, 4), func_149913_i(world, x + 1, y, z, 5));
            default -> Math.max(func_149913_i(world, x, y, z + 1, 3), func_149913_i(world, x, y, z - 1, 2));
        };
    }

    /** {@code func_149913_i}: what a block beside it gives into its side: a wire its strength, another accepted source its strong signal. */
    protected int func_149913_i(IBlockAccess world, int x, int y, int z, int side) {
        Block block = world.getBlock(x, y, z);
        if (block == null || !func_149908_a(block)) return 0;
        return block == Blocks.redstone_wire ? world.getBlockMetadata(x, y, z) : world.isBlockProvidingPowerTo(x, y, z, side);
    }

    @Override
    public boolean canProvidePower() {
        return mcc$vanilla == null || super.canProvidePower();
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (mcc$vanilla != null) super.onBlockAdded(world, x, y, z);
        else func_149911_e(world, x, y, z);
    }

    /** Notifies the block the diode points at that its input changed (1.7.10's notifyNeighbors). */
    protected void func_149911_e(World world, int x, int y, int z) {
        int dir = getDirection(world.getBlockMetadata(x, y, z));
        int nx = x - Direction.offsetX[dir];
        int nz = z - Direction.offsetZ[dir];
        world.notifyBlockOfNeighborChange(nx, y, nz, this);
        world.notifyBlocksOfNeighborChange(nx, y, nz, this, Direction.directionToFacing[dir]);
    }

    @Override
    public void onBlockDestroyedByPlayer(World world, int x, int y, int z, int meta) {
        if (mcc$vanilla == null && isRepeaterPowered) mcc$notifyAround(world, x, y, z);
        super.onBlockDestroyedByPlayer(world, x, y, z, meta);
    }

    /** {@code func_149908_a}: whether a block beside it counts as a side input. */
    protected boolean func_149908_a(Block block) {
        return block.canProvidePower();
    }

    /** {@code func_149904_f}: the strength it gives. */
    protected int func_149904_f(IBlockAccess world, int x, int y, int z, int meta) {
        return 15;
    }

    /** Whether the block is one of the game's repeaters or comparators. */
    public static boolean isRedstoneRepeaterBlockID(Block block) {
        return Blocks.unpowered_repeater.func_149907_e(block) || Blocks.unpowered_comparator.func_149907_e(block);
    }

    /** {@code func_149907_e}: whether the block is this one, lit or not. */
    public boolean func_149907_e(Block block) {
        return block == getBlockPowered() || block == getBlockUnpowered();
    }

    /** {@code func_149912_i}: whether the block in front is a repeater or comparator turned another way. */
    public boolean func_149912_i(World world, int x, int y, int z, int meta) {
        int dir = getDirection(meta);
        int fx = x - Direction.offsetX[dir];
        int fz = z - Direction.offsetZ[dir];
        return isRedstoneRepeaterBlockID(world.getBlock(fx, y, fz)) && getDirection(world.getBlockMetadata(fx, y, fz)) != dir;
    }

    /** {@code func_149899_k}: how long it stays lit after a short pulse. */
    protected int func_149899_k(int meta) {
        return func_149901_b(meta);
    }

    /** {@code func_149901_b}: the delay in ticks. Abstract in 1.7.10, as the two below. */
    protected int func_149901_b(int meta) {
        return 2;
    }

    protected BlockRedstoneDiode getBlockPowered() {
        return this;
    }

    protected BlockRedstoneDiode getBlockUnpowered() {
        return this;
    }

    @Override
    public boolean isAssociatedBlock(Block block) {
        return mcc$vanilla != null ? super.isAssociatedBlock(block) : func_149907_e(block);
    }

    /** The diode turns to the one who placed it, and looks for its input at once. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy") || placer == null) return; // a mod's block running in a vanilla one
        int facing = ((legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer) * 4.0F / 360.0F + 0.5D) & 3) + 2) % 4;
        world.setBlockMetadataWithNotify(x, y, z, facing, 3);
        if (mcc$vanilla != null) onNeighborBlockChange(world, x, y, z, this);
        else if (isGettingInput(world, x, y, z, facing)) world.scheduleBlockUpdate(x, y, z, this, 1);
    }
}
