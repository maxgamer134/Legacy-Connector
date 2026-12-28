package org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_12_2.git.jbredwards.fluidlogged_api.api.block.IFluidloggable;
import legacyconnector.v1_12_2.git.jbredwards.fluidlogged_api.api.util.FluidState;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.ChunkCache;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * Fluidlogged API (1.12.2) bridge: the library kept a fluid inside any block in its own per-chunk storage and patched every vanilla fluid,
 * block, entity and render method (109 coremod hooks) to read it. On 1.21.1 a block holds a fluid in its own state (waterlogging,
 * {@code BlockStateProperties.WATERLOGGED}) and the game's fluid ticks, collisions, swimming, buckets and the chunk renderer already read it.
 * So the library jar is not loaded (loader {@code CompatLibraryBridges}); its API (shim package {@code legacyconnector.v1_12_2.git.jbredwards
 * .fluidlogged_api.api}) is answered from the modern fluid state, and mod blocks implementing its {@link IFluidloggable} are hosted by a
 * waterloggable modern block ({@link FluidloggableBlock1122}). Nothing of the library's flow or render code is re-implemented.
 *
 * <p>Doors, which the library filled too (its {@code BlockDoor} hooks keep and notify that water) and which have no waterlogged state on 1.21.1,
 * keep their water beside the block ({@link org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122}: per-chunk, saved, sent to the
 * clients, read by the game's fluid lookups and the chunk renderers); the library's door hooks are carried out by the bridge itself
 * ({@code CoremodSitesR9D1122}), since its jar is not loaded.</p>
 *
 * <p>What 1.21.1 cannot hold is refused, not faked: only water, only sources, only blocks with a waterlogged state (vanilla's waterloggables,
 * modern mods' and the hosted {@link IFluidloggable} blocks) or doors; water that is part of a block (seagrass, kelp, bubble columns) cannot be
 * drained out of it.</p>
 */
public final class FluidloggedBridge1122 {
    private FluidloggedBridge1122() {}

    /** The waterloggable hosts made so far (their waterlogged states share the models of the dry ones, see client/FluidloggableModels1122). */
    private static final List<FluidloggableBlock1122> HOSTS = new CopyOnWriteArrayList<>();
    /** Set while the bridge itself changes a block's water: the host then does not keep or restore water on its own. */
    private static final ThreadLocal<int[]> EXPLICIT = ThreadLocal.withInitial(() -> new int[1]);

    // ------------------------------------------------------------------ hosts

    /**
     * The modern host of a mod block that implements the library's {@link IFluidloggable}: a waterloggable block (with a block entity when the
     * legacy block has one), or null for every other block. Called by BlockBridge1122 before it picks a plain host.
     */
    public static net.minecraft.world.level.block.Block host(Block legacy, BlockBehaviour.Properties properties, boolean entity) {
        install(); // block registration runs before any world loads, on both sides
        if (!(legacy instanceof IFluidloggable)) return null;
        FluidloggableBlock1122 host = entity ? new FluidloggableEntityBlock1122(legacy, properties) : new FluidloggableBlock1122(legacy, properties);
        HOSTS.add(host);
        return host;
    }

    private static volatile boolean installed;

    /**
     * Turns the held-water storage of doors on (its saving, the client copies), when the library is bridged (its id is among the loader's
     * bridged mods). Called on both sides before worlds load: from the 1.12.2 registration ({@link #host}), the client's model registration and
     * {@code Compat1122.register}. Cheap and idempotent.
     */
    public static void install() {
        if (installed) return;
        installed = true;
        boolean bridged = false;
        for (String id : org.kylebeep.legacyconnector.core.LegacyMods.bridgedIds("1.12.2")) {
            if ("fluidlogged_api".equalsIgnoreCase(id)) bridged = true;
        }
        if (bridged) org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.install();
    }

    public static List<FluidloggableBlock1122> hosts() {
        return HOSTS;
    }

    static boolean explicit() {
        return EXPLICIT.get()[0] > 0;
    }

    static boolean explicitly(java.util.function.BooleanSupplier change) {
        int[] depth = EXPLICIT.get();
        depth[0]++;
        try {
            return change.getAsBoolean();
        } finally {
            depth[0]--;
        }
    }

    // ------------------------------------------------------------------ reads

    /** The legacy world of a block view (a world, or the world of a chunk cache), or null. */
    public static World world(IBlockAccess access) {
        if (access instanceof World w) return w;
        if (access instanceof ChunkCache cache) return cache.mcc$world();
        return null;
    }

    /** The client's legacy world (null on a dedicated server or without a world). */
    public static World clientWorld() {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return null;
        return ClientWorld.get();
    }

    /** The modern state at a legacy position of a block view, or null for a view that is not backed by a modern level (a mod's own). */
    static BlockState modernAt(IBlockAccess access, BlockPos pos) {
        World w = world(access);
        if (w != null) return w.mcc$access() == null ? null : w.mcc$stateAtLegacy(pos);
        var getter = WorldBridge1122.viewGetter(access);
        return getter == null ? null : getter.getBlockState(pos.mcc$modern());
    }

    /** The fluid held by a block that is not itself a fluid block (a waterlogged block's water), or EMPTY. */
    public static FluidState stored(IBlockAccess access, BlockPos pos) {
        BlockState state;
        try {
            state = modernAt(access, pos);
        } catch (RuntimeException e) {
            return FluidState.EMPTY;
        }
        if (state == null) return FluidState.EMPTY;
        var fluid = state.getFluidState();
        if (fluid.isEmpty()) return fromModern(held(access, pos)); // a door's water, kept beside the block
        // the block is the fluid (a liquid block, or what legacy code reads as water: seagrass, a water-material plant)
        if (legacyconnector.v1_12_2.git.jbredwards.fluidlogged_api.api.util.FluidloggedUtils.isFluid(StatesBridge1122.toLegacy(state))) return FluidState.EMPTY;
        return fromModern(fluid);
    }

    /** The water a door holds at a legacy position of a block view (HeldFluids1122), or null. */
    private static net.minecraft.world.level.material.FluidState held(IBlockAccess access, BlockPos pos) {
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.any()) return null;
        try {
            World w = world(access);
            if (w != null && w.mcc$access() instanceof Level level) return org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.at(level, pos.mcc$modern());
            var getter = WorldBridge1122.viewGetter(access);
            return getter == null ? null : getter.getFluidState(pos.mcc$modern());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The legacy fluid state of a modern one. */
    public static FluidState fromModern(net.minecraft.world.level.material.FluidState fluid) {
        if (fluid == null || fluid.isEmpty()) return FluidState.EMPTY;
        var type = fluid.getType();
        var source = type instanceof FlowingFluid flowing ? flowing.getSource() : type;
        legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid legacy = FluidBridge1122.legacyOf(source);
        if (legacy == null && source == Fluids.WATER) legacy = FluidRegistry.WATER;
        if (legacy == null && source == Fluids.LAVA) legacy = FluidRegistry.LAVA;
        if (legacy == null) {
            var stack = FluidBridge1122.fromModern(new net.neoforged.neoforge.fluids.FluidStack(source, 1000));
            legacy = stack == null ? null : stack.getFluid();
        }
        if (legacy == null) return FluidState.EMPTY;
        IBlockState state = StatesBridge1122.toLegacy(fluid.createLegacyBlock());
        if (state == null || state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR) {
            return legacy.getBlock() == null ? FluidState.EMPTY : FluidState.of(legacy);
        }
        return FluidState.mcc$of(legacy, state);
    }

    /** Whether a fluid can be kept inside blocks on 1.21.1: water (the only fluid a block state holds). */
    public static boolean canBeHeldInBlocks(FluidState fluid) {
        return !fluid.isEmpty() && fluid.isValid() && FluidRegistry.WATER.equals(fluid.getFluid());
    }

    /**
     * Whether a block the library's callbacks do not cover holds water on 1.21.1: its modern block has a waterlogged state, or it is a door (kept
     * beside the block, HeldFluids1122).
     */
    public static boolean modernWaterloggable(IBlockState legacy) {
        try {
            BlockState modern = StatesBridge1122.toModern(legacy);
            return modern.hasProperty(BlockStateProperties.WATERLOGGED) || org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.accepts(modern);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ writes

    /**
     * Puts water into the block at a position or drains it, the way 1.21.1 waterlogs: the block's WATERLOGGED state, and a water tick so the
     * water spreads. False when 1.21.1 cannot do it (see the class comment).
     */
    public static boolean apply(World world, BlockPos pos, FluidState target, int flags) {
        if (world == null || pos == null || target == null || world.mcc$access() == null) return false;
        BlockState state = world.mcc$stateAtLegacy(pos);
        if (!state.hasProperty(BlockStateProperties.WATERLOGGED)) return applyHeld(world, pos, state, target);
        boolean wet = state.getValue(BlockStateProperties.WATERLOGGED);
        if (target.isEmpty()) {
            if (!wet) return false;
            return explicitly(() -> world.mcc$setModernState(pos, state.setValue(BlockStateProperties.WATERLOGGED, false), flags));
        }
        if (!canBeHeldInBlocks(target) || !target.isSource()) return false;
        if (wet) return false;
        boolean placed = explicitly(() -> world.mcc$setModernState(pos, state.setValue(BlockStateProperties.WATERLOGGED, true), flags));
        if (placed && world.mcc$access() instanceof Level level && !level.isClientSide()) {
            level.scheduleTick(pos.mcc$modern(), Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return placed;
    }

    /**
     * A block without a waterlogged state: a door keeps its water beside the block (HeldFluids1122, which gives the water its tick, tells the
     * neighbours and the clients); other blocks refuse.
     */
    private static boolean applyHeld(World world, BlockPos pos, BlockState state, FluidState target) {
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.accepts(state) || !(world.mcc$access() instanceof Level level)) return false;
        install();
        if (target.isEmpty()) return org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.drain(level, pos.mcc$modern());
        if (!canBeHeldInBlocks(target) || !target.isSource()) return false;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122.hold(level, pos.mcc$modern(), Fluids.WATER.getSource(false));
    }

    public static void relight(World world, BlockPos pos) {
        if (world != null && world.mcc$access() instanceof Level level) level.getLightEngine().checkBlock(pos.mcc$modern());
    }

    /** The neighbours of a fluid get a neighbour update, the fluid itself a tick: the modern game's own reaction to a fluid change. */
    public static void notifyFluids(World world, BlockPos pos, boolean notifyHere, Set<EnumFacing> sides) {
        if (world == null || !(world.mcc$access() instanceof Level level) || level.isClientSide()) return;
        var p = pos.mcc$modern();
        var block = level.getBlockState(p).getBlock();
        if (notifyHere) {
            var fluid = level.getFluidState(p);
            if (!fluid.isEmpty()) level.scheduleTick(p, fluid.getType(), fluid.getType().getTickDelay(level));
        }
        for (EnumFacing side : sides) level.neighborChanged(p.relative(side.mcc$modern()), block, p);
    }

    // ------------------------------------------------------------------ Forge fluid block details the shim keeps protected

    /** A vanilla liquid as a Forge fluid block (the library made BlockLiquid one). */
    public static legacyconnector.v1_12_2.net.minecraftforge.fluids.IFluidBlock vanillaFluidBlock(FluidState fluid) {
        return new legacyconnector.v1_12_2.net.minecraftforge.fluids.IFluidBlock() {
            @Override
            public legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid getFluid() {
                return fluid.getFluid();
            }

            @Override
            public legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack drain(World world, BlockPos pos, boolean doDrain) {
                FluidState here = FluidState.of(world.getBlockState(pos));
                if (here.isEmpty() || !here.isSource()) return null;
                if (doDrain) world.setBlockToAir(pos);
                return new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(here.getFluid(), 1000);
            }

            @Override
            public boolean canDrain(World world, BlockPos pos) {
                FluidState here = FluidState.of(world.getBlockState(pos));
                return !here.isEmpty() && here.isSource();
            }

            @Override
            public float getFilledPercentage(World world, BlockPos pos) {
                FluidState here = FluidState.of(world.getBlockState(pos));
                return here.isEmpty() ? 0 : here.getHeight();
            }
        };
    }

    private static final java.util.Map<String, java.lang.reflect.Field> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Object field(Object owner, Class<?> declaring, String name) {
        try {
            java.lang.reflect.Field f = FIELDS.computeIfAbsent(declaring.getName() + "." + name, k -> {
                try {
                    java.lang.reflect.Field found = declaring.getDeclaredField(name);
                    found.setAccessible(true);
                    return found;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    throw new IllegalStateException(e);
                }
            });
            return f.get(owner);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static float quantaFraction(legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase block) {
        Object v = field(block, legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase.class, "quantaFraction");
        return v instanceof Float f ? f : 8.0F / 9.0F;
    }

    public static boolean createsSources(legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidClassic block) {
        return field(block, legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidClassic.class, "canCreateSources") instanceof Boolean b && b;
    }

    /** Client-only: loaded only when the client asks. */
    private static final class ClientWorld {
        static World get() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? null : WorldBridge1122.wrap(level);
        }
    }
}
