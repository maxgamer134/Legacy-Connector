package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.core.registry.SharedIdentityMap;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns 1.12.2 items into modern items. Subtypes (an item's metadata values, as its {@code getSubItems} lists them) become one
 * modern item each, as the 1.13 flattening did: {@code mod:gem}, {@code mod:gem_1}, ...
 */
public final class ItemBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Items");
    private static final Map<Item, Map<Integer, net.minecraft.world.item.Item>> VARIANTS = new IdentityHashMap<>();
    private static final SharedIdentityMap<Block, Item> BLOCK_ITEMS = new SharedIdentityMap<>();
    private static final List<Item> MOD_ITEMS = new ArrayList<>();
    private static final java.util.Set<Item> SUBTYPE_FAILURES = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    /** Incomplete listings may depend on mod state that is populated only after item registration. */
    private static final java.util.Set<Item> DEFERRED_ENUMERATION = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    /** True only while Connector is asking a legacy item for speculative registration subtypes. */
    private static final ThreadLocal<Integer> SUBTYPE_DISCOVERY_DEPTH = ThreadLocal.withInitial(() -> 0);

    public static boolean mcc$discoveringSubtypes() { return SUBTYPE_DISCOVERY_DEPTH.get() > 0; }

    // Creative-stack samples for name diagnostics: one per item/meta, bounded both by count and estimated size.
    // These are populated from the subtype enumeration already performed at registration, never by an extra mod callback.
    private static final int MAX_NAME_SAMPLES = 16384;
    private static final int MAX_NAME_SAMPLE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_NAME_SAMPLE_TAG_BYTES = 8192;
    private record NameSample(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, int bytes) {}
    private static final Map<Item, Map<Integer, NameSample>> NAME_SAMPLES = new IdentityHashMap<>();
    private static int nameSampleCount;
    private static int nameSampleBytes;

    /** One actual creative stack for this precise modern variant, or null when no safe sample was retained. */
    public static synchronized net.minecraft.world.item.ItemStack nameSample(Item item, int meta, net.minecraft.world.item.Item modern) {
        Map<Integer, NameSample> byMeta = NAME_SAMPLES.get(item);
        NameSample sample = byMeta == null ? null : byMeta.get(meta);
        if (sample == null) return null;
        try {
            var copy = sample.stack().mcc$diagnosticCopy(MAX_NAME_SAMPLE_TAG_BYTES);
            if (copy == null) return null;
            var stack = Stacks1122.toModern(copy);
            return !stack.isEmpty() && stack.getItem() == modern ? stack : null;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static synchronized void rememberNameSamples(Item item, List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        Map<Integer, NameSample> previous = NAME_SAMPLES.get(item);
        int previousBytes = 0;
        if (previous != null) for (NameSample sample : previous.values()) previousBytes += sample.bytes();
        int baseCount = nameSampleCount - (previous == null ? 0 : previous.size());
        int baseBytes = nameSampleBytes - previousBytes;
        int stagedBytes = 0;
        Map<Integer, NameSample> samples = new LinkedHashMap<>();
        for (var stack : stacks) {
            try {
                if (stack == null || stack.isEmpty() || stack.getItem() != item || stack.mcc$rawDamage() < 0) continue;
                int meta = stack.mcc$rawDamage();
                NameSample old = samples.get(meta);
                if (old != null && (old.stack().hasTagCompound() || !stack.hasTagCompound())) continue;
                if (old == null && baseCount + samples.size() >= MAX_NAME_SAMPLES) break;
                var snapshot = stack.mcc$diagnosticCopy(MAX_NAME_SAMPLE_TAG_BYTES);
                if (snapshot == null) continue;
                int bytes = 128 + (snapshot.hasTagCompound() ? snapshot.getTagCompound().mcc$modern().sizeInBytes() : 0);
                int replacedBytes = old == null ? 0 : old.bytes();
                if (baseBytes + stagedBytes - replacedBytes + bytes > MAX_NAME_SAMPLE_BYTES) continue;
                samples.put(meta, new NameSample(snapshot, bytes));
                stagedBytes += bytes - replacedBytes;
            } catch (RuntimeException | LinkageError ignored) {
                // A diagnostic sample must never prevent subtype registration.
            }
        }
        if (samples.isEmpty()) NAME_SAMPLES.remove(item);
        else NAME_SAMPLES.put(item, samples);
        nameSampleCount = baseCount + samples.size();
        nameSampleBytes = baseBytes + stagedBytes;
    }

    private ItemBridge1122() {}

    public static Item itemOf(Block block) {
        Item known = AbsentNames.closed() ? BLOCK_ITEMS.published(block) : null;
        return known != null ? known : itemOfLocked(block);
    }

    private static synchronized Item itemOfLocked(Block block) {
        Item item = BLOCK_ITEMS.get(block);
        if (item == null && block != null && block.getRegistryName() != null && "minecraft".equals(block.getRegistryName().getNamespace())) {
            // a vanilla block (Blocks.LOG): its item is the vanilla item of the same name
            Item vanilla = Registries1122.ITEMS.getValue(block.getRegistryName());
            if (vanilla != null && vanilla.mcc$vanillaModern != null) item = vanilla;
            else if (block.mcc$modern instanceof net.minecraft.world.level.block.Block mb && mb.asItem() != net.minecraft.world.item.Items.AIR) item = Vanilla1122.itemForModern(mb.asItem());
        }
        // Native block stand-ins have their own item registration (which may have a different ID).
        if (item == null && block != null && block.mcc$modern instanceof net.minecraft.world.level.block.Block nativeBlock
                && !(nativeBlock instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)
                && nativeBlock.asItem() != net.minecraft.world.item.Items.AIR) {
            item = Vanilla1122.itemForModern(nativeBlock.asItem());
        }
        // an ItemBlock a mod already created (IC2 Classic's ItemBlockFluid for Blocks.WATER) is known before the registry event adds it
        if (item == null && block != null) {
            item = legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.mcc$plainBlockItemMap().get(block);
        }
        return item;
    }

    /**
     * The game's blocks {@code Item.registerItems} gave no item to: {@code Item.getItemFromBlock} answered air for them, also where an item of the same
     * name places the block (a door, a cake). The modern game answers with the item of the unlit lamp for the lit one.
     */
    private static final java.util.Set<String> WITHOUT_ITEM = java.util.Set.of("acacia_door", "bed", "beetroots", "birch_door", "brewing_stand", "cake", "carrots",
            "cauldron", "cocoa", "dark_oak_door", "daylight_detector_inverted", "double_stone_slab", "double_stone_slab2", "double_wooden_slab", "end_gateway", "end_portal", "fire", "flower_pot", "flowing_lava", "flowing_water",
            "frosted_ice", "iron_door", "jungle_door", "lava", "lit_furnace", "lit_redstone_lamp", "lit_redstone_ore", "melon_stem", "nether_wart",
            "piston_extension", "piston_head", "portal", "potatoes", "powered_comparator", "powered_repeater", "pumpkin_stem", "purpur_double_slab", "redstone_wire", "reeds", "skull",
            "spruce_door", "standing_sign", "tripwire", "unlit_redstone_torch", "unpowered_comparator", "unpowered_repeater", "wall_banner", "wall_sign", "water",
            "wheat", "wooden_door");

    /** The item the old game's table had for a block, null for none; one a mod registered for a block of the game counts. */
    public static synchronized Item listedItemOf(Block block) {
        if (block != null && block.getRegistryName() != null && "minecraft".equals(block.getRegistryName().getNamespace())
                && WITHOUT_ITEM.contains(block.getRegistryName().getPath())) {
            // the question lets the item of that name join its registry: worlds without written numbers count on that order
            itemOf(block);
            Item own = BLOCK_ITEMS.get(block);
            return own != null ? own : legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.mcc$plainBlockItemMap().get(block);
        }
        return itemOf(block);
    }

    public static synchronized List<Item> modItems() {
        return new ArrayList<>(MOD_ITEMS);
    }

    /** The modern item of a legacy item and metadata (the base variant when that subtype was never listed). */
    /** Whether this metadata is one of the item's registered subtypes. */
    public static synchronized boolean hasVariant(Item item, int meta) {
        Map<Integer, net.minecraft.world.item.Item> v = VARIANTS.get(item);
        return v != null && v.containsKey(meta);
    }

    /**
     * Whether the item stands for another mod's items ({@link #bindVariants}) and that mod has none for the metadata. A stack a player has keeps its number then
     * (the first item carries it), but a recipe must not ask for that first item or make it: it is a different material.
     */
    public static synchronized boolean missingSubtype(Item item, int meta) {
        return BOUND.contains(item) && item.getHasSubtypes() && !hasVariant(item, meta);
    }

    /** The same for any item with subtypes a mod registered: a metadata value its mod lists no kind for (an ore dictionary entry of a metal no mod has). */
    static synchronized boolean unlistedSubtype(Item item, int meta) {
        return VARIANTS.containsKey(item) && meta != legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE && item.getHasSubtypes()
                && !item.isDamageable() && !hasVariant(item, meta);
    }

    /** The modern items of an item, by subtype (metadata). */
    public static synchronized Map<Integer, net.minecraft.world.item.Item> variants(Item item) {
        Map<Integer, net.minecraft.world.item.Item> v = VARIANTS.get(item);
        return v == null ? Map.of() : new java.util.LinkedHashMap<>(v);
    }

    /**
     * The metadata values to look at for an item's subtypes: every registered variant (they go past 15: Techguns' shared item has well over a
     * hundred), plus 0-15 for an item without listed variants (a vanilla item, whose subtypes are found per metadata).
     */
    public static synchronized java.util.SortedSet<Integer> subtypeMetas(Item item) {
        java.util.SortedSet<Integer> out = new java.util.TreeSet<>();
        Map<Integer, net.minecraft.world.item.Item> v = VARIANTS.get(item);
        if (v != null) out.addAll(v.keySet());
        for (int meta = 0; meta < 16; meta++) out.add(meta);
        return out;
    }

    public static synchronized net.minecraft.world.item.Item modern(Item item, int meta) {
        Map<Integer, net.minecraft.world.item.Item> v = VARIANTS.get(item);
        if (v == null) return item.mcc$vanillaModern == null ? null : Vanilla1122.modernVariant(item, meta);
        net.minecraft.world.item.Item i = v.get(meta);
        return i != null ? i : v.values().iterator().next();
    }

    /** ItemBlocks whose block is not registered yet (a mod that registers its items before its blocks), by block: registered once the block is. */
    private static final Map<Object, List<Item>> PENDING_BLOCK_ITEMS = new java.util.IdentityHashMap<>();
    /** The items ever put there, as they came (the map's own order is another one at every start). */
    private static final List<Item> PENDING_ORDER = new ArrayList<>();
    private static boolean flushingPending;

    static synchronized void register(Item item) {
        if (!flushingPending && item instanceof ItemBlock ib && ib.getBlock() != null && BlockBridge1122.modern(ib.getBlock()) == null
                && Registries1122.BLOCKS.mcc$name(ib.getBlock()) == null) {
            PENDING_BLOCK_ITEMS.computeIfAbsent(ib.getBlock(), k -> new java.util.ArrayList<>()).add(item);
            PENDING_ORDER.add(item);
            return;
        }
        registerNow(item);
    }

    /**
     * After a block registry override ({@link BlockBridge1122#adoptOverride}): the original block's item becomes the replacement's, as Forge's
     * BlockCallbacks.onAdd did ({@code blockToItem.forcePut(newBlock, oldItem)}), and ItemBlocks waiting for the replacement are registered.
     */
    static synchronized void adoptBlock(Block original, Block replacement) {
        Item item = BLOCK_ITEMS.remove(original);
        if (item != null && !BLOCK_ITEMS.containsKey(replacement)) BLOCK_ITEMS.put(replacement, item);
        var map = legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.getBlockItemMap();
        synchronized (map) {
            Item known = map.get(original);
            if (known != null && !map.containsKey(replacement)) map.forcePut(replacement, known);
        }
        blockRegistered(replacement);
    }

    /**
     * An item registry override (Forge 1.12's ForgeRegistry on a registry that allows overrides): {@code replacement} was registered under the
     * name of {@code original}. As in 1.12 the replacement becomes the item of that name: the modern items made for the original (ids,
     * subtypes, saved stacks) now run the replacement's code; the original's block loses its item and the replacement's block gets it
     * (Forge's ItemCallbacks.onAdd). Stacks of the original object still convert to the same modern items.
     */
    static synchronized void adoptOverride(Item original, Item replacement) {
        String by = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
        Map<Integer, net.minecraft.world.item.Item> v = VARIANTS.get(original);
        if (v == null) {
            // the original never became a modern item (an ItemBlock still waiting for its block): the replacement registers as a new item
            for (var waiting : PENDING_BLOCK_ITEMS.values()) waiting.removeIf(i -> i == original);
            LOG.info("Registry override: {} of {} replaces {} under {}; the first had no modern item, so it is registered as a new one",
                    replacement.getClass().getName(), by, original.getClass().getName(), replacement.getRegistryName());
            register(replacement);
            return;
        }
        for (var modern : v.values()) {
            if (modern instanceof Legacy1122Item li) li.mcc$rebind(replacement);
            else if (modern instanceof Legacy1122BlockItem bi) bi.mcc$rebind(replacement);
        }
        VARIANTS.put(replacement, v); // the original's entry stays: stacks of the original object convert to the same modern items
        for (int i = 0; i < MOD_ITEMS.size(); i++) if (MOD_ITEMS.get(i) == original) MOD_ITEMS.set(i, replacement);
        replacement.mcc$modern = original.mcc$modern;
        if (BLOCK_ITEM_IDS.containsKey(original)) BLOCK_ITEM_IDS.put(replacement, BLOCK_ITEM_IDS.get(original));
        KINDS.replaced(original, replacement);
        var map = legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.getBlockItemMap();
        if (original instanceof ItemBlock ob && ob.getBlock() != null) {
            if (BLOCK_ITEMS.get(ob.getBlock()) == original) BLOCK_ITEMS.remove(ob.getBlock());
            synchronized (map) {
                if (map.get(ob.getBlock()) == original) map.remove(ob.getBlock());
            }
        }
        if (replacement instanceof ItemBlock rb && rb.getBlock() != null) {
            BLOCK_ITEMS.put(rb.getBlock(), replacement);
            synchronized (map) {
                map.forcePut(rb.getBlock(), replacement);
            }
        }
        Dispensers1122.onItemRegistered(replacement);
        var first = v.values().iterator().next();
        LOG.info("Registry override: {} now runs {} in place of {} (by {}; {} modern item(s))", BuiltInRegistries.ITEM.getKey(first),
                replacement.getClass().getName(), original.getClass().getName(), by, v.size());
        String limits = itemLimits(first, replacement);
        if (limits != null) LOG.warn("Registry override of {}: the modern item was made for {}, so {}", BuiltInRegistries.ITEM.getKey(first),
                original.getClass().getName(), limits);
    }

    /** What a modern item made for another legacy item cannot do for {@code replacement}: null when nothing. */
    static String itemLimits(net.minecraft.world.item.Item modern, Item replacement) {
        boolean placesBlock = modern instanceof net.minecraft.world.item.BlockItem;
        if (replacement instanceof ItemBlock rb && rb.getBlock() != null) {
            if (!placesBlock) return "it places no block (the first item was no block item)";
            var block = BlockBridge1122.modern(rb.getBlock());
            if (block != null && block != ((net.minecraft.world.item.BlockItem) modern).getBlock()) return "it places the first item's block";
            return null;
        }
        return placesBlock ? "it stays a block item of the first item's block" : null;
    }

    /** Registers the ItemBlocks that waited for this block. */
    static synchronized void blockRegistered(Object block) {
        var items = PENDING_BLOCK_ITEMS.remove(block);
        if (items != null) for (Item i : items) registerNow(i);
    }

    /** End of the registry events: ItemBlocks whose block never came are registered as they are (plain items). */
    public static synchronized void flushPendingBlockItems() {
        flushingPending = true;
        try {
            java.util.Set<Item> waiting = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            for (var l : PENDING_BLOCK_ITEMS.values()) waiting.addAll(l);
            List<Item> all = new ArrayList<>();
            for (Item i : PENDING_ORDER) if (waiting.remove(i)) all.add(i);
            PENDING_BLOCK_ITEMS.clear();
            PENDING_ORDER.clear();
            org.kylebeep.legacyconnector.core.LoadSteps.each(all, "the item", i -> i, ItemBridge1122::registerNow);
        } finally {
            flushingPending = false;
        }
    }

    /**
     * A plain item block of another version's hybrid block ({@link HybridBlock1122}): the block's own version's item block, so placing it runs
     * the block's own placement; answers whether it was registered. An item block of the add-on's own class stays a 1.12 item.
     */
    static synchronized boolean registerHybridItemBlock(ItemBlock item, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        if (item.getClass() != ItemBlock.class || !(item.getBlock() instanceof HybridBlock1122 view)) return false;
        var host = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.hybridHost(view.mcc$hybrid());
        Object modern = host == null ? null : host.registerItemBlock(view.mcc$hybrid(), org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(name.getNamespace()), name.getPath());
        if (!(modern instanceof net.minecraft.world.item.Item m)) return false;
        item.mcc$modern = m;
        Map<Integer, net.minecraft.world.item.Item> v = new LinkedHashMap<>();
        v.put(0, m);
        VARIANTS.put(item, v);
        BLOCK_ITEMS.put(view, item);
        return true;
    }

    /** The items of {@link #bindVariants}. */
    private static final java.util.Set<Item> BOUND = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /**
     * A legacy item that stands for the content of a mod of another version or a modern one: each metadata is one of that mod's items, and those items read back as this one with the metadata. It is no registered item of its own.
     */
    public static synchronized void bindVariants(Item item, Map<Integer, net.minecraft.world.item.Item> variants) {
        Map<Integer, net.minecraft.world.item.Item> v = new LinkedHashMap<>(variants);
        item.mcc$modern = v.values().iterator().next();
        VARIANTS.put(item, v);
        BOUND.add(item);
        if (item instanceof ItemBlock ib) BLOCK_ITEMS.put(ib.getBlock(), item);
        v.forEach((meta, modern) -> Vanilla1122.aliasVariant(item, meta, modern));
    }

    private static void registerNow(Item item) {
        ResourceLocation base = BlockBridge1122.modernId(item.getRegistryName());
        if (item instanceof ItemBlock ib && ib.getBlock() != null && BlockBridge1122.modern(ib.getBlock()) != null) {
            var block = BlockBridge1122.modern(ib.getBlock());
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(block);
            // an ItemBlock registered under its own name keeps it (BuildCraft's pipes: one pipe_holder block, an item per pipe type);
            // under the block's id they all collided and every one but the first was dropped, leaving unregistered items in the tabs
            ResourceLocation itemId = base != null && !base.equals(blockId) ? base : blockId;
            // known before the subtypes are listed: a block's getSubBlocks builds stacks of the block (new ItemStack(block, 1, meta)), which resolve to
            // this item only through here (BuildCraft's engines listed nothing but the first)
            if (itemId.equals(blockId) || !BLOCK_ITEMS.containsKey(ib.getBlock())) BLOCK_ITEMS.put(ib.getBlock(), item);
            // an ItemBlock with subtypes (Candy World's gummy, chocolate and candy cane blocks) is one modern item per metadata, as other items are
            Map<Integer, net.minecraft.world.item.Item> v = new LinkedHashMap<>();
            List<Integer> metas = hasSubtypes(item) ? metas(item) : List.of(0);
            List<Runnable> moved = new ArrayList<>();
            for (int meta : metas) {
                ResourceLocation id = v.isEmpty() ? itemId : subtypeId(item, itemId, meta);
                if (v.isEmpty() && meta != 0) {
                    // without a metadata 0 the lowest one has the plain id; stacks saved while it had an id of its own keep loading
                    for (ResourceLocation numbered : org.kylebeep.legacyconnector.core.NameMappings.plainSubtype(
                            org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM, itemId, meta, null)) aliasNumbered(numbered, itemId);
                }
                v.put(meta, registerVariant(id, new Legacy1122BlockItem(item, meta, block, properties(item)), moved, ownId(item, itemId, id)));
            }
            moved.forEach(Runnable::run);
            BLOCK_ITEM_IDS.put(item, itemId);
            var modern = v.values().iterator().next();
            // the block's own item is its first subtype (the last one registered won Item.byBlock)
            net.minecraft.world.item.Item.BY_BLOCK.put(block, modern);
            item.mcc$modern = modern;
            VARIANTS.put(item, v);
            MOD_ITEMS.add(item);
            Dispensers1122.onItemRegistered(item);
            return;
        }
        Map<Integer, net.minecraft.world.item.Item> variants = new LinkedHashMap<>();
        List<Runnable> moved = new ArrayList<>();
        for (int meta : metas(item)) {
            ResourceLocation id = meta == 0 ? base : subtypeId(item, base, meta);
            variants.put(meta, registerVariant(id, new Legacy1122Item(item, meta, properties(item)), moved, ownId(item, base, id)));
        }
        moved.forEach(Runnable::run);
        item.mcc$modern = variants.values().iterator().next();
        VARIANTS.put(item, variants);
        MOD_ITEMS.add(item);
        Dispensers1122.onItemRegistered(item);
        // a plain item of later vanilla (a mod's own copper ingot) stands for the vanilla item in stack conversions
        LaterVanilla1122.consider(item);
    }

    /**
     * Items are registered (and their subtypes listed) when Forge posts the item registry event, before mods' own registries: an item
     * whose {@code getSubItems} reads one (Electroblob's Wizardry spell books: one subtype per registered spell) listed nothing but meta 0
     * then. After postInit (when mods have filled their registries) the subtypes are listed again and the missing variants registered.
     * Also retry failed or empty listings, even for an item that did not set the subtype flag; some mods still list metadata variants.
     */
    /**
     * The id of an item subtype: its own name (English name, else name key; core/NameMappings), {@code <base>_<meta>} only for a subtype with
     * no name of its own. The numbered id stays an alias, so worlds that hold it keep their items.
     */
    /**
     * The id each ItemBlock's subtypes are named after (its first variant may have had to take another, {@link #registerVariant}): the late
     * subtypes keep the ids they would get from it.
     */
    private static final Map<Item, ResourceLocation> BLOCK_ITEM_IDS = new IdentityHashMap<>();

    /**
     * Registers a variant. When another legacy item, or another metadata, holds the id (two names the layer made one, or a subtype's id that
     * is also an item's name), the variant goes to {@code moved}, to be run once the item's other variants have their ids, and gets an id of
     * its own. Any other holder of the id stays, and the variant's stacks resolve to it: an unregistered copy has an unbound registry holder,
     * which vanilla code that reads it (advancement inventory triggers, tags) fails on.
     */
    static net.minecraft.world.item.Item registerVariant(ResourceLocation id, net.minecraft.world.item.Item variant, List<Runnable> moved,
            java.util.function.Supplier<ResourceLocation> ownId) {
        if (BuiltInRegistries.ITEM.containsKey(id) && otherLegacyContent(BuiltInRegistries.ITEM.get(id), variant)) {
            moved.add(() -> LegacyRegistrar.register(BuiltInRegistries.ITEM, ownId.get(), variant));
            return variant;
        }
        net.minecraft.world.item.Item kept = LegacyRegistrar.register(BuiltInRegistries.ITEM, id, variant);
        return kept != null ? kept : variant;
    }

    private static boolean otherLegacyContent(net.minecraft.world.item.Item there, net.minecraft.world.item.Item variant) {
        if (there instanceof Legacy1122Item a) return !(variant instanceof Legacy1122Item b && a.legacy() == b.legacy() && a.meta() == b.meta());
        if (there instanceof Legacy1122BlockItem a) return !(variant instanceof Legacy1122BlockItem b && a.legacy() == b.legacy() && a.meta() == b.meta());
        return false;
    }

    /** Which item has the kinds of a base id. */
    private static final org.kylebeep.legacyconnector.core.registry.KindBases KINDS = new org.kylebeep.legacyconnector.core.registry.KindBases();

    /** What a variant whose {@code id} is taken gets: the item's own id for the one that has the item's name, else a free one. */
    private static java.util.function.Supplier<ResourceLocation> ownId(Item item, ResourceLocation base, ResourceLocation id) {
        return () -> id.equals(base) ? KINDS.own(item, base) : LegacyRegistrar.ownId(id);
    }

    private static ResourceLocation subtypeId(Item item, ResourceLocation named, int meta) {
        ResourceLocation base = KINDS.of(item, named, meta);
        java.util.function.Supplier<String> key = () -> {
            try {
                return item.getUnlocalizedName(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, 1, meta));
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        };
        ResourceLocation id = org.kylebeep.legacyconnector.core.NameMappings.subtype(org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM,
                base, meta, null, org.kylebeep.legacyconnector.core.registry.KindBases.named(base, named, () -> org.kylebeep.legacyconnector.core.NameMappings.nameOfKey(key.get())),
                org.kylebeep.legacyconnector.core.registry.KindBases.named(base, named, () -> org.kylebeep.legacyconnector.core.NameMappings.keyWithoutName(key.get())), c -> BuiltInRegistries.ITEM.containsKey(c) || BuiltInRegistries.BLOCK.containsKey(c));
        aliasNumbered(ResourceLocation.fromNamespaceAndPath(base.getNamespace(), base.getPath() + "_" + meta), id);
        return id;
    }

    /** The numbered id of a subtype leads to its id, unless other content has it. */
    private static void aliasNumbered(ResourceLocation numbered, ResourceLocation id) {
        if (numbered.equals(id) || BuiltInRegistries.ITEM.containsKey(numbered) || BuiltInRegistries.BLOCK.containsKey(numbered)) return;
        try {
            BuiltInRegistries.ITEM.addAlias(numbered, id);
        } catch (IllegalArgumentException e) {
            LOG.debug("Could not alias {} to {}: {}", numbered, id, e.getMessage());
        }
    }

    private static boolean completingSubtypes;

    public static synchronized void completeSubtypes() {
        completingSubtypes = true;
        try {
            completeSubtypes0();
        } finally {
            completingSubtypes = false;
        }
        org.kylebeep.legacyconnector.core.NameMappings.aliasRenamedSubtypes();
    }


    private static void completeSubtypes0() {
        int before = subtypesAdded;
        org.kylebeep.legacyconnector.core.LoadSteps.each(MOD_ITEMS, "the late subtypes of", item -> item, ItemBridge1122::completeSubtypes);
        DEFERRED_ENUMERATION.clear();
        int added = subtypesAdded - before;
        if (added > 0) LOG.info("{} item subtype(s) that depend on mod registries registered after them", added);
    }

    private static int subtypesAdded;

    private static void completeSubtypes(Item item) {
        if (!hasSubtypes(item) && !SUBTYPE_FAILURES.contains(item) && !DEFERRED_ENUMERATION.contains(item)) return;
        Map<Integer, net.minecraft.world.item.Item> variants = VARIANTS.get(item);
        if (variants == null || item.getRegistryName() == null) return;
        ResourceLocation base = BlockBridge1122.modernId(item.getRegistryName());
        if (item instanceof ItemBlock) {
            if (!(variants.values().iterator().next() instanceof Legacy1122BlockItem first)) return;
            LegacyRegistrar.lateKinds(first.getBlock(), () -> addLateSubtypes(item, variants, base));
        } else {
            addLateSubtypes(item, variants, base);
        }
    }

    private static void addLateSubtypes(Item item, Map<Integer, net.minecraft.world.item.Item> variants, ResourceLocation base) {
        var listed = metas(item);
        List<Runnable> moved = new ArrayList<>();
        for (int meta : listed) {
            if (variants.containsKey(meta)) continue;
            net.minecraft.world.item.Item modern;
            ResourceLocation id, kinds = base;
            if (variants.values().iterator().next() instanceof Legacy1122BlockItem first) {
                modern = new Legacy1122BlockItem(item, meta, first.getBlock(), properties(item));
                kinds = BLOCK_ITEM_IDS.getOrDefault(item, BuiltInRegistries.ITEM.getKey(first));
                id = subtypeId(item, kinds, meta);
            } else {
                modern = new Legacy1122Item(item, meta, properties(item));
                id = meta == 0 ? base : subtypeId(item, base, meta);
            }
            variants.put(meta, registerVariant(id, modern, moved, ownId(item, kinds, id)));
            subtypesAdded++;
        }
        moved.forEach(Runnable::run);
    }

    /** Call mod code defensively; retry on the post-init subtype pass when its dependencies may be ready. */
    static boolean hasSubtypes(Item item) {
        try {
            return item.getHasSubtypes();
        } catch (RuntimeException | LinkageError e) {
            if (SUBTYPE_FAILURES.add(item)) LOG.warn("Could not inspect subtypes of {} (will retry after initialization): {}", item.getRegistryName(), e.toString());
            return item.mcc$rawHasSubtypes();
        }
    }

    private static final java.util.Set<String> PROPERTY_FAILURES = new java.util.HashSet<>();

    private static void propertyFailure(Item item, String property, Throwable error) {
        String key = item.getClass().getName() + "." + property;
        if (PROPERTY_FAILURES.add(key)) LOG.warn("Could not inspect {} of {} (using its stored default): {}", property, item.getRegistryName(), error.toString());
    }

    static int maxDamage(Item item) {
        try { return item.getMaxDamage(); }
        catch (RuntimeException | LinkageError e) { propertyFailure(item, "maxDamage", e); return item.mcc$rawMaxDamage(); }
    }

    static boolean damageable(Item item) {
        try { return item.isDamageable(); }
        catch (RuntimeException | LinkageError e) { propertyFailure(item, "damageable", e); return item.mcc$rawDamageable(); }
    }

    /**
     * An item whose durability depends on the stack (1.12 Forge's {@code getMaxDamage(ItemStack)}): it says it is damageable, has no subtypes and
     * no fixed maximum (Tinkers' Construct's tools read theirs from the tool's stats). The modern item has no durability component then, so the
     * damage stays in the stack's damage value unclamped ({@code Legacy1122Item}) and the legacy item answers the maximum per stack.
     */
    public static boolean stackDurability(Item item) {
        try {
            return item != null && item.mcc$vanillaModern == null && item.isDamageable() && item.getMaxDamage() <= 0 && !item.getHasSubtypes();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Item classes that answer the maximum per stack ({@code Item.getMaxDamage(ItemStack)} of a mod class). */
    private static final ClassValue<Boolean> OWN_MAX = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("getMaxDamage", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // the next class up
                } catch (LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    public static boolean ownMaxDamage(Item item) {
        return OWN_MAX.get(item.getClass());
    }

    static int stackLimit(Item item) {
        try { return item.getItemStackLimit(); }
        catch (RuntimeException | LinkageError e) { propertyFailure(item, "stackLimit", e); return item.mcc$rawStackLimit(); }
    }

    /** The metadata values the creative inventory lists for this item (at least 0). */
    private static boolean listsItself(List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list, Item item) {
        for (var s : list) if (!s.isEmpty() && s.getItem() == item) return true;
        return false;
    }

    /** The subtypes of an item; those of one that goes through every block or item for them only once every mod has loaded (facades). */
    static List<Integer> metas(Item item) {
        if (completingSubtypes) return listMetas(item);
        List<Integer> metas = new ArrayList<>();
        if (!org.kylebeep.legacyconnector.core.RegistryWalk.asks(item, () -> metas.addAll(listMetas(item)))) return metas;
        DEFERRED_ENUMERATION.add(item);
        return new ArrayList<>(List.of(0));
    }

    /** The tabs an item is in, as {@code isInCreativeTab} answers: those {@code getCreativeTabs} names, and its own one always. */
    static java.util.Set<CreativeTabs> tabsOf(Item item) {
        var out = new java.util.LinkedHashSet<CreativeTabs>();
        try {
            var tabs = item.getCreativeTabs();
            if (tabs != null) for (var tab : tabs) if (tab != null) out.add(tab);
        } catch (RuntimeException | LinkageError e) {
            // its own one is left
        }
        var own = item.getCreativeTab();
        if (own != null) out.add(own);
        return out;
    }

    private static List<Integer> listMetas(Item item) {
        List<Integer> out = new ArrayList<>();
        // an item that never called setHasSubtypes but lists stacks of several metadata values in the creative inventory is still one item per
        // value in 1.12 (Galacticraft's buggy: 0 to 3 are the storage sizes); an item with durability uses its damage as damage instead
        boolean subtypes = hasSubtypes(item);
        boolean listingWorked = false;
        if (subtypes || (maxDamage(item) <= 0 && !damageable(item))) {
            try {
                NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list = NonNullList.create();
                int depth = SUBTYPE_DISCOVERY_DEPTH.get();
                SUBTYPE_DISCOVERY_DEPTH.set(depth + 1);
                try {
                    item.getSubItems(CreativeTabs.SEARCH, list);
                    // many items list their subtypes only for their own tab (Electroblob's Wizardry spell books: `if (tab == WizardryTabs.SPELLS)`)
                    var own = item.getCreativeTab();
                    if (own != null && own != CreativeTabs.SEARCH) item.getSubItems(own, list);
                    // ... or under each of the several tabs they name
                    for (CreativeTabs tab : tabsOf(item)) if (tab != own && tab != CreativeTabs.SEARCH) item.getSubItems(tab, list);
                    // an item with no tab of its own that lists its stacks only for a given mod tab (1.12's inventory asked every item for every tab)
                    if (!listsItself(list, item)) {
                        for (CreativeTabs tab : CreativeTabs.mcc$get$CREATIVE_TAB_ARRAY()) {
                            if (tab == null || tab == CreativeTabs.SEARCH || tab == own) continue;
                            item.getSubItems(tab, list);
                            if (listsItself(list, item)) break;
                        }
                    }
                } finally {
                    if (depth == 0) SUBTYPE_DISCOVERY_DEPTH.remove(); else SUBTYPE_DISCOVERY_DEPTH.set(depth);
                }
                // an item without setHasSubtypes whose listed stacks carry NBT (Forestry's cans: meta 1 plus the fluid in the tag) is one item with data, not subtypes
                boolean tagged = false;
                if (!subtypes) for (var s : list) if (!s.isEmpty() && s.getItem() == item && s.hasTagCompound()) tagged = true;
                if (!tagged) for (var s : list) if (!s.isEmpty() && s.getItem() == item && s.mcc$rawDamage() >= 0 && !out.contains(s.mcc$rawDamage())) out.add(s.mcc$rawDamage());
                // Empty listings may be waiting for a mod registry; an NBT-only item intentionally has no metadata variants.
                if (out.isEmpty() && !tagged) DEFERRED_ENUMERATION.add(item);
                else DEFERRED_ENUMERATION.remove(item);
                listingWorked = !tagged;
                try {
                    rememberNameSamples(item, list);
                } catch (RuntimeException | LinkageError ignored) {
                    // Diagnostics cannot change the result of mod subtype discovery.
                }
            } catch (RuntimeException | LinkageError e) {
                DEFERRED_ENUMERATION.add(item);
                // an item registered from inside its own constructor (IC2 registers in ItemIC2's, before ItemMulti sets the property getSubItems reads) is
                // listed again once the mods are initialised: only that second listing is worth a warning
                if (completingSubtypes) LOG.warn("Could not list the subtypes of {}: {}", item.getRegistryName(), e.toString());
                else LOG.debug("Could not list the subtypes of {} yet (listed again after initialization): {}", item.getRegistryName(), e.toString());
            }
        }
        // only beside a listing that worked: a first empty one may wait for its mod's registries (listed again after initialization); an item that
        // lists nothing at all (hidden machines) is filled on that pass
        if (subtypes && listingWorked && (!out.isEmpty() || completingSubtypes)) {
            var itemName = item.getRegistryName();
            var named = itemName == null ? java.util.Set.<Integer>of()
                    : org.kylebeep.legacyconnector.v1_12_2.advancement.Advancements1122.namedSubtypes(itemName.toString());
            for (int meta : unlistedBlockMetas(item)) {
                // only values the mod's own advancements or recipes name: a block's other values (fill levels, double slabs) were never stacks of it
                if (out.contains(meta) || !named.contains(meta)) continue;
                out.add(meta);
                var known = VARIANTS.get(item);
                var name = item.getRegistryName();
                if (name != null && (known == null || !known.containsKey(meta))) UNLISTED_ADDED.computeIfAbsent(name.getNamespace(), k -> new java.util.TreeSet<>()).add(name.getPath() + "." + meta);
            }
        }
        if (out.isEmpty() || (!subtypes && !out.contains(0))) out.add(0, 0);
        // the ids must not depend on the order the mod lists its stacks in: Dragon Mounts' eggs come from a hash map of enum constants, whose order
        // differs from start to start. The first one took the block's own id, so a server and its client named different items, and metadata 0,
        // whose id is always the plain one, lost its item when it was not first
        java.util.Collections.sort(out);
        return out;
    }

    /**
     * The metadata values of a subtype block item that the creative inventory leaves out but that name a block state of their own (Immersive
     * Engineering's multiblock machines and blast furnaces: hidden from the tabs, yet each a stack of its own meta that advancements, manuals and
     * recipes show). In 1.12 every such stack drew its own model; as one modern item they all drew meta 0. A value counts when the item places that
     * very meta, the block reads it back unchanged ({@code getMetaFromState(getStateFromMeta(m)) == m}) and drops it ({@code damageDropped}), and its
     * state is not one an earlier value already gave.
     */
    /** Per mod, the "item.meta" subtypes {@link #unlistedBlockMetas} added (for the load summary). */
    private static final Map<String, java.util.SortedSet<String>> UNLISTED_ADDED = new java.util.concurrent.ConcurrentHashMap<>();

    /** A summary of the subtypes added that no creative tab listed, or an empty string. */
    public static String unlistedSummary() {
        StringBuilder sb = new StringBuilder();
        for (var e : new java.util.TreeMap<>(UNLISTED_ADDED).entrySet()) {
            // per item: how many of its values were added ("metal_multiblock x12")
            var perItem = new java.util.TreeMap<String, Integer>();
            for (String s : e.getValue()) perItem.merge(s.substring(0, s.lastIndexOf('.')), 1, Integer::sum);
            sb.append(' ').append(e.getKey()).append('=').append(e.getValue().size()).append(' ')
                    .append(perItem.entrySet().stream().map(p -> p.getKey() + " x" + p.getValue()).toList());
        }
        return sb.toString();
    }

    static List<Integer> unlistedBlockMetas(Item item) {
        List<Integer> out = new ArrayList<>();
        if (!(item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock ib)) return out;
        legacyconnector.v1_12_2.net.minecraft.block.Block block;
        try {
            block = ib.getBlock();
        } catch (RuntimeException | LinkageError e) {
            return out;
        }
        if (block == null) return out;
        java.util.Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int m = 0; m < 16; m++) {
            try {
                if (ib.getMetadata(m) != m) continue;
                var state = block.getStateFromMeta(m);
                // the block also drops that meta (1.12's subtype contract): a log's higher values only turn it (its drop is the wood type)
                if (state == null || block.getMetaFromState(state) != m || block.damageDropped(state) != m || !seen.add(state)) continue;
                out.add(m);
            } catch (RuntimeException | LinkageError e) {
                // a value the block can not read is no subtype
            }
        }
        return out;
    }

    /**
     * Mod bus: the durability and stack size of every 1.12 item as its finished object answers it. The modern item is built when the mod registers the legacy one,
     * and mods register from a superclass constructor before their own constructor sets the durability (IC2's electric tools, armour and
     * batteries call setMaxDamage(27) after ItemIC2 registered them): 1.12 read getMaxDamage on use, so the modern defaults follow the item now.
     */
    public static void onModifyDefaultComponents(net.neoforged.neoforge.event.ModifyDefaultComponentsEvent event) {
        List<Map.Entry<Item, Map<Integer, net.minecraft.world.item.Item>>> entries;
        synchronized (ItemBridge1122.class) {
            entries = new ArrayList<>(VARIANTS.entrySet());
        }
        var seen = java.util.Collections.newSetFromMap(new IdentityHashMap<net.minecraft.world.item.Item, Boolean>());
        for (var e : entries) {
            Item item = e.getKey();
            if (item.mcc$vanillaModern != null || stackDurability(item)) continue;
            int max = maxDamage(item);
            boolean wear = damageable(item) && max > 0;
            int stack = org.kylebeep.legacyconnector.core.inventory.BigStacks.ofItem(stackLimit(item));
            for (var modern : e.getValue().values()) {
                if (modern == null || !seen.add(modern) || !(modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item
                        || modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem)) continue;
                var have = modern.components();
                Integer haveMax = have.get(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
                if (wear) {
                    if (haveMax != null && haveMax == max + 1) continue;
                    event.modify(modern, b -> b.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, max + 1)
                            .set(net.minecraft.core.component.DataComponents.DAMAGE, 0)
                            .set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1));
                } else if (haveMax != null || have.getOrDefault(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1) != stack) {
                    // a stack size the mod set after registering the item counts as well: 1.12 asked for it on use
                    event.modify(modern, b -> b.remove(net.minecraft.core.component.DataComponents.MAX_DAMAGE)
                            .remove(net.minecraft.core.component.DataComponents.DAMAGE)
                            .set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, stack));
                }
            }
        }
    }

    static net.minecraft.world.item.Item.Properties properties(Item item) {
        var p = org.kylebeep.legacyconnector.core.host.HostProperties.item();
        int maxDamage = maxDamage(item);
        if (damageable(item) && maxDamage > 0) p.durability(maxDamage + 1); // 1.12 broke at damage > max (max + 1 uses), the modern game at damage >= max
        else p.stacksTo(org.kylebeep.legacyconnector.core.inventory.BigStacks.ofItem(stackLimit(item)));
        var songKey = Records1122.songKey(item);
        if (songKey != null) p.jukeboxPlayable(songKey);
        if (item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFood food) {
            // Construction can precede a mod's other registrations; never query subclass callbacks with an empty stack here.
            var b = new net.minecraft.world.food.FoodProperties.Builder()
                    .nutrition(food.mcc$rawHealAmount())
                    .saturationModifier(food.mcc$rawSaturationModifier());
            if (food.mcc$alwaysEdible()) b.alwaysEdible();
            if (food instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSoup) b.usingConvertsTo(net.minecraft.world.item.Items.BOWL);
            try {
                var given = food.mcc$componentEffect();
                var effect = given == null ? null : given.mcc$toModern();
                if (effect != null) b.effect(() -> new net.minecraft.world.effect.MobEffectInstance(effect), food.mcc$potionEffectProbability());
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not read the food effect of {}: {}", item.getRegistryName(), e.toString());
            }
            p.food(b.build());
        }
        return p;
    }
}
