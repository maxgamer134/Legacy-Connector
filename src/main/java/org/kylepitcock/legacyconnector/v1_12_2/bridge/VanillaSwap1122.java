package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylepitcock.legacyconnector.core.degraded.LegacyCall;
import org.kylepitcock.legacyconnector.core.flatten.VanillaFlattening;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A mod's block or potion registered under a vanilla name ({@code minecraft:slime}, {@code minecraft:portal}, {@code minecraft:saturation}):
 * in Forge 1.12.2 it replaced the registry entry, so the block or effect the world held under that name ran the mod's code everywhere
 * (world generation, saved worlds, other mods). Here the vanilla modern block or effect stays (its states, loot, tags and recipes keep
 * working) and runs the mod's object: the hooks the mod's class declares are forwarded to it from the game's call sites
 * ({@code mixin/VanillaSwap*1122Mixin}), legacy lookups, state reads and the {@code Blocks}/{@code MobEffects} constants answer it.
 *
 * <p>A call the mod passes on to {@code super} reaches the shim's base default, which runs the vanilla behaviour of that call
 * ({@link #superToVanilla}). A replacement whose states the vanilla block cannot hold (other properties than the vanilla metadata maps to)
 * is not swapped: it keeps the alias of its own (a loss, logged).
 */
public final class VanillaSwap1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Blocks");

    private VanillaSwap1122() {}

    /** The swap of a vanilla modern block: the replacement and the hooks its own classes declare. */
    public static final class BlockSwap {
        final Block replacement;
        final Block original;
        final boolean collision, walk, fallen, landed, tick, randomTick, neighbor, added, broken, display;

        BlockSwap(Block original, Block replacement) {
            this.original = original;
            this.replacement = replacement;
            Class<?> c = replacement.getClass();
            Class<?> W = World.class, P = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, S = IBlockState.class,
                    E = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
            collision = declared(c, "onEntityCollision", W, P, S, E) || declared(c, "onEntityCollidedWithBlock", W, P, S, E);
            walk = declared(c, "onEntityWalk", W, P, E);
            fallen = declared(c, "onFallenUpon", W, P, E, float.class);
            landed = declared(c, "onLanded", W, E);
            tick = declared(c, "updateTick", W, P, S, Random.class);
            randomTick = tick || declared(c, "randomTick", W, P, S, Random.class);
            neighbor = declared(c, "neighborChanged", S, W, P, Block.class, P);
            added = declared(c, "onBlockAdded", W, P, S);
            broken = declared(c, "breakBlock", W, P, S);
            display = declared(c, "randomDisplayTick", S, W, P, Random.class);
        }

        public Block replacement() {
            return replacement;
        }
    }

    /** The swap of a vanilla modern effect: a modern effect object (never registered) that runs the replacement potion. */
    public static final class EffectSwap {
        final Potion replacement;
        final net.minecraft.world.effect.MobEffect runner;
        final boolean ticks, ready;

        EffectSwap(Potion replacement) {
            this.replacement = replacement;
            this.runner = org.kylepitcock.legacyconnector.v1_12_2.entity.Effects1122.runner(replacement);
            Class<?> L = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
            ticks = declared(replacement.getClass(), "performEffect", L, int.class);
            ready = declared(replacement.getClass(), "isReady", int.class, int.class);
        }
    }

    /** Whether the class or one of its superclasses below the shim declares the method (the mod's own code, not the shim's vanilla classes). */
    static boolean declared(Class<?> c, String name, Class<?>... params) {
        for (; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.") || c.getName().startsWith("legacyconnector_synth.")) return false;
            try {
                c.getDeclaredMethod(name, params);
                return true;
            } catch (NoSuchMethodException e) {
                // keep looking up
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ adopting

    /**
     * {@code replacement} was registered under the vanilla name of {@code original}: answers whether the vanilla modern block now runs it.
     * False when its states do not fit the vanilla block (the caller keeps the alias fallback).
     */
    public static boolean adoptBlock(Block original, Block replacement) {
        if (!(original.mcc$modern instanceof net.minecraft.world.level.block.Block modern) || modern instanceof org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            return false;
        }
        String why = misfit(replacement, modern);
        if (why != null) {
            LOG.warn("Registry override of {} by {}: {}; it keeps a block of its own instead (a loss: the world's {} does not run it)",
                    replacement.getRegistryName(), replacement.getClass().getName(), why, replacement.getRegistryName());
            return false;
        }
        var swap = new BlockSwap(original, replacement);
        store(modern, swap);
        replacement.mcc$modern = modern;
        int statics = constants(legacyconnector.v1_12_2.net.minecraft.init.Blocks.class, original, replacement);
        LOG.info("Registry override: {} ({}) now runs {} in place of the vanilla block (by {}; {} constant(s) answer it)", replacement.getRegistryName(),
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modern), replacement.getClass().getName(),
                legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), statics);
        return true;
    }

    /** Why the vanilla block cannot hold the replacement's states, or null when every metadata value it uses is a state of the vanilla block. */
    private static String misfit(Block replacement, net.minecraft.world.level.block.Block modern) {
        boolean tiles;
        try {
            tiles = replacement.hasTileEntity(replacement.getDefaultState());
        } catch (RuntimeException | LinkageError e) {
            tiles = false;
        }
        if (tiles && !(modern instanceof net.minecraft.world.level.block.EntityBlock)) return "it has tile entities and the vanilla block has none";
        var name = replacement.getRegistryName();
        int id = VanillaFlattening.blockId(name.getPath());
        for (int meta = 0; meta < 16; meta++) {
            IBlockState s;
            try {
                s = replacement.getStateFromMeta(meta);
                if (s == null || replacement.getMetaFromState(s) != meta) continue; // no state of its own at this value
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            if (meta == 0 && id < 0) continue; // one state: the vanilla block's default
            BlockState flat = id < 0 ? null : VanillaFlattening.state(id, meta);
            if (flat == null || flat.getBlock() != modern) return "its metadata " + meta + " is no state of the vanilla block";
        }
        return null;
    }

    /** A potion registered under a vanilla effect's name: answers whether the vanilla modern effect now runs it. */
    public static boolean adoptPotion(Potion original, Potion replacement) {
        var holder = original.mcc$modern();
        if (holder == null || holder.value() instanceof org.kylepitcock.legacyconnector.v1_12_2.entity.Effects1122.LegacyEffect) return false;
        var swap = new EffectSwap(replacement);
        store(holder.value(), swap);
        int statics = constants(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.class, original, replacement);
        LoggerFactory.getLogger("LegacyConnector/Potions").info("Registry override: {} now runs {} in place of the vanilla effect (by {}; {} constant(s) answer it)",
                replacement.getRegistryName(), replacement.getClass().getName(),
                legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), statics);
        return true;
    }

    /**
     * An item registered under a vanilla item's name: legacy lookups and {@code Items} constants answer it and its stacks are the vanilla
     * item's, but the vanilla modern item keeps its own behaviour (a loss, logged).
     */
    public static void adoptItem(legacyconnector.v1_12_2.net.minecraft.item.Item original, legacyconnector.v1_12_2.net.minecraft.item.Item replacement) {
        replacement.mcc$vanillaModern = original.mcc$vanillaModern;
        replacement.mcc$modern = original.mcc$modern;
        int statics = constants(legacyconnector.v1_12_2.net.minecraft.init.Items.class, original, replacement);
        LoggerFactory.getLogger("LegacyConnector/Items").warn("Registry override: {} now answers {} in legacy lookups ({} constant(s) answer it); the vanilla"
                + " item keeps its own behaviour (a loss: the mod's item code does not run in it)", replacement.getRegistryName(), replacement.getClass().getName(), statics);
    }

    /**
     * Forge refreshed the {@code @ObjectHolder("minecraft")} constants after an override: the constants holding the original (or another
     * stand-in of the same vanilla name) now hold the replacement.
     */
    private static int constants(Class<?> owner, Object original, Object replacement) {
        var name = ((legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry<?>) replacement).getRegistryName();
        int n = 0;
        for (var f : owner.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInstance(replacement)) continue;
            try {
                f.setAccessible(true);
                Object held = f.get(null);
                if (held == replacement) { // the mod set it itself
                    n++;
                    continue;
                }
                if (held != original && !(held instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry<?> e
                        && name != null && name.equals(e.getRegistryName()))) continue;
                org.kylepitcock.legacyconnector.core.StaticFields.set(f, replacement);
                n++;
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("Could not repoint {}.{}: {}", owner.getSimpleName(), f.getName(), e.toString());
            }
        }
        return n;
    }

    /** Swaps of objects without the mixin's field (the game's blocks and effects all have it; unit tests run without mixins). */
    private static final java.util.Map<Object, Object> UNMIXED = new java.util.concurrent.ConcurrentHashMap<>();

    private static void store(Object target, Object swap) {
        if (target instanceof SwapTarget1122 t) t.legacyconnector$setSwap1122(swap);
        else UNMIXED.put(target, swap);
    }

    private static Object stored(Object target) {
        return target instanceof SwapTarget1122 t ? t.legacyconnector$swap1122() : UNMIXED.isEmpty() ? null : UNMIXED.get(target);
    }

    /** Undoes a swap (tests). */
    static void forget(Object target) {
        if (target instanceof SwapTarget1122 t) t.legacyconnector$setSwap1122(null);
        if (target != null) UNMIXED.remove(target);
    }

    // ------------------------------------------------------------------ reads

    /** The legacy state of a swapped vanilla block's state: the replacement's state of the same metadata. */
    public static IBlockState read(BlockSwap swap, IBlockState vanilla) {
        if (vanilla == null) return swap.replacement.getDefaultState();
        try {
            return swap.replacement.getStateFromMeta(vanilla.getBlock().getMetaFromState(vanilla) & 15);
        } catch (RuntimeException | LinkageError e) {
            return swap.replacement.getDefaultState();
        }
    }

    /** The swap of a modern block, or null (one field read). */
    public static BlockSwap swapOf(net.minecraft.world.level.block.Block block) {
        return stored(block) instanceof BlockSwap s ? s : null;
    }

    // ------------------------------------------------------------------ super calls

    /** The vanilla call a forwarded call stands in for, while the replacement's code runs: its {@code super} call runs it. */
    private static final ThreadLocal<Object[]> SUPER = new ThreadLocal<>();

    /**
     * The shim's base default of a forwarded hook was reached (the mod's override called {@code super}): runs the vanilla behaviour of the
     * call being forwarded once, and answers true; false outside a forwarded call of this block.
     */
    public static boolean superToVanilla(Object legacy) {
        Object[] frame = SUPER.get();
        if (frame == null || frame[0] != legacy || frame[1] == null) return false;
        Runnable vanilla = (Runnable) frame[1];
        frame[1] = null;
        vanilla.run();
        return true;
    }

    interface LegacyCallBody {
        void run() throws Exception;
    }

    static void forward(String site, BlockSwap swap, Runnable vanilla, LegacyCallBody body) {
        Object[] outer = SUPER.get();
        SUPER.set(new Object[] {swap.replacement, vanilla});
        try {
            body.run();
        } catch (Exception | LinkageError e) {
            LegacyCall.failed(site, swap.replacement, e, null);
        } finally {
            SUPER.set(outer);
        }
    }

    private static World world(Level level) {
        return WorldBridge1122.wrap(level);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
    }

    private static legacyconnector.v1_12_2.net.minecraft.entity.Entity entity(Entity e) {
        return EntityBridge1122.wrap(e);
    }

    // ------------------------------------------------------------------ forwarded calls (answer whether the call was forwarded)

    public static boolean entityInside(BlockSwap s, BlockState state, Level level, BlockPos pos, Entity entity, Runnable vanilla) {
        if (!s.collision) return false;
        forward("entityInside", s, vanilla, () -> s.replacement.onEntityCollision(world(level), pos(pos), StatesBridge1122.toLegacy(state), entity(entity)));
        return true;
    }

    public static boolean stepOn(BlockSwap s, Level level, BlockPos pos, Entity entity, Runnable vanilla) {
        if (!s.walk) return false;
        forward("stepOn", s, vanilla, () -> s.replacement.onEntityWalk(world(level), pos(pos), entity(entity)));
        return true;
    }

    public static boolean fallOn(BlockSwap s, Level level, BlockPos pos, Entity entity, float distance, Runnable vanilla) {
        if (!s.fallen) return false;
        forward("fallOn", s, vanilla, () -> s.replacement.onFallenUpon(world(level), pos(pos), entity(entity), distance));
        return true;
    }

    public static boolean landed(BlockSwap s, Entity entity, Runnable vanilla) {
        if (!s.landed) return false;
        forward("updateEntityAfterFallOn", s, vanilla, () -> s.replacement.onLanded(world(entity.level()), entity(entity)));
        return true;
    }

    public static boolean tick(BlockSwap s, BlockState state, ServerLevel level, BlockPos pos, Runnable vanilla) {
        if (!s.tick) return false;
        forward("tick", s, vanilla, () -> {
            World w = world(level);
            s.replacement.updateTick(w, pos(pos), StatesBridge1122.toLegacy(state), w.rand);
        });
        return true;
    }

    public static boolean randomTick(BlockSwap s, BlockState state, ServerLevel level, BlockPos pos, Runnable vanilla) {
        if (!s.randomTick) return false;
        forward("randomTick", s, vanilla, () -> {
            World w = world(level);
            s.replacement.randomTick(w, pos(pos), StatesBridge1122.toLegacy(state), w.rand);
        });
        return true;
    }

    public static boolean neighborChanged(BlockSwap s, BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbor,
            BlockPos from, Runnable vanilla) {
        if (!s.neighbor) return false;
        forward("neighborChanged", s, vanilla, () -> s.replacement.neighborChanged(StatesBridge1122.toLegacy(state), world(level), pos(pos),
                StatesBridge1122.legacyBlock(neighbor.defaultBlockState()), pos(from)));
        return true;
    }

    public static boolean onPlace(BlockSwap s, BlockState state, Level level, BlockPos pos, BlockState old, Runnable vanilla) {
        if (!s.added || old.is(state.getBlock())) return false;
        forward("onPlace", s, vanilla, () -> s.replacement.onBlockAdded(world(level), pos(pos), StatesBridge1122.toLegacy(state)));
        return true;
    }

    public static boolean onRemove(BlockSwap s, BlockState state, Level level, BlockPos pos, BlockState next, Runnable vanilla) {
        if (!s.broken || next.is(state.getBlock())) return false;
        forward("onRemove", s, vanilla, () -> s.replacement.breakBlock(world(level), pos(pos), StatesBridge1122.toLegacy(state)));
        return true;
    }

    public static boolean animateTick(BlockSwap s, BlockState state, Level level, BlockPos pos, RandomSource random, Runnable vanilla) {
        if (!s.display) return false;
        forward("animateTick", s, vanilla, () -> s.replacement.randomDisplayTick(StatesBridge1122.toLegacy(state), world(level), pos(pos),
                new Random(random.nextLong())));
        return true;
    }

    // ------------------------------------------------------------------ effects

    /** The swap of a modern effect, or null. */
    public static EffectSwap effectSwapOf(net.minecraft.world.effect.MobEffect effect) {
        return stored(effect) instanceof EffectSwap s ? s : null;
    }

    /** A tick of a swapped vanilla effect: the replacement's performEffect (its runner), or null to keep the vanilla one. */
    public static Boolean applyEffectTick(EffectSwap s, net.minecraft.world.entity.LivingEntity entity, int amplifier) {
        return s.ticks ? s.runner.applyEffectTick(entity, amplifier) : null;
    }

    /** Whether a swapped vanilla effect ticks now: the replacement's isReady, or null to keep the vanilla answer. */
    public static Boolean shouldApply(EffectSwap s, int duration, int amplifier) {
        return s.ready ? s.runner.shouldApplyEffectTickThisTick(duration, amplifier) : null;
    }
}
