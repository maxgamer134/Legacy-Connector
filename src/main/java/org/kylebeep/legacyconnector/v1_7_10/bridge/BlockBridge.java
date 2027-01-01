package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.core.registry.SharedIdentityMap;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Identity and state translation between legacy blocks and modern blocks.
 *
 * <ul>
 *     <li>Mod blocks: one modern {@link LegacyBlockAdapter} per legacy block; legacy metadata is the adapter's
 *     {@code meta} property, so {@code (block, meta)} maps 1:1 to a block state. A metadata value that has a subtype item of its
 *     own lives in a flattened subtype block ({@code mod:name_N}, see {@link BlockFlattening1710}) whose default state it is.</li>
 *     <li>Vanilla blocks: wrappers whose metadata is translated through {@link VanillaFlattening}.</li>
 *     <li>Modern-only blocks (new vanilla blocks, other modern mods): wrappers with a single metadata value.</li>
 * </ul>
 */
public final class BlockBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Blocks");
    /**
     * First numeric id handed to mod blocks (vanilla 1.7.10 used 0-197 for blocks). Blocks and items shared one id space in 1.7.10 (an ItemBlock had
     * its block's id), so mods look an item up by Block.getIdFromBlock (Thaumcraft's Thaumometer shows a scanned node that way): a block id inside
     * the vanilla item ids 256-422 and the records 2256-2267 resolved to that vanilla item (an aura node scanned as a golden sword).
     */
    static final int FIRST_MOD_ID = 423;
    /** Ids of modern-only blocks that cannot share their item's id: this plus the modern block registry id (see ItemBridge.modernOnlyBlockId). */
    /**
     * Above every modern-only item id (ItemBridge's 20000 + item registry id): ATM10 has more than 20,000 items, and with a base of
     * 40000 the two ranges overlapped, so Thaumcraft's scans (block ids turned back into items) named unrelated blocks and items.
     */
    static final int MODERN_BLOCK_ID_BASE = 1_000_000;

    private static final CaseIndexedMap<Block> BY_NAME = new CaseIndexedMap<>();
    private static final SharedIdentityMap<Block, String> NAMES = new SharedIdentityMap<>();
    private static final Map<Integer, Block> BY_ID = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Block, Integer> IDS = new IdentityHashMap<>();
    /** Wrappers for modern blocks without a legacy id, and vanilla wrappers by modern block. */
    private static final Map<net.minecraft.world.level.block.Block, Block> MODERN_WRAPPERS = new IdentityHashMap<>();
    private static final List<Block> MOD_BLOCKS = new ArrayList<>();
    private static int nextId = FIRST_MOD_ID;

    private BlockBridge() {}

    /** The registered objects, copied under the registry lock: other threads register items while a tab or JEI iterates. */
    private static synchronized List<Object> snapshot() {
        return new ArrayList<Object>(BY_NAME.values());
    }


    /** The layer's own wrappers of vanilla (and modern-only) blocks, without blocks a mod made. */
    public static synchronized List<Block> vanillaWrappers() {
        return vanillaEntries(false);
    }

    /**
     * Blocks a mod put in place of a vanilla singleton without registering them ({@code Blocks.leaves = new LOTRBlockLeavesVanilla1()}
     * set by reflection): they stand in the name and id tables but not in {@link #modBlocks()}.
     */
    public static synchronized List<Block> unregisteredReplacements() {
        return vanillaEntries(true);
    }

    private static List<Block> vanillaEntries(boolean modMade) {
        java.util.Set<Block> mods = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        mods.addAll(MOD_BLOCKS);
        List<Block> out = new ArrayList<>();
        for (Block b : BY_NAME.values()) {
            if (b.mcc$vanilla == null || mods.contains(b)) continue;
            boolean shim = b.getClass().getName().startsWith("legacyconnector.");
            if (shim != modMade) out.add(b);
        }
        return out;
    }

    public static RegistryNamespaced legacyRegistry() {
        return new legacyconnector.v1_7_10.cpw.mods.fml.common.registry.FMLControlledNamespacedRegistry<Block>(name -> byName(name), o -> o instanceof Block b0 ? nameOf(b0) : null, BlockBridge::byId, o -> o instanceof Block b1 ? idOf(b1) : -1,
                () -> {
                    org.kylebeep.legacyconnector.core.RegistryWalk.starts();
                    return all().iterator();
                }, BlockBridge::addDirect, "minecraft:air");
    }

    /**
     * A mod's direct {@code Block.blockRegistry.addObject(id, name, block)} (MCreator mods) of a block nothing registered yet: registered as through
     * GameRegistry.registerBlock, an unprefixed name under the active mod's id. False for what stays the registry's own default (a swap of a held entry).
     */
    static synchronized boolean addDirect(String name, Object obj) {
        if (!(obj instanceof Block block) || name == null || nameOf(block) != null) return false;
        int colon = name.indexOf(':');
        String domain = colon < 0 ? null : name.substring(0, colon);
        if (domain != null && domain.equals("minecraft")) return false;
        if (domain == null && (LegacyModContainer1710.active() == null || byName("minecraft:" + name) != null)) return false; // a vanilla name is a swap
        try {
            register(block, ItemBlock.class, name.substring(colon + 1), domain, new Object[0]);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not register {} written directly to the block registry: {}", name, e.toString());
            return false;
        }
    }

    /**
     * Every registered block, vanilla ones included: their wrappers are made when the legacy Blocks class first loads, so a
     * mod iterating the registry (MineTweaker's {@code <minecraft:...>} brackets) before anything touched them saw only mod blocks.
     */
    public static List<Object> all() {
        ensureVanilla();
        return snapshot();
    }

    public static List<Block> modBlocks() {
        return Collections.unmodifiableList(MOD_BLOCKS);
    }

    // ------------------------------------------------------------------ vanilla wrappers


    /** 1.7.10 runtime classes of vanilla blocks whose declared type is less specific (mods cast to these). */
    private static final Map<String, String> RUNTIME_CLASSES = Map.ofEntries(
            Map.entry("air", "BlockAir"), Map.entry("stone", "BlockStone"), Map.entry("dirt", "BlockDirt"), Map.entry("planks", "BlockWood"),
            Map.entry("sapling", "BlockSapling"), Map.entry("flowing_water", "BlockDynamicLiquid"), Map.entry("water", "BlockStaticLiquid"),
            Map.entry("flowing_lava", "BlockDynamicLiquid"), Map.entry("lava", "BlockStaticLiquid"), Map.entry("gravel", "BlockGravel"),
            Map.entry("gold_ore", "BlockOre"), Map.entry("iron_ore", "BlockOre"), Map.entry("coal_ore", "BlockOre"),
            Map.entry("log", "BlockOldLog"), Map.entry("log2", "BlockNewLog"), Map.entry("leaves", "BlockOldLeaf"), Map.entry("leaves2", "BlockNewLeaf"),
            Map.entry("sponge", "BlockSponge"), Map.entry("glass", "BlockGlass"), Map.entry("lapis_ore", "BlockOre"), Map.entry("lapis_block", "BlockCompressed"),
            Map.entry("dispenser", "BlockDispenser"), Map.entry("sandstone", "BlockSandStone"), Map.entry("noteblock", "BlockNote"),
            Map.entry("bed", "BlockBed"), Map.entry("golden_rail", "BlockRailPowered"), Map.entry("detector_rail", "BlockRailDetector"),
            Map.entry("web", "BlockWeb"), Map.entry("wool", "BlockColored"), Map.entry("brown_mushroom", "BlockMushroom"),
            Map.entry("red_mushroom", "BlockMushroom"), Map.entry("gold_block", "BlockCompressed"), Map.entry("iron_block", "BlockCompressed"),
            Map.entry("double_stone_slab", "BlockStoneSlab"), Map.entry("stone_slab", "BlockStoneSlab"), Map.entry("tnt", "BlockTNT"),
            Map.entry("bookshelf", "BlockBookshelf"), Map.entry("obsidian", "BlockObsidian"), Map.entry("torch", "BlockTorch"),
            Map.entry("mob_spawner", "BlockMobSpawner"), Map.entry("oak_stairs", "BlockStairs"), Map.entry("diamond_ore", "BlockOre"),
            Map.entry("diamond_block", "BlockCompressed"), Map.entry("crafting_table", "BlockWorkbench"), Map.entry("wheat", "BlockCrops"),
            Map.entry("farmland", "BlockFarmland"), Map.entry("furnace", "BlockFurnace"), Map.entry("lit_furnace", "BlockFurnace"),
            Map.entry("standing_sign", "BlockSign"), Map.entry("wooden_door", "BlockDoor"), Map.entry("ladder", "BlockLadder"),
            Map.entry("rail", "BlockRail"), Map.entry("stone_stairs", "BlockStairs"), Map.entry("wall_sign", "BlockSign"),
            Map.entry("lever", "BlockLever"), Map.entry("stone_pressure_plate", "BlockPressurePlate"), Map.entry("iron_door", "BlockDoor"),
            Map.entry("wooden_pressure_plate", "BlockPressurePlate"), Map.entry("redstone_ore", "BlockRedstoneOre"),
            Map.entry("lit_redstone_ore", "BlockRedstoneOre"), Map.entry("unlit_redstone_torch", "BlockRedstoneTorch"),
            Map.entry("redstone_torch", "BlockRedstoneTorch"), Map.entry("stone_button", "BlockButtonStone"), Map.entry("snow_layer", "BlockSnow"),
            Map.entry("ice", "BlockIce"), Map.entry("snow", "BlockSnowBlock"), Map.entry("cactus", "BlockCactus"), Map.entry("clay", "BlockClay"),
            Map.entry("reeds", "BlockReed"), Map.entry("jukebox", "BlockJukebox"), Map.entry("fence", "BlockFence"), Map.entry("pumpkin", "BlockPumpkin"),
            Map.entry("netherrack", "BlockNetherrack"), Map.entry("soul_sand", "BlockSoulSand"), Map.entry("glowstone", "BlockGlowstone"),
            Map.entry("lit_pumpkin", "BlockPumpkin"), Map.entry("cake", "BlockCake"), Map.entry("trapdoor", "BlockTrapDoor"),
            Map.entry("monster_egg", "BlockSilverfish"), Map.entry("stonebrick", "BlockStoneBrick"), Map.entry("brown_mushroom_block", "BlockHugeMushroom"),
            Map.entry("red_mushroom_block", "BlockHugeMushroom"), Map.entry("iron_bars", "BlockPane"), Map.entry("glass_pane", "BlockPane"),
            Map.entry("melon_block", "BlockMelon"), Map.entry("pumpkin_stem", "BlockStem"), Map.entry("melon_stem", "BlockStem"),
            Map.entry("vine", "BlockVine"), Map.entry("fence_gate", "BlockFenceGate"), Map.entry("brick_stairs", "BlockStairs"),
            Map.entry("stone_brick_stairs", "BlockStairs"), Map.entry("waterlily", "BlockLilyPad"), Map.entry("nether_brick_fence", "BlockFence"),
            Map.entry("nether_brick_stairs", "BlockStairs"), Map.entry("nether_wart", "BlockNetherWart"), Map.entry("enchanting_table", "BlockEnchantmentTable"),
            Map.entry("brewing_stand", "BlockBrewingStand"), Map.entry("end_portal", "BlockEndPortal"), Map.entry("end_portal_frame", "BlockEndPortalFrame"), Map.entry("dragon_egg", "BlockDragonEgg"),
            Map.entry("redstone_lamp", "BlockRedstoneLight"), Map.entry("lit_redstone_lamp", "BlockRedstoneLight"),
            Map.entry("double_wooden_slab", "BlockWoodSlab"), Map.entry("wooden_slab", "BlockWoodSlab"), Map.entry("cocoa", "BlockCocoa"),
            Map.entry("sandstone_stairs", "BlockStairs"), Map.entry("emerald_ore", "BlockOre"), Map.entry("ender_chest", "BlockEnderChest"),
            Map.entry("tripwire", "BlockTripWire"), Map.entry("emerald_block", "BlockCompressed"), Map.entry("spruce_stairs", "BlockStairs"),
            Map.entry("birch_stairs", "BlockStairs"), Map.entry("jungle_stairs", "BlockStairs"), Map.entry("command_block", "BlockCommandBlock"),
            Map.entry("cobblestone_wall", "BlockWall"), Map.entry("flower_pot", "BlockFlowerPot"), Map.entry("carrots", "BlockCarrot"),
            Map.entry("potatoes", "BlockPotato"), Map.entry("wooden_button", "BlockButtonWood"), Map.entry("skull", "BlockSkull"),
            Map.entry("anvil", "BlockAnvil"), Map.entry("trapped_chest", "BlockChest"), Map.entry("light_weighted_pressure_plate", "BlockPressurePlateWeighted"),
            Map.entry("heavy_weighted_pressure_plate", "BlockPressurePlateWeighted"), Map.entry("redstone_block", "BlockCompressedPowered"),
            Map.entry("quartz_ore", "BlockOre"), Map.entry("quartz_block", "BlockQuartz"), Map.entry("quartz_stairs", "BlockStairs"),
            Map.entry("activator_rail", "BlockRailPowered"), Map.entry("dropper", "BlockDropper"), Map.entry("stained_hardened_clay", "BlockColored"),
            Map.entry("stained_glass_pane", "BlockStainedGlassPane"), Map.entry("acacia_stairs", "BlockStairs"), Map.entry("dark_oak_stairs", "BlockStairs"),
            Map.entry("hay_block", "BlockHay"), Map.entry("carpet", "BlockCarpet"), Map.entry("hardened_clay", "BlockHardenedClay"),
            Map.entry("packed_ice", "BlockPackedIce"), Map.entry("double_plant", "BlockDoublePlant"), Map.entry("stained_glass", "BlockStainedGlass"));

    /** The legacy runtime class for a vanilla block if it exists (hand-written or synthesized) and fits the declared type. */
    @SuppressWarnings("unchecked")
    private static <T extends Block> Class<? extends T> runtimeClass(String legacyName, Class<T> declared) {
        String simple = RUNTIME_CLASSES.get(legacyName);
        // the class itself, else its nearest 1.7.10 superclass this modset has: a class no mod names is not synthesized, and a plain Block
        // wrapper lost what the ancestor implements (nether wart as BlockBush is an IPlantable; Natura's wart bag casts it)
        for (; simple != null; simple = BLOCK_SUPERCLASSES.get(simple)) {
            for (String prefix : org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.api1710("net.minecraft.block.")) {
                try {
                    Class<?> c = Class.forName(prefix + simple, false, Block.class.getClassLoader());
                    if (declared.isAssignableFrom(c) && !java.lang.reflect.Modifier.isAbstract(c.getModifiers()) && hasVanillaConstructor(c)) {
                        return (Class<? extends T>) c;
                    }
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // not part of this modset's API
                }
            }
        }
        return declared;
    }

    private static boolean hasVanillaConstructor(Class<?> c) {
        try {
            Declared.publicConstructor(c, VanillaInfo.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** Simple name -> simple name of the 1.7.10 superclass, for net/minecraft/block classes (from the legacy hierarchy table). */
    private static final Map<String, String> BLOCK_SUPERCLASSES = loadBlockSuperclasses();

    private static Map<String, String> loadBlockSuperclasses() {
        Map<String, String> out = new HashMap<>();
        String pkg = "net/minecraft/block/";
        try (var in = BlockBridge.class.getClassLoader().getResourceAsStream("legacyconnector/legacy/1.7.10/hierarchy.txt")) {
            if (in == null) return out;
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                String[] p = line.split(" ");
                if (p.length < 2 || !p[0].startsWith(pkg) || !p[1].startsWith(pkg)) continue;
                String sub = p[0].substring(pkg.length()), sup = p[1].substring(pkg.length());
                if (sub.indexOf('/') < 0 && sup.indexOf('/') < 0 && !sup.equals("Block")) out.put(sub, sup);
            }
        } catch (java.io.IOException | RuntimeException e) {
            // no table: only the exact classes are tried
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public static synchronized <T extends Block> T vanilla(String legacyName, Class<T> type) {
        String full = legacyName.indexOf(':') < 0 ? "minecraft:" + legacyName : legacyName;
        Block existing = BY_NAME.get(full);
        if (existing != null) return (T) existing;
        int id = VanillaFlattening.blockId(full);
        VanillaInfo info = new VanillaInfo(full, id, null);
        try {
            Class<? extends T> cls = runtimeClass(full.substring(full.indexOf(':') + 1), type);
            Constructor<? extends T> c;
            try {
                c = Declared.publicConstructor(cls, VanillaInfo.class);
            } catch (NoSuchMethodException e) {
                c = Declared.publicConstructor(type, VanillaInfo.class);
            }
            T block = c.newInstance(info);
            BY_NAME.put(full, block);
            NAMES.put(block, full);
            if (id >= 0) {
                BY_ID.putIfAbsent(id, block);
                IDS.put(block, id);
                block.mcc$registeredIdPlusOne = id + 1;
            }
            IdCache.invalidate();
            return block;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create vanilla wrapper " + type + " for " + legacyName, e);
        }
    }

    /** What every vanilla slot holds now: the vanilla wrapper, or the mod block that took the slot over. */
    public static synchronized java.util.List<Block> vanillaSlots() {
        java.util.List<Block> out = new ArrayList<>();
        for (Block b : BY_NAME.values()) if (b.mcc$vanilla != null) out.add(b);
        return out;
    }

    /** Today's blocks for the vanilla blocks of the vanilla class a mod's block extends, those of its own material: a mod's cable that is a log by class is no log. */
    public static java.util.List<net.minecraft.world.level.block.Block> todayOfItsClass(Block legacy) {
        Class<?> type = org.kylebeep.legacyconnector.core.WaterKinds.vanillaClass(legacy.getClass(), Block.class.getPackageName() + ".");
        if (type == null) return java.util.List.of();
        java.util.Objects.requireNonNull(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone); // all of them are made now
        java.util.Set<net.minecraft.world.level.block.Block> out = new java.util.LinkedHashSet<>();
        for (Block vanilla : vanillaSlots()) if (type.isInstance(vanilla) && vanilla.getMaterial() == legacy.getMaterial()) out.addAll(vanillaModerns(vanilla));
        return java.util.List.copyOf(out);
    }

    /** The modern blocks that stand for a vanilla block (or for the mod's block that took its place), over all its metadata values. */
    static java.util.Set<net.minecraft.world.level.block.Block> vanillaModerns(Block vanilla) {
        java.util.Set<net.minecraft.world.level.block.Block> moderns = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (int meta = 0; meta < 16; meta++) {
            try {
                moderns.add(stateOfVanilla(vanilla.mcc$vanilla, meta).getBlock());
            } catch (RuntimeException ignored) {
                // a metadata the block never had
            }
        }
        return moderns;
    }

    /** A mod-made block that replaced a vanilla singleton takes over the vanilla block's identity. */
    public static synchronized void adoptVanilla(Block replacement, Block original) {
        VanillaInfo info = original.mcc$vanilla;
        // a second mod's replacement of the same block: the world holds the first one's by then, not the vanilla singleton
        Block held = BY_NAME.get(info.legacyName());
        java.util.function.Predicate<Object> gone = legacy -> legacy != null && (legacy == original || legacy == held);
        replacement.mcc$vanilla = info;
        BY_NAME.put(info.legacyName(), replacement);
        NAMES.put(replacement, info.legacyName());
        if (info.legacyId() >= 0) {
            BY_ID.put(info.legacyId(), replacement);
            IDS.put(replacement, info.legacyId());
            replacement.mcc$registeredIdPlusOne = info.legacyId() + 1;
        }
        IdCache.invalidate();
        // the world keeps the vanilla block; reading it back answers the replacement, as 1.7.10's id table did after the swap
        // (LOTR's structures compare world.getBlock(...) with Blocks.fence, which now holds its LOTRBlockFenceVanilla)
        MODERN_WRAPPERS.replaceAll((modern, legacy) -> gone.test(legacy) ? replacement : legacy);
        PER_STATE_BLOCKS.replaceAll((state, legacy) -> gone.test(legacy) ? replacement : legacy);
        replacement.mcc$inheritDrops(original);
        java.util.Set<net.minecraft.world.level.block.Block> moderns = vanillaModerns(replacement);
        if (!org.kylebeep.legacyconnector.core.perf.Perf.BLOCK_LOOKUP_CACHE) return;
        for (var modern : moderns) {
            if (modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot && gone.test(slot.legacyconnector$slot1710())) {
                slot.legacyconnector$setSlot1710(replacement);
            }
        }
    }

    /**
     * A mod put a block object of its own into another mod's block's registry slot (its id and name through the registry's tables, the
     * owner's static field, the item block's block field), as 1.7.10 add-ons did to extend another mod's block with a subclass: from now on
     * the original's modern blocks (base, flattened members, deepslate twin) run the replacement, and the replacement answers the original's
     * name, id and item. The modern blocks, their states, ids and items are unchanged; only the legacy code behind them changes. Works
     * after the registries are frozen (add-ons swap in postInit). A replacement that registered a modern block of its own stays a name/id
     * alias. Answers whether the block was adopted.
     */
    public static boolean adoptModBlock(Block replacement, Block original) {
        java.util.List<org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter> hosts;
        String name;
        synchronized (BlockBridge.class) {
            hosts = adoptModBlockLocked(replacement, original);
            if (hosts == null) return false;
            name = NAMES.get(original);
        }
        // outside this class's lock: ItemBridge's lock is taken before this one elsewhere, and the cache rebuild runs legacy code
        ItemBridge.adoptBlock(original, replacement);
        // what the replacement's constructor set (hardness, sound, light...), and the state caches built from the original's answers
        org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.refreshSwapped(hosts);
        String by = swapOwner(replacement);
        LOG.info("Registry swap: {} now runs {} in place of {} (by {}; {} modern block(s){})", name != null ? name : "an unnamed block",
                replacement.getClass().getName(), original.getClass().getName(), by, hosts.size(),
                original.getClass().isInstance(replacement) ? "" : "; not a subclass: every hook was read again from its class");
        String lost = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.hostLimits(hosts.get(0), original, replacement);
        if (lost != null) LOG.warn("Registry swap of {}: {}", name != null ? name : original.getClass().getName(), lost);
        return true;
    }

    /** The table part of {@link #adoptModBlock}: the hosts rebound, or null when the swap is no adoption. */
    private static java.util.List<org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter> adoptModBlockLocked(Block replacement, Block original) {
        if (replacement == original || replacement.mcc$modern != null || original.mcc$modern == null) return null;
        var hosts = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.rebindAll(original, replacement);
        if (hosts.isEmpty()) return null;
        replacement.mcc$modern = original.mcc$modern;
        String name = NAMES.get(original);
        if (name != null) {
            BY_NAME.put(name, replacement);
            NAMES.put(replacement, name);
        }
        Integer id = IDS.get(original);
        if (id != null) {
            BY_ID.put(id, replacement);
            IDS.put(replacement, id);
            replacement.mcc$registeredIdPlusOne = id + 1;
        }
        int at = MOD_BLOCKS.indexOf(original);
        if (at >= 0) MOD_BLOCKS.set(at, replacement);
        IdCache.invalidate();
        MODERN_WRAPPERS.replaceAll((modern, legacy) -> legacy == original ? replacement : legacy);
        PER_STATE_BLOCKS.replaceAll((state, legacy) -> legacy == original ? replacement : legacy);
        if (org.kylebeep.legacyconnector.core.perf.Perf.BLOCK_LOOKUP_CACHE) {
            for (var modern : BuiltInRegistries.BLOCK) {
                if (modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot && slot.legacyconnector$slot1710() == original) {
                    slot.legacyconnector$setSlot1710(replacement);
                }
            }
        }
        return hosts;
    }

    /** The legacy mod that swapped a block in: the one whose code is running, else the owner of the replacement's class. */
    private static String swapOwner(Block replacement) {
        var active = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        if (active != null) return active.getModId();
        String owner = modIdOf(replacement.getClass());
        return owner != null ? owner : "an unknown mod";
    }

    /** Called from the wrapper constructor: copies modern properties into the legacy fields. */
    public static void initVanilla(Block block, VanillaInfo info) {
        BlockState state = stateOfVanilla(info, 0);
        float hardness = state.getBlock().defaultDestroyTime();
        float resistance = state.getBlock().getExplosionResistance();
        block.mcc$setVanillaProperties(hardness, resistance, state.getLightEmission(), state.canOcclude() ? 255 : 0, state.isRandomlyTicking());
        if (reads(info, state)) MODERN_WRAPPERS.putIfAbsent(state.getBlock(), block);
    }

    /**
     * Whether a block made for {@code info} is what the modern block reads as: 1.7.10's own block of it, or the wrapper named like the modern block. Not a
     * stand-in that a mod's name answers with. One made before {@code Blocks} (a bridged name whose block is not there yet stands on air) answered for all
     * air of the game: no 1.7.10 mod saw air any more, and a climb "until the block is air" went through every int while the server stood still. Air
     * reads as id 0 alone, also where a name leads to no modern block.
     */
    private static boolean reads(VanillaInfo info, BlockState state) {
        if (state.isAir()) return info.legacyId() == 0;
        // two old blocks that are one today: the table says which it reads as (a dead bush, not the tall grass that comes first and looks like one with metadata 0)
        if (info.modern() == null && info.legacyId() >= 0 && !VanillaFlattening.splitsAcrossIds(state.getBlock())) {
            int key = VanillaFlattening.legacyKey(state);
            if (key >= 0) return key >> 4 == info.legacyId();
        }
        return info.modern() == null || info.legacyId() >= 0 || BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(info.legacyName());
    }

    public static Material vanillaMaterial(VanillaInfo info) {
        BlockState s = stateOfVanilla(info, 0);
        if (s.isAir()) return Material.air;
        // Tags (fluid tags too) are not bound while mods load: lava is told by its fluid type. Mods compare materials by identity
        // (Thaumcraft's crucible heats only over Material.lava or Material.fire), so these must be the shared constants.
        if (s.liquid()) return s.getFluidState().getType().isSame(net.minecraft.world.level.material.Fluids.LAVA) ? Material.lava : Material.water;
        // Block tags are not bound while mods load, so the material comes from the block's class, sound and name.
        var block = s.getBlock();
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (block instanceof net.minecraft.world.level.block.BaseFireBlock) return Material.fire;
        if (block instanceof net.minecraft.world.level.block.NetherPortalBlock || block instanceof net.minecraft.world.level.block.EndPortalBlock) return Material.portal;
        if (block instanceof net.minecraft.world.level.block.TntBlock) return Material.tnt;
        if (block instanceof net.minecraft.world.level.block.CactusBlock) return Material.cactus;
        if (block instanceof net.minecraft.world.level.block.WebBlock) return Material.web;
        if (block instanceof net.minecraft.world.level.block.CakeBlock) return Material.cake;
        if (block instanceof net.minecraft.world.level.block.AnvilBlock) return Material.anvil;
        if (block instanceof net.minecraft.world.level.block.piston.PistonBaseBlock || block instanceof net.minecraft.world.level.block.piston.PistonHeadBlock) return Material.piston;
        if (block instanceof net.minecraft.world.level.block.CarpetBlock) return Material.carpet;
        if (block instanceof net.minecraft.world.level.block.SpongeBlock || block instanceof net.minecraft.world.level.block.WetSpongeBlock) return Material.sponge;
        if (block instanceof net.minecraft.world.level.block.DragonEggBlock) return Material.dragonEgg;
        if (path.equals("packed_ice") || path.equals("blue_ice")) return Material.packedIce;
        if (block instanceof net.minecraft.world.level.block.IceBlock || path.equals("ice")) return Material.ice;
        if (block instanceof net.minecraft.world.level.block.SnowLayerBlock) return Material.snow;
        if (path.equals("snow_block")) return Material.craftedSnow;
        if (path.equals("pumpkin") || path.equals("carved_pumpkin") || path.equals("jack_o_lantern") || path.equals("melon")) return Material.gourd;
        if (block instanceof net.minecraft.world.level.block.RedstoneLampBlock) return Material.redstoneLight;
        if (block instanceof net.minecraft.world.level.block.RedStoneWireBlock || block instanceof net.minecraft.world.level.block.DiodeBlock
                || block instanceof net.minecraft.world.level.block.LeverBlock || block instanceof net.minecraft.world.level.block.ButtonBlock
                || block instanceof net.minecraft.world.level.block.TorchBlock) {
            return Material.circuits;
        }
        var sound = s.getSoundType();
        if (block instanceof net.minecraft.world.level.block.LeavesBlock) return Material.leaves;
        if (block instanceof net.minecraft.world.level.block.SpreadingSnowyDirtBlock) return Material.grass;
        if (block instanceof net.minecraft.world.level.block.ColoredFallingBlock || path.endsWith("sand") && !path.contains("stone")) return Material.sand;
        if (sound == net.minecraft.world.level.block.SoundType.WOOL) return Material.cloth;
        if (path.equals("dirt") || path.equals("coarse_dirt") || path.equals("podzol") || path.equals("farmland") || path.equals("dirt_path")
                || path.equals("rooted_dirt")) {
            return Material.ground;
        }
        if (path.equals("clay")) return Material.clay;
        if (path.equals("gravel")) return Material.sand;
        if (sound == net.minecraft.world.level.block.SoundType.WOOD && block.defaultBlockState().blocksMotion()) return Material.wood;
        if (s.canBeReplaced() && !s.blocksMotion()) return Material.vine;
        if (!s.blocksMotion()) return Material.plants;
        if (s.getSoundType() == net.minecraft.world.level.block.SoundType.GLASS) return Material.glass;
        if (s.getSoundType() == net.minecraft.world.level.block.SoundType.METAL) return Material.iron;
        if (s.getSoundType() == net.minecraft.world.level.block.SoundType.WOOD) return Material.wood;
        return Material.rock;
    }

    private static BlockState stateOfVanilla(VanillaInfo info, int meta) {
        if (info.modern() instanceof net.minecraft.world.level.block.Block b) return b.defaultBlockState();
        return info.legacyId() >= 0 ? VanillaFlattening.state(info.legacyId(), meta) : Blocks.AIR.defaultBlockState();
    }

    // ------------------------------------------------------------------ mod registration

    private static final java.util.Set<String> DERIVED_NAMES = new java.util.HashSet<>();

    /**
     * The registry name of a block a 1.4.7/1.5.2 mod registered without one: its unlocalized name, which the numeric-id versions never needed to be unique
     * (ExtrabiomesXL's four quarter logs are four blocks all named extrabiomes.log.quarter; the duplicates were dropped, so 2x2 trees were built of one block's
     * bark corner on every side, #357). A later block with a taken name gets its id appended.
     */
    public static synchronized String uniqueDerivedName(Block block, String name) {
        LegacyModContainer1710 owner = LegacyModContainer1710.active();
        if (DERIVED_NAMES.add((owner == null ? "" : owner.record().contentId) + ":" + name)) return name;
        int legacyId = legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(block);
        return name + "." + (legacyId >= 0 ? legacyId : nextId);
    }

    /**
     * The own name of legacy content with the given name key ({@code tile.x}, {@code item.x}) for a numbered id (core/NameMappings): its English
     * name (the jar's en_US lang file, or a name registered in code before the content), else the key itself; NameMappings makes the path.
     */
    public static String ownName(String unlocalized) {
        return org.kylebeep.legacyconnector.core.NameMappings.nameOfKey(unlocalized);
    }

    /**
     * The own name of an item's damage value for its id: its English name when that tells it apart from damage 0; else its display name
     * (a mod that names its subtypes in {@code getItemStackDisplayName}, a colour or tier in front of one shared name key) when that does;
     * else the shared English name (the subtype then keeps a number: nothing names it).
     */
    public static String subtypeOwnName(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta) {
        Block of = item instanceof ItemBlock ib ? ib.mcc$block() : null;
        String early = nameBeforeItIsSet(item, meta, of != null ? nameOf(of) : ItemBridge.nameOf(item));
        if (early != null) return early;
        String own = ownName(unlocalized(item, meta));
        if (own != null && !own.equals(ownName(unlocalized(item, 0)))) return own;
        String display = displayPath(item, meta);
        if (display != null && !display.equals(displayPath(item, 0))) return display;
        return own;
    }

    /**
     * The English name of a subtype whose block or item registers itself inside {@code setBlockName}/{@code setUnlocalizedName}: it has no name
     * yet, so its key is {@code tile.null1}. Nearly every mod registers it under that same name, so the lang file is asked with the registered
     * one. Null when it has a name, or the lang file has no text for that key: then the subtype is numbered in the first start of a game folder
     * and named from the second on ({@link ItemBridge#learnSubtypeNames}), and a folder of each kind cannot join the other.
     */
    static String nameBeforeItIsSet(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta, String registered) {
        if (registered == null) return null;
        Block of = item instanceof ItemBlock ib ? ib.mcc$block() : null;
        for (String name : new String[] {registered.substring(registered.indexOf(':') + 1), registered}) {
            java.util.function.Supplier<String> ask = () -> {
                String own = org.kylebeep.legacyconnector.core.NameMappings.englishPath(unlocalized(item, meta));
                return own == null || own.equals(org.kylebeep.legacyconnector.core.NameMappings.englishPath(unlocalized(item, 0))) ? null : own;
            };
            String own = of != null ? of.mcc$unnamedAs(name, ask) : item.mcc$unnamedAs(name, ask);
            if (own != null) return own;
        }
        return null;
    }

    /** The name key of an item's damage value when it differs from damage 0's (null when every subtype shares one). */
    public static String subtypeKey(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta) {
        String key = unlocalized(item, meta);
        return key != null && !key.equals(unlocalized(item, 0)) ? org.kylebeep.legacyconnector.core.NameMappings.keyWithoutName(key) : null;
    }

    private static String unlocalized(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta) {
        try {
            return item.getUnlocalizedName(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The id path of an item stack's display name (formatting codes dropped), null when the mod cannot name it yet. */
    private static String displayPath(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta) {
        try {
            String name = item.getItemStackDisplayName(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta));
            if (name == null) return null;
            return org.kylebeep.legacyconnector.core.NameMappings.ownPath(name.replaceAll("§.", ""));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** An id a block or an item already has. */
    public static boolean idTaken(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.ITEM.containsKey(id);
    }

    /**
     * The mod id a mod handed to {@code GameRegistry.registerItem/registerBlock}, as far as it counts: Forge 1.7 dropped it and named everything after the
     * mod that is loading ({@code GameData.addPrefix}), so a mod that names another mod there still gets its own prefix. Before 1.7 it was the prefix, and
     * while no mod is active it is the only hint.
     */
    public static String givenModId(String modId) {
        LegacyModContainer1710 active = LegacyModContainer1710.active();
        return active != null && active.record().version.startsWith("1.7") ? null : modId;
    }

    /** Worlds saved while {@link #givenModId} counted hold the other mod's namespace: those ids lead to what is registered now. */
    public static void aliasGivenModId(Item item, Block block, String modId) {
        if (modId == null || givenModId(modId) != null) return;
        String given = Ids.modernModId(org.kylebeep.legacyconnector.core.LegacyMods.contentId(modId));
        if (item != null) for (net.minecraft.world.item.Item modern : List.copyOf(item.mcc$variants.values())) aliasNamespace(BuiltInRegistries.ITEM, modern, given);
        if (block != null && block.mcc$modern instanceof net.minecraft.world.level.block.Block modern) {
            aliasNamespace(BuiltInRegistries.BLOCK, modern, given);
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(modern);
            if (BuiltInRegistries.ITEM.containsKey(id)) aliasNamespace(BuiltInRegistries.ITEM, BuiltInRegistries.ITEM.get(id), given);
        }
    }

    private static <T> void aliasNamespace(net.minecraft.core.Registry<T> registry, T entry, String namespace) {
        ResourceLocation id = entry == null ? null : registry.getKey(entry);
        if (id != null && registry.containsKey(id) && registry.get(id) == entry) aliasRenamed(registry, ResourceLocation.fromNamespaceAndPath(namespace, id.getPath()), id);
    }

    public static void register(Block block, Class<? extends ItemBlock> itemClass, String name, String modId, Object[] itemArgs) {
        // another version's add-on's block that extends a mod's block registers when that version's registry gets it (Hybrids1710), not from
        // the parent's constructor (a 1.7.10 mod's setBlockName registering itself)
        if (Hybrids1710.heldBack(block, name)) return;
        // a block of a numeric-id version that took another block's id (cleared, then constructed there) holds that block's place: no block of its own
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.BlockSwaps164.adoptOnRegister(block)) return;
        CONSTRUCTED_BY.put(block, constructingClass());
        registerLocked(block, itemClass, name, modId, itemArgs);
    }

    /**
     * Per registered mod block, the mod class that made it (the first caller outside the block's own constructors and this layer: Botania's
     * {@code ModBlocks}). Its static fields are what a mod's later release registered from (1.12.2 Botania's registry event registered what its
     * {@code ModBlocks} fields held), which {@link Hybrids1710#registerUnclaimed} reads.
     */
    private static final java.util.Map<Block, Class<?>> CONSTRUCTED_BY = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private static Class<?> constructingClass() {
        return WALKER.walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !Block.class.isAssignableFrom(c) && !c.getName().startsWith("legacyconnector.") && !c.getName().startsWith("org.kylebeep.")
                        && !c.getName().startsWith("java.") && !c.getName().startsWith("jdk."))
                .findFirst().orElse(null));
    }

    /**
     * Two mods of one jar whose content goes by one mod's id ({@code LegacyModRecord.contentId}) may each have a block of the same name: the second
     * one's gets its mod's id behind it instead of being dropped.
     */
    static String ownInSharedDomain(LegacyModContainer1710 owner, String domain, String name, java.util.function.Predicate<String> known) {
        if (owner == null || owner.record().contentId.equals(owner.record().legacyId) || !known.test(domain + ":" + name)) return name;
        return name + "_" + owner.record().legacyId;
    }

    /** The mod class that made {@code block} when it registered, or null. */
    static Class<?> constructedBy(Block block) {
        return block == null ? null : CONSTRUCTED_BY.get(block);
    }

    private static synchronized void registerLocked(Block block, Class<? extends ItemBlock> itemClass, String name, String modId, Object[] itemArgs) {
        if (NAMES.containsKey(block)) {
            LOG.warn("Legacy block {} registered twice (as {})", block, name);
            return;
        }
        if (name == null) {
            // 1.5.2 and 1.6.4 let a mod register a block under its unlocalized name or no name at all (FML derived one)
            String unlocalized = block.getUnlocalizedName();
            name = unlocalized != null && !unlocalized.isEmpty() ? unlocalized.replaceFirst("^tile\\.", "") : block.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
            // a block that was never named (Applied Energistics 1 registers its multi-blocks with a null name): the id its mod gave it
        }
        if (name.equals("null") && legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(block) >= 0) name = "block" + legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(block);
        LegacyModContainer1710 owner = LegacyModContainer1710.active();
        // Immibis Core registers the blocks of every Immibis mod from its own code, so no mod is "active" then: the mod whose package holds the
        // block's class owns it (otherwise RedLogic's gates would be minecraft:redlogic.gates).
        org.kylebeep.legacyconnector.core.LegacyModRecord byPackage = owner == null && modId == null ? ownerByPackage(block.getClass()) : null;
        String legacyDomain = modId != null ? org.kylebeep.legacyconnector.core.LegacyMods.contentId(modId) : owner != null ? owner.record().contentId
                : byPackage != null ? byPackage.contentId : "minecraft";
        name = ownInSharedDomain(owner, legacyDomain, name, BY_NAME::containsKey);
        // a mod passing its own id gets its own namespace too (a copy next to another version's copy has its own, LegacyModRecord.modernId)
        String namespace = owner != null && (modId == null || modId.equalsIgnoreCase(owner.record().legacyId)) ? owner.record().modernId
                : byPackage != null ? byPackage.modernId : Ids.modernModId(legacyDomain);
        ResourceLocation derivedId = ResourceLocation.fromNamespaceAndPath(namespace, Ids.normalizePath(name).replace('/', '_'));
        // a mapping list may give an unreadable name a readable one (blocks.names, core/NameMappings); the derived id stays an alias
        ResourceLocation id = org.kylebeep.legacyconnector.core.NameMappings.mappedOrOwnName(org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM,
                derivedId, legacyDomain, () -> ownName(block.getUnlocalizedName()),
                () -> org.kylebeep.legacyconnector.core.NameMappings.formerNameOfKey(block.getUnlocalizedName()), BlockBridge::idTaken, derivedId.getPath(), name);
        String legacyName = legacyDomain + ":" + name;
        // another block's id (names that differ only in what a modern id cannot say): an id of its own, unless the very name was registered
        // before (the first then stays)
        if (!BY_NAME.containsKey(legacyName) && BuiltInRegistries.BLOCK.containsKey(id) && BuiltInRegistries.BLOCK.get(id) instanceof LegacyBlockAdapter) {
            id = LegacyRegistrar.ownId(id);
        }

        LegacyBlockAdapter adapter = (LegacyBlockAdapter) LegacyRegistrar.register(BuiltInRegistries.BLOCK, id, (net.minecraft.world.level.block.Block) LegacyBlockAdapter.create(block));
        if (!id.equals(derivedId)) {
            aliasRenamed(BuiltInRegistries.BLOCK, derivedId, id);
            aliasRenamed(BuiltInRegistries.ITEM, derivedId, id); // its item block keeps the block's id
        }
        block.mcc$modern = adapter.block();
        BY_NAME.put(legacyName, block);
        NAMES.put(block, legacyName);
        int numeric = nextId++;
        if (numeric >= 2256 && numeric <= 2267) {
            nextId = 2268;
            numeric = nextId++;
        }
        for (var world = Numbers1710.now; world != null && world.blocks().at(numeric) != 0; ) numeric = nextId++; // only when registered into an open world
        BY_ID.put(numeric, block);
        IDS.put(block, numeric);
        block.mcc$registeredIdPlusOne = numeric + 1;
        IdCache.invalidate();
        MOD_BLOCKS.add(block);
        VanillaEquivalents.consider(block, legacyName);
        org.kylebeep.legacyconnector.compat.backport.BackportStandIns1710.registered(block, legacyName);
        registerDeepVariant(block, adapter, id);
        if (GENERATOR_MODS.contains(namespace)) considerHiddenOre(block, namespace);

        if (itemClass != null) {
            ItemBlock item = instantiateItemBlock(itemClass, block, itemArgs);
            if (item != null) ItemBridge.registerBlockItem(item, block, id, legacyName);
        }
    }

    /**
     * The registered block whose name, compared without case, underscores and dots, is {@code namespace:path}: how another version names it
     * (1.12.2 Botania's {@code botania:terraplate} for 1.7.10's {@code Botania:terraPlate}). Null when none.
     */
    static synchronized Block byLooseName(String namespace, String path) {
        String want = loose(path);
        for (Map.Entry<String, Block> e : BY_NAME.entrySet()) {
            String n = e.getKey();
            int c = n.indexOf(':');
            if (c < 0 || !loose(n.substring(c + 1)).equals(want)) continue;
            String domain = n.substring(0, c);
            if (domain.equalsIgnoreCase(namespace) || Ids.modernModId(domain).equals(namespace)) return e.getValue();
        }
        return null;
    }

    private static String loose(String s) {
        return s.replace("_", "").replace(".", "").toLowerCase(java.util.Locale.ROOT);
    }

    /** A plain item block for a registered block that has none (another version's add-on's item block of it); answers its modern item. */
    static net.minecraft.world.item.Item plainItemBlock(Block block) {
        var modern = modernBlock(block);
        var existing = net.minecraft.world.item.Item.BY_BLOCK.get(modern);
        if (existing != null && existing != net.minecraft.world.item.Items.AIR) return existing;
        String legacyName;
        synchronized (BlockBridge.class) {
            legacyName = NAMES.get(block);
        }
        ItemBlock item = instantiateItemBlock(ItemBlock.class, block, new Object[0]);
        if (item == null || legacyName == null) return null;
        ItemBridge.registerBlockItem(item, block, BuiltInRegistries.BLOCK.getKey(modern), legacyName);
        var made = net.minecraft.world.item.Item.BY_BLOCK.get(modern);
        return made != null && made != net.minecraft.world.item.Items.AIR ? made : ItemBridge.toModern(item, 1, 0).getItem();
    }

    /** Old id -> renamed id in a registry (a renamed legacy block or item, core/NameMappings): existing worlds and recipes resolve. */
    static void aliasRenamed(net.minecraft.core.Registry<?> registry, ResourceLocation old, ResourceLocation now) {
        if (!aliasable(old, now, registry::containsKey, registry::resolve)) return;
        // a block of that id gets its own item under it later: an alias would hand that item's id to this one (core/NameMappings moves a
        // subtype aside when its numbered id is another block's)
        if (registry == BuiltInRegistries.ITEM && BuiltInRegistries.BLOCK.containsKey(old)) return;
        try {
            registry.addAlias(old, now);
        } catch (RuntimeException e) {
            // never fail a registration over an alias (NeoForge 21.1.222 throws IllegalStateException for a loop)
            LOG.warn("Could not alias {} to {}: {}", old, now, e.getMessage());
        }
    }

    /**
     * Whether {@code old -> now} may be added: not a self alias, {@code old} is no registered entry, the alias is not there already
     * (a block item asks for the pair its block asked for before; NeoForge 21.1.222 reports that as a loop) and {@code now} does not lead back to {@code old}.
     */
    static boolean aliasable(ResourceLocation old, ResourceLocation now, java.util.function.Predicate<ResourceLocation> registered,
            java.util.function.UnaryOperator<ResourceLocation> resolve) {
        if (old.equals(now) || registered.test(old)) return false;
        if (now.equals(resolve.apply(old))) return false;
        return !old.equals(resolve.apply(now));
    }

    /**
     * Forge 1.5.2/1.6.4 blocks that a mod constructed (which put them in {@code Block.blocksList}) and never passed to
     * {@code GameRegistry.registerBlock}: the game still had them, with whatever item the mod wrote to {@code Item.itemsList}
     * (Forestry's ore block). They are registered under their unlocalized name, for the mod whose phase constructed them ({@link #implicitOwner}).
     */
    public static synchronized int registerImplicit() {
        int[] total = {0};
        legacyconnector.v1_6_4.net.minecraft.util.Ids.inEachSpace(() -> total[0] += registerImplicitInSpace());
        implicitSweepDone = true;
        return total[0];
    }

    /**
     * The blocks whose mod already wrote their own item into {@code Item.itemsList} (Forestry's ore block, which it never passes to registerBlock) are
     * registered when every mod's init is done, before any postInit: the game had their items from the constructor on, and a mod that reads them in
     * postInit (Thermal Expansion builds its pulverizer recipes from the ore dictionary there, where the ore stacks of such a block still had no item
     * and were dropped, #248 #382). Blocks without an item of their own wait for the end-of-loading sweep, as their mods may still register them.
     */
    public static synchronized int registerImplicitDeclared() {
        int[] total = {0};
        legacyconnector.v1_6_4.net.minecraft.util.Ids.inEachSpace(() -> total[0] += registerImplicitInSpace(true));
        return total[0];
    }

    private static int registerImplicitInSpace() {
        return registerImplicitInSpace(false);
    }

    private static int registerImplicitInSpace(boolean declaredOnly) {
        boolean numeric = false;
        for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) numeric |= m.version.equals("1.6.4") || m.version.equals("1.5.2") || m.version.equals("1.4.7");
        if (!numeric) return 0;
        int count = 0;
        Block[] list = legacyconnector.v1_6_4.net.minecraft.util.Ids.blocksList();
        for (int id = 1; id < list.length; id++) {
            Block block = list[id];
            if (block == null || block.mcc$modern != null || block.mcc$vanilla != null || NAMES.containsKey(block)) continue;
            if (declaredOnly && !(legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id) instanceof ItemBlock own && own.mcc$block() == block)) continue;
            if (registerImplicitOne(block, id)) count++;
        }
        if (count > 0) LOG.info("Registered {} legacy block(s) that their mods never registered (the numeric id table had them)", count);
        return count;
    }

    /** Set once the end-of-loading sweep ran: registries are frozen after it, so nothing registers on demand any more. */
    private static boolean implicitSweepDone;

    /**
     * A legacy block of an id-based version that its mod constructed and never registered, asked for its item (Mystcraft builds
     * {@code new ItemStack(block, 1, 0)} of a fluid block in postInit): the 1.6.4 game had an item for every block id. While registries are
     * open (mods loading) it is registered now, as the end-of-loading sweep would, so the mod gets the item it asked for. Needs the
     * block's name to be set (a mod names it right after constructing it); an unnamed block stays unregistered (the stack binds later).
     */
    public static synchronized boolean registerImplicitNow(Block block) {
        if (implicitSweepDone || block == null || block.mcc$vanilla != null || !hasIdBasedMods()) return false;
        int id = legacyconnector.v1_6_4.net.minecraft.util.Ids.claimedBlockId(block);
        if (id <= 0 || legacyconnector.v1_6_4.net.minecraft.util.Ids.block(id) != block) return false;
        // a block whose mod wrote its own ItemBlock into Item.itemsList (Item.itemsList[id] = new ItemBlock(id - 256): Mystcraft's crystal, Forestry's
        // ore) had that item from then on, and the mod may build stacks of it in the same phase (Mystcraft's symbols, in its init): registered now
        // with that item, as registerImplicitDeclared does for the rest after every init
        if (block.mcc$modern == null && !NAMES.containsKey(block)
                && legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id) instanceof ItemBlock own && own.mcc$block() == block) {
            return registerImplicitOne(block, id) && ItemBridge.fromBlock(block) != null;
        }
        // otherwise only fluid blocks (Mystcraft's): they register as blocks without an item. Any other block may still be registered by its mod with an ItemBlock class
        // of its own (Forestry's subtype items) after it asked for the item; registering it here first took that class away and dropped 30 items.
        if (block.getMaterial() == null || !block.getMaterial().isLiquid()) return false;
        if (block.mcc$modern != null) return ensureItemBlock(block, id);
        // A block the mod has not registered yet is left alone here: mods build stacks of their blocks before they call
        // GameRegistry.registerBlock(block, itemClass), and registering it now with a plain ItemBlock would drop that item class and its
        // subtypes (Forestry 1.4.7 lost 30 items that way). Blocks nobody registers are still picked up by the end-of-loading sweep.
        return false;
    }

    private static boolean hasIdBasedMods() {
        for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (m.version.equals("1.6.4") || m.version.equals("1.5.2") || m.version.equals("1.4.7")) return true;
        }
        return false;
    }

    /**
     * A registered block of an id-based version without an item (a fluid block, which registers as a block only): 1.6.4 had an ItemBlock for every
     * block id, and mods build stacks of such blocks. Its item (the one the mod put in {@code Item.itemsList}, else a plain ItemBlock) is registered now.
     */
    private static boolean ensureItemBlock(Block block, int id) {
        String legacyName = NAMES.get(block);
        if (legacyName == null || ItemBridge.fromBlock(block) != null) return false;
        try {
            legacyconnector.v1_7_10.net.minecraft.item.Item existing = legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id);
            ItemBlock item = existing instanceof ItemBlock ib && ib.mcc$block() == block ? ib : instantiateItemBlock(ItemBlock.class, block, new Object[0]);
            if (item == null) return false;
            ItemBridge.registerBlockItem(item, block, BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) block.mcc$modern), legacyName);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not give the legacy block {} (id {}) its item: {}", block, id, e.toString());
            return false;
        }
    }

    /** The items the layer made for blocks that had none in the old game. */
    private static final java.util.Set<legacyconnector.v1_7_10.net.minecraft.item.Item> MADE_UP =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * Whether the old game had no such item: its block was constructed by a mod of 1.6.4 or older and never registered (a planted crop, a multiblock part).
     * Creative tabs and item viewers went through {@code Item.itemsList}, so nothing could list it.
     */
    public static boolean hadNoItem(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        return MADE_UP.contains(item);
    }

    private static boolean registerImplicitOne(Block block, int id) {
        org.kylebeep.legacyconnector.core.LegacyModRecord owner = implicitOwner(block);
        if (owner == null) return false;
        String name = block.getUnlocalizedName();
        name = name != null && !name.isEmpty() && !name.equals("tile.null") ? name.replaceFirst("^tile\\.", "") : "block" + id;
        try {
            // a second object under a name its mod already used: told apart by its class, not its number
            if (BY_NAME.containsKey(owner.contentId + ":" + name)) name = name + "_" + block.getClass().getSimpleName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
            for (int n = 2; BY_NAME.containsKey(owner.contentId + ":" + name); n++) name = name.replaceAll("_v\\d+$", "") + "_v" + n;
            legacyconnector.v1_7_10.net.minecraft.item.Item item = legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id);
            boolean hasItemBlock = item instanceof ItemBlock ib0 && ib0.mcc$block() == block;
            // Up to 1.6.4 only registering a block gave it an item (the game's own Block.<clinit> filled Item.itemsList for vanilla blocks alone). A block the
            // mod only constructed gets a plain ItemBlock all the same: commands, drops and pick block of today need one. No list shows it (MADE_UP).
            boolean itemless = item == null;
            register(block, hasItemBlock ? null : ItemBlock.class, name, owner.legacyId, new Object[0]);
            if (hasItemBlock && block.mcc$modern != null) {
                ItemBridge.registerBlockItem((ItemBlock) item, block, BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) block.mcc$modern), NAMES.get(block));
            } else if (!hasItemBlock) {
                legacyconnector.v1_7_10.net.minecraft.item.Item made = ItemBridge.fromBlock(block);
                if (itemless && made != null) MADE_UP.add(made);
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not register the unregistered legacy block {} (id {}): {}", block, id, e.toString());
            return false;
        }
    }

    /**
     * The mod an id-era block or item that was never registered belongs to: the mod whose phase constructed it, as FML 1.4.7-1.6.4 gave the id
     * to the active mod. Only an object made outside any phase falls back to its class's package; an instance of a shim class itself
     * ({@code new Block(id, material)}) names no mod package and has no owner then. The package alone is ambiguous when several mods of a jar
     * share it (each module's main class in one package): the first of them in the mod list took every module's blocks.
     */
    public static org.kylebeep.legacyconnector.core.LegacyModRecord implicitOwner(Object obj) {
        org.kylebeep.legacyconnector.core.LegacyModRecord owner = legacyconnector.v1_6_4.net.minecraft.util.Ids.constructedBy(obj);
        if (owner != null) return owner;
        if (obj.getClass().getName().startsWith("legacyconnector.")) return legacyconnector.v1_6_4.net.minecraft.util.Ids.constructedIn(obj);
        return ownerOf(obj.getClass());
    }

    /**
     * The mod whose code is running, for work done while no mod's phase runs: a mod's static initialiser (its main class is loaded before the mod is active). The nearest
     * main class of a mod on the stack, else the mod of the nearest mod class; null when the game or the layer does the work itself.
     */
    public static org.kylebeep.legacyconnector.core.LegacyModRecord runningMod() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> {
            Class<?> nearest = null;
            for (var it = frames.iterator(); it.hasNext();) {
                Class<?> c = it.next().getDeclaringClass();
                String name = c.getName();
                if (c.getClassLoader() == null || name.startsWith("legacyconnector.") || name.startsWith("org.kylebeep.legacyconnector.") || name.startsWith("java.") || name.startsWith("jdk.")) continue;
                for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) if (name.equals(m.mainClassName)) return m;
                if (name.startsWith("net.minecraft.") || name.startsWith("net.neoforged.") || name.startsWith("cpw.mods.")) break;
                if (nearest == null) nearest = c;
            }
            return nearest == null ? null : ownerOf(nearest);
        });
    }

    /** Id of the legacy mod that owns {@code cls} (its package, else the longest shared package prefix), or null. */
    public static String modIdOf(Class<?> cls) {
        org.kylebeep.legacyconnector.core.LegacyModRecord m = ownerByPackage(cls);
        if (m == null) m = ownerOf(cls);
        return m == null ? null : m.legacyId;
    }

    /** The legacy mod whose main class lives in the package of (or above) {@code cls}; null when no mod's own package contains it. */
    static org.kylebeep.legacyconnector.core.LegacyModRecord ownerByPackage(Class<?> cls) {
        String name = cls.getName();
        org.kylebeep.legacyconnector.core.LegacyModRecord best = null;
        int bestLen = 0;
        for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            String main = m.mainClassName;
            int dot = main == null ? -1 : main.lastIndexOf('.');
            if (dot <= 0) continue;
            String pkg = main.substring(0, dot + 1);
            if (pkg.indexOf('.') != pkg.lastIndexOf('.') && name.startsWith(pkg) && pkg.length() > bestLen) {
                best = m;
                bestLen = pkg.length();
            }
        }
        return best;
    }

    /** The legacy mod whose main class shares the longest package prefix with {@code cls}; of several, one of the class's own jar. */
    static org.kylebeep.legacyconnector.core.LegacyModRecord ownerOf(Class<?> cls) {
        return ofOwnJar(closestByPackage(cls.getName(), org.kylebeep.legacyconnector.core.LegacyMods.all()), cls.getModule().getName());
    }

    /** The mods {@link #ownerOf} chooses from: before that choice was made by the jar, any of them could be the owner. */
    static java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> possibleOwners(Class<?> cls) {
        return closestByPackage(cls.getName(), org.kylebeep.legacyconnector.core.LegacyMods.all());
    }

    private static org.kylebeep.legacyconnector.core.LegacyModRecord ofOwnJar(java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> mods, String module) {
        if (mods.size() > 1 && module != null) {
            for (var m : mods) {
                try {
                    if (m.container != null && module.equals(m.container.getModInfo().getOwningFile().moduleName())) return m;
                } catch (RuntimeException e) {
                    // a mod without a file of its own
                }
            }
        }
        return mods.isEmpty() ? null : mods.get(0);
    }

    /** The mods whose main class shares the longest package prefix with the class {@code name}, in the order of {@code mods}. */
    static java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> closestByPackage(String name, java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> mods) {
        java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> best = new java.util.ArrayList<>();
        int bestLen = -1;
        for (var m : mods) {
            String main = m.mainClassName == null ? "" : m.mainClassName;
            int i = 0;
            int n = Math.min(main.length(), name.length());
            int lastDot = 0;
            while (i < n && main.charAt(i) == name.charAt(i)) {
                if (main.charAt(i) == '.') lastDot = i;
                i++;
            }
            if (lastDot < bestLen) continue;
            if (lastDot > bestLen) best.clear();
            bestLen = lastDot;
            best.add(m);
        }
        return best;
    }

    /**
     * Ores that generate deep (legacy y=0 is modern y=-64) get a deepslate twin, placed instead of the ore where the rock is
     * deepslate. The twin is the same legacy block (drops, hardness, behaviour), without an item of its own.
     */
    private static void registerDeepVariant(Block block, LegacyBlockAdapter adapter, ResourceLocation id) {
        if (!isOre(block, id.getPath()) || adapter instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost) return;
        // a twin only for stone ores: the registry name and the block's unlocalized name may say another ground (nether_, end_, sand...)
        if (groundByName(block, id.getPath()) != null) {
            NON_STONE.add(block);
            skippedTwin(id);
            return;
        }
        // decided after postInit, when the mod's generators have said what they replace (a nether ore the name does not betray)
        NAMED_CANDIDATES.add(new Object[] {block, adapter, id});
    }

    /** Ores a world generator puts into rock other than stone (or whose names say so): no deepslate twin unless a generator also uses stone. */
    private static final SharedIdentityMap<Block, Boolean> NON_STONE_KNOWN = new SharedIdentityMap<>();
    private static final java.util.Set<Block> NON_STONE = java.util.Collections.newSetFromMap(NON_STONE_KNOWN);
    /** Ores a generator puts into stone. */
    private static final SharedIdentityMap<Block, Boolean> STONE_KNOWN = new SharedIdentityMap<>();
    private static final java.util.Set<Block> STONE_GENERATED = java.util.Collections.newSetFromMap(STONE_KNOWN);
    private static final List<Object[]> NAMED_CANDIDATES = new ArrayList<>();

    /** Whether the ore's host rock is known not to be stone (names or generator target). */
    public static boolean nonStoneHost(Block block) {
        return NON_STONE.contains(block) && !STONE_GENERATED.contains(block);
    }

    /** The ground the block's names say ({@link org.kylebeep.legacyconnector.v1_12_2.bridge.OreHost#of}), or null for stone. */
    static String groundByName(Block block, String path) {
        List<String> texts = new ArrayList<>();
        texts.add(path);
        try {
            String n = block.getUnlocalizedName();
            if (n != null) texts.add(n);
        } catch (RuntimeException | LinkageError e) {
            // the registry name alone
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.OreHost.of(texts, null);
    }

    /** A block that gets no twin keeps saved worlds readable: a twin id of an earlier build reads as the plain ore. */
    private static void skippedTwin(ResourceLocation id) {
        ResourceLocation twin = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_deepslate");
        aliasRenamed(BuiltInRegistries.BLOCK, twin, id);
        org.kylebeep.legacyconnector.core.TwinNames.note("1.7.10", BuiltInRegistries.BLOCK, twin, id);
    }

    /**
     * When every block and item is there: the deepslate names an earlier build may have given this block, its subtypes and their items, and which nothing has
     * now ({@link org.kylebeep.legacyconnector.core.TwinNames#dropped}).
     */
    public static synchronized void formerTwins() {
        int known = 0;
        for (Block block : MOD_BLOCKS) {
            try {
                if (!(block.mcc$modern instanceof LegacyBlockAdapter base) || base.isDeepVariant() || base.isFlattenedMember()) continue;
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(base.block());
                if (id.getNamespace().equals("minecraft") || !BuiltInRegistries.BLOCK.containsKey(id)) continue;
                ItemBlock item = Item.getItemFromBlock(block) instanceof ItemBlock ib ? ib : null;
                if (mayHaveHadTwin(block, base, id, item)) known += formerTwins(base, id, item == null ? java.util.Map.of() : item.mcc$variants,
                        item == null ? d -> d : item::getMetadata);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("The former deepslate names of {} are not known: {}", block.getClass().getName(), e.toString());
            }
        }
        if (known > 0) LOG.info("{} deepslate name(s) that earlier builds may have saved read as what they were made from", known);
    }

    /** Whether any build's rule could have taken the block for an ore: rock that is called or listed as one, or of a mod with a world generator. */
    private static boolean mayHaveHadTwin(Block block, LegacyBlockAdapter base, ResourceLocation id, ItemBlock item) {
        if (base.deepVariant() != null || NON_STONE.contains(block)) return true;
        if (block.getMaterial() != Material.rock && block.getMaterial() != Material.iron) return false;
        if (GENERATOR_MODS.contains(id.getNamespace()) || oreNamed(block, id.getPath()) || org.kylebeep.legacyconnector.core.TwinNames.soundsLikeOre(id)) return true;
        if (item == null) return false;
        for (int damage : item.mcc$variants.keySet()) {
            for (int ore : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreIDs(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, damage))) {
                if (legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreName(ore).startsWith("ore")) return true;
            }
        }
        return false;
    }

    /** @param placed the metadata the item of a damage value places */
    static int formerTwins(LegacyBlockAdapter base, ResourceLocation id, java.util.Map<Integer, ? extends net.minecraft.world.item.Item> items,
            java.util.function.IntUnaryOperator placed) {
        ResourceLocation form = id.withSuffix(org.kylebeep.legacyconnector.core.TwinNames.SUFFIX);
        int known = formerTwin(BuiltInRegistries.BLOCK, form, id, id);
        java.util.Set<Integer> numbers = new java.util.TreeSet<>();
        for (LegacyBlockAdapter member : base.members()) numbers.add(member.keyMeta());
        for (int damage : items.keySet()) numbers.add(org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.meta(placed.applyAsInt(damage)));
        for (int meta : numbers) {
            if (meta == 0) continue;
            ResourceLocation numbered = form.withSuffix("_" + meta);
            net.minecraft.world.level.block.Block now = base.stateForMeta(meta).getBlock();
            if (now == base.block() && !BuiltInRegistries.BLOCK.containsKey(numbered)) {
                // the subtype has no block of its own now: its block was saved without a metadata when it had only the one
                org.kylebeep.legacyconnector.core.SwappedNames.add(numbered, saved -> base.stateForMeta(saved == 0 ? meta : saved));
                org.kylebeep.legacyconnector.core.TwinNames.note("1.7.10", BuiltInRegistries.BLOCK, numbered, id);
                known++;
            } else known += formerTwin(BuiltInRegistries.BLOCK, numbered, BuiltInRegistries.BLOCK.getKey(now), id);
        }
        for (net.minecraft.world.item.Item item : items.values()) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
            known += formerTwin(BuiltInRegistries.ITEM, itemId.withSuffix(org.kylebeep.legacyconnector.core.TwinNames.SUFFIX), itemId, itemId);
        }
        return known;
    }

    private static int formerTwin(net.minecraft.core.Registry<?> registry, ResourceLocation form, ResourceLocation now, ResourceLocation stem) {
        return org.kylebeep.legacyconnector.core.TwinNames.dropped("1.7.10", registry, form, now, stem) ? 1 : 0;
    }

    /** After postInit, before the subtype blocks are made: the twins of the name-detected ores whose generators did not say another rock. */
    public static synchronized void registerNamedTwins() {
        List<Object[]> todo = new ArrayList<>(NAMED_CANDIDATES);
        NAMED_CANDIDATES.clear();
        for (Object[] c : todo) {
            Block block = (Block) c[0];
            ResourceLocation id = (ResourceLocation) c[2];
            if (nonStoneHost(block)) {
                skippedTwin(id);
                continue;
            }
            if (((LegacyBlockAdapter) c[1]).deepVariant() != null) continue;
            registerDeepVariantUnchecked(block, (LegacyBlockAdapter) c[1], id);
        }
    }

    private static void registerDeepVariantUnchecked(Block block, LegacyBlockAdapter adapter, ResourceLocation id) {
        try {
            LegacyBlockAdapter twin = LegacyBlockAdapter.create(block);
            ResourceLocation twinId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_deepslate");
            LegacyRegistrar.register(BuiltInRegistries.BLOCK, twinId, (net.minecraft.world.level.block.Block) twin);
            org.kylebeep.legacyconnector.core.TwinNames.note("1.7.10", BuiltInRegistries.BLOCK, twinId, id);
            adapter.linkDeepVariant(twin);
            DEEP_VARIANTS.add(block);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("No deepslate variant for {}: {}", id, e.toString());
        }
    }

    /**
     * A legacy {@code WorldGenMinable} that puts {@code ore} into stone: the block is an ore whatever its name, material or render type
     * (Xycraft's ore block is not Material.rock and has its own render type), so it gets a deepslate twin too. Called when the generator is
     * built (preInit/init/postInit, while the registries are open); a twin that cannot be registered any more is skipped.
     */
    public static void oreGeneratedInStone(Block ore, Block target) {
        if (ore == null || target == null) return;
        // many mods make a new generator for every vein: once registration is over there is only the note to take, and it is there already
        var known = target != legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone ? NON_STONE_KNOWN : STONE_KNOWN;
        if (!org.kylebeep.legacyconnector.core.LegacyLifecycle.isRegistrationOpen() && known.published(ore) != null) return;
        oreGeneratedInStoneLocked(ore, target);
    }

    private static synchronized void oreGeneratedInStoneLocked(Block ore, Block target) {
        if (target != legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone) {
            NON_STONE.add(ore); // netherrack, end stone, sand, gravel, another mod's rock: the generator says where this ore sits
            return;
        }
        STONE_GENERATED.add(ore);
        if (!(ore.mcc$modern instanceof LegacyBlockAdapter adapter) || adapter.deepVariant() != null || adapter.isDeepVariant()
                || adapter instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost) return;
        if (!org.kylebeep.legacyconnector.core.LegacyLifecycle.isRegistrationOpen()) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(adapter.block());
        if (id == null || BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_deepslate"))) return;
        registerDeepVariantUnchecked(ore, adapter, id);
    }

    /**
     * A full rock (or iron) block registered under an {@code ore...} ore dictionary name: it gets its deepslate twin (the name need not say
     * "ore"). The ore can be one metadata value of a block that also holds machines, so the block may be a {@code BlockContainer} with a
     * renderer of its own as long as the registered value is a full opaque cube without a tile entity (Applied Energistics' Certus ore, #359).
     */
    public static synchronized void oreRegisteredInOreDict(ItemBlock item, int damage, String oreName) {
        Block block = item.mcc$block();
        if (block != null && org.kylebeep.legacyconnector.v1_12_2.bridge.OreHost.of(List.of(oreName), null) != null) {
            NON_STONE.add(block); // oreNetherCopper, oreEndTin, oreSand...: not a stone ore
            return;
        }
        if (block == null) return;
        // a shared multi-metadata ore block with both stone and non-stone subtypes still hosts stone ores
        STONE_GENERATED.add(block);
        if (!(block.mcc$modern instanceof LegacyBlockAdapter adapter) || adapter.deepVariant() != null || adapter.isDeepVariant()) return;
        if (!org.kylebeep.legacyconnector.core.LegacyLifecycle.isRegistrationOpen()) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(adapter.block());
        if (id == null || BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_deepslate"))) return;
        try {
            int meta = damage == legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE ? 0 : org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.meta(item.getMetadata(damage));
            if (block.getMaterial() != Material.rock && block.getMaterial() != Material.iron) return;
            if (block.hasTileEntity(meta)) return;
            if (block.getRenderType() != 0 && !block.isOpaqueCube()) return;
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        registerDeepVariantUnchecked(block, adapter, id);
    }

    private static final List<Supplier<Block>[]> PENDING_ORES = new ArrayList<>();

    /** An id-era {@code new WorldGenMinable(id, ...)} whose ore block is not constructed yet: retried by {@link #flushPendingOreTwins}. */
    @SuppressWarnings("unchecked")
    public static synchronized void oreGeneratedInStoneLater(Supplier<Block> ore, Supplier<Block> target) {
        PENDING_ORES.add(new Supplier[] {ore, target});
    }

    /** After postInit (registration still open): the ores of generators that were built before their block existed get their twin. */
    public static synchronized void flushPendingOreTwins() {
        List<Supplier<Block>[]> todo = new ArrayList<>(PENDING_ORES);
        PENDING_ORES.clear();
        for (Supplier<Block>[] pair : todo) {
            try {
                oreGeneratedInStone(pair[0].get(), pair[1].get());
            } catch (RuntimeException | LinkageError e) {
                // no twin for it
            }
        }
    }

    /**
     * A mod that registers a world generator and has full, ore-hard rock blocks that no name marks as ore (Forestry's one "resources" block with
     * apatite/copper/tin metas, generated by the mod's own vein generator that only builds when the first chunk generates, after the registries
     * closed): its rock blocks get a deepslate twin. A twin is inert where the block is never generated into deepslate. Called for every
     * registered generator while the registries are open.
     */
    public static synchronized void generatorRegistered() {
        LegacyModContainer1710 owner = LegacyModContainer1710.active();
        if (owner == null) return;
        String ns = owner.record().modernId;
        GENERATOR_MODS.add(ns);
        if (!org.kylebeep.legacyconnector.core.LegacyLifecycle.isRegistrationOpen()) return;
        for (Block block : new ArrayList<>(MOD_BLOCKS)) considerHiddenOre(block, ns);
    }

    /** Namespaces of the mods that registered a world generator. */
    private static final java.util.Set<String> GENERATOR_MODS = new java.util.HashSet<>();

    /** Storage-named rock blocks already logged (a block is considered again for each generator its mod registers). */
    private static final java.util.Set<ResourceLocation> STORAGE_NAMED_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static boolean rockOfOreHardness(Block block) {
        if (block.hasTileEntity() || block.getMaterial() != Material.rock || block.getRenderType() != 0) return false;
        float hardness = block.getHardness(0);
        return hardness >= 2.0F && hardness <= 5.0F;
    }

    static void considerHiddenOre(Block block, String ns) {
        if (!(block.mcc$modern instanceof LegacyBlockAdapter adapter) || adapter.deepVariant() != null || adapter.isDeepVariant()
                || adapter instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(adapter.block());
        if (id == null || !id.getNamespace().equals(ns)) return;
        if (nonStoneHost(block) || groundByName(block, id.getPath()) != null) return;
        try {
            if (!rockOfOreHardness(block)) return;
            if (!block.isOpaqueCube()) {
                skippedTwin(id); // an ore fills its place in the rock; a hearth or a pedestal of stone does not
                return;
            }
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        if (storageNamed(block, id.getPath())) {
            // a block of metal or gems is rock of the right hardness, but no ore (no deepslate twin or ore background); an earlier build's twin
            // id reads as the block. Logged: the name alone decides here, so a hidden ore named like a storage block would show up in this line
            if (STORAGE_NAMED_LOGGED.add(id)) LOG.info("No deepslate twin for {}: rock of ore hardness from a mod with a world generator, but its name says a storage block", id);
            skippedTwin(id);
            return;
        }
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_deepslate"))) return;
        registerDeepVariantUnchecked(block, adapter, id);
    }

    /**
     * Whether the registry or unlocalized name says a storage block: "block" as a word ({@code blockUranium}, {@code uranium_block}, {@code tile.block.tin}),
     * or as the start or end of a one-word lowercase name ({@code blockuraniumblock}, {@code tinblock}), or "storage".
     */
    static boolean storageNamed(Block block, String path) {
        List<String> texts = new ArrayList<>();
        texts.add(path);
        try {
            String n = block.getUnlocalizedName();
            if (n != null) texts.add(n);
        } catch (RuntimeException | LinkageError e) {
            // the registry name alone
        }
        for (String text : texts) {
            for (String word : text.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+")) {
                if (word.equals("block") || word.equals("blocks") || word.equals("storage")) return true;
                // "oreredanttrollblock": a one-word name that starts with "ore" is an ore whatever it ends in (a storage block is named for its metal)
                if (word.length() > 8 && word.startsWith("ore")) continue;
                if (word.length() > 5 && (word.startsWith("block") || word.endsWith("block"))) return true;
            }
        }
        return false;
    }

    private static final List<Block> DEEP_VARIANTS = new ArrayList<>();

    /** Blocks that have a deepslate twin. */
    public static synchronized List<Block> blocksWithDeepVariant() {
        return new ArrayList<>(DEEP_VARIANTS);
    }

    /**
     * A full rock block whose name has "ore" as a word ({@code oreCopper}, {@code copper_ore}, {@code tile.ore.tin}, not {@code core}).
     * The names are checked first: the block's own methods run during registration only for ore-named blocks (RotaryCraft's
     * getRenderType initialises its machine registry, which needs blocks not registered yet: the class failed for good and the mod with it).
     */
    static boolean isOre(Block block, String name) {
        if (!oreNamed(block, name)) return false;
        try {
            // a renderer of its own says renderAsNormalBlock false for a full cube too (one that adds a glow or an overlay, #721): the opaque cube decides
            return block.getMaterial() == Material.rock && (block.getRenderType() == 0 || block.isOpaqueCube());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static boolean oreNamed(Block block, String name) {
        for (Class<?> c = block.getClass(); c != null && c != Block.class; c = c.getSuperclass()) {
            String n = c.getSimpleName();
            if (n.endsWith("Ore") || n.endsWith("Ores") || n.startsWith("BlockOre")) return true;
        }
        for (String word : name.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+")) {
            if (word.equals("ore") || word.equals("ores")) return true;
            // 1.4.7 to 1.6.4 names are one lowercase word ("copperore", "tinore"): a word ending in "ore" (as OreBackgrounds.isOreName)
            if (word.length() > 4 && word.endsWith("ore") && !word.endsWith("store") && !NOT_ORE_WORDS.contains(word)) return true;
        }
        return false;
    }

    /** Words that end in "ore" without being ores. */
    private static final java.util.Set<String> NOT_ORE_WORDS = java.util.Set.of("core", "more", "store", "score", "before", "ignore", "restore",
            "explore", "shore", "chore", "bore", "snore", "pore", "spore", "fore", "adore", "galore", "lore", "sore", "wore", "tore", "yore");

    private static ItemBlock instantiateItemBlock(Class<? extends ItemBlock> cls, Block block, Object[] args) {
        Object[] full = new Object[(args == null ? 0 : args.length) + 1];
        full[0] = block;
        if (args != null) System.arraycopy(args, 0, full, 1, args.length);
        outer:
        for (Constructor<?> c : Declared.constructors(cls)) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != full.length) continue;
            for (int i = 0; i < p.length; i++) {
                if (full[i] != null && !Declared.boxed(p[i]).isInstance(full[i])) continue outer;
            }
            try {
                c.setAccessible(true);
                return (ItemBlock) c.newInstance(full);
            } catch (ReflectiveOperationException e) {
                LOG.error("Could not construct item block {} for {}", cls.getName(), block, e);
                return null;
            }
        }
        // A 1.6.4 ItemBlock subclass takes the id of its block minus 256 where 1.7.10's takes the block (Forge 9.11's registerBlock(block, itemClass, name)).
        for (Constructor<?> c : Declared.constructors(cls)) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != full.length || p[0] != int.class) continue;
            Object[] byId = full.clone();
            byId[0] = legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(block) - 256;
            boolean fits = true;
            for (int i = 1; i < p.length; i++) fits &= byId[i] == null || Declared.boxed(p[i]).isInstance(byId[i]);
            if (!fits) continue;
            try {
                c.setAccessible(true);
                return (ItemBlock) c.newInstance(byId);
            } catch (ReflectiveOperationException e) {
                LOG.error("Could not construct item block {} for {}", cls.getName(), block, e);
                return null;
            }
        }
        // FML 1.6.4's registerBlock(block, itemClass, name) tried the item's (int) constructor and then (int, Block): an ItemBlock subclass that
        // needs its block declares (int id, Block block, extra args...).
        for (Constructor<?> c : Declared.constructors(cls)) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != full.length + 1 || p[0] != int.class || !Declared.boxed(p[1]).isInstance(block)) continue;
            Object[] withId = new Object[p.length];
            withId[0] = legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(block) - 256;
            System.arraycopy(full, 0, withId, 1, full.length);
            boolean fits = true;
            for (int i = 2; i < p.length; i++) fits &= withId[i] == null ? !p[i].isPrimitive() : Declared.boxed(p[i]).isInstance(withId[i]);
            if (!fits) continue;
            try {
                c.setAccessible(true);
                return (ItemBlock) c.newInstance(withId);
            } catch (ReflectiveOperationException e) {
                LOG.error("Could not construct item block {} for {}", cls.getName(), block, e);
                return null;
            }
        }
        LOG.error("No matching constructor on {} for (Block{} extra args)", cls.getName(), args == null ? "" : ", " + args.length);
        return null;
    }

    // ------------------------------------------------------------------ lookups

    /**
     * Makes {@code block} the answer to {@code GameRegistry.findBlock} for {@code legacyName} ("Mod:name"): a stand-in's block for a library
     * hosted at another version ({@code StandIns}); its stacks come from {@code ItemBridge.aliasBlockItem}.
     */
    public static synchronized Block aliasName(String legacyName, Block block) {
        BY_NAME.put(legacyName, block);
        NAMES.putIfAbsent(block, legacyName);
        return block;
    }

    private static final AbsentNames<String> ABSENT = new AbsentNames<>(BY_NAME::changes);

    static int nameChanges() {
        return BY_NAME.changes();
    }

    public static Block byName(String name) {
        String full = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        if (AbsentNames.closed()) {
            Block known = BY_NAME.published(full);
            if (known != null) return known;
            if (ABSENT.has(full)) return null;
        }
        synchronized (BlockBridge.class) {
            Object asked = ABSENT.asking();
            Block found = search(full);
            if (found == null) ABSENT.add(full, asked);
            return found;
        }
    }

    private static Block search(String full) {
        Block b = BY_NAME.get(full);
        if (b != null) return b;
        // Case-insensitive legacy ids ("IC2:blockOre") and modern names of other mods.
        Block ci = BY_NAME.getIgnoreCase(full);
        if (ci != null) return ci;
        String content = org.kylebeep.legacyconnector.core.LegacyMods.contentName(full);
        if (content != null) return byName(content);
        // Configs name blocks by their unlocalized name ("Railcraft:tile.railcraft.ore") where the block was registered as "ore".
        int colon = full.indexOf(':');
        String path = full.substring(colon + 1);
        if (path.startsWith("tile.")) {
            String ns = full.substring(0, colon + 1);
            String bare = path.substring("tile.".length());
            Block stripped = BY_NAME.getIgnoreCase(ns + bare);
            if (stripped == null) {
                int dot = bare.indexOf('.');
                if (dot > 0 && bare.substring(0, dot).equalsIgnoreCase(full.substring(0, colon))) stripped = BY_NAME.getIgnoreCase(ns + bare.substring(dot + 1));
            }
            if (stripped != null) return stripped;
        }
        Block copy = org.kylebeep.legacyconnector.compat.backport.BackportStandIns1710.block(full); // a copy of the game's block its mod no longer registers
        if (copy != null) return copy;
        ResourceLocation rl = ResourceLocation.tryParse(full.toLowerCase(java.util.Locale.ROOT));
        if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) return rawLegacyBlock(org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, rl).defaultBlockState());
        return null;
    }

    public static String nameOf(Block block) {
        String known = AbsentNames.closed() ? NAMES.published(block) : null;
        return known != null ? known : nameOfLocked(block);
    }

    private static synchronized String nameOfLocked(Block block) {
        String n = NAMES.get(block);
        if (n != null) return n;
        if (block != null && block.mcc$vanilla != null) return block.mcc$vanilla.legacyName();
        return block == null ? null : RegistryNamespaced.replacementName(block);
    }

    public static int idOf(Block block) {
        if (block == null) return -1;
        // registered ids live on the block too (written with IDS, never removed): no lock for the common case
        int registered = block.mcc$registeredIdPlusOne;
        if (registered != 0) return worldId(registered - 1);
        if (block.mcc$vanilla == null && RegistryNamespaced.replacedBy(block) instanceof Block original && original != block) return idOf(original);
        // A modern-only block (beehive, bee nest, other modern mods' blocks) gets an id that byId resolves back (its item's
        // where possible, as 1.7.10 ItemBlocks shared their block's id); -1 made Thaumcraft's scans look up a null item.
        // Looked up outside this class's lock (it takes ItemBridge's); remembered until ids or registries change (IdCache).
        if (block.mcc$vanilla == null || block.mcc$vanilla.legacyId() >= 0) return -1;
        int gen = IdCache.generation();
        int cached = IdCache.read(block.mcc$modernIdCache, gen);
        if (cached != Integer.MIN_VALUE) return cached;
        int id = ItemBridge.modernOnlyBlockId(block);
        block.mcc$modernIdCache = IdCache.pack(gen, id);
        return id;
    }

    /** The legacy id registered for a block, or -1 (no modern-only id: ItemBridge.idOf uses it and must not recurse). */
    static int registeredIdOf(Block block) {
        return block == null ? -1 : worldId(block.mcc$registeredIdPlusOne - 1);
    }

    /** The open world's number of a block that has {@code start} while no world is open. */
    private static int worldId(int start) {
        var world = Numbers1710.now;
        return world == null || start < FIRST_MOD_ID ? start : world.blocks().own(start);
    }

    /** All that has a number of its own, for {@link Numbers1710}: mods' blocks as they were registered, and the modern ones that have no item. */
    static java.util.List<org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry> numbered() {
        ensureVanilla();
        java.util.List<org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry> out = new ArrayList<>();
        synchronized (BlockBridge.class) {
            BY_ID.keySet().stream().filter(id -> id >= FIRST_MOD_ID).sorted().forEach(id -> out.add(new org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry(
                    String.valueOf(NAMES.get(BY_ID.get(id))), false, id, id, org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.LOW)));
        }
        for (var modern : BuiltInRegistries.BLOCK) {
            if (modern instanceof LegacyBlockAdapter || old(modern) || ItemBridge.sharesNumber(modern)) continue;
            var id = BuiltInRegistries.BLOCK.getKey(modern);
            int place = BuiltInRegistries.BLOCK.getId(modern);
            boolean low = id.getNamespace().equals("minecraft");
            out.add(new org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry(id.toString(), true, place, MODERN_BLOCK_ID_BASE + place,
                    low ? org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.LOW : org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.BEYOND));
        }
        return out;
    }

    /** The block a {@link org.kylebeep.legacyconnector.core.numbers.WorldNumbers#at} answer means. */
    static Block ofCode(int code) {
        if (code < 0) return rawLegacyBlock(BuiltInRegistries.BLOCK.byId(-code - 1).defaultBlockState());
        synchronized (BlockBridge.class) {
            return code == 0 ? null : BY_ID.get(code - 1);
        }
    }

    /** Whether a 1.7.10 block of the game has the name. */
    static boolean oldName(String name) {
        ensureVanilla(); // before the lock: each constant takes it
        Block b;
        synchronized (BlockBridge.class) {
            b = BY_NAME.get(name);
        }
        return b != null && b.mcc$vanilla != null && b.mcc$vanilla.legacyId() >= 0;
    }

    /** Whether a modern block reads as one 1.7.10 had. */
    static boolean old(net.minecraft.world.level.block.Block modern) {
        Block b = rawLegacyBlock(modern.defaultBlockState());
        return b == null || b.mcc$vanilla == null || b.mcc$vanilla.legacyId() >= 0;
    }

    /** The number of a modern block that has none through an item. */
    static int modernNumber(int place) {
        var world = Numbers1710.now;
        int n = world == null ? -1 : world.blocks().modern(place);
        return n >= 0 ? n : world != null && world.blocks().at(MODERN_BLOCK_ID_BASE + place) != 0 ? -1 : MODERN_BLOCK_ID_BASE + place;
    }

    /** The block registered under a numeric id, without resolving item ids (ItemBridge.byId uses it: the two must not call each other). */
    public static Block registeredById(int id) {
        Block b;
        var world = Numbers1710.now;
        // below FIRST_MOD_ID as well: in a world of the original game a mod's block may have any number the game left free, from 165 on
        int at = world == null ? 0 : world.blocks().at(id);
        if (at < 0) return rawLegacyBlock(BuiltInRegistries.BLOCK.byId(-at - 1).defaultBlockState());
        ensureVanilla(); // before the lock: each constant takes it
        synchronized (BlockBridge.class) {
            // nobody has the number in this world: neither has who had it at the start
            b = at > 0 ? BY_ID.get(at - 1) : world != null && (id >= FIRST_MOD_ID && world.blocks().knows(id) || world.blocks().kept(id)) ? null : BY_ID.get(id);
        }
        return b != null ? b : modernById(id);
    }

    /** A modern-only block by an id in the {@link #MODERN_BLOCK_ID_BASE} range, or null. */
    private static Block modernById(int id) {
        if (id < MODERN_BLOCK_ID_BASE) return null;
        net.minecraft.world.level.block.Block modern = BuiltInRegistries.BLOCK.byId(id - MODERN_BLOCK_ID_BASE);
        if (modern == null || modern instanceof LegacyBlockAdapter) return null;
        Block b = rawLegacyBlock(modern.defaultBlockState());
        return idOf(b) == id ? b : null;
    }

    public static Block byId(int id) {
        Block b = registeredById(id);
        if (b != null) return b;
        // 1.7.10 ItemBlocks share their block's id, so mods probe Block.blockRegistry with item ids
        // (ForgeMultipart's IMC check); item ids here are separate, so resolve them through the item.
        // Below 4096 are only the items of modern blocks, which share their number.
        return id >= 4096 || id < 0 || ItemBridge.modernHas(id) ? ItemBridge.blockOf(ItemBridge.byId(id)) : null;
    }

    /** The generated Blocks class creates every vanilla wrapper; make sure it ran before any lookup. */
    static void ensureVanilla() {
        if (vanillaReady) return;
        try {
            Class.forName("legacyconnector.v1_7_10.net.minecraft.init.Blocks", true, BlockBridge.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        // Class.forName cost half of the render thread's time with a minimap mod reading every block of every section (Crafting Dead, #188).
        // Ready once the generated class's last constant is assigned (a call during its own static initializer returns early, before that).
        try {
            var c = Class.forName("legacyconnector.v1_7_10.net.minecraft.init.Blocks", false, BlockBridge.class.getClassLoader());
            var fields = Declared.fields(c);
            if (fields.length > 0 && fields[fields.length - 1].get(null) != null) vanillaReady = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // stays on the slow path
        }
    }

    private static volatile boolean vanillaReady;

    /**
     * 1.7.10's {@code Block.getBlockFromItem} was {@code getBlockById(Item.getIdFromItem(item))} on FML's block registry, which
     * answers its default ({@code Blocks.air}) for an id without a block: an item that places no block (or null) gives air, never
     * null. Mods rely on it: DragonAPI's {@code BlockKey} throws on a null block, so its wood/ore lookups by item
     * ({@code ModWoodList.getModWood(ItemStack)}) failed for every plain item (ChromatiCraft's crystal furnace NEI handler).
     */
    public static Block fromItem(Item item) {
        Block b = item instanceof ItemBlock ib ? ib.mcc$block() : item == null ? null : ItemBridge.blockOf(item);
        if (b != null) return b;
        if (vanillaReady && AbsentNames.closed()) return BY_ID.get(0);
        ensureVanilla();
        synchronized (BlockBridge.class) {
            return BY_ID.get(0);
        }
    }

    // ------------------------------------------------------------------ state translation

    /**
     * The legacy block of a modern state. Called for every legacy block read (World.getBlock) on the server thread and on every
     * world generation thread: the answer for a modern block never changes once made, so it is kept on the block itself
     * ({@code perf.blockLookupCache}) and only the first lookup per modern block takes the bridge's lock.
     */
    public static Block legacyBlock(BlockState state) {
        return rawLegacyBlock(org.kylebeep.legacyconnector.api.internal.BlockReadAs.as1710(state)); // an addon's read-as pairing (LegacyBlocks.readAs)
    }

    /**
     * The legacy block of a modern state as it is, without an addon's read-as pairing ({@code LegacyBlocks.readAs}): for writes, which must
     * keep the block that is there, and for conversions of a state that was already read through the pairing.
     */
    public static Block rawLegacyBlock(BlockState state) {
        var modern = state.getBlock();
        if (modern instanceof LegacyBlockAdapter a) return (Block) a.legacy();
        Block readAs = VanillaEquivalents.readBlock(state);
        if (readAs != null) return readAs;
        if (modern == net.minecraft.world.level.block.Blocks.LAVA || modern == net.minecraft.world.level.block.Blocks.WATER) {
            // A settled liquid of any level is the "still" block, as 1.7.10 worlds held it (Blocks.lava, Blocks.water; flowing_* only while it moved): legacy structure
            // checks compare against Blocks.lava (Thaumcraft's infernal furnace never formed, its middle lava was read as flowing_lava).
            Block still = stillLiquid(state);
            if (still != null) return still;
        }
        // (no slot: unit tests, which run without the mixins)
        if (org.kylebeep.legacyconnector.core.perf.Perf.BLOCK_LOOKUP_CACHE && modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot) {
            Object known = slot.legacyconnector$slot1710();
            if (known == PER_STATE) return perStateBlock(state);
            if (known != null) return (Block) known;
            if (VanillaFlattening.splitsAcrossIds(modern)) {
                slot.legacyconnector$setSlot1710(PER_STATE);
                return perStateBlock(state);
            }
            ensureVanilla(); // before the lock: each constant takes it
            Block made = legacyBlockLocked(state);
            slot.legacyconnector$setSlot1710(made);
            return made;
        }
        if (VanillaFlattening.splitsAcrossIds(modern)) return perStateBlock(state);
        ensureVanilla();
        return legacyBlockLocked(state);
    }

    /** Marker in a modern block's lookup slot: its legacy block depends on the state (slab or double slab, lit or unlit furnace). */
    private static final Object PER_STATE = new Object();
    private static final Map<BlockState, Block> PER_STATE_BLOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The legacy block of a state of a modern block that several legacy ids flattened into. Thaumcraft's jar check compares
     * {@code Blocks.wooden_slab} by identity, and every slab used to read as the double slab (the lowest id), with metadata 0.
     */
    private static Block perStateBlock(BlockState state) {
        Block known = PER_STATE_BLOCKS.get(state);
        if (known != null) return known;
        int key = VanillaFlattening.nearestLegacyKey(state);
        Block b = null;
        ensureVanilla();
        if (key >= 0) {
            synchronized (BlockBridge.class) {
                b = BY_ID.get(key >> 4);
            }
        }
        if (b == null) b = legacyBlockLocked(state);
        PER_STATE_BLOCKS.put(state, b);
        return b;
    }

    private static Block stillLiquid(BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) return null;
        ensureVanilla();
        String name = state.getBlock() == net.minecraft.world.level.block.Blocks.LAVA ? "minecraft:lava" : "minecraft:water";
        Block known = AbsentNames.closed() ? BY_NAME.published(name) : null;
        if (known != null) return known;
        synchronized (BlockBridge.class) {
            return BY_NAME.get(name);
        }
    }

    private static synchronized Block legacyBlockLocked(BlockState state) {
        if (state.getBlock() instanceof LegacyBlockAdapter a) return (Block) a.legacy();
        Block wrapper = MODERN_WRAPPERS.get(state.getBlock());
        if (wrapper != null) return wrapper;
        // void and cave air (above the build height, in caves) are 1.7.10's air: as wrappers they had a full collision box
        // (Mystcraft's linking raised the player through "solid" void air forever)
        if (state.isAir() && state.getBlock() != net.minecraft.world.level.block.Blocks.AIR) {
            ensureVanilla();
            Block air = BY_ID.get(0);
            if (air != null) {
                MODERN_WRAPPERS.put(state.getBlock(), air);
                return air;
            }
        }
        ensureVanilla();
        int key = VanillaFlattening.legacyKey(state);
        Block b = key >= 0 ? BY_ID.get(key >> 4) : null;
        if (b == null) {
            // Modern-only block (new vanilla content, other modern mods): a single-meta wrapper.
            ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            VanillaInfo info = new VanillaInfo(rl.toString(), -1, state.getBlock());
            b = switch (org.kylebeep.legacyconnector.core.LaterBlocks.kind(state.getBlock())) {
                case PLANT -> new legacyconnector.v1_7_10.net.minecraft.block.BlockBush(info);
                case SHEARED_PLANT -> new legacyconnector.v1_7_10.net.minecraft.block.BlockLaterSeagrass(info);
                case LEAVES -> new legacyconnector.v1_7_10.net.minecraft.block.BlockLaterLeaves(info);
                case OTHER -> new Block(info);
            };
            BY_NAME.putIfAbsent(rl.toString(), b);
            NAMES.putIfAbsent(b, rl.toString());
        }
        MODERN_WRAPPERS.put(state.getBlock(), b);
        return b;
    }

    public static int legacyMeta(BlockState state) {
        state = org.kylebeep.legacyconnector.api.internal.BlockReadAs.as1710(state); // an addon's read-as pairing (LegacyBlocks.readAs)
        if (state.getBlock() instanceof LegacyBlockAdapter) return LegacyBlockAdapter.metaOf(state);
        int readAs = VanillaEquivalents.readMeta(state);
        if (readAs >= 0) return readAs;
        if (!org.kylebeep.legacyconnector.core.perf.Perf.BLOCK_LOOKUP_CACHE
                || !((Object) state instanceof org.kylebeep.legacyconnector.core.perf.LegacyStateSlot slot)) return vanillaMeta(state);
        // a vanilla state's metadata depends on the state alone (the flattening table): remembered on the state, plus one
        int known = slot.legacyconnector$meta1710();
        if (known != 0) return known - 1;
        int meta = vanillaMeta(state);
        slot.legacyconnector$setMeta1710(meta + 1);
        return meta;
    }

    /** {@code state} was already read through the read-as pairing ({@link #legacyMeta}): converted as it is, so a pairing applies once. */
    private static int vanillaMeta(BlockState state) {
        if (state.isAir()) return org.kylebeep.legacyconnector.v1_7_10.adapter.AirWithMetadata.metadata(state);
        Block wrapper = rawLegacyBlock(state);
        if (wrapper.mcc$vanilla == null || wrapper.mcc$vanilla.legacyId() < 0) return 0;
        // a chest (single, or either half of a pair) has no state table: its metadata is the facing, 2 north, 3 south, 4 west, 5 east, as in 1.7.10
        if (state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock && state.hasProperty(net.minecraft.world.level.block.ChestBlock.FACING)) {
            return state.getValue(net.minecraft.world.level.block.ChestBlock.FACING).get3DDataValue();
        }
        // nearest: a state 1.7.10 never had as such (a lower door half hinged right, a waterlogged stair) reads as the legacy state
        // sharing most of its properties, not as the block's first metadata (a door's facing would read as east)
        int key = VanillaFlattening.settledKey(VanillaFlattening.nearestLegacyKey(state));
        return key >= 0 && key >> 4 == wrapper.mcc$vanilla.legacyId() ? key & 15 : 0;
    }

    private static final java.util.Set<Block> UNREGISTERED_WARNED = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /**
     * Forge 1.7.10's {@code Block.rotateBlock} default for the game's own blocks ({@code RotationHelper.rotateVanillaBlock}): wrenches rotate stairs,
     * pistons, furnaces, dispensers, logs and the like about {@code axis}. A facing the block has turns by Forge's rotation matrix; any other block of
     * a vertical axis takes the modern quarter turn ({@code BlockState.rotate}: logs, stairs, chests...). Done on the server only; the client call answers
     * whether the block would turn, so the wrench swings. While land generates (a structure turning its blocks) the block is read and turned in the
     * generation region: the real level would wait for the chunk being generated, for ever (#770).
     */
    public static boolean rotateVanilla(Block block, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection axis) {
        if (world == null || world.mcc$level() == null || axis == null || axis == legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UNKNOWN) return false;
        BlockState state = world.mcc$standing(x, y, z); // never the real level: generators turn the blocks they place
        if (state == null || legacyBlock(state) != block) return false;
        BlockState turned = null;
        for (net.minecraft.world.level.block.state.properties.Property<?> property : state.getProperties()) {
            if (property instanceof net.minecraft.world.level.block.state.properties.DirectionProperty facing
                    && (facing == net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING
                            || facing == net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING_HOPPER)) {
                var from = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(state.getValue(facing).get3DDataValue());
                var to = from.getRotation(axis).mcc$modern();
                if (to != null && to != state.getValue(facing) && facing.getPossibleValues().contains(to)) turned = state.setValue(facing, to);
                break;
            }
        }
        if (turned == null && state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS)
                && axis != legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP
                && axis != legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.DOWN) {
            // a log turned about a horizontal axis: upright becomes lying across that axis's perpendicular, lying across it becomes upright
            var current = state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS);
            var about = axis.mcc$modern().getAxis();
            net.minecraft.core.Direction.Axis next = current == about ? null
                    : current == net.minecraft.core.Direction.Axis.Y ? (about == net.minecraft.core.Direction.Axis.X ? net.minecraft.core.Direction.Axis.Z
                            : net.minecraft.core.Direction.Axis.X) : net.minecraft.core.Direction.Axis.Y;
            if (next != null) turned = state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, next);
        }
        if (turned == null && (axis == legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP
                || axis == legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.DOWN)) {
            BlockState r = state.rotate(axis == legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP
                    ? net.minecraft.world.level.block.Rotation.CLOCKWISE_90 : net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90);
            if (r != state) turned = r;
        }
        if (turned == null) return false;
        world.mcc$restate(x, y, z, turned);
        return true;
    }

    public static BlockState toModern(Block block, int meta) {
        if (block == null) return Blocks.AIR.defaultBlockState();
        var equivalent = VanillaEquivalents.state(block, meta);
        if (equivalent != null) return equivalent;
        if (block.mcc$modern instanceof LegacyBlockAdapter a) return a.stateForMeta(meta);
        // 1.7.10 kept the metadata written to air
        if (meta != 0 && block.mcc$vanilla != null && block.mcc$vanilla.legacyId() == 0) return org.kylebeep.legacyconnector.v1_7_10.adapter.AirWithMetadata.of(meta);
        if (block.mcc$vanilla != null) return supported(stateOfVanilla(block.mcc$vanilla, meta));
        if (UNREGISTERED_WARNED.add(block)) LOG.warn("Legacy block {} used in the world before it was registered; placing air (logged once per block)", block);
        return Blocks.AIR.defaultBlockState();
    }

    /**
     * The legacy stack a pick-block of a vanilla (or modern-only) block state gives: the modern block's clone stack (birch leaves,
     * sugar cane, crop seeds, the wool of its colour) as a legacy stack, which maps back to the 1.7.10 item and damage that
     * mods key data by (Thaumcraft's aspects for leaves:2 or the reeds item). Null when the block has no item (fire, portals).
     */
    public static legacyconnector.v1_7_10.net.minecraft.item.ItemStack legacyPick(BlockState state, net.minecraft.world.level.LevelReader level,
            net.minecraft.core.BlockPos pos) {
        net.minecraft.world.item.ItemStack modern;
        try {
            modern = level != null ? state.getBlock().getCloneItemStack(level, pos, state) : new net.minecraft.world.item.ItemStack(state.getBlock());
        } catch (RuntimeException e) {
            modern = new net.minecraft.world.item.ItemStack(state.getBlock());
        }
        if (modern.isEmpty()) return null;
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modern.copyWithCount(1));
    }

    /** A vanilla leaf written from legacy code must not start out as one beside no wood: it would decay within minutes (Erebus's jungle trees). See OldLeaves. */
    private static BlockState supported(BlockState state) {
        return org.kylebeep.legacyconnector.core.flatten.OldLeaves.written(state);
    }

    public static BlockState withMeta(BlockState current, int meta) {
        if (current.getBlock() instanceof LegacyBlockAdapter a) return a.stateForMeta(meta);
        // a write keeps the block that is there: the read-as pairing only changes what legacy code reads
        return org.kylebeep.legacyconnector.core.flatten.ToldByTile.stays(current, toModern(rawLegacyBlock(current), meta));
    }

    public static net.minecraft.world.level.block.Block modernBlock(Block block) {
        return toModern(block, 0).getBlock();
    }
}
