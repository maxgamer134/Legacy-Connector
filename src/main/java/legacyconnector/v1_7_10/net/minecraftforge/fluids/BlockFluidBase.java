package legacyconnector.v1_7_10.net.minecraftforge.fluids;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * Forge 1.7.10 base of fluid blocks: a block whose metadata is the fluid's level (0 = a full source block), flowing
 * by scheduled updates ({@link BlockFluidClassic}, {@link BlockFluidFinite}).
 */
public abstract class BlockFluidBase extends Block implements IFluidBlock {
    protected static final Map<Block, Boolean> defaultDisplacements = new HashMap<>();

    static {
        defaultDisplacements.put(Blocks.wooden_door, false);
        defaultDisplacements.put(Blocks.iron_door, false);
        defaultDisplacements.put(Blocks.standing_sign, false);
        defaultDisplacements.put(Blocks.wall_sign, false);
        defaultDisplacements.put(Blocks.reeds, false);
    }

    public Map<Block, Boolean> displacements = new HashMap<>(defaultDisplacements);

    protected int quantaPerBlock = 8;
    protected float quantaPerBlockFloat = 8F;
    protected int density = 1;
    protected int densityDir = -1;
    protected int temperature = 300;
    protected int tickRate = 20;
    protected int renderPass = 1;
    protected int maxScaledLight = 0;
    protected final String fluidName;
    /** The fluid this block was built for (Forge kept it next to the name). */
    protected Fluid definedFluid;

    public BlockFluidBase(Fluid fluid, Material material) {
        super(material);
        this.setTickRandomly(true); // a finite fluid at rest, and a mod's own decay, wake up by random ticks only
        this.disableStats();
        this.fluidName = fluid.getName();
        this.definedFluid = fluid;
        this.density = fluid.density;
        this.temperature = fluid.temperature;
        this.maxScaledLight = fluid.luminosity;
        this.tickRate = fluid.viscosity / 200;
        this.densityDir = fluid.density > 0 ? -1 : 1;
        // as Forge's did: the first fluid block becomes the fluid's block (MineFactoryReloaded takes its fluid icons from
        // fluid.getBlock() and failed on null)
        fluid.mcc$constructedBy(this);
    }

    public BlockFluidBase setQuantaPerBlock(int quantaPerBlock) {
        if (quantaPerBlock > 16 || quantaPerBlock < 1) quantaPerBlock = 8;
        this.quantaPerBlock = quantaPerBlock;
        this.quantaPerBlockFloat = quantaPerBlock;
        return this;
    }

    public BlockFluidBase setDensity(int density) {
        if (density == 0) density = 1;
        this.density = density;
        this.densityDir = density > 0 ? -1 : 1;
        return this;
    }

    public BlockFluidBase setTemperature(int temperature) {
        this.temperature = temperature;
        return this;
    }

    public BlockFluidBase setTickRate(int tickRate) {
        if (tickRate <= 0) tickRate = 20;
        this.tickRate = tickRate;
        return this;
    }

    public BlockFluidBase setRenderPass(int renderPass) {
        this.renderPass = renderPass;
        return this;
    }

    public BlockFluidBase setMaxScaledLight(int maxScaledLight) {
        this.maxScaledLight = maxScaledLight;
        return this;
    }

    public int getDensity() {
        return density;
    }

    public int getTemperature() {
        return temperature;
    }

    /** The metadata of a full block. */
    public abstract int getMaxRenderHeightMeta();

    public int getQuantaPerBlock() {
        return quantaPerBlock;
    }

    /** The density of the fluid block at a position; {@code Integer.MAX_VALUE} where there is none (vanilla's liquids are none). */
    public static final int getDensity(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof BlockFluidBase fluid ? fluid.density : Integer.MAX_VALUE;
    }

    public static final int getTemperature(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof BlockFluidBase fluid ? fluid.temperature : Integer.MAX_VALUE;
    }

    public BlockFluidBase setFluidStack(FluidStack stack) {
        return this;
    }

    public static boolean isFluidBlock(Block block) {
        return block instanceof BlockFluidBase || block instanceof IFluidBlock;
    }

    public abstract int getQuantaValue(IBlockAccess world, int x, int y, int z);

    public abstract boolean canCollideCheck(int meta, boolean fullHit);

    public float getQuantaPercentage(IBlockAccess world, int x, int y, int z) {
        int quantaRemaining = getQuantaValue(world, x, y, z);
        return quantaRemaining / quantaPerBlockFloat;
    }

    // ------------------------------------------------------------------ the block

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        Block block = world.getBlock(x, y, z);
        return block != this && (block == null || !block.isOpaqueCube()); // towards another fluid, too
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
    public boolean isCollidable() {
        return true;
    }

    @Override
    public boolean requiresUpdates() {
        return false;
    }

    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    /** A fluid can be put wherever it could flow. */
    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return canDisplace(world, x, y, z);
    }

    /** The brighter of its own cell and the one above. */
    @Override
    public int getMixedBrightnessForBlock(IBlockAccess world, int x, int y, int z) {
        int here = world.getLightBrightnessForSkyBlocks(x, y, z, 0);
        int above = world.getLightBrightnessForSkyBlocks(x, y + 1, z, 0);
        return Math.max(here & 255, above & 255) | Math.max(here >> 16 & 255, above >> 16 & 255) << 16;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public int getRenderType() {
        return FluidRegistry.renderIdFluid;
    }

    @Override
    public int getRenderBlockPass() {
        return renderPass;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, Random random, int fortune) {
        return null;
    }

    @Override
    public int tickRate(World world) {
        return tickRate;
    }

    /**
     * Forge's class had no getIcon: the block's own icon, the one a mod's registerBlockIcons keeps, is what it drew on every side. Only a block that
     * registered none (1.7.10 drew the missing texture) shows its fluid's icons here.
     */
    @Override
    public IIcon getIcon(int side, int meta) {
        IIcon own = super.getIcon(side, meta);
        if (own != null && !mcc$placeholder(own.getIconName())) return own;
        Fluid fluid = FluidRegistry.getFluid(fluidName);
        if (fluid == null || mcc$inIcon.get()) return null;
        // A fluid whose getStillIcon() asks its own block for the icon (1.6.4 mods did, the block held the icon there) would recurse for ever
        mcc$inIcon.set(Boolean.TRUE);
        try {
            return side != 0 && side != 1 ? fluid.getFlowingIcon() : fluid.getStillIcon();
        } finally {
            mcc$inIcon.set(Boolean.FALSE);
        }
    }

    /** Vanilla's name for a block that was given no texture ({@code MISSING_ICON_BLOCK_<id>_<name>}), or no name at all. */
    static boolean mcc$placeholder(String icon) {
        if (icon == null) return true;
        String name = icon.toLowerCase(java.util.Locale.ROOT);
        return name.contains("missing_icon_block_") || name.endsWith("missingno");
    }

    private static final ThreadLocal<Boolean> mcc$inIcon = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
        world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        if (maxScaledLight == 0) return super.getLightValue(world, x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        return (int) (meta / quantaPerBlockFloat * maxScaledLight);
    }

    /** Whether the light depends on the fluid's level ({@link #getLightValue}). */
    public boolean mcc$scalesLight() {
        return maxScaledLight != 0;
    }

    // ------------------------------------------------------------------ flow direction (renderers and entity pushing)

    /**
     * The angle of the flow at a position (what fluid renderers rotate the flowing texture by), or -1000 where it is still or
     * not a liquid. Vanilla liquids answer through {@link legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid}.
     */
    public static double getFlowDirection(IBlockAccess world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == null || !block.getMaterial().isLiquid()) return -1000.0D;
        if (!(block instanceof BlockFluidBase fluid)) {
            return legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid.getFlowDirection(world, x, y, z, block.getMaterial());
        }
        Vec3 vec = fluid.getFlowVector(world, x, y, z);
        return vec.xCoord == 0.0D && vec.zCoord == 0.0D ? -1000.0D : Math.atan2(vec.zCoord, vec.xCoord) - Math.PI / 2.0D;
    }

    /** The normalised direction the fluid flows in at a position: towards lower quanta, and down along walls it falls past. */
    public Vec3 getFlowVector(IBlockAccess world, int x, int y, int z) {
        Vec3 vec = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        int decay = quantaPerBlock - getQuantaValue(world, x, y, z);
        for (int side = 0; side < 4; ++side) {
            int x2 = x;
            int z2 = z;
            switch (side) {
                case 0 -> --x2;
                case 1 -> --z2;
                case 2 -> ++x2;
                default -> ++z2;
            }
            int otherDecay = quantaPerBlock - getQuantaValue(world, x2, y, z2);
            if (otherDecay >= quantaPerBlock) {
                if (!world.getBlock(x2, y, z2).getMaterial().blocksMovement()) {
                    otherDecay = quantaPerBlock - getQuantaValue(world, x2, y - 1, z2);
                    if (otherDecay >= 0) {
                        int power = otherDecay - (decay - quantaPerBlock);
                        vec = vec.addVector((x2 - x) * power, 0.0D, (z2 - z) * power);
                    }
                }
            } else if (otherDecay >= 0) {
                int power = otherDecay - decay;
                vec = vec.addVector((x2 - x) * power, 0.0D, (z2 - z) * power);
            }
        }
        if (world.getBlock(x, y + 1, z) == this) {
            boolean wall = isBlockSolid(world, x, y, z - 1, 2) || isBlockSolid(world, x, y, z + 1, 3) || isBlockSolid(world, x - 1, y, z, 4)
                    || isBlockSolid(world, x + 1, y, z, 5) || isBlockSolid(world, x, y + 1, z - 1, 2) || isBlockSolid(world, x, y + 1, z + 1, 3)
                    || isBlockSolid(world, x - 1, y + 1, z, 4) || isBlockSolid(world, x + 1, y + 1, z, 5);
            if (wall) vec = vec.normalize().addVector(0.0D, -6.0D, 0.0D);
        }
        return vec.normalize();
    }

    /** Entities in a falling (dense) fluid are pushed along its flow. */
    @Override
    public void velocityToAddToEntity(World world, int x, int y, int z, Entity entity, Vec3 vec) {
        if (densityDir > 0 || vec == null) return;
        Vec3 flow = getFlowVector(world, x, y, z);
        vec.xCoord += flow.xCoord * (quantaPerBlock * 4);
        vec.yCoord += flow.yCoord * (quantaPerBlock * 4);
        vec.zCoord += flow.zCoord * (quantaPerBlock * 4);
    }

    // ------------------------------------------------------------------ helpers shared by the flows

    /** Whether this fluid may take the place of the block there. */
    public boolean canDisplace(IBlockAccess world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == null || block.isAir(world, x, y, z)) return true;
        if (block == this) return false;
        Boolean explicit = displacements.get(block);
        if (explicit != null) return explicit;
        Material material = block.getMaterial();
        if (material.blocksMovement() || material == Material.portal) return false;
        int other = getDensity(world, x, y, z);
        return other == Integer.MAX_VALUE || density > other;
    }

    /** As {@link #canDisplace}, and a block that is no fluid leaves its drops; the caller sets the block. */
    public boolean displaceIfPossible(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == null || block.isAir(world, x, y, z)) return true;
        if (block == this) return false;
        Boolean explicit = displacements.get(block);
        if (explicit == null) {
            Material material = block.getMaterial();
            if (material.blocksMovement() || material == Material.portal) return false;
            int other = getDensity(world, x, y, z);
            if (other != Integer.MAX_VALUE) return density > other;
        } else if (!explicit) {
            return false;
        }
        block.dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
        return true;
    }

    public FluidStack drain(World world, int x, int y, int z, boolean doDrain) {
        return null;
    }

    public boolean canDrain(World world, int x, int y, int z) {
        return false;
    }

    /** How full the block is, a source counting as full; negative for a fluid that rises. */
    public float getFilledPercentage(World world, int x, int y, int z) {
        float remaining = (getQuantaValue(world, x, y, z) + 1) / quantaPerBlockFloat;
        return Math.min(remaining, 1.0F) * (density > 0 ? 1 : -1);
    }

    @Override
    public Fluid getFluid() {
        return FluidRegistry.getFluid(fluidName);
    }

    /** The quanta at a position when they are below the threshold, else -1. */
    public final int getQuantaValueBelow(IBlockAccess world, int x, int y, int z, int belowThis) {
        int quantaRemaining = getQuantaValue(world, x, y, z);
        return quantaRemaining >= belowThis ? -1 : quantaRemaining;
    }

    /** The quanta at a position when they are above the threshold, else -1. */
    public final int getQuantaValueAbove(IBlockAccess world, int x, int y, int z, int aboveThis) {
        int quantaRemaining = getQuantaValue(world, x, y, z);
        return quantaRemaining <= aboveThis ? -1 : quantaRemaining;
    }
}
