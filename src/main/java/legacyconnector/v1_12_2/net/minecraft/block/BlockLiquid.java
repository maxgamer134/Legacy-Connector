package legacyconnector.v1_12_2.net.minecraft.block;

import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 water and lava blocks (vanilla's BlockStaticLiquid/BlockDynamicLiquid extend it). The flowing itself is the modern fluid's; this
 * keeps the level property and the height maths mods use. A vanilla liquid's level is read from the modern fluid in the world.
 */
public abstract class BlockLiquid extends Block {
    public static final PropertyInteger LEVEL = PropertyInteger.create("level", 0, 15);

    protected BlockLiquid(Material materialIn) {
        super(materialIn);
        setDefaultState(blockState.getBaseState().withProperty(LEVEL, 0));
        setTickRandomly(true);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer getRenderLayer() {
        return blockMaterial == Material.WATER ? legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.TRANSLUCENT : legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.SOLID;
    }

    /** Drawn as a liquid, from the levels around it. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState state) {
        return mcc$vanilla != null ? super.getRenderType(state) : legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.LIQUID;
    }

    /** {@link #getFlow} for the layer. */
    public final legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d mcc$ownFlow(IBlockAccess worldIn, BlockPos pos, IBlockState state) {
        return getFlow(worldIn, pos, state);
    }

    /** How much of the block a level leaves empty (0 is a source: 1/9). */
    public static float getLiquidHeightPercent(int meta) {
        if (meta >= 8) meta = 0;
        return (float) (meta + 1) / 9.0F;
    }

    /** The liquid's surface height in the block (full under more of the same liquid). */
    public static float getBlockLiquidHeight(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
        int i = mcc$level(state, worldIn, pos);
        return (i & 7) == 0 && worldIn.getBlockState(pos.up()).getMaterial() == state.getMaterial() ? 1.0F : 1.0F - getLiquidHeightPercent(i);
    }

    @Override
    public float getBlockLiquidHeight(World worldIn, BlockPos pos, IBlockState state, legacyconnector.v1_12_2.net.minecraft.block.material.Material material) {
        return getBlockLiquidHeight(state, worldIn, pos);
    }

    /** The level of the liquid at a position: the state's LEVEL, else the modern fluid's (8 - amount, 8 and up when falling). */
    private static int mcc$level(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
        boolean vanilla = state.getBlock().mcc$modern instanceof net.minecraft.world.level.block.Block b
                && !(b instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block);
        if (!vanilla && state.getPropertyKeys().contains(LEVEL)) return state.getValue(LEVEL);
        if (worldIn instanceof World w && w.mcc$access() != null) {
            var fluid = w.mcc$access().getFluidState(org.kylebeep.legacyconnector.v1_12_2.bridge.Inventories1122.pos(pos));
            if (fluid.isEmpty() || fluid.isSource()) return 0;
            return (fluid.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING) ? 8 : 0) | Math.max(0, 8 - fluid.getAmount()) & 7;
        }
        return 0;
    }

    public static float getLiquidHeight(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
        return (float) pos.getY() + getBlockLiquidHeight(state, worldIn, pos);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState blockState, IBlockAccess worldIn, BlockPos pos) {
        return NULL_AABB;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    /** A look through the liquid: only one that asks for liquids stops, and at a source. */
    @Override
    public boolean canCollideCheck(IBlockState state, boolean hitIfLiquid) {
        return mcc$vanilla != null ? super.canCollideCheck(state, hitIfLiquid) : hitIfLiquid && state.getValue(LEVEL) == 0;
    }

    /** The flow pushes what stands in it. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d modifyAcceleration(World worldIn, BlockPos pos, legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn,
            legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d motion) {
        return motion.add(getFlow(worldIn, pos, worldIn.getBlockState(pos)));
    }

    @Override
    public boolean isPassable(IBlockAccess worldIn, BlockPos pos) {
        return getMaterialLegacy() != Material.LAVA;
    }

    @Override
    public boolean isReplaceable(IBlockAccess worldIn, BlockPos pos) {
        return true;
    }

    @Override
    public int quantityDropped(java.util.Random random) {
        return 0;
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(LEVEL, meta);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(LEVEL);
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, LEVEL);
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess worldIn, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    @Override
    public int tickRate(World worldIn) {
        if (material == Material.WATER) return 5;
        if (material == Material.LAVA) return worldIn != null && World.mcc$get$provider(worldIn) != null && World.mcc$get$provider(worldIn).isNether() ? 10 : 30;
        return 0;
    }

    /** The level of the same liquid at a position, -1 for anything else. */
    protected int getDepth(IBlockState state) {
        return state.getMaterial() == material ? state.getValue(LEVEL) : -1;
    }

    /** {@link #getDepth} with falling liquid as full; a block that merely holds the material (a waterlogged one) has the level of the fluid in it. */
    protected int getRenderedDepth(IBlockState state) {
        if (state.getMaterial() != material) return -1;
        int depth;
        if (state.getPropertyKeys().contains(LEVEL)) {
            depth = getDepth(state);
        } else {
            var fluid = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state).getFluidState();
            depth = fluid.isEmpty() || fluid.isSource() ? 0 : 8 - fluid.getAmount();
        }
        return depth >= 8 ? 0 : depth;
    }

    /**
     * The direction of the flow at a position, of length 1 (zero where the liquid stands still): towards the sides where it is lower, looking one block
     * down over an edge, and mostly downwards where falling liquid runs along a wall. Worked out from the block view that is given, as 1.12.2 did, so it
     * answers for a chunk cache too.
     */
    protected legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getFlow(IBlockAccess worldIn, BlockPos pos, IBlockState state) {
        int own = getRenderedDepth(state);
        double x = 0.0D;
        double z = 0.0D;
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
            BlockPos at = pos.offset(side);
            IBlockState beside = worldIn.getBlockState(at);
            int depth = getRenderedDepth(beside);
            int fall;
            if (depth >= 0) {
                fall = depth - own;
            } else {
                int below = beside.getMaterial().blocksMovement() ? -1 : getRenderedDepth(worldIn.getBlockState(at.down()));
                if (below < 0) continue;
                fall = below - (own - 8);
            }
            x += side.getXOffset() * fall;
            z += side.getZOffset() * fall;
        }
        var flow = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(x, 0.0D, z);
        if (state.getPropertyKeys().contains(LEVEL) && state.getValue(LEVEL) >= 8) {
            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
                BlockPos at = pos.offset(side);
                if (causesDownwardCurrent(worldIn, at, side) || causesDownwardCurrent(worldIn, at.up(), side)) {
                    flow = flow.normalize().add(0.0D, -6.0D, 0.0D);
                    break;
                }
            }
        }
        return flow.normalize();
    }

    /** Whether the flow is pushed down at this side (a solid face that is not ice, or the same liquid flowing). */
    public boolean causesDownwardCurrent(IBlockAccess worldIn, BlockPos pos, EnumFacing side) {
        IBlockState state = worldIn.getBlockState(pos);
        Material m = state.getMaterial();
        if (m == material) return false;
        if (side == EnumFacing.UP) return true;
        if (m == Material.ICE) return false;
        // 1.12.2's own exceptions: glass, pistons, leaves... and stairs
        Block block = state.getBlock();
        if (isExceptionBlockForAttaching(block) || mcc$named(block, "piston", "sticky_piston", "piston_head") || block instanceof BlockStairs) return false;
        return state.getBlockFaceShape(worldIn, pos, side) == BlockFaceShape.SOLID;
    }

    /** Whether the side of the liquid is visible: no more of it above and the block there is not opaque. */
    public boolean shouldRenderSides(IBlockAccess blockAccess, BlockPos pos) {
        for (int i = -1; i <= 1; ++i) {
            for (int j = -1; j <= 1; ++j) {
                IBlockState state = blockAccess.getBlockState(pos.add(i, 0, j));
                if (state.getMaterial() != material && !state.isFullBlock()) return true;
            }
        }
        return false;
    }

    /** The direction of the flow at a position (the modern fluid's flow vector there). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d mcc$flow(IBlockAccess worldIn, BlockPos pos) {
        if (worldIn instanceof World w && w.mcc$access() != null) {
            var mp = org.kylebeep.legacyconnector.v1_12_2.bridge.Inventories1122.pos(pos);
            var v = w.mcc$access().getFluidState(mp).getFlow(w.mcc$access(), mp);
            return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(v.x, v.y, v.z);
        }
        return legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.ZERO;
    }

    /** The angle of the flow (for boats and the flowing texture), -1000 where the liquid stands still. */
    public static float getSlopeAngle(IBlockAccess worldIn, BlockPos pos, Material materialIn, IBlockState state) {
        legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d v = state.getBlock() instanceof BlockLiquid l ? l.mcc$flow(worldIn, pos)
                : legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.ZERO;
        return v.x == 0.0D && v.z == 0.0D ? -1000.0F : (float) Math.atan2(v.z, v.x) - (float) (Math.PI / 2D);
    }

    /** Lava touching water: a source turns to obsidian, flowing lava to cobblestone (true when that happened). */
    public boolean checkForMixing(World worldIn, BlockPos pos, IBlockState state) {
        if (material != Material.LAVA) return false;
        boolean water = false;
        for (EnumFacing f : EnumFacing.values()) {
            if (f != EnumFacing.DOWN && worldIn.getBlockState(pos.offset(f)).getMaterial() == Material.WATER) {
                water = true;
                break;
            }
        }
        if (!water) return false;
        int level = state.getValue(LEVEL);
        if (level == 0) {
            worldIn.setBlockState(pos, legacyconnector.v1_12_2.net.minecraft.init.Blocks.OBSIDIAN.getDefaultState());
            triggerMixEffects(worldIn, pos);
            return true;
        }
        if (level <= 4) {
            worldIn.setBlockState(pos, legacyconnector.v1_12_2.net.minecraft.init.Blocks.COBBLESTONE.getDefaultState());
            triggerMixEffects(worldIn, pos);
            return true;
        }
        return false;
    }

    /** The fizz and smoke of lava meeting water. */
    protected void triggerMixEffects(World worldIn, BlockPos pos) {
        var level = worldIn.mcc$access(); // nothing to hear while a chunk generates
        if (level != null) level.levelEvent(1501, org.kylebeep.legacyconnector.v1_12_2.bridge.Inventories1122.pos(pos), 0);
    }

    /** The flowing block of a liquid material (vanilla water or lava). */
    public static BlockDynamicLiquid getFlowingBlock(Material materialIn) {
        if (materialIn == Material.WATER) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWING_WATER;
        if (materialIn == Material.LAVA) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWING_LAVA;
        throw new IllegalArgumentException("Invalid material");
    }

    /** The still block of a liquid material (vanilla water or lava). */
    public static BlockStaticLiquid getStaticBlock(Material materialIn) {
        if (materialIn == Material.WATER) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER;
        if (materialIn == Material.LAVA) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.LAVA;
        throw new IllegalArgumentException("Invalid material");
    }

    /** Motes in still water, the murmur of flowing water, sparks and pops over lava, and drops through the block below. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState stateIn, legacyconnector.v1_12_2.net.minecraft.world.World worldIn,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, java.util.Random rand) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122.superToVanilla(this)) return; // a swapped vanilla block's super call
        if (mcc$modern instanceof org.kylebeep.legacyconnector.core.OwnLiquid own && own.mcc$holdsGameFluid()) return; // the game's fluid in it shows the same
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        boolean water = material == Material.WATER;
        if (water) {
            int level = stateIn.getValue(LEVEL);
            if (level > 0 && level < 8) {
                if (rand.nextInt(64) == 0) {
                    worldIn.playSound(x + 0.5D, y + 0.5D, z + 0.5D, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.BLOCK_WATER_AMBIENT, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS,
                            rand.nextFloat() * 0.25F + 0.75F, rand.nextFloat() + 0.5F, false);
                }
            } else if (rand.nextInt(10) == 0) {
                worldIn.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SUSPENDED, x + rand.nextFloat(), y + rand.nextFloat(), z + rand.nextFloat(), 0.0D, 0.0D, 0.0D);
            }
        }
        IBlockState above = worldIn.getBlockState(pos.up());
        if (material == Material.LAVA && above.getMaterial() == Material.AIR && !above.isOpaqueCube()) {
            if (rand.nextInt(100) == 0) {
                double px = x + rand.nextFloat();
                double py = y + stateIn.getBoundingBox(worldIn, pos).maxY;
                double pz = z + rand.nextFloat();
                worldIn.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.LAVA, px, py, pz, 0.0D, 0.0D, 0.0D);
                worldIn.playSound(px, py, pz, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.BLOCK_LAVA_POP, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS, 0.2F + rand.nextFloat() * 0.2F,
                        0.9F + rand.nextFloat() * 0.15F, false);
            }
            if (rand.nextInt(200) == 0) {
                worldIn.playSound(x, y, z, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.BLOCK_LAVA_AMBIENT, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS, 0.2F + rand.nextFloat() * 0.2F,
                        0.9F + rand.nextFloat() * 0.15F, false);
            }
        }
        if (rand.nextInt(10) == 0 && worldIn.getBlockState(pos.down()).isTopSolid()) {
            Material below = worldIn.getBlockState(pos.down(2)).getMaterial();
            if (!below.blocksMovement() && !below.isLiquid()) {
                worldIn.spawnParticle(water ? legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.DRIP_WATER : legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.DRIP_LAVA, x + rand.nextFloat(), y - 1.05D,
                        z + rand.nextFloat(), 0.0D, 0.0D, 0.0D);
            }
        }
    }

    // 1.8, client only: the class tinted itself, so a mod's subclass needs no colour of its own (from 1.9 on only the game's own blocks had a handler)

    @Override
    public int colorMultiplier(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int renderPass) {
        return blockMaterial == Material.WATER ? legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeColorHelper.getWaterColorAtPos(world, pos) : 0xFFFFFF;
    }

    @Override
    public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos,
            EnumFacing side) {
        if (world.getBlockState(pos.offset(side)).getMaterial() == getMaterialLegacy()) return false;
        return side == EnumFacing.UP || super.shouldSideBeRendered(state, world, pos, side);
    }
}
