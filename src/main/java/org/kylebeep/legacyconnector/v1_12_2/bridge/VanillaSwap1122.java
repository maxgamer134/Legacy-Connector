package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Random;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.world.World;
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
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.util.Declared;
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
        public final Block replacement;
        /** The mod declares {@code onBlockAdded}. */
        public final boolean added;
        final Block original;
        final boolean collision, walk, fallen, landed, tick, randomTick, neighbor, broken, display;
        /** The replacement's tile entity is the mod's own, and the vanilla block holds it ({@link org.kylebeep.legacyconnector.core.SwappedTiles}). */
        final boolean tiles;
        /** The states of the modern block that were the replaced one (the lit furnace was a block of its own), or null for all of them. */
        final java.util.Set<BlockState> states;
        final boolean activated, clicked, placedBy, event, harvested, destroyed, removed, harvest, dropChance, ownDrops, resistance;

        BlockSwap(Block original, Block replacement) {
            this(original, replacement, false, null);
        }

        BlockSwap(Block original, Block replacement, boolean tiles, java.util.Set<BlockState> states) {
            this.original = original;
            this.tiles = tiles;
            this.states = states;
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
            broken = tiles ? answers(c, "breakBlock", W, P, S) : declared(c, "breakBlock", W, P, S);
            display = declared(c, "randomDisplayTick", S, W, P, Random.class);
            Class<?> F = float.class, I = int.class;
            activated = tiles && answers(c, "onBlockActivated", W, P, S, EntityPlayer.class, EnumHand.class, EnumFacing.class, F, F, F) || declared(c, "onBlockActivated", W, P, S, EntityPlayer.class, EnumHand.class, EnumFacing.class, F, F, F);
            clicked = declared(c, "onBlockClicked", W, P, EntityPlayer.class);
            placedBy = declared(c, "onBlockPlacedBy", W, P, S, EntityLivingBase.class, ItemStack.class);
            event = declared(c, "eventReceived", S, W, P, I, I);
            harvested = declared(c, "onBlockHarvested", W, P, S, EntityPlayer.class);
            destroyed = declared(c, "onPlayerDestroy", W, P, S) || declared(c, "onBlockDestroyedByPlayer", W, P, S);
            removed = declared(c, "removedByPlayer", S, W, P, EntityPlayer.class, boolean.class);
            harvest = declared(c, "harvestBlock", W, EntityPlayer.class, P, S, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.class, ItemStack.class);
            dropChance = declared(c, "dropBlockAsItemWithChance", W, P, S, F, I);
            ownDrops = OWN_DROPS.get(c);
            resistance = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.ownResistance(replacement);
        }

        public Block replacement() {
            return replacement;
        }

        boolean runs(BlockState state) {
            return states == null || states.contains(state);
        }

        /** Whether the world ticks it at random: a block that says so, with code of its own for it. Vanilla's may do so no more (a torch did in 1.12.2). */
        public boolean ticksRandomly() {
            return randomTick && replacement.getTickRandomly();
        }
    }

    /**
     * Whether the class or a superclass before the base {@code Block} has code for the hook, the shim's classes of the game's blocks included: what the game's
     * block does today for its own block entity (open it, drop what is in it) does nothing for the mod's.
     */
    static boolean answers(Class<?> c, String name, Class<?>... params) {
        for (; c != null && c != Block.class; c = c.getSuperclass()) if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, name, params)) return true;
        return false;
    }

    /** The swap of a vanilla modern effect: a modern effect object (never registered) that runs the replacement potion. */
    public static final class EffectSwap {
        final Potion replacement;
        final net.minecraft.world.effect.MobEffect runner;
        final boolean ticks, ready;

        EffectSwap(Potion replacement) {
            this.replacement = replacement;
            this.runner = org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.runner(replacement);
            Class<?> L = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
            ticks = declared(replacement.getClass(), "performEffect", L, int.class);
            ready = declared(replacement.getClass(), "isReady", int.class, int.class);
        }
    }

    /** Whether the class or one of its superclasses below the shim declares the method (the mod's own code, not the shim's vanilla classes). */
    static boolean declared(Class<?> c, String name, Class<?>... params) {
        for (; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.") || c.getName().startsWith("legacyconnector_synth.")) return false;
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, name, params)) return true;
        }
        return false;
    }

    /** Whether a block's class says itself what or how much it drops (the vanilla loot table does not answer for it then). */
    private static final ClassValue<Boolean> OWN_DROPS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            Class<?> S = IBlockState.class, I = int.class, R = Random.class, P = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class,
                    A = legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class;
            return declared(c, "getItemDropped", S, R, I) || declared(c, "quantityDropped", R) || declared(c, "quantityDropped", S, I, R)
                    || declared(c, "quantityDroppedWithBonus", I, R) || declared(c, "damageDropped", S) || declared(c, "getDrops", A, P, S, I)
                    || declared(c, "getDrops", legacyconnector.v1_12_2.net.minecraft.util.NonNullList.class, A, P, S, I);
        }
    };

    public static boolean ownDrops(Block block) {
        return OWN_DROPS.get(block.getClass());
    }

    // ------------------------------------------------------------------ adopting

    /**
     * {@code replacement} was registered under the vanilla name of {@code original}: answers whether the vanilla modern block now runs it.
     * False when its states do not fit the vanilla block (the caller keeps the alias fallback).
     */
    public static boolean adoptBlock(Block original, Block replacement) {
        if (!(original.mcc$modern instanceof net.minecraft.world.level.block.Block modern) || modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            return false;
        }
        var moderns = new java.util.LinkedHashSet<net.minecraft.world.level.block.Block>();
        String why = misfit(replacement, modern, moderns);
        if (why != null && modern == net.minecraft.world.level.block.Blocks.FLOWER_POT && replacement instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFlowerPot) {
            org.kylebeep.legacyconnector.core.HandedPot.set(() -> StatesBridge1122.toModern(replacement.getDefaultState()));
            if (ownSignal(replacement)) org.kylebeep.legacyconnector.core.SwappedSignals.setPots(new Signals(state -> replacement, true));
            LOG.info("Registry override of {} by {}: a plant the game's pot does not take goes into the mod's, a block of its own", replacement.getRegistryName(),
                    replacement.getClass().getName());
            return false;
        }
        if (why != null) {
            LOG.warn("Registry override of {} by {}: {}; it keeps a block of its own instead (a loss: the world's {} does not run it)",
                    replacement.getRegistryName(), replacement.getClass().getName(), why, replacement.getRegistryName());
            return false;
        }
        var swap = new BlockSwap(original, replacement, ownTile(replacement), states(replacement, moderns));
        for (var each : moderns) {
            add(each, swap);
            if (!swap.tiles && ownSignal(replacement)) org.kylebeep.legacyconnector.core.SwappedSignals.set(each, new Signals(state -> {
                BlockSwap runs = swapOf(each, state);
                return runs == null ? null : runs.replacement;
            }, false));
        }
        if (swap.tiles) org.kylebeep.legacyconnector.core.SwappedTiles.set(modern, new Tiles(modern));
        replacement.mcc$modern = modern;
        String numbers = "";
        for (var each : moderns) numbers = numbers(replacement).write(numbers(original), each, swap::runs);
        if (!numbers.isEmpty()) LOG.info("Its constructor's values go into the vanilla block:{}", numbers);
        int statics = constants(legacyconnector.v1_12_2.net.minecraft.init.Blocks.class, original, replacement);
        String mod = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
        LOG.info("Registry override: {} ({}) now runs {} in place of the vanilla block (by {}; {} constant(s) answer it)", replacement.getRegistryName(),
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modern), replacement.getClass().getName(), mod, statics);
        formerly(mod, replacement.getRegistryName().getPath(), modern);
        return true;
    }

    private static final Class<?>[] HAS_SIGNAL = {IBlockState.class},
            SIGNAL = {IBlockState.class, World.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class};

    /** Whether the mod's own code says what a comparator reads from the block. */
    private static boolean ownSignal(Block block) {
        return declared(block.getClass(), "hasComparatorInputOverride", HAS_SIGNAL) || declared(block.getClass(), "getComparatorInputOverride", SIGNAL);
    }

    /**
     * What a comparator reads from a vanilla block that runs a mod's without a tile entity of its own; what the mod's class does not say stays vanilla's.
     * {@code pot}: the game's pots, which only answer like the mod's pot with the same plant (it reads the plant from the tile entity the world shows there).
     */
    private record Signals(java.util.function.Function<BlockState, Block> mods, boolean pot) implements org.kylebeep.legacyconnector.core.SwappedSignals.Signal {
        private IBlockState state(Block block, BlockState state) {
            return pot ? block.getDefaultState() : StatesBridge1122.toLegacy(state);
        }

        @Override
        public boolean has(BlockState state, boolean game) {
            Block block = mods.apply(state);
            if (block == null || !declared(block.getClass(), "hasComparatorInputOverride", HAS_SIGNAL)) return game;
            try {
                return block.hasComparatorInputOverride(state(block, state));
            } catch (RuntimeException | LinkageError e) {
                return LegacyCall.failed("hasComparatorInputOverride", block, e, game);
            }
        }

        @Override
        public int value(BlockState state, Level level, BlockPos pos, int game) {
            Block block = mods.apply(state);
            if (block == null || !declared(block.getClass(), "getComparatorInputOverride", SIGNAL)) return game;
            try {
                return block.getComparatorInputOverride(state(block, state), world(level), pos(pos));
            } catch (RuntimeException | LinkageError e) {
                return LegacyCall.failed("getComparatorInputOverride", block, e, game);
            }
        }
    }

    private record Former(net.minecraft.resources.ResourceLocation name, net.minecraft.world.level.block.Block modern) {}

    private static final java.util.List<Former> FORMER = new java.util.ArrayList<>();

    /** Before a block could be swapped, the mod's had an id of its own ({@code Registries1122}), and its item had that id too: worlds saved with them. */
    static synchronized void formerly(String mod, String path, net.minecraft.world.level.block.Block modern) {
        if (mod == null || mod.equals("minecraft")) return;
        FORMER.add(new Former(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(mod, path), modern));
    }

    /** When everything is registered, so that a mod's other block or item of that name keeps it. */
    public static synchronized void formerNames() {
        for (Former f : FORMER) {
            int id = VanillaFlattening.blockId(f.name.getPath());
            java.util.function.IntFunction<BlockState> states = meta -> {
                BlockState state = id < 0 ? null : VanillaFlattening.state(id, meta);
                return state == null || state.isAir() ? f.modern.defaultBlockState() : state;
            };
            var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(f.name)) continue;
            org.kylebeep.legacyconnector.core.SwappedNames.add(f.name, states);
            var item = states.apply(0).getBlock().asItem();
            if (item == net.minecraft.world.item.Items.AIR || items.containsKey(f.name) || !items.resolve(f.name).equals(f.name)) continue;
            items.addAlias(f.name, items.getKey(item));
        }
        FORMER.clear();
    }

    private static org.kylebeep.legacyconnector.core.SwappedNumbers numbers(Block block) {
        return new org.kylebeep.legacyconnector.core.SwappedNumbers(block.mcc$hardness(), block.mcc$resistance() / 5.0F, block.mcc$light());
    }

    private static final String SHIM_TILES = "legacyconnector.v1_12_2.net.minecraft.tileentity.";

    /** The class of the tile entity the replacement makes for its default state, or null when it cannot make one without a world. */
    private static String tileClass(Block replacement) {
        try {
            var tile = replacement.createTileEntity(null, replacement.getDefaultState());
            return tile == null ? null : tile.getClass().getName();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Whether the vanilla block holds the replacement's own tile entity instead of its block entity. The vanilla block entity holds vanilla's data only: it stands
     * in for the shim's own vanilla tile (a mod comparator that makes TileEntityComparator), never for a tile class of the mod's, whose fields and code
     * would be lost (a coloured comparator's colour), nor for one that cannot be told before a world exists.
     */
    private static boolean ownTile(Block replacement) {
        try {
            if (!replacement.hasTileEntity(replacement.getDefaultState())) return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        String tile = tileClass(replacement);
        return tile == null || !tile.startsWith(SHIM_TILES);
    }

    /** The states of the modern blocks that were the replacement's legacy block, or null when all of them were. */
    private static java.util.Set<BlockState> states(Block replacement, java.util.Collection<net.minecraft.world.level.block.Block> moderns) {
        var mine = new java.util.HashSet<BlockState>();
        boolean all = true;
        for (var modern : moderns) {
            var of = states(replacement, modern);
            if (of == null) mine.addAll(modern.getStateDefinition().getPossibleStates());
            else {
                mine.addAll(of);
                all = false;
            }
        }
        return all ? null : java.util.Set.copyOf(mine);
    }

    private static java.util.Set<BlockState> states(Block replacement, net.minecraft.world.level.block.Block modern) {
        String name = replacement.getRegistryName().toString();
        var mine = new java.util.HashSet<BlockState>();
        boolean all = true;
        for (BlockState state : modern.getStateDefinition().getPossibleStates()) {
            int key = VanillaFlattening.settledKey(VanillaFlattening.nearestLegacyKey(state));
            String legacy = key < 0 ? null : VanillaFlattening.legacyName(key >> 4);
            if (legacy == null || legacy.equals(name)) mine.add(state);
            else all = false;
        }
        return all || mine.isEmpty() ? null : java.util.Set.copyOf(mine);
    }

    /** What a vanilla block holds for the replacements in it that have tile entities of their own. */
    private record Tiles(net.minecraft.world.level.block.Block modern) implements org.kylebeep.legacyconnector.core.SwappedTiles.Maker {
        @Override
        public boolean holds(BlockState state) {
            var swap = swapOf(modern, state);
            return swap != null && swap.tiles;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity make(BlockPos pos, BlockState state) {
            var swap = swapOf(modern, state);
            var placing = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.mcc$placingOf(swap.replacement);
            try {
                if (!swap.replacement.hasTileEntity(placing != null ? placing : StatesBridge1122.toLegacy(state))) return null;
            } catch (RuntimeException | LinkageError e) {
                // unknown: keep the host
            }
            var host = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity(pos, state);
            host.mcc$adoptPlacing();
            return host;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntityType<?> type() {
            return TileEntityBridge1122.type();
        }

        @Override
        public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> ticker() {
            return (level, pos, state, host) -> ((org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity) host).tick();
        }

        @Override
        public boolean comparator(BlockState state) {
            try {
                return swapOf(modern, state).replacement.hasComparatorInputOverride(StatesBridge1122.toLegacy(state));
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        @Override
        public int comparator(BlockState state, Level level, BlockPos pos) {
            var swap = swapOf(modern, state);
            try {
                return swap.replacement.getComparatorInputOverride(StatesBridge1122.toLegacy(state), world(level), pos(pos));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getComparatorInputOverride", swap.replacement, e, null);
                return 0;
            }
        }
    }

    private static final java.util.Set<net.minecraft.world.level.block.Block> TILE_BLOCKS = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());

    /** The vanilla blocks that hold mods' own tile entities: the host's type must accept them. */
    static java.util.List<net.minecraft.world.level.block.Block> tileBlocks() {
        return java.util.List.copyOf(TILE_BLOCKS);
    }

    /**
     * Why the vanilla block cannot hold the replacement's states, or null when every metadata value it uses is a state of the vanilla block, or of one of the
     * blocks it is today (a torch on a wall is a block of its own, as is each colour of wool): {@code moderns} gets them all.
     */
    static String misfit(Block replacement, net.minecraft.world.level.block.Block modern, java.util.Set<net.minecraft.world.level.block.Block> moderns) {
        moderns.add(modern);
        boolean tiles;
        try {
            tiles = replacement.hasTileEntity(replacement.getDefaultState());
        } catch (RuntimeException | LinkageError e) {
            tiles = false;
        }
        if (tiles && !(modern instanceof net.minecraft.world.level.block.EntityBlock)) return "it has tile entities and the vanilla block has none";
        if (tiles && ownTile(replacement)) {
            var other = org.kylebeep.legacyconnector.core.SwappedTiles.in(modern);
            if (other != null && !(other instanceof Tiles)) return "another Minecraft version's mod has its tile entity in it";
            var type = TileEntityBridge1122.type();
            if (type != null && !type.isValid(modern.defaultBlockState())) return "it has tile entities of its own, and the game's list of blocks with tile entities is closed";
        }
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
            // what a tile entity holds besides the metadata (a plant, a colour, a face) is today a block of its own: one legacy state, several blocks
            boolean split = !tiles && modern != net.minecraft.world.level.block.Blocks.FLOWER_POT;
            if (flat == null || flat.isAir() || flat.getBlock() != modern && !split) return "its metadata " + meta + " is no state of the vanilla block";
            moderns.add(flat.getBlock());
        }
        return null;
    }

    /** A potion registered under a vanilla effect's name: answers whether the vanilla modern effect now runs it. */
    public static boolean adoptPotion(Potion original, Potion replacement) {
        var holder = original.mcc$modern();
        if (holder == null || holder.value() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.LegacyEffect) return false;
        var swap = new EffectSwap(replacement);
        store(holder.value(), swap);
        int statics = constants(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.class, original, replacement);
        LoggerFactory.getLogger("LegacyConnector/Potions").info("Registry override: {} now runs {} in place of the vanilla effect (by {}; {} constant(s) answer it)",
                replacement.getRegistryName(), replacement.getClass().getName(),
                legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), statics);
        return true;
    }

    /** A potion type registered under a vanilla one's name: the game's potion of that name gives its effects from now on, and the constant answers it. */
    public static void adoptPotionType(legacyconnector.v1_12_2.net.minecraft.potion.PotionType original, legacyconnector.v1_12_2.net.minecraft.potion.PotionType replacement) {
        org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.register(replacement);
        int statics = constants(legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.class, original, replacement);
        LoggerFactory.getLogger("LegacyConnector/Potions").info("Registry override: {} now has the effects of {}'s type in place of the vanilla one's ({} constant(s) answer it)",
                replacement.getRegistryName(), legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), statics);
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
        for (var f : Declared.fields(owner)) {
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
                org.kylebeep.legacyconnector.core.StaticFields.set(f, replacement);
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

    /** A second replacement of the same legacy block takes the first one's place; one modern block can stand for several legacy ones. */
    private static void add(net.minecraft.world.level.block.Block modern, BlockSwap swap) {
        var all = new java.util.ArrayList<BlockSwap>();
        for (BlockSwap s : swaps(modern)) if (!swap.replacement.getRegistryName().equals(s.replacement.getRegistryName())) all.add(s);
        all.add(swap);
        store(modern, all.size() == 1 ? swap : all.toArray(new BlockSwap[0]));
        if (swap.tiles) TILE_BLOCKS.add(modern);
    }

    private static BlockSwap[] swaps(net.minecraft.world.level.block.Block modern) {
        Object stored = stored(modern);
        return stored instanceof BlockSwap s ? new BlockSwap[] {s} : stored instanceof BlockSwap[] all ? all : new BlockSwap[0];
    }

    private static Object stored(Object target) {
        return target instanceof SwapTarget1122 t ? t.legacyconnector$swap1122() : UNMIXED.isEmpty() ? null : UNMIXED.get(target);
    }

    /** Undoes a swap (tests). */
    static void forget(Object target) {
        if (target instanceof SwapTarget1122 t) t.legacyconnector$setSwap1122(null);
        if (target != null) UNMIXED.remove(target);
        if (target instanceof net.minecraft.world.level.block.Block b) {
            TILE_BLOCKS.remove(b);
            org.kylebeep.legacyconnector.core.SwappedTiles.set(b, null);
            org.kylebeep.legacyconnector.core.SwappedSignals.set(b, null);
        }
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

    /** The swap a state of a modern block runs, or null (one field read for nearly every block). */
    public static BlockSwap swapOf(net.minecraft.world.level.block.Block block, BlockState state) {
        Object stored = stored(block);
        if (stored == null) return null;
        if (stored instanceof BlockSwap s) return s.runs(state) ? s : null;
        if (stored instanceof BlockSwap[] all) for (BlockSwap s : all) if (s.runs(state)) return s;
        return null;
    }

    /** The swap of a modern block's default state, or null. */
    public static BlockSwap swapOf(net.minecraft.world.level.block.Block block) {
        return stored(block) == null ? null : swapOf(block, block.defaultBlockState());
    }

    /** Whether the replacement runs in some state of the modern block. */
    public static boolean runsIn(net.minecraft.world.level.block.Block block, Block replacement) {
        for (BlockSwap s : swaps(block)) if (s.replacement == replacement) return true;
        return false;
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

    /** Whether the block is running a forwarded call whose {@code super} call has not come yet: that one is {@link #superToVanilla}'s. */
    public static boolean awaitsSuper(Object legacy) {
        Object[] frame = SUPER.get();
        return frame != null && frame[0] == legacy && frame[1] != null;
    }

    /** A forwarded call known by its hook, which may have an answer (a click, a block event), and the vanilla call it stands in for. */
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

    private static final ThreadLocal<Frame> HOOK = new ThreadLocal<>();

    /** Whether the world runs that hook of the replacement and its {@code super} call has not come yet: {@link #superToVanilla(Object, String)} would answer it. */
    public static boolean awaitsSuper(Object legacy, String hook) {
        Frame f = HOOK.get();
        return f != null && !f.ran && f.legacy == legacy && f.hook.equals(hook);
    }

    /**
     * {@link #superToVanilla(Object)} for the hooks forwarded by name (clicks, placing, block events, breaking by a player): the mod's override of
     * {@code hook} passed the call on, so the vanilla behaviour of it runs, once.
     */
    public static boolean superToVanilla(Object legacy, String hook) {
        if (!awaitsSuper(legacy, hook)) return false;
        HOOK.get().run();
        return true;
    }

    /** The same for a hook with an answer: vanilla's, or false outside a forwarded call. */
    public static boolean superAnswer(Object legacy, String hook) {
        return superToVanilla(legacy, hook) && Boolean.TRUE.equals(HOOK.get().answer);
    }

    interface Body {
        Object run() throws Exception;
    }

    /** Runs the mod's hook. One that throws is logged, and the vanilla behaviour takes its place. */
    static Frame hook(String hook, BlockSwap swap, Supplier<Object> vanilla, Body body) {
        Frame outer = HOOK.get(), frame = new Frame(swap.replacement, hook, vanilla);
        Object[] unnamed = SUPER.get();
        HOOK.set(frame);
        SUPER.remove(); // another hook of the block, called by this one, is not the call the world made
        try {
            frame.answer = body.run();
        } catch (Exception | LinkageError e) {
            LegacyCall.failed(hook, swap.replacement, e, null);
            if (!frame.ran) frame.run();
        } finally {
            if (outer == null) HOOK.remove();
            else HOOK.set(outer);
            if (unnamed != null) SUPER.set(unnamed);
            Stacks1122.flushViews();
        }
        return frame;
    }

    private static Supplier<Object> action(Runnable vanilla) {
        return () -> {
            vanilla.run();
            return null;
        };
    }

    private record Plain(Block legacy, String site) {}

    /** The replacement whose next call at that site from the game is vanilla's own: set around a call into the state that must not come back to the mod. */
    private static final ThreadLocal<Plain> PLAIN = new ThreadLocal<>();

    /** Runs {@code call}, a call into a state of {@code legacy} at {@code site}, with that call's forwarding left out (what it causes elsewhere is forwarded). */
    public static void plain(Block legacy, String site, Runnable call) {
        Plain outer = PLAIN.get();
        PLAIN.set(new Plain(legacy, site));
        try {
            call.run();
        } finally {
            if (outer == null) PLAIN.remove();
            else PLAIN.set(outer);
        }
    }

    private static boolean isPlain(BlockSwap s, String site) {
        Plain p = PLAIN.get();
        return p != null && p.legacy == s.replacement && p.site.equals(site);
    }

    private static boolean takePlain(BlockSwap s, String site) {
        if (!isPlain(s, site)) return false;
        PLAIN.remove();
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
        if (!s.collision || takePlain(s, "entityInside")) return false;
        forward("entityInside", s, vanilla, () -> s.replacement.onEntityCollision(world(level), pos(pos), StatesBridge1122.toLegacy(state), entity(entity)));
        return true;
    }

    public static boolean stepOn(BlockSwap s, Level level, BlockPos pos, Entity entity, Runnable vanilla) {
        if (!s.walk) return false;
        if (!org.kylebeep.legacyconnector.core.entity.Footsteps.walks(entity)) return true; // canTriggerWalking() came first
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
        if (!s.tick || takePlain(s, "tick")) return false;
        forward("tick", s, vanilla, () -> {
            World w = world(level);
            s.replacement.updateTick(w, pos(pos), StatesBridge1122.toLegacy(state), w.rand);
        });
        return true;
    }

    public static boolean randomTick(BlockSwap s, BlockState state, ServerLevel level, BlockPos pos, Runnable vanilla) {
        if (!s.randomTick || takePlain(s, "tick")) return false;
        forward("randomTick", s, vanilla, () -> {
            World w = world(level);
            s.replacement.randomTick(w, pos(pos), StatesBridge1122.toLegacy(state), w.rand);
        });
        return true;
    }

    public static boolean neighborChanged(BlockSwap s, BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbor,
            BlockPos from, Runnable vanilla) {
        if (!s.neighbor || takePlain(s, "neighborChanged")) return false;
        forward("neighborChanged", s, vanilla, () -> s.replacement.neighborChanged(StatesBridge1122.toLegacy(state), world(level), pos(pos),
                StatesBridge1122.legacyBlock(neighbor.defaultBlockState()), pos(from)));
        return true;
    }

    /** Whether the other state is the same legacy block (a torch moved from the floor to the wall): 1.12.2 told a block nothing of a change of its state. */
    private static boolean same(BlockSwap s, BlockState state, BlockState other) {
        return other.is(state.getBlock()) || swapOf(other.getBlock(), other) == s;
    }

    public static boolean onPlace(BlockSwap s, BlockState state, Level level, BlockPos pos, BlockState old, Runnable vanilla) {
        if (!s.added || same(s, state, old)) return false;
        forward("onPlace", s, vanilla, () -> s.replacement.onBlockAdded(world(level), pos(pos), StatesBridge1122.toLegacy(state)));
        return true;
    }

    public static boolean onRemove(BlockSwap s, BlockState state, Level level, BlockPos pos, BlockState next, Runnable vanilla) {
        if (!s.broken || same(s, state, next)) return false;
        forward("onRemove", s, vanilla, () -> s.replacement.breakBlock(world(level), pos(pos), StatesBridge1122.toLegacy(state)));
        if (s.tiles) level.removeBlockEntity(pos); // the game's own part of the call: a block entity never outlives its block
        return true;
    }

    public static boolean animateTick(BlockSwap s, BlockState state, Level level, BlockPos pos, RandomSource random, Runnable vanilla) {
        if (!s.display) return false;
        forward("animateTick", s, vanilla, () -> s.replacement.randomDisplayTick(StatesBridge1122.toLegacy(state), world(level), pos(pos),
                new Random(random.nextLong())));
        return true;
    }

    private static EntityPlayer player(Player p) {
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer e ? e : null;
    }

    public static boolean attack(BlockSwap s, Level level, BlockPos pos, Player player, Runnable vanilla) {
        if (!s.clicked || takePlain(s, "onBlockClicked")) return false;
        hook("onBlockClicked", s, action(vanilla), () -> {
            s.replacement.onBlockClicked(world(level), pos(pos), player(player));
            return null;
        });
        return true;
    }

    public static boolean placedBy(BlockSwap s, BlockState state, Level level, BlockPos pos, LivingEntity placer, net.minecraft.world.item.ItemStack stack,
            Runnable vanilla) {
        if (!s.placedBy) {
            if (!s.tiles || !answers(s.replacement.getClass(), "onBlockPlacedBy", World.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, IBlockState.class,
                    EntityLivingBase.class, ItemStack.class)) return false;
            // the game's block places as ever, and the old one tells its tile entity (its name)
            vanilla.run();
            hook("placed", s, () -> null, () -> {
                s.replacement.onBlockPlacedBy(world(level), pos(pos), StatesBridge1122.toLegacy(level.getBlockState(pos)),
                        placer != null && entity(placer) instanceof EntityLivingBase l ? l : null, Stacks1122.view(stack));
                return null;
            });
            return true;
        }
        hook("onBlockPlacedBy", s, action(vanilla), () -> {
            s.replacement.onBlockPlacedBy(world(level), pos(pos), StatesBridge1122.toLegacy(state),
                    placer != null && entity(placer) instanceof EntityLivingBase l ? l : null, Stacks1122.view(stack));
            return null;
        });
        return true;
    }

    /** The answer of the replacement's block event, or null to ask vanilla's block. */
    public static Boolean triggerEvent(BlockSwap s, BlockState state, Level level, BlockPos pos, int id, int param, Supplier<Object> vanilla) {
        if (!s.event || takePlain(s, "eventReceived")) return null;
        return Boolean.TRUE.equals(hook("eventReceived", s, vanilla,
                () -> s.replacement.eventReceived(StatesBridge1122.toLegacy(state), world(level), pos(pos), id, param)).answer);
    }

    /**
     * A right click, or null when the replacement has no say in it. Its one hook covers both modern ones, so its {@code super} call runs both: the click with
     * the held item and, of the main hand, the one without where that one leaves it to the block. 1.12.2 asked the block for either hand.
     */
    public static ItemInteractionResult useItemOn(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
            Supplier<ItemInteractionResult> vanilla) {
        if (!s.activated || isPlain(s, "onBlockActivated")) return null; // the click without an item that may follow is still part of it
        ItemInteractionResult[] of = {null};
        boolean used = activate(s, state, level, pos, player, hand, hit, () -> {
            of[0] = vanilla.get();
            if (of[0] == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == InteractionHand.MAIN_HAND) {
                plain(s.replacement, "onBlockActivated", () -> {
                    if (state.useWithoutItem(level, player, hit).consumesAction()) of[0] = ItemInteractionResult.sidedSuccess(level.isClientSide);
                });
            }
            return of[0].consumesAction();
        });
        if (!used) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return of[0] != null && of[0].consumesAction() ? of[0] : ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A right click asked for without an item (code of other mods; the game's own click went through {@link #useItemOn}), or null as there. */
    public static InteractionResult useWithoutItem(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
            Supplier<InteractionResult> vanilla) {
        if (!s.activated || takePlain(s, "onBlockActivated")) return null;
        return activate(s, state, level, pos, player, InteractionHand.MAIN_HAND, hit, () -> vanilla.get().consumesAction())
                ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    private static boolean activate(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
            Supplier<Object> vanilla) {
        return Boolean.TRUE.equals(hook("onBlockActivated", s, vanilla, () -> {
            EntityPlayer p = player(player);
            return p == null ? HOOK.get().run() : (Object) org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.click(s.replacement,
                    StatesBridge1122.toLegacy(state), level, pos, player, p, hand, hit);
        }).answer);
    }

    /** A player is about to break the block; the game's own part (particles, the other half of a door) always runs too. */
    public static void harvested(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player) {
        if (!s.harvested || s.removed) return; // Forge's removedByPlayer called it
        hook("onBlockHarvested", s, () -> null, () -> {
            s.replacement.onBlockHarvested(world(level), pos(pos), StatesBridge1122.toLegacy(state), player(player));
            return null;
        });
    }

    /** A player broke the block. */
    public static void destroyed(BlockSwap s, BlockState state, net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        if (!s.destroyed || !(level instanceof Level l)) return;
        hook("onPlayerDestroy", s, () -> null, () -> {
            s.replacement.onPlayerDestroy(world(l), pos(pos), StatesBridge1122.toLegacy(state));
            return null;
        });
    }

    /** The player's break takes the block away: the replacement's answer whether it did, or null to let the game do it. */
    public static Boolean removed(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, Supplier<Object> vanilla) {
        if (!s.removed) return null;
        return Boolean.TRUE.equals(hook("removedByPlayer", s, vanilla,
                () -> s.replacement.removedByPlayer(StatesBridge1122.toLegacy(state), world(level), pos(pos), player(player), willHarvest)).answer);
    }

    /** A player harvests the block: whether the replacement did it itself. Its {@code super} call is the vanilla block's harvest, with the replacement's drops. */
    public static boolean harvest(BlockSwap s, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.level.block.entity.BlockEntity tile,
            net.minecraft.world.item.ItemStack tool) {
        if (!s.harvest || !(level instanceof ServerLevel)) return false;
        try {
            World w = world(level);
            s.replacement.harvestBlock(w, player(player), pos(pos), StatesBridge1122.toLegacy(state), TileViews1122.view(w, tile), Stacks1122.view(tool));
            return true;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("harvestBlock", s.replacement, e, null);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** The replacement being asked for its drops: what of its code asks the vanilla block again gets the loot table's. */
    private static final ThreadLocal<Block> DROPS = new ThreadLocal<>();

    /** What the block drops as the replacement says, or null to ask the vanilla loot table. An explosion left each stack with the chance 1 / size. */
    public static java.util.List<net.minecraft.world.item.ItemStack> drops(BlockSwap s, BlockState state,
            net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        if (!s.ownDrops && !s.dropChance || DROPS.get() == s.replacement) return null;
        Block outer = DROPS.get();
        DROPS.set(s.replacement);
        try {
            IBlockState old = StatesBridge1122.toLegacy(state);
            Float blast = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS);
            var origin = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
            if (blast == null || blast <= 1.0F || origin == null) {
                return org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.drops(s.replacement, old, params, s.dropChance, s.replacement::getDrops);
            }
            World w = world(params.getLevel());
            var out = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
            for (ItemStack stack : Block.mcc$captureSpawns(s.replacement, () -> s.replacement.dropBlockAsItemWithChance(w, pos(BlockPos.containing(origin)), old, 1.0F / blast, 0))) {
                if (!stack.isEmpty()) out.add(Stacks1122.toModern(stack));
            }
            return out;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getDrops", s.replacement, e, null);
            return null;
        } finally {
            if (outer == null) DROPS.remove();
            else DROPS.set(outer);
        }
    }

    /** How well the block resists the explosion as the replacement says, or null for the vanilla block's value. */
    public static Float resistance(BlockSwap s, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!s.resistance || !(level instanceof Level l)) return null;
        try {
            return org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.resistance(s.replacement, l, pos, explosion);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getExplosionResistance", s.replacement, e, null);
            return null;
        }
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
