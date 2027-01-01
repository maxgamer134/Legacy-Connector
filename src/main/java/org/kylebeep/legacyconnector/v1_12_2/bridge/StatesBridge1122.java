package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * Converts between 1.12.2 block states (properties) and modern ones: the META property of a legacy block, or for vanilla blocks the
 * 1.12 numeric id and metadata through the game's flattening table (stone:1 is granite, a lit furnace is LIT=true), so vanilla states
 * keep their properties both ways when the legacy block is an instance of its own class (Blocks.STONE is a BlockStone).
 */
public final class StatesBridge1122 {
    private StatesBridge1122() {}

    /** Modern state -> legacy vanilla state (legacy states are interned, as modern ones are). */
    private static final Map<BlockState, Object> TO_LEGACY = new ConcurrentHashMap<>();
    /** Legacy vanilla state -> modern state. */
    private static final Map<IBlockState, BlockState> TO_MODERN = new ConcurrentHashMap<>();
    /** A sentinel for "no legacy state" in {@link #TO_LEGACY}. */
    private static final Object NONE = new Object();

    /** The legacy block of a modern block (a legacy mod block or a vanilla one), or null. */
    public static Block legacyBlock(BlockState state) {
        state = org.kylebeep.legacyconnector.api.internal.BlockReadAs.as1122(state); // an addon's read-as pairing (LegacyBlocks.readAs)
        // a vanilla block a mod replaced in the registry (VanillaSwap1122) reads as the mod's block
        var swap = VanillaSwap1122.swapOf(state.getBlock(), state);
        if (swap != null) return swap.replacement();
        if (state.getBlock() instanceof Legacy1122Block b) return b.legacy();
        IBlockState legacy = vanillaToLegacy(state);
        if (legacy != null) return legacy.getBlock();
        Block vanilla = Vanilla1122.legacyBlockOf(state.getBlock());
        if (vanilla != null || state.isAir()) return vanilla;
        if (state.getFluidState().is(net.minecraft.tags.FluidTags.WATER) && underwaterPlant(state)) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER;
        return Vanilla1122.standInBlock(state.getBlock());
    }

    /** A legacy block took the place of another one for the same modern block: the states are looked up again. */
    static void forgetLegacy() {
        LEGACY_CHANGES.incrementAndGet(); // before the clear: an answer still being made is dropped by its own thread
        TO_LEGACY.clear();
        DIMS_LIGHT.clear();
    }

    /**
     * Whether a state takes light away in 1.12.2 (its light opacity is not 0), for the states whose answer never changes: the game's own blocks.
     * {@link #ASK} for all others. Kept by state, not by position, so no block written to a world can make an answer wrong.
     */
    private static final Map<BlockState, Object> DIMS_LIGHT = new ConcurrentHashMap<>();
    private static final Object ASK = new Object();

    /**
     * Whether a block counts in 1.12's height map: its 1.12.2 light opacity there (a mod's block is asked with the world, as a loaded chunk did), or
     * the modern one of a block 1.12.2 never had. {@code shift}: how far legacy heights lie above the modern position.
     */
    public static boolean dimsLight(legacyconnector.v1_12_2.net.minecraft.world.World world, net.minecraft.world.level.BlockGetter blocks, BlockState state,
            net.minecraft.core.BlockPos p, int shift) {
        if (state.isAir()) return false;
        // read-as pairings and replaced blocks are looked at every time: both may come later than the first question
        boolean own = org.kylebeep.legacyconnector.api.internal.BlockReadAs.as1122(state) == state && VanillaSwap1122.swapOf(state.getBlock(), state) == null
                && !(state.getBlock() instanceof Legacy1122Block);
        Object known = own ? DIMS_LIGHT.get(state) : ASK;
        if (known instanceof Boolean b) return b;
        int changes = LEGACY_CHANGES.get();
        IBlockState legacy = toLegacy(state);
        boolean modern = legacy == null || legacy.getBlock().mcc$vanilla == null && legacy.getBlock() instanceof Vanilla1122.StandIn;
        boolean dims = (modern ? state.getLightBlock(blocks, p) : world == null ? legacy.getLightOpacity()
                : legacy.getLightOpacity(world, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY() - shift, p.getZ()))) != 0;
        if (known == null) {
            boolean fixed = modern ? state.getBlock().getClass().getName().startsWith("net.minecraft.") && !state.getBlock().hasDynamicShape()
                    : gamesOwn(legacy.getBlock()) && legacy.getBlock().mcc$vanilla.integer(VanillaTable1122.meta(legacy.getBlock(), legacy), "opacity") != null;
            Object answer = fixed ? (Object) dims : ASK;
            DIMS_LIGHT.put(state, answer);
            if (LEGACY_CHANGES.get() != changes) DIMS_LIGHT.remove(state, answer); // looked up while a block was replaced
        }
        return dims;
    }

    /** A block of the shim's own classes with 1.12.2's values: a mod's setLightOpacity does not change what it answers. */
    private static boolean gamesOwn(Block block) {
        return block.mcc$vanilla != null && (block.getClass().getName().startsWith("legacyconnector.v1_12_2.net.minecraft.") || block instanceof Vanilla1122.StandIn);
    }

    /** Counts {@link #forgetLegacy} calls. */
    private static final java.util.concurrent.atomic.AtomicInteger LEGACY_CHANGES = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * What stops {@code World.getTopSolidOrLiquidBlock}: a material that blocks movement, of a block that says it is neither leaves nor foliage there. A
     * block no 1.12.2 mod made answers by its modern kind.
     */
    public static boolean isGround(legacyconnector.v1_12_2.net.minecraft.world.World world, BlockState state, net.minecraft.core.BlockPos p, int shift) {
        if (state.getBlock() instanceof Legacy1122Block) {
            IBlockState legacy = toLegacy(state);
            try {
                if (!legacy.getMaterial().blocksMovement()) return false;
                var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY() - shift, p.getZ());
                return !legacy.getBlock().isLeaves(legacy, world, pos) && !legacy.getBlock().isFoliage(world, pos);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("getTopSolidOrLiquidBlock", legacy.getBlock(), e, null);
            }
        }
        return org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.blocksMovement(state)
                && !org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.leaves(state);
    }

    public static IBlockState toLegacy(BlockState state) {
        state = org.kylebeep.legacyconnector.api.internal.BlockReadAs.as1122(state); // an addon's read-as pairing (LegacyBlocks.readAs)
        // a vanilla block a mod replaced in the registry (VanillaSwap1122): the mod's block's state of the same metadata
        var swap = VanillaSwap1122.swapOf(state.getBlock(), state);
        return swap != null ? VanillaSwap1122.read(swap, toLegacyRead(state)) : toLegacyRead(state);
    }

    private static IBlockState toLegacyRead(BlockState state) {
        if (state.getBlock() instanceof Legacy1122Block b) {
            try {
                return stateOfMeta(b.legacy(), state.getValue(Legacy1122Block.META));
            } catch (RuntimeException | LinkageError e) {
                return b.legacy().getDefaultState();
            }
        }
        // another version's hybrid block (an add-on's block extending a 1.7.10 mod's): its view, which casts back to the add-on's block
        HybridBlock1122 hybrid = HybridBlock1122.ofModern(state.getBlock());
        if (hybrid != null) {
            // the state its parent's 1.12.2 release made of that metadata (HybridStates1122), or the one plain state
            try {
                return hybrid.getStateFromMeta(org.kylebeep.legacyconnector.core.crossversion.CrossVersion.hostMeta(hybrid.mcc$hybrid(), state));
            } catch (RuntimeException e) {
                return hybrid.getDefaultState();
            }
        }
        IBlockState legacy = vanillaToLegacy(state);
        if (legacy != null) return legacy;
        Block vanilla = Vanilla1122.legacyBlockOf(state.getBlock());
        // an underwater plant 1.12.2 never had (seagrass, kelp, a bubble column): 1.12 had plain water there, and legacy generators test for
        // liquid to stay off the sea, so it reads as water rather than as its (rock) stand-in
        if (vanilla == null && !state.isAir() && state.getFluidState().is(net.minecraft.tags.FluidTags.WATER) && underwaterPlant(state)) {
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER.getDefaultState();
        }
        // a block 1.12.2 never had (a barrel, a modern mod's machine): its own stand-in, so legacy code does not see air where it stands
        if (vanilla == null && !state.isAir()) {
            vanilla = Vanilla1122.standInBlock(state.getBlock());
            // a 1.7.10 mod's block: its metadata is the stand-in's
            int meta = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignMeta("1.12.2", state);
            if (meta > 0) return vanilla.getStateFromMeta(meta);
        }
        return vanilla == null ? null : vanilla.getDefaultState();
    }

    /** Whether a block standing in water is a plant or column with nothing to collide with (seagrass, kelp, bubble columns), not a waterlogged solid. */
    private static boolean underwaterPlant(BlockState state) {
        try {
            return !state.blocksMotion() && state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The legacy state of a modern vanilla state by its 1.12 id and metadata, or null when 1.12 had no such block. */
    static IBlockState vanillaToLegacy(BlockState state) {
        Object known = TO_LEGACY.get(state);
        if (known != null) return known == NONE ? null : (IBlockState) known;
        int changes = LEGACY_CHANGES.get();
        IBlockState out = null;
        try {
            // mods compare with Blocks.LAVA and Blocks.WATER (So Many Enchantments' cooled lava counts the lava around it, #717)
            int key = VanillaFlattening.settledKey(VanillaFlattening.nearestLegacyKey(state));
            String name = key < 0 ? null : VanillaFlattening.legacyName(key >> 4);
            if (name != null) {
                Block block = Registries1122.BLOCKS.find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
                // only a block of its own class has the properties of the metadata (a plain wrapper keeps the old answer)
                // or its block is the one this one stands for (an ore in deepslate: a vein miner, a magnet or an ore scanner looks for the ore)
                if (block != null && (!block.getBlockState().getProperties().isEmpty() || block.mcc$modern == state.getBlock()
                        || block.mcc$modern != null && VanillaFlattening.standIn(state.getBlock()) == block.mcc$modern)) {
                    // a block of today that only reads as the old one and says nothing of its state (a pumpkin has no face): as the old game first placed it
                    out = state.getValues().isEmpty() && VanillaFlattening.standIn(state.getBlock()) != null ? block.getDefaultState()
                            : block.getStateFromMeta(savedMeta(name, key, state));
                }
            }
        } catch (RuntimeException | LinkageError e) {
            out = null;
        }
        Object answer = out == null ? NONE : out;
        TO_LEGACY.put(state, answer);
        if (LEGACY_CHANGES.get() != changes) TO_LEGACY.remove(state, answer); // looked up while a block was replaced
        return out;
    }

    /**
     * The metadata of a flattened key that 1.12.2 itself wrote. The flattening upgrades metadata a block never wrote too (a torch's 0, a ladder's
     * 0 and 1) and gives it the state of a real one, and the reverse table keeps the lowest key: an east wall torch read back as torch
     * metadata 0 (1.12 reads that as a standing torch), a north ladder as ladder 0, so every turned or placed state of those came back wrong.
     * A key 1.12 never saved gives way to the one of the same block that flattens to the same state and that 1.12 saved.
     */
    private static int savedMeta(String name, int key, BlockState state) {
        int meta = key & 15;
        var row = VanillaTable1122.block(name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name);
        if (row == null || row.canonical(meta) == meta) return meta;
        int id = key >> 4;
        for (int m = 0; m < 16; m++) {
            if (row.canonical(m) == m && VanillaFlattening.state(id, m) == state) return m;
        }
        return meta;
    }

    private static final IBlockState[] NO_META_FIXES = new IBlockState[0];
    private static final int META_FIX_STATE_LIMIT = 4096;

    /**
     * The legacy state a mod block's metadata stands for. 1.12 kept the state object in the world, so a block whose getStateFromMeta does not
     * read back what its getMetaFromState wrote still kept its state until the chunk reloaded; here every read goes through the metadata. For
     * such a metadata (a powered beam relay writes {@code facing | 8} and reads the facing as {@code byIndex(meta % 6)}) the answer is the
     * block's valid state that writes it, the one sharing most properties with what getStateFromMeta answered; otherwise getStateFromMeta.
     */
    public static IBlockState stateOfMeta(Block block, int meta) {
        IBlockState[] fixes = block.mcc$metaReads;
        if (fixes == null) block.mcc$metaReads = fixes = metaFixes(block);
        IBlockState fix = fixes.length == 0 ? null : fixes[meta & 15];
        return fix != null ? fix : block.getStateFromMeta(meta);
    }

    /**
     * Saved properties ({@code Name} and {@code Properties}) that an earlier build of the layer wrote: up to 0.6.3 most of the game's blocks had one property of
     * ours, the metadata, so a hay bale on its side was {@code hay_block {meta: "4"}}. Answers the state of that metadata, or null when it is not such a tag.
     */
    public static IBlockState stateOfSavedMeta(Block block, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound properties) {
        String meta = properties.getString("meta");
        if (meta.isEmpty() || meta.length() > 2 || !meta.chars().allMatch(c -> c >= '0' && c <= '9') || Integer.parseInt(meta) > 15) return null;
        if (block.getRegistryName() == null || !"minecraft".equals(block.getRegistryName().getNamespace()) || block.getBlockState().getProperty("meta") != null) return null;
        try {
            return stateOfMeta(block, Integer.parseInt(meta));
        } catch (RuntimeException e) {
            return null; // a number the block never had
        }
    }

    /**
     * The per-block table behind {@link #stateOfMeta}, built once per block (on the first metadata read, then kept in
     * {@code Block.mcc$metaReads}) only from that block's own {@code getStateFromMeta}, {@code getMetaFromState} and valid states; there is no
     * list of blocks. For each metadata 0-15 whose read-back does not write the same metadata again, the entry is the valid state that does,
     * sharing most properties with the read; every other entry is null (getStateFromMeta answers). Blocks with more than 4096 valid states, or
     * whose methods throw, get the empty table.
     */
    static IBlockState[] metaFixes(Block block) {
        try {
            var valid = block.getBlockState().getValidStates();
            if (valid.size() > META_FIX_STATE_LIMIT) return NO_META_FIXES;
            IBlockState[] out = null;
            for (int m = 0; m < 16; m++) {
                IBlockState read = canonical(block.getStateFromMeta(m));
                if (read == null || (block.getMetaFromState(read) & 15) == m) continue;
                IBlockState best = null;
                int bestShared = -1;
                for (IBlockState candidate : valid) {
                    if ((block.getMetaFromState(candidate) & 15) != m) continue;
                    int shared = 0;
                    for (var e : candidate.getProperties().entrySet()) {
                        if (java.util.Objects.equals(e.getValue(), read.getProperties().get(e.getKey()))) shared++;
                    }
                    if (shared > bestShared) {
                        best = candidate;
                        bestShared = shared;
                    }
                }
                if (best == null) continue;
                if (out == null) out = new IBlockState[16];
                out[m] = best;
            }
            return out == null ? NO_META_FIXES : out;
        } catch (RuntimeException | LinkageError e) {
            return NO_META_FIXES;
        }
    }

    /**
     * Whether the block's metadata stands for this exact state, so that {@link #toModern} keeps all of it. A state with properties
     * the metadata does not store (a render part only the mod's renderer asks for, a connection from getActualState) is not.
     */
    public static boolean metaHolds(IBlockState state) {
        if (state == null) return true;
        state = canonical(state);
        try {
            Block block = state.getBlock();
            // an ExtendedBlockState's getStateFromMeta answers with its extended wrapper of the plain state (CoFH's machines): compared plain
            return state.equals(canonical(stateOfMeta(block, block.getMetaFromState(state))));
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** Whether a block's states can carry an animation (Forge's {@code forge_animation}), so that its renderer draws the parts that move. */
    public static boolean animated(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        return block.getBlockState() instanceof legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState container
                && container.getUnlistedProperties().contains(legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties.AnimationProperty);
    }

    /**
     * The block's own state instance with the properties of a state some mod wrapped or copied (EnderIO's BlockStateWrapperBase delegates the
     * properties to the state it wraps but is not equal to it): lookups by state identity and equals need the container's instance.
     */
    public static IBlockState canonical(IBlockState state) {
        if (state == null || state.getClass() == legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer.StateImplementation.class) return state;
        // the unlisted properties of an extended state are render data, not part of the state's identity
        if (state instanceof legacyconnector.v1_12_2.net.minecraftforge.common.property.IExtendedBlockState extended && extended.getClean() != null
                && extended.getClean() != state) return canonical(extended.getClean());
        if (state instanceof legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer.StateImplementation) return state;
        try {
            IBlockState out = state.getBlock().getDefaultState();
            for (var e : state.getProperties().entrySet()) out = withValue(out, e.getKey(), e.getValue());
            return out;
        } catch (RuntimeException | LinkageError e) {
            return state;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState withValue(IBlockState state, legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty property, Comparable value) {
        return state.withProperty(property, value);
    }

    /**
     * A legacy block object that stands for blocks of another mod: its states are the modern ones given per item metadata (the first one for a metadata
     * without one), turned the way the legacy state is where the modern block has a property of the same name. It is no registered block of its own.
     */
    public static void bindStates(Block legacy, Map<Integer, BlockState> byMeta) {
        BlockState first = byMeta.values().iterator().next();
        VanillaBlocks1122.bind(legacy, first.getBlock());
        for (IBlockState state : legacy.getBlockState().getValidStates()) {
            BlockState modern = first;
            try {
                modern = byMeta.getOrDefault(legacy.damageDropped(state), first);
            } catch (RuntimeException | LinkageError e) {
                // a block whose drop needs its registered item: the first one
            }
            for (var e : state.getProperties().entrySet()) modern = withNamed(modern, e.getKey().getName(), String.valueOf(e.getValue()));
            TO_MODERN.put(state, modern);
        }
    }

    /** The state with the property of this name set to the value of this name, or as it is when it has none such. */
    private static BlockState withNamed(BlockState state, String property, String value) {
        var p = state.getBlock().getStateDefinition().getProperty(property);
        return p == null ? state : withNamed(state, p, value.toLowerCase(java.util.Locale.ROOT));
    }

    private static <T extends Comparable<T>> BlockState withNamed(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    public static BlockState toModern(IBlockState state) {
        if (state == null) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        Block legacy = state.getBlock();
        if (legacy.mcc$modern instanceof Legacy1122Block b) {
            int meta;
            try {
                meta = legacy.getMetaFromState(state) & 15;
            } catch (RuntimeException | LinkageError e) {
                meta = 0;
            }
            return SubtypeBlocks1122.canonical(b.stateForMeta(meta));
        }
        if (legacy.mcc$modern instanceof net.minecraft.world.level.block.Block vanilla) {
            BlockState known = TO_MODERN.get(state);
            if (known != null) return known;
            BlockState out = vanilla.defaultBlockState();
            try {
                var name = legacy.getRegistryName();
                int id = name == null || !"minecraft".equals(name.getNamespace()) ? -1 : VanillaFlattening.blockId(name.getPath());
                // a block without properties can still be one state of today's block (the lit redstone ore)
                if (id < 0 && state.getPropertyKeys().isEmpty()) return out;
                if (id >= 0) {
                    BlockState flat = VanillaFlattening.state(id, legacy.getMetaFromState(state) & 15);
                    // today's stone slab and stone stairs have names 1.12.2 used for other blocks: they stay themselves.
                    // A mod's block in place of the game's is in each block that one is today (a torch on a wall)
                    if (flat != null && !flat.isAir() && (legacy.mcc$vanilla != null || flat.is(vanilla) || VanillaSwap1122.runsIn(flat.getBlock(), legacy))) out = flat;
                } else {
                    BlockState foreign = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignState("1.12.2", vanilla, legacy.getMetaFromState(state) & 15);
                    if (foreign != null && !foreign.isAir()) out = foreign;
                }
            } catch (RuntimeException | LinkageError e) {
                // the block's default state
            }
            out = org.kylebeep.legacyconnector.core.flatten.OldLeaves.written(out);
            TO_MODERN.put(state, out);
            return out;
        }
        // a legacy block without a registered modern block (a duplicate name, a failed registration) can not be stored in a chunk or sent to a client
        if (legacy.mcc$modern == null && UNREGISTERED_REPORTED.add(legacy.getClass().getName())) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("{} ({}) has no registered modern block; placing it places air instead",
                    legacy.getClass().getName(), legacy.getRegistryName());
        }
        return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }

    private static final java.util.Set<String> UNREGISTERED_REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
}
