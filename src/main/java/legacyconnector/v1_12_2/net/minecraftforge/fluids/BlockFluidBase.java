package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * Forge 1.12.2's base of fluid blocks: the fluid's quanta per block (the level is the block's {@link #LEVEL}), its density (which way it
 * flows and what it displaces), tick rate, temperature and render layer, and the displacement rules every fluid block shares.
 */
public abstract class BlockFluidBase extends Block implements IFluidBlock {
    /** The unlisted render properties of 1.12's fluid blocks ({@link #getExtendedState} fills them for mods' models). */
    public static final com.google.common.collect.ImmutableList<legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty<?>> FLUID_RENDER_PROPS;
    /** The fluid level of the block (0 is a source block), stored as its metadata. */
    public static final legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger LEVEL =
            legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.create("level", 0, 15);
    /** Forge's unlisted render data of a fluid block: the flow angle, the heights of the four top corners and the side overlays. */
    public static final legacyconnector.v1_12_2.net.minecraftforge.common.property.PropertyFloat FLOW_DIRECTION =
            new legacyconnector.v1_12_2.net.minecraftforge.common.property.PropertyFloat("flow_direction", -1000.0F, 1000.0F);
    public static final legacyconnector.v1_12_2.net.minecraftforge.common.property.PropertyFloat[] LEVEL_CORNERS = new legacyconnector.v1_12_2.net.minecraftforge.common.property.PropertyFloat[4];
    public static final UnlistedPropertyBool[] SIDE_OVERLAYS = new UnlistedPropertyBool[4];

    static {
        for (int i = 0; i < 4; i++) {
            LEVEL_CORNERS[i] = new legacyconnector.v1_12_2.net.minecraftforge.common.property.PropertyFloat("level_corner_" + i, 0.0F, 1.0F);
            SIDE_OVERLAYS[i] = new UnlistedPropertyBool("side_overlay_" + i);
        }
        FLUID_RENDER_PROPS = com.google.common.collect.ImmutableList.<legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty<?>>builder()
                .add(FLOW_DIRECTION).add(LEVEL_CORNERS).add(SIDE_OVERLAYS).build();
    }

    /** An unlisted boolean property (a listed one used as unlisted). */
    public static final class UnlistedPropertyBool extends legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties.PropertyAdapter<Boolean> {
        public UnlistedPropertyBool(String name) {
            super(legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool.create(name));
        }
    }

    /** Blocks every fluid washes away (true) or leaves alone (false), whatever their material says. */
    protected static final Map<Block, Boolean> defaultDisplacements = new HashMap<>();

    protected Map<Block, Boolean> displacements = new HashMap<>(defaultDisplacements);
    protected int quantaPerBlock = 8;
    protected float quantaPerBlockFloat = 8.0F;
    protected float quantaFraction = 8.0F / 9.0F;
    protected int density = 1;
    protected int densityDir = -1;
    protected int temperature = 295;
    protected int tickRate = 1;
    protected BlockRenderLayer renderLayer = BlockRenderLayer.TRANSLUCENT;
    protected int maxScaledLight = 0;
    protected boolean canDisplace = true;
    protected final String fluidName;
    protected final Fluid definedFluid;
    private volatile MetaStateCache mcc$metaStateCache;

    private static final class MetaStateCache {
        final IBlockState base;
        final java.util.concurrent.atomic.AtomicReferenceArray<IBlockState> states = new java.util.concurrent.atomic.AtomicReferenceArray<>(16);

        MetaStateCache(IBlockState base) {
            this.base = base;
        }
    }

    public BlockFluidBase(Fluid fluid, Material material, legacyconnector.v1_12_2.net.minecraft.block.material.MapColor mapColor) {
        super(material, mapColor);
        this.fluidName = fluid.getName();
        this.definedFluid = fluid;
        mcc$init(fluid);
    }

    public BlockFluidBase(Fluid fluid, Material material) {
        super(material);
        this.fluidName = fluid.getName();
        this.definedFluid = fluid;
        mcc$init(fluid);
    }

    private void mcc$init(Fluid fluid) {
        // Forge 1.12: the fluid's viscosity sets the speed (water 1000 = every 5 ticks, lava 6000 = 30)
        this.tickRate = Math.max(1, fluid.getViscosity() / 200);
        setDensity(fluid.getDensity());
        this.temperature = fluid.getTemperature();
        this.maxScaledLight = fluid.getLuminosity();
        if (fluid.getBlock() == null) fluid.setBlock(this);
    }

    /** Forge: inside a fluid block the fog has the fluid's colour (white for a fluid that sets none), whatever the block's material. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getFogColor(legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d originalColor, float partialTicks) {
        Fluid fluid = getFluid();
        if (fluid == null) return super.getFogColor(world, pos, state, entity, originalColor, partialTicks);
        int color = fluid.getColor();
        return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
    }

    @Override
    public Fluid getFluid() {
        Fluid f = FluidRegistry.getFluid(fluidName);
        return f != null ? f : definedFluid;
    }

    public BlockFluidBase setQuantaPerBlock(int quantaPerBlock) {
        if (quantaPerBlock > 16 || quantaPerBlock < 1) quantaPerBlock = 8;
        this.quantaPerBlock = quantaPerBlock;
        this.quantaPerBlockFloat = quantaPerBlock;
        this.quantaFraction = (quantaPerBlock - 1) / (float) quantaPerBlock;
        return this;
    }

    public BlockFluidBase setRenderLayer(BlockRenderLayer renderLayer) {
        this.renderLayer = renderLayer;
        return this;
    }

    /** Its updates never run at once, only a tick later. */
    @Override
    public boolean requiresUpdates() {
        return false;
    }

    public BlockFluidBase setTickRate(int tickRate) {
        if (tickRate <= 0) tickRate = 20;
        this.tickRate = tickRate;
        return this;
    }

    public BlockFluidBase setMaxScaledLight(int maxScaledLight) {
        this.maxScaledLight = maxScaledLight;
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

    public BlockFluidBase setFluidStack(FluidStack stack) {
        return this;
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
        // Forge's container carries the fluid's render properties as unlisted ones (Betweenlands' water casts it)
        return new legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState(this,
                new legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty[] {LEVEL},
                FLUID_RENDER_PROPS.toArray(new legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty<?>[0]));
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        IBlockState base = getDefaultState();
        int level = meta & 15;
        MetaStateCache cache = mcc$metaStateCache;
        if (cache == null || cache.base != base) {
            // Mod-provided states can implement withProperty differently and must be asked on every call.
            if (!legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState.mcc$isSafeToCache(base)) {
                return base.withProperty(LEVEL, level);
            }
            cache = new MetaStateCache(base);
            mcc$metaStateCache = cache;
        }
        IBlockState state = cache.states.get(level);
        if (state == null) {
            state = base.withProperty(LEVEL, level);
            if (!legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState.mcc$isSafeToCache(state)) return state;
            if (!cache.states.compareAndSet(level, null, state)) state = cache.states.get(level);
        }
        return state;
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(LEVEL);
    }

    // ------------------------------------------------------------------ displacement

    /** Whether the fluid could flow into the position (air, blocks its displacement rules or materials let it wash away, lighter fluids). */
    public boolean canDisplace(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block.isAir(state, world, pos)) return true;
        if (block == this) return false;
        if (displacements.containsKey(block)) return displacements.get(block);
        Material material = state.getMaterial();
        if (material.blocksMovement() || material == Material.PORTAL || material == Material.STRUCTURE_VOID) return false;
        int otherDensity = getDensity(world, pos);
        if (otherDensity == Integer.MAX_VALUE) return true;
        return this.density > otherDensity;
    }

    /** {@link #canDisplace}, dropping what is washed away unless it is a fluid; true when the fluid may flow in. */
    public boolean displaceIfPossible(World world, BlockPos pos) {
        if (!canDisplace(world, pos)) return false;
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (!block.isAir(state, world, pos) && !mcc$isFluid(state) && block != Blocks.SNOW_LAYER) {
            block.dropBlockAsItem(world, pos, state, 0);
        }
        return true;
    }

    public abstract int getQuantaValue(IBlockAccess world, BlockPos pos);

    @Override
    public abstract boolean canCollideCheck(IBlockState state, boolean fullHit);

    public abstract int getMaxRenderHeightMeta();

    // ------------------------------------------------------------------ ticking

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        world.scheduleUpdate(pos, this, tickRate);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block neighborBlock, BlockPos neighbourPos) {
        world.scheduleUpdate(pos, this, tickRate);
    }

    @Override
    public int tickRate(World world) {
        return tickRate;
    }

    // ------------------------------------------------------------------ fluid queries

    /** The density of the fluid at a position, the game's water (1000) and lava (3000) included; MAX_VALUE where there is none. */
    public static int getDensity(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof BlockFluidBase own) return own.getDensity();
        Fluid fluid = mcc$fluidOf(state);
        return fluid == null ? Integer.MAX_VALUE : fluid.getDensity();
    }

    public static int getTemperature(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof BlockFluidBase own) return own.getTemperature();
        Fluid fluid = mcc$fluidOf(state);
        return fluid == null ? Integer.MAX_VALUE : fluid.getTemperature();
    }

    /** Forge 1.12.2's private getFluid(IBlockState). */
    private static Fluid mcc$fluidOf(IBlockState state) {
        Block block = state.getBlock();
        if (block instanceof IFluidBlock holder) return holder.getFluid();
        if (block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid) {
            if (state.getMaterial() == Material.WATER) return FluidRegistry.WATER;
            if (state.getMaterial() == Material.LAVA) return FluidRegistry.LAVA;
        }
        return null;
    }

    /** The angle the fluid flows at a position (-1000 when still), for the flowing texture. */
    public static double getFlowDirection(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof BlockFluidBase fluid)) return -1000.0;
        Vec3d vec = fluid.getFlowVector(world, pos);
        return vec.x == 0.0D && vec.z == 0.0D ? -1000.0D : Math.atan2(vec.z, vec.x) - Math.PI / 2D;
    }

    public final int getDensity() {
        return density;
    }

    public final int getTemperature() {
        return temperature;
    }

    /** The surface height of the fluid at a position for rendering; {@code up} is the state the fluid would rise into (1 under more fluid). */
    public float getFluidHeightForRender(IBlockAccess world, BlockPos pos, IBlockState up) {
        IBlockState here = world.getBlockState(pos);
        if (here.getBlock() == this) {
            if (mcc$isFluid(up)) return 1.0F;
            if (getMetaFromState(here) == getMaxRenderHeightMeta()) return quantaFraction;
        }
        if (here.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid) {
            int level = here.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid.LEVEL);
            return Math.min(1.0F - legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid.getLiquidHeightPercent(level), quantaFraction);
        }
        return !here.getMaterial().isSolid() && up.getBlock() == this ? 1.0F : getQuantaPercentage(world, pos) * quantaFraction;
    }

    private static boolean mcc$isFluid(IBlockState state) {
        return state.getMaterial().isLiquid() || state.getBlock() instanceof IFluidBlock;
    }

    /** The state a model draws: how high the fluid stands at its four corners, where it flows, and which sides meet a solid face. */
    @Override
    public IBlockState getExtendedState(IBlockState oldState, IBlockAccess world, BlockPos pos) {
        if (!(oldState instanceof legacyconnector.v1_12_2.net.minecraftforge.common.property.IExtendedBlockState state)) return oldState;
        state = state.withProperty(FLOW_DIRECTION, (float) getFlowDirection(world, pos));
        IBlockState[][] upBlockState = new IBlockState[3][3];
        float[][] height = new float[3][3];
        float[][] corner = new float[2][2];
        upBlockState[1][1] = world.getBlockState(pos.down(densityDir));
        height[1][1] = getFluidHeightForRender(world, pos, upBlockState[1][1]);
        if (height[1][1] == 1.0F) {
            for (float[] row : corner) java.util.Arrays.fill(row, 1.0F);
        } else {
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    if (i == 1 && j == 1) continue;
                    BlockPos other = pos.add(i - 1, 0, j - 1);
                    upBlockState[i][j] = world.getBlockState(other.down(densityDir));
                    height[i][j] = getFluidHeightForRender(world, other, upBlockState[i][j]);
                }
            }
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 2; j++) corner[i][j] = getFluidHeightAverage(height[i][j], height[i][j + 1], height[i + 1][j], height[i + 1][j + 1]);
            }
            // fluid above a neighbour pulls the corners it touches up to the top
            boolean n = mcc$isFluid(upBlockState[0][1]), s = mcc$isFluid(upBlockState[2][1]);
            boolean w = mcc$isFluid(upBlockState[1][0]), e = mcc$isFluid(upBlockState[1][2]);
            if (mcc$isFluid(upBlockState[0][0]) || n || w) corner[0][0] = 1.0F;
            if (mcc$isFluid(upBlockState[0][2]) || n || e) corner[0][1] = 1.0F;
            if (mcc$isFluid(upBlockState[2][0]) || s || w) corner[1][0] = 1.0F;
            if (mcc$isFluid(upBlockState[2][2]) || s || e) corner[1][1] = 1.0F;
        }
        for (int i = 0; i < 4; i++) {
            EnumFacing side = EnumFacing.byHorizontalIndex(i);
            BlockPos other = pos.offset(side);
            state = state.withProperty((legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty<Boolean>) SIDE_OVERLAYS[i],
                    world.getBlockState(other).getBlockFaceShape(world, other, side.getOpposite())
                    == legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape.SOLID);
        }
        return state.withProperty(LEVEL_CORNERS[0], corner[0][0]).withProperty(LEVEL_CORNERS[1], corner[0][1])
                .withProperty(LEVEL_CORNERS[2], corner[1][1]).withProperty(LEVEL_CORNERS[3], corner[1][0]);
    }

    /** The fuller the block, the brighter. */
    @Override
    public int getLightValue(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, IBlockAccess world, BlockPos pos) {
        if (maxScaledLight == 0) return super.getLightValue(state, world, pos);
        return (int) (getQuantaPercentage(world, pos) * maxScaledLight);
    }

    /** Whether the light depends on the fluid's level ({@link #getLightValue}). */
    public boolean mcc$scalesLight() {
        return maxScaledLight != 0;
    }

    public float getQuantaPercentage(IBlockAccess world, BlockPos pos) {
        int quantaRemaining = getQuantaValue(world, pos);
        return quantaRemaining / quantaPerBlockFloat;
    }

    /** The direction the fluid flows at a position, from the levels around it. */
    public Vec3d getFlowVector(IBlockAccess world, BlockPos pos) {
        double x = 0.0D;
        double z = 0.0D;
        int decay = getFlowDecay(world, pos);
        for (EnumFacing side : new EnumFacing[] {EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST}) {
            BlockPos other = pos.offset(side);
            int otherDecay = getFlowDecay(world, other);
            if (otherDecay >= quantaPerBlock) {
                if (!world.getBlockState(other).getMaterial().blocksMovement()) {
                    otherDecay = getFlowDecay(world, other.up(densityDir));
                    if (otherDecay < quantaPerBlock) {
                        int power = otherDecay - (decay - quantaPerBlock);
                        x += side.getXOffset() * power;
                        z += side.getZOffset() * power;
                    }
                }
            } else {
                int power = otherDecay - decay;
                x += side.getXOffset() * power;
                z += side.getZOffset() * power;
            }
        }
        Vec3d vec = new Vec3d(x, 0.0D, z);
        return vec.x == 0.0D && vec.z == 0.0D ? vec : vec.normalize();
    }

    private int getFlowDecay(IBlockAccess world, BlockPos pos) {
        int quantaValue = getQuantaValue(world, pos);
        return quantaValue > 0 && world.getBlockState(pos.up(-densityDir)).getBlock() == this ? 0 : quantaPerBlock - quantaValue;
    }

    /** Pushes entities in the fluid along its flow (fluids lighter than air do not push). */
    public Vec3d modifyAcceleration(World world, BlockPos pos, Entity entity, Vec3d vec) {
        return densityDir > 0 ? vec : vec.add(getFlowVector(world, pos));
    }

    /** How full the block is (-1..1, negative for gases). */
    @Override
    public float getFilledPercentage(World world, BlockPos pos) {
        return getFilledPercentage((IBlockAccess) world, pos);
    }

    public int getQuantaPerBlock() {
        return quantaPerBlock;
    }

    public int getDensityDir() {
        return densityDir;
    }

    /** Fluids are drawn by the fluid renderer of the layer, not as block models. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState state) {
        return legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.MODEL;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return NULL_AABB;
    }

    /** Mobs path through it. */
    @Override
    public boolean isPassable(IBlockAccess world, BlockPos pos) {
        return true;
    }

    /** A fluid block drops nothing (also when a piston pushes it away). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.item.Item getItemDropped(IBlockState state, java.util.Random rand, int fortune) {
        return legacyconnector.v1_12_2.net.minecraft.init.Items.AIR;
    }

    @Override
    public int quantityDropped(java.util.Random random) {
        return 0;
    }

    /** Fences, panes and torches do not attach to it. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape.UNDEFINED;
    }

    @Override
    public boolean isReplaceable(IBlockAccess world, BlockPos pos) {
        return true;
    }

    static {
        for (Block kept : new Block[] {Blocks.OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.JUNGLE_DOOR, Blocks.ACACIA_DOOR, Blocks.DARK_OAK_DOOR,
                Blocks.TRAPDOOR, Blocks.IRON_TRAPDOOR, Blocks.OAK_FENCE, Blocks.SPRUCE_FENCE, Blocks.BIRCH_FENCE, Blocks.JUNGLE_FENCE, Blocks.DARK_OAK_FENCE,
                Blocks.ACACIA_FENCE, Blocks.NETHER_BRICK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.SPRUCE_FENCE_GATE, Blocks.BIRCH_FENCE_GATE, Blocks.JUNGLE_FENCE_GATE,
                Blocks.DARK_OAK_FENCE_GATE, Blocks.ACACIA_FENCE_GATE, Blocks.WOODEN_PRESSURE_PLATE, Blocks.STONE_PRESSURE_PLATE,
                Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, Blocks.LADDER, Blocks.IRON_BARS, Blocks.GLASS_PANE,
                Blocks.STAINED_GLASS_PANE, Blocks.PORTAL, Blocks.END_PORTAL, Blocks.COBBLESTONE_WALL, Blocks.BARRIER, Blocks.STANDING_BANNER, Blocks.WALL_BANNER,
                Blocks.CAKE, Blocks.IRON_DOOR, Blocks.STANDING_SIGN, Blocks.WALL_SIGN, Blocks.REEDS}) {
            if (kept != null) defaultDisplacements.put(kept, false);
        }
    }

    @Override
    public BlockRenderLayer getRenderLayer() {
        return renderLayer;
    }

    /** A face is drawn unless the neighbour there is the same fluid (or a solid block, except on top). */
    @Override
    public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        IBlockState neighbor = world.getBlockState(pos.offset(side));
        if (neighbor.getMaterial() == state.getMaterial()) return false;
        if (side == (densityDir < 0 ? EnumFacing.UP : EnumFacing.DOWN)) return true;
        return super.shouldSideBeRendered(state, world, pos, side);
    }

    /** The average of corner heights that are not air (-1 marks air), for the rendered surface. */
    public float getFluidHeightAverage(float... flow) {
        float total = 0;
        int count = 0;
        for (float f : flow) {
            if (f >= quantaFraction) {
                total += f * 10;
                count += 10;
            }
            if (f >= 0) {
                total += f;
                count++;
            }
        }
        return count == 0 ? 0 : total / count;
    }

    /** Forge: whether an entity's eyes (or body) are inside this fluid at the height it has here. */
    public Boolean isEntityInsideMaterial(IBlockAccess world, BlockPos blockpos, IBlockState iblockstate, Entity entity, double yToTest,
            Material materialIn, boolean testingHead) {
        if (materialIn == null || materialIn != getDefaultState().getMaterial()) return null;
        if (!testingHead) return true;
        float height = getFluidHeightForRender(world, blockpos, world.getBlockState(blockpos.down(densityDir)));
        double top = blockpos.getY() + (densityDir < 0 ? height : 1.0D - height);
        return densityDir < 0 ? yToTest < top : yToTest > top;
    }

    /** The quanta at a position, the full number where the same fluid goes on in the direction it comes from. */
    int getEffectiveQuanta(IBlockAccess world, BlockPos pos) {
        int quanta = getQuantaValue(world, pos);
        return quanta > 0 && quanta < quantaPerBlock && hasVerticalFlow(world, pos) ? quantaPerBlock : quanta;
    }

    boolean hasVerticalFlow(IBlockAccess world, BlockPos pos) {
        return world.getBlockState(pos.down(densityDir)).getBlock() == this;
    }

    /** How full the block is, for a reader that has only the block access. */
    public float getFilledPercentage(IBlockAccess world, BlockPos pos) {
        int quantaRemaining = getEffectiveQuanta(world, pos);
        float remaining = (quantaRemaining + 1.0F) / (quantaPerBlockFloat + 1.0F);
        return remaining * (density > 0 ? 1 : -1);
    }

    /** The surface height of the fluid in the block: how full it is, none for a fluid that rises. */
    public float getBlockLiquidHeight(World world, BlockPos pos, IBlockState state, legacyconnector.v1_12_2.net.minecraft.block.material.Material material) {
        return Math.max(getFilledPercentage(world, pos), 0.0F);
    }

    /** The quanta at a position when they are below the threshold, else -1. */
    public final int getQuantaValueBelow(IBlockAccess world, BlockPos pos, int belowThis) {
        int quantaRemaining = getQuantaValue(world, pos);
        return quantaRemaining >= belowThis ? -1 : quantaRemaining;
    }

    /** The quanta at a position when they are above the threshold, else -1. */
    public final int getQuantaValueAbove(IBlockAccess world, BlockPos pos, int aboveThis) {
        int quantaRemaining = getQuantaValue(world, pos);
        return quantaRemaining <= aboveThis ? -1 : quantaRemaining;
    }
}
