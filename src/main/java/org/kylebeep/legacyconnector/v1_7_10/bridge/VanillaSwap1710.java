package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A mod's block written over a vanilla one in the block registry (its name and id; an End overhaul's dragon egg, a fence that joins the mod's own
 * fences), or substituted for it with {@code GameRegistry.addSubstitutionAlias}: up to 1.7.10 the id table then answered the mod's block, so
 * every such block of the world ran the mod's code. Here the vanilla modern block stays (its states, loot, tags and recipes keep working) and
 * runs the mod's object: the hooks the mod's class declares are forwarded to it from the game's call sites ({@code mixin/VanillaSwap*Mixin}). The 1.12.2
 * counterpart is {@code VanillaSwap1122}.
 *
 * <p>A call the mod passes on to {@code super} ends in the shim's base default, which runs the vanilla behaviour of that call
 * ({@link #superToVanilla}). A replacement with a tile entity of its own class: the vanilla block holds that one ({@link org.kylebeep.legacyconnector.core.SwappedTiles});
 * a block that draws itself (its tile entity's renderer or a block handler) also has the bounds and collision boxes of the mod's.
 */
public final class VanillaSwap1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Blocks");

    private VanillaSwap1710() {}

    /** The replacement of one legacy block and the hooks its own classes declare. */
    public static final class BlockSwap {
        final Block replacement;
        final boolean collision, walk, fallen, tick, neighbor, added, broken, preDestroy, display, activated, clicked, placedBy, event, harvested, destroyed;
        final boolean harvest, dropChance, ownDrops, removed, resistance;
        /** The tile entity is the mod's own, and the vanilla block holds it. */
        final boolean tiles;
        /** The tile entity's renderer or a block handler draws the block, so its boxes are the mod's as well. */
        final boolean ownLook;

        BlockSwap(Block replacement) {
            this.replacement = replacement;
            Class<?> c = replacement.getClass(), W = World.class, I = int.class, F = float.class, P = EntityPlayer.class,
                    E = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
            collision = declared(c, "onEntityCollidedWithBlock", W, I, I, I, E);
            walk = declared(c, "onEntityWalking", W, I, I, I, E);
            fallen = declared(c, "onFallenUpon", W, I, I, I, E, F);
            tick = declared(c, "updateTick", W, I, I, I, Random.class);
            neighbor = declared(c, "onNeighborBlockChange", W, I, I, I, Block.class);
            added = declared(c, "onBlockAdded", W, I, I, I);
            broken = ownTile(replacement) ? answers(c, "breakBlock", W, I, I, I, Block.class, I) : declared(c, "breakBlock", W, I, I, I, Block.class, I);
            preDestroy = declared(c, "onBlockPreDestroy", W, I, I, I, I);
            display = declared(c, "randomDisplayTick", W, I, I, I, Random.class);
            tiles = ownTile(replacement);
            ownLook = tiles && ownLook(replacement);
            activated = tiles && answers(c, "onBlockActivated", W, I, I, I, P, I, F, F, F) || declared(c, "onBlockActivated", W, I, I, I, P, I, F, F, F);
            clicked = declared(c, "onBlockClicked", W, I, I, I, P);
            placedBy = declared(c, "onBlockPlacedBy", W, I, I, I, EntityLivingBase.class, ItemStack.class);
            event = declared(c, "onBlockEventReceived", W, I, I, I, I, I);
            harvested = declared(c, "onBlockHarvested", W, I, I, I, I, P);
            destroyed = declared(c, "onBlockDestroyedByPlayer", W, I, I, I, I);
            dropChance = declared(c, "dropBlockAsItemWithChance", W, I, I, I, I, F, I);
            harvest = dropChance || declared(c, "harvestBlock", W, P, I, I, I, I);
            removed = declared(c, "removedByPlayer", W, P, I, I, I) || declared(c, "removedByPlayer", W, P, I, I, I, boolean.class);
            resistance = LegacyBlockCore.ownResistance(replacement);
            ownDrops = ownDrops(c) || declared(c, "getDrops", W, I, I, I, I, I);
        }

        public Block replacement() {
            return replacement;
        }

        /** Whether the replacement asked for random ticks and has something to do in them. */
        public boolean ticksRandomly() {
            return tick && replacement.getTickRandomly();
        }
    }

    /** Whether the class or one of its superclasses below the shim declares the method (the mod's own code, not the shim's vanilla classes). */
    static boolean declared(Class<?> c, String name, Class<?>... params) {
        for (; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.") || c.getName().startsWith("legacyconnector_synth.")) return false;
            if (OwnMethods.declares(c, name, params)) return true;
        }
        return false;
    }

    /**
     * Whether the class or a superclass before the base {@code Block} has code for the hook, the shim's classes of the game's blocks included: what the game's
     * block does today for its own block entity (open it, drop what is in it) does nothing for the mod's.
     */
    static boolean answers(Class<?> c, String name, Class<?>... params) {
        for (; c != null && c != Block.class; c = c.getSuperclass()) if (OwnMethods.declares(c, name, params)) return true;
        return false;
    }

    /** Whether the mod's class says itself what or how much the block drops (the vanilla loot table does not answer for it then). */
    private static boolean ownDrops(Class<?> c) {
        Class<?> I = int.class, R = Random.class;
        return declared(c, "getItemDropped", I, R, I) || declared(c, "quantityDropped", R) || declared(c, "quantityDropped", I, I, R)
                || declared(c, "quantityDroppedWithBonus", I, R) || declared(c, "damageDropped", I);
    }

    private static final ClassValue<Boolean> OWN_DROPS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return ownDrops(type);
        }
    };

    /** The same of a block object: a mod's block that took a vanilla block's place and says its own drops. */
    public static boolean ownDrops(Block block) {
        return OWN_DROPS.get(block.getClass());
    }

    // ------------------------------------------------------------------ adopting

    /**
     * The block registry now answers {@code object} for a vanilla block whose identity it holds ({@link BlockBridge#adoptVanilla}): the world's blocks run
     * it from here on. A mod that only wrote the {@code Blocks} constant does not get here: the world kept vanilla's object then. Safe to repeat.
     */
    public static synchronized void adopt(Object object, Object original) {
        if (!(object instanceof Block replacement) || replacement.mcc$vanilla == null || shimClass(replacement)) return;
        Collection<net.minecraft.world.level.block.Block> moderns = BlockBridge.vanillaModerns(replacement);
        for (var modern : moderns) for (BlockSwap s : stored(modern)) if (s.replacement == replacement) return;
        String why = misfit(replacement, moderns);
        if (why != null) {
            LOG.warn("Registry replacement of {} by {}: {}; the world's block keeps vanilla's behaviour (a loss: the mod's block code does not run in it)",
                    replacement.mcc$vanilla.legacyName(), replacement.getClass().getName(), why);
            return;
        }
        BlockSwap swap = new BlockSwap(replacement);
        replacement.mcc$ownTiles = swap.tiles;
        for (var modern : moderns) {
            if (swap.tiles) {
                org.kylebeep.legacyconnector.core.SwappedTiles.set(modern, new Tiles(modern));
                TILE_BLOCKS.add(modern);
            }
            List<BlockSwap> all = new ArrayList<>();
            // a second replacement of the same vanilla block takes the first one's place; one modern block can stand for several legacy ones
            for (BlockSwap s : stored(modern)) {
                if (s.replacement != original && !s.replacement.mcc$vanilla.legacyName().equals(replacement.mcc$vanilla.legacyName())) all.add(s);
            }
            all.add(swap);
            store(modern, all.toArray(new BlockSwap[0]));
            if (!swap.tiles && (declared(replacement.getClass(), "hasComparatorInputOverride") || declared(replacement.getClass(), "getComparatorInputOverride", SIGNAL))) {
                org.kylebeep.legacyconnector.core.SwappedSignals.set(modern, new Signals(modern));
            }
        }
        var row = VanillaObjects1710.block(replacement.mcc$vanilla.legacyName());
        String numbers = "";
        if (row != null) {
            var own = new org.kylebeep.legacyconnector.core.SwappedNumbers(replacement.mcc$hardness(), replacement.mcc$resistance() / 5.0F, replacement.getLightValue());
            var vanilla = new org.kylebeep.legacyconnector.core.SwappedNumbers(row.hardness(), row.resistance() / 5.0F, row.light());
            for (var modern : moderns) numbers = own.write(vanilla, modern, state -> swapOf(modern, state) == swap);
        }
        LOG.info("Registry replacement: {} now runs {} in the world{}", replacement.mcc$vanilla.legacyName(), replacement.getClass().getName(),
                numbers.isEmpty() ? "" : ", with its" + numbers);
    }

    private static boolean shimClass(Block block) {
        return block.getClass().getName().startsWith("legacyconnector.");
    }

    private static final String SHIM_TILES = "legacyconnector.v1_7_10.net.minecraft.tileentity.";

    /**
     * Whether the vanilla block holds the replacement's own tile entity instead of its block entity. The game's holds the game's data only: it stands in for the
     * shim's own vanilla tile, never for a tile class of the mod's, nor for one that cannot be told before a world exists.
     */
    private static boolean ownTile(Block replacement) {
        try {
            if (!replacement.hasTileEntity(0)) return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        String tile;
        try {
            var made = replacement.createTileEntity(null, 0);
            tile = made == null ? null : made.getClass().getName();
        } catch (RuntimeException | LinkageError e) {
            tile = null;
        }
        return tile == null || !tile.startsWith(SHIM_TILES);
    }

    /** A render type the game never had: -1 (nothing but the tile entity's renderer) or a block handler's. */
    private static boolean ownLook(Block replacement) {
        try {
            int type = replacement.getRenderType();
            return type < 0 || type > 41;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static final java.util.Set<net.minecraft.world.level.block.Block> TILE_BLOCKS = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());

    /** The vanilla blocks that hold mods' own tile entities: the host's type must accept them. */
    static List<net.minecraft.world.level.block.Block> tileBlocks() {
        return List.copyOf(TILE_BLOCKS);
    }

    /** The replacements that draw themselves in the world's vanilla blocks, with the states each runs in (the client gives those the mod's look). */
    public static Map<Block, List<BlockState>> ownLooks() {
        var out = new java.util.LinkedHashMap<Block, List<BlockState>>();
        for (var modern : tileBlocks()) {
            for (BlockState state : modern.getStateDefinition().getPossibleStates()) {
                BlockSwap s = swapOf(modern, state);
                if (s != null && s.ownLook) out.computeIfAbsent(s.replacement, k -> new ArrayList<>()).add(state);
            }
        }
        return out;
    }

    private static final Class<?>[] SIGNAL = {World.class, int.class, int.class, int.class, int.class};

    /** What a comparator reads from a vanilla block that runs a mod's without a tile entity of its own; what the mod's class does not say stays vanilla's. */
    private record Signals(net.minecraft.world.level.block.Block modern) implements org.kylebeep.legacyconnector.core.SwappedSignals.Signal {
        @Override
        public boolean has(BlockState state, boolean game) {
            BlockSwap swap = swapOf(modern, state);
            if (swap == null || !declared(swap.replacement.getClass(), "hasComparatorInputOverride")) return game;
            try {
                return swap.replacement.hasComparatorInputOverride();
            } catch (RuntimeException | LinkageError e) {
                return LegacyCall.failed("hasComparatorInputOverride", swap.replacement, e, game);
            }
        }

        @Override
        public int value(BlockState state, Level level, BlockPos pos, int game) {
            BlockSwap swap = swapOf(modern, state);
            if (swap == null || !declared(swap.replacement.getClass(), "getComparatorInputOverride", SIGNAL)) return game;
            try {
                return swap.replacement.getComparatorInputOverride(world(level), pos.getX(), pos.getY(), pos.getZ(), 0);
            } catch (RuntimeException | LinkageError e) {
                return LegacyCall.failed("getComparatorInputOverride", swap.replacement, e, game);
            }
        }
    }

    /** What a vanilla block holds for the replacements in it that have tile entities of their own. */
    private record Tiles(net.minecraft.world.level.block.Block modern) implements org.kylebeep.legacyconnector.core.SwappedTiles.Maker {
        @Override
        public boolean holds(BlockState state) {
            BlockSwap s = swapOf(modern, state);
            return s != null && s.tiles;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity make(BlockPos pos, BlockState state) {
            try {
                if (!swapOf(modern, state).replacement.hasTileEntity(BlockBridge.legacyMeta(state))) return null;
            } catch (RuntimeException | LinkageError e) {
                // unknown: keep the host
            }
            return new org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity(pos, state);
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntityType<?> type() {
            return TileEntityBridge.type();
        }

        @Override
        public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> ticker() {
            return (level, pos, state, host) -> ((org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity) host).tick();
        }

        @Override
        public boolean comparator(BlockState state) {
            try {
                return swapOf(modern, state).replacement.hasComparatorInputOverride();
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        @Override
        public int comparator(BlockState state, Level level, BlockPos pos) {
            Block block = swapOf(modern, state).replacement;
            try {
                return block.getComparatorInputOverride(world(level), pos.getX(), pos.getY(), pos.getZ(), 0);
            } catch (RuntimeException | LinkageError e) {
                return LegacyCall.failed("getComparatorInputOverride", block, e, 0);
            }
        }

        @Override
        public net.minecraft.world.phys.shapes.VoxelShape shape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
            BlockSwap s = swapOf(modern, state);
            return s != null && s.ownLook ? SwappedShapes1710.outline(s.replacement, level, pos) : null;
        }

        @Override
        public net.minecraft.world.phys.shapes.VoxelShape collision(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
                net.minecraft.world.phys.shapes.CollisionContext context) {
            BlockSwap s = swapOf(modern, state);
            return s != null && s.ownLook ? SwappedShapes1710.collision(s.replacement, level, pos, context) : null;
        }
    }

    /** Why the vanilla block cannot run the replacement, or null. */
    static String misfit(Block replacement, Collection<net.minecraft.world.level.block.Block> moderns) {
        if (moderns.isEmpty()) return "no block of this version stands for it";
        boolean tiles;
        try {
            tiles = replacement.hasTileEntity(0);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (!tiles) return null;
        boolean own = ownTile(replacement);
        for (var modern : moderns) {
            if (!own && !(modern instanceof net.minecraft.world.level.block.EntityBlock)) return "it has the game's tile entity and the vanilla block has none today";
            if (!own) continue;
            var other = org.kylebeep.legacyconnector.core.SwappedTiles.in(modern);
            if (other != null && !(other instanceof Tiles)) return "another Minecraft version's mod has its tile entity in it";
            var type = TileEntityBridge.type();
            if (type != null && !type.isValid(modern.defaultBlockState())) return "it has tile entities of its own, and the game's list of blocks with tile entities is closed";
        }
        return null;
    }

    private static final BlockSwap[] NONE = {};
    /** Swaps of blocks without the mixin's field (the game's blocks all have it; unit tests run without mixins). */
    private static final Map<Object, BlockSwap[]> UNMIXED = new java.util.concurrent.ConcurrentHashMap<>();

    private static void store(net.minecraft.world.level.block.Block modern, BlockSwap[] swaps) {
        if (modern instanceof SwapTarget1710 t) t.legacyconnector$setSwaps1710(swaps);
        else if (swaps == null) UNMIXED.remove(modern);
        else UNMIXED.put(modern, swaps);
    }

    private static BlockSwap[] stored(net.minecraft.world.level.block.Block modern) {
        BlockSwap[] s = modern instanceof SwapTarget1710 t ? t.legacyconnector$swaps1710() : UNMIXED.isEmpty() ? null : UNMIXED.get(modern);
        return s == null ? NONE : s;
    }

    /** Undoes the swaps of a modern block (tests). */
    static void forget(net.minecraft.world.level.block.Block modern) {
        if (TILE_BLOCKS.remove(modern)) org.kylebeep.legacyconnector.core.SwappedTiles.set(modern, null);
        store(modern, null);
        org.kylebeep.legacyconnector.core.SwappedSignals.set(modern, null);
    }

    /** The swap a state runs, or null (one field read for nearly every block). */
    public static BlockSwap swapOf(net.minecraft.world.level.block.Block block, BlockState state) {
        BlockSwap[] all = stored(block);
        if (all.length == 0) return null;
        Block legacy = BlockBridge.rawLegacyBlock(state);
        for (BlockSwap s : all) if (s.replacement == legacy) return s;
        return null;
    }

    // ------------------------------------------------------------------ super calls

    /** A forwarded call: which hook of which block, and the vanilla call it stands in for. */
    static final class Frame {
        final Object legacy;
        final String hook;
        final Supplier<Object> vanilla;
        boolean ran;
        Object answer;

        Frame(Object legacy, String hook, Supplier<Object> vanilla) {
            this.legacy = legacy;
            this.hook = hook;
            this.vanilla = vanilla;
        }

        Object run() {
            ran = true;
            return answer = vanilla.get();
        }
    }

    private static final ThreadLocal<Frame> SUPER = new ThreadLocal<>();

    /**
     * The shim's base default of {@code hook} was reached: when the replacement's override of that hook, being run in the world's vanilla block, passed the call
     * on to {@code super}, runs the vanilla behaviour of the call (once) and answers true; false otherwise.
     */
    public static boolean superToVanilla(Object legacy, String hook) {
        Frame f = SUPER.get();
        if (f == null || f.ran || f.legacy != legacy || !f.hook.equals(hook)) return false;
        f.run();
        return true;
    }

    /** Whether the world runs that hook of the replacement and the vanilla behaviour has not run yet: {@link #superToVanilla} would run it. */
    public static boolean awaitsSuper(Object legacy, String hook) {
        Frame f = SUPER.get();
        return f != null && !f.ran && f.legacy == legacy && f.hook.equals(hook);
    }

    /** The same for a hook with an answer: vanilla's, or false outside a forwarded call. */
    public static boolean superAnswer(Object legacy, String hook) {
        return superToVanilla(legacy, hook) && Boolean.TRUE.equals(SUPER.get().answer);
    }

    interface Body {
        Object run() throws Exception;
    }

    /** Runs the mod's hook. One that throws is logged, and the vanilla behaviour takes its place. */
    static Frame forward(String hook, BlockSwap swap, Supplier<Object> vanilla, Body body) {
        Frame outer = SUPER.get(), frame = new Frame(swap.replacement, hook, vanilla);
        SUPER.set(frame);
        try {
            Object answer = body.run();
            frame.answer = answer;
        } catch (Exception | LinkageError e) {
            LegacyCall.failed(hook, swap.replacement, e, null);
            if (!frame.ran) frame.run();
        } finally {
            if (outer == null) SUPER.remove();
            else SUPER.set(outer);
        }
        return frame;
    }

    private static Supplier<Object> action(Runnable vanilla) {
        return () -> {
            vanilla.run();
            return null;
        };
    }

    private record Plain(Block legacy, String hook) {}

    /** The replacement whose next call of that hook from the game is vanilla's own: set around a call into the state that must not come back to the mod. */
    private static final ThreadLocal<Plain> PLAIN = new ThreadLocal<>();

    /** Runs {@code call}, a call into a state of {@code legacy} that is its {@code hook}, with that call's forwarding left out (what it causes elsewhere is forwarded). */
    public static void plain(Block legacy, String hook, Runnable call) {
        Plain outer = PLAIN.get();
        PLAIN.set(new Plain(legacy, hook));
        try {
            call.run();
        } finally {
            if (outer == null) PLAIN.remove();
            else PLAIN.set(outer);
        }
    }

    private static boolean isPlain(BlockSwap s, String hook) {
        Plain p = PLAIN.get();
        return p != null && p.legacy == s.replacement && p.hook.equals(hook);
    }

    private static boolean takePlain(BlockSwap s, String hook) {
        if (!isPlain(s, hook)) return false;
        PLAIN.remove();
        return true;
    }

    private static World world(net.minecraft.world.level.LevelAccessor level) {
        return World.mcc$wrap(level);
    }

    private static legacyconnector.v1_7_10.net.minecraft.entity.Entity entity(Entity e) {
        return EntityBridge.wrap(e);
    }

    private static EntityPlayer player(Player p) {
        return p == null ? null : (EntityPlayer) EntityBridge.wrap(p);
    }

    // ------------------------------------------------------------------ forwarded calls (answer whether the call was forwarded)

    public static boolean entityInside(BlockSwap s, Level level, BlockPos pos, Entity entity, Runnable vanilla) {
        if (!s.collision || takePlain(s, "onEntityCollidedWithBlock")) return false;
        forward("onEntityCollidedWithBlock", s, action(vanilla), () -> {
            s.replacement.onEntityCollidedWithBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), entity(entity));
            return null;
        });
        return true;
    }

    /** 1.7.10 called it once per step, not on every move. */
    public static boolean stepOn(BlockSwap s, Level level, BlockPos pos, Entity entity, Runnable vanilla) {
        if (!s.walk) return false;
        if (!org.kylebeep.legacyconnector.core.entity.Footsteps.stepped(entity)) return true;
        forward("onEntityWalking", s, action(vanilla), () -> {
            s.replacement.onEntityWalking(world(level), pos.getX(), pos.getY(), pos.getZ(), entity(entity));
            return null;
        });
        return true;
    }

    /** 1.7.10 hurt the faller itself, after the block's hook; today the block does it, so a hook that leaves {@code super} out must not save the faller. */
    public static boolean fallOn(BlockSwap s, Level level, BlockPos pos, Entity entity, float distance, Runnable vanilla) {
        if (!s.fallen) return false;
        Frame f = forward("onFallenUpon", s, action(vanilla), () -> {
            s.replacement.onFallenUpon(world(level), pos.getX(), pos.getY(), pos.getZ(), entity(entity), distance);
            return null;
        });
        if (!f.ran) entity.causeFallDamage(distance, 1.0F, entity.damageSources().fall());
        return true;
    }

    /** 1.7.10 had one update for scheduled and random ticks. */
    public static boolean tick(BlockSwap s, ServerLevel level, BlockPos pos, Runnable vanilla) {
        if (!s.tick || takePlain(s, "updateTick")) return false;
        forward("updateTick", s, action(vanilla), () -> {
            World w = world(level);
            s.replacement.updateTick(w, pos.getX(), pos.getY(), pos.getZ(), w.rand);
            return null;
        });
        return true;
    }

    public static boolean neighborChanged(BlockSwap s, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbor, Runnable vanilla) {
        if (!s.neighbor || takePlain(s, "onNeighborBlockChange")) return false;
        forward("onNeighborBlockChange", s, action(vanilla), () -> {
            s.replacement.onNeighborBlockChange(world(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyBlock(neighbor.defaultBlockState()));
            return null;
        });
        return true;
    }

    /**
     * Whether {@code other} is the same legacy block with another metadata: no new block to 1.7.10's {@code setBlockMetadata}. (Its {@code setBlock} with the
     * same block and another metadata did call the hooks; a modern block change does not tell the two apart.)
     */
    private static boolean same(BlockSwap s, BlockState other) {
        return !other.isAir() && BlockBridge.rawLegacyBlock(other) == s.replacement;
    }

    /** Positions whose onBlockAdded already ran in a placement of this tick, whose replayed call is left out. */
    private static final Map<Long, Long> ADDED = new java.util.concurrent.ConcurrentHashMap<>();

    private static long key(Level level, BlockPos pos) {
        return pos.asLong() ^ ((long) System.identityHashCode(level) << 40);
    }

    /**
     * 1.7.10 ran {@code onBlockAdded} inside {@code setBlock}, so before {@code onBlockPlacedBy}. A player's placement is captured here, and the game calls onPlace
     * after the whole use: a block that takes a default direction in onBlockAdded would undo the player's. It runs now; its replay is left out for a
     * block with a tile entity, as in Forge.
     */
    public static void addedFirst(BlockSwap s, Level level, BlockPos pos, BlockState state) {
        if (!s.added || !s.placedBy || level.isClientSide || !level.captureBlockSnapshots) return;
        BlockState old = null;
        for (var snapshot : level.capturedBlockSnapshots) if (snapshot.getPos().equals(pos)) old = snapshot.getState();
        if (old == null || same(s, old)) return;
        state.onPlace(level, pos, old, false);
        ADDED.put(key(level, pos), level.getGameTime());
    }

    private static boolean addedAlready(Level level, BlockPos pos) {
        if (ADDED.isEmpty()) return false;
        Long when = ADDED.remove(key(level, pos));
        return when != null && when == level.getGameTime(); // an older one is of a placement that was cancelled
    }

    public static boolean onPlace(BlockSwap s, Level level, BlockPos pos, BlockState old, Runnable vanilla) {
        // Forge's replay (ForgeHooks.onPlaceItemIntoWorld) left out only the blocks with a tile entity: the others heard it a second time
        if (s.added && addedAlready(level, pos) && s.replacement.hasTileEntity(world(level).getBlockMetadata(pos.getX(), pos.getY(), pos.getZ()))) return true;
        if (!s.added || same(s, old)) return false;
        forward("onBlockAdded", s, action(vanilla), () -> {
            s.replacement.onBlockAdded(world(level), pos.getX(), pos.getY(), pos.getZ());
            return null;
        });
        return true;
    }

    public static boolean onRemove(BlockSwap s, BlockState state, Level level, BlockPos pos, BlockState next, Runnable vanilla) {
        if (!s.broken && !s.preDestroy || same(s, next)) return false;
        int meta = BlockBridge.legacyMeta(state);
        if (s.preDestroy) {
            forward("onBlockPreDestroy", s, () -> null, () -> {
                s.replacement.onBlockPreDestroy(world(level), pos.getX(), pos.getY(), pos.getZ(), meta);
                return null;
            });
        }
        if (!s.broken) return false;
        Frame f = forward("breakBlock", s, action(vanilla), () -> {
            s.replacement.breakBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), s.replacement, meta);
            return null;
        });
        // the game's own part of the call: a block entity never outlives its block
        if ((!f.ran || s.tiles) && state.hasBlockEntity() && !next.is(state.getBlock())) level.removeBlockEntity(pos);
        return true;
    }

    public static boolean animateTick(BlockSwap s, Level level, BlockPos pos, RandomSource random, Runnable vanilla) {
        if (!s.display) return false;
        forward("randomDisplayTick", s, action(vanilla), () -> {
            s.replacement.randomDisplayTick(world(level), pos.getX(), pos.getY(), pos.getZ(), new Random(random.nextLong()));
            return null;
        });
        return true;
    }

    public static boolean attack(BlockSwap s, Level level, BlockPos pos, Player player, Runnable vanilla) {
        if (!s.clicked || takePlain(s, "onBlockClicked")) return false;
        forward("onBlockClicked", s, action(vanilla), () -> {
            s.replacement.onBlockClicked(world(level), pos.getX(), pos.getY(), pos.getZ(), player(player));
            return null;
        });
        return true;
    }

    public static boolean placedBy(BlockSwap s, Level level, BlockPos pos, LivingEntity placer, net.minecraft.world.item.ItemStack stack, Runnable vanilla) {
        if (!s.placedBy) {
            if (!s.tiles || !answers(s.replacement.getClass(), "onBlockPlacedBy", World.class, int.class, int.class, int.class, EntityLivingBase.class, ItemStack.class)) return false;
            // the game's block places as ever, and the old one tells its tile entity (its name)
            vanilla.run();
            forward("placed", s, () -> null, () -> {
                s.replacement.onBlockPlacedBy(world(level), pos.getX(), pos.getY(), pos.getZ(), placer == null ? null : (EntityLivingBase) EntityBridge.wrap(placer),
                        ItemStack.mcc$wrap(stack));
                return null;
            });
            return true;
        }
        forward("onBlockPlacedBy", s, action(vanilla), () -> {
            s.replacement.onBlockPlacedBy(world(level), pos.getX(), pos.getY(), pos.getZ(), placer == null ? null : (EntityLivingBase) EntityBridge.wrap(placer),
                    ItemStack.mcc$wrap(stack));
            return null;
        });
        return true;
    }

    /** The answer of the replacement's block event, or null to ask vanilla's block. */
    public static Boolean triggerEvent(BlockSwap s, Level level, BlockPos pos, int id, int param, Supplier<Object> vanilla) {
        if (!s.event || takePlain(s, "onBlockEventReceived")) return null;
        return Boolean.TRUE.equals(forward("onBlockEventReceived", s, vanilla,
                () -> s.replacement.onBlockEventReceived(world(level), pos.getX(), pos.getY(), pos.getZ(), id, param)).answer);
    }

    /**
     * A right click, or null when the replacement has no say in it. Its one hook covers both modern ones, so its {@code super} call runs both: the
     * click with the held item, and without one where that one leaves it to the block.
     */
    public static ItemInteractionResult useItemOn(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
            Supplier<ItemInteractionResult> vanilla) {
        if (!s.activated || isPlain(s, "onBlockActivated")) return null; // the click without an item that may follow is still part of it
        if (hand != InteractionHand.MAIN_HAND) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION; // 1.7.10 had no off hand
        ItemInteractionResult[] of = {null};
        boolean used = activate(s, level, pos, player, hit, () -> {
            of[0] = vanilla.get();
            if (of[0] == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
                plain(s.replacement, "onBlockActivated", () -> of[0] = state.useWithoutItem(level, player, hit).consumesAction() ? ItemInteractionResult.sidedSuccess(level.isClientSide) : of[0]);
            }
            return of[0].consumesAction();
        });
        if (!used) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return of[0] != null && of[0].consumesAction() ? of[0] : ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A right click asked for without an item (code of other mods; the game's own click went through {@link #useItemOn}), or null as there. */
    public static InteractionResult useWithoutItem(BlockSwap s, Level level, BlockPos pos, Player player, BlockHitResult hit, Supplier<InteractionResult> vanilla) {
        if (!s.activated || takePlain(s, "onBlockActivated")) return null;
        return activate(s, level, pos, player, hit, () -> vanilla.get().consumesAction()) ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    private static boolean activate(BlockSwap s, Level level, BlockPos pos, Player player, BlockHitResult hit, Supplier<Object> vanilla) {
        return Boolean.TRUE.equals(forward("onBlockActivated", s, vanilla, () -> LegacyBlockCore.click(s.replacement, level, pos, player, hit)).answer);
    }

    // ------------------------------------------------------------------ breaking and drops

    /** A player is about to break the block; the game's own part (particles, game event) always runs too. */
    public static void harvested(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player) {
        if (!s.harvested) return;
        forward("onBlockHarvested", s, () -> null, () -> {
            s.replacement.onBlockHarvested(world(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyMeta(state), player(player));
            return null;
        });
    }

    /** A player broke the block. */
    public static void destroyed(BlockSwap s, BlockState state, net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        if (!s.destroyed) return;
        forward("onBlockDestroyedByPlayer", s, () -> null, () -> {
            s.replacement.onBlockDestroyedByPlayer(world(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyMeta(state));
            return null;
        });
    }

    /** The player's break takes the block away: the replacement's answer whether it did, or null to let the game do it. */
    public static Boolean removed(BlockSwap s, Level level, BlockPos pos, Player player, boolean willHarvest, Supplier<Object> vanilla) {
        if (!s.removed) return null;
        return Boolean.TRUE.equals(forward("removedByPlayer", s, vanilla,
                () -> s.replacement.removedByPlayer(world(level), player(player), pos.getX(), pos.getY(), pos.getZ(), willHarvest)).answer);
    }

    /** How well the block resists the explosion as the replacement says, or null for the vanilla block's value. */
    public static Float resistance(BlockSwap s, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!s.resistance || !(level instanceof Level l)) return null;
        try {
            return LegacyBlockCore.resistance(s.replacement, l, pos, explosion);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getExplosionResistance", s.replacement, e, null);
            return null;
        }
    }

    /** A player harvests the block: whether the replacement did it (its own {@code harvestBlock}, or its own way of dropping under the base one). */
    public static boolean harvest(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player) {
        if (!s.harvest || !(level instanceof ServerLevel)) return false;
        try {
            s.replacement.harvestBlock(world(level), player(player), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyMeta(state));
            return true;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("harvestBlock", s.replacement, e, null);
            return false;
        }
    }

    /** The game drops the block where no player harvests it (a piston, lost support): whether the replacement did it its own way. */
    public static boolean dropped(BlockState state, net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        BlockSwap s = swapOf(state.getBlock(), state);
        if (s == null || !s.dropChance || !(level instanceof ServerLevel)) return false;
        try {
            s.replacement.dropBlockAsItemWithChance(world(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyMeta(state), 1.0F, 0);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("dropBlockAsItemWithChance", s.replacement, e, null);
            return false;
        }
    }

    /** What the block drops as the replacement says, or null to ask the vanilla loot table. */
    public static List<net.minecraft.world.item.ItemStack> drops(BlockSwap s, BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        float blast = EXPLODING.get() == null ? 0.0F : EXPLODING.get();
        if (blast > 0.0F && (s.dropChance || s.ownDrops) && DROPS.get() != s.replacement) {
            var at = BlockPos.containing(params.getParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN));
            EXPLODING.remove();
            try {
                s.replacement.dropBlockAsItemWithChance(world(params.getLevel()), at.getX(), at.getY(), at.getZ(), BlockBridge.legacyMeta(state), 1.0F / blast, 0);
                return List.of();
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("dropBlockAsItemWithChance", s.replacement, e, null);
                return null;
            } finally {
                EXPLODING.set(blast);
            }
        }
        if (!s.ownDrops || DROPS.get() == s.replacement) return null;
        Block outer = DROPS.get();
        DROPS.set(s.replacement);
        try {
            List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
            for (ItemStack stack : LegacyBlockCore.legacyDrops(s.replacement, params, BlockBridge.legacyMeta(state))) {
                if (stack != null && stack.mcc$count() > 0) out.add(stack.mcc$modern());
            }
            return out;
        } finally {
            if (outer == null) DROPS.remove();
            else DROPS.set(outer);
        }
    }

    /** The size of the explosion that is asking a replacement for its drops: 1.7.10's called {@code dropBlockAsItemWithChance} with the chance 1 / size. */
    private static final ThreadLocal<Float> EXPLODING = new ThreadLocal<>();

    public static void explode(float size, Runnable vanilla) {
        Float outer = EXPLODING.get();
        EXPLODING.set(size);
        try {
            vanilla.run();
        } finally {
            if (outer == null) EXPLODING.remove();
            else EXPLODING.set(outer);
        }
    }

    /** The replacement being asked for its drops: its {@code super.getDrops} asks the vanilla loot table, which must answer itself. */
    private static final ThreadLocal<Block> DROPS = new ThreadLocal<>();
}
