package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.core.registry.SharedIdentityMap;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Item identity and metadata translation.
 *
 * <p><b>Metadata flattening.</b> 1.7.10 used the damage value for two unrelated things: tool wear and item
 * subtypes ({@code dye:4} is lapis). Modern Minecraft has neither subtypes nor numeric damage-as-id, so - like the
 * vanilla 1.13 flattening - every subtype a legacy item reports through {@code getSubItems} becomes its own modern
 * item ({@code mymod:gem}, {@code mymod:gem_1}, ...). That makes tags, recipes, JEI and every modern system see
 * them as distinct items. Tool wear maps to the {@code DAMAGE} component, and unexpected subtype values that were
 * never registered ride along in the {@code legacyconnector:legacy_meta} component.</p>
 */
public final class ItemBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Items");
    private static final int FIRST_MOD_ID = 4096;
    /**
     * Numeric ids of items with no 1.7.10 equivalent (modern vanilla content such as the beehive, other modern mods' items) are
     * this base plus the item's modern registry id, which the server syncs to clients: the same on both sides, and resolved
     * back by {@link #byId}. 1.7.10 code passes items around by number (Thaumcraft's Thaumometer sends Item.getIdFromItem of a
     * scanned block to the server and reads Item.getItemById back); -1 gave a null item, which Thaumcraft then registered
     * aspects for and dereferenced on every later scan.
     */
    private static final int MODERN_ID_BASE = 20000;

    private static final CaseIndexedMap<Item> BY_NAME = new CaseIndexedMap<>();
    /** Modern item -> legacy wrapper answers of legacyOfModern; cleared whenever a name is indexed. */
    private static final Map<net.minecraft.world.item.Item, Item> LEGACY_OF_MODERN = new java.util.concurrent.ConcurrentHashMap<>();
    private static final SharedIdentityMap<Item, String> NAMES = new SharedIdentityMap<>();
    private static final Map<Integer, Item> BY_ID = new HashMap<>();
    private static final Map<Item, Integer> IDS = new IdentityHashMap<>();
    private static final SharedIdentityMap<Block, Item> BLOCK_ITEMS = new SharedIdentityMap<>();
    private static final SharedIdentityMap<Item, Block> ITEM_BLOCKS = new SharedIdentityMap<>();
    /** modern vanilla item -> {legacy wrapper, meta}, built on first use ({@link #buildVanillaReverse}) and read-only afterwards. */
    private static volatile Map<net.minecraft.world.item.Item, Object[]> vanillaReverse;
    private static final List<Item> MOD_ITEMS = new ArrayList<>();
    private static final Map<String, ItemStack> CUSTOM_STACKS = new HashMap<>();
    private static int nextId = FIRST_MOD_ID;
    /** Item whose subtypes are being discovered; its stacks carry metadata in a placeholder. */
    private static Item discovering;

    private ItemBridge() {}

    /** The registered objects, copied under the registry lock: other threads register items while a tab or JEI iterates. */
    private static synchronized List<Object> snapshot() {
        return new ArrayList<Object>(BY_NAME.values());
    }


    public static RegistryNamespaced legacyRegistry() {
        return new legacyconnector.v1_7_10.cpw.mods.fml.common.registry.FMLControlledNamespacedRegistry<Item>(ItemBridge::byName, o -> o instanceof Item i0 ? nameOf(i0) : null, ItemBridge::byId, o -> o instanceof Item i1 ? idOf(i1) : -1,
                () -> {
                    org.kylebeep.legacyconnector.core.RegistryWalk.starts();
                    return all().iterator();
                }, ItemBridge::addDirect);
    }

    private static volatile boolean vanillaListed;

    /**
     * Every registered item, vanilla ones included. Vanilla wrappers are made on first use (the legacy Items class, a block's
     * item on {@link #fromBlock}), so a mod iterating the registry (MineTweaker's {@code <minecraft:dirt>} brackets) before
     * anything touched them saw only mod items: they are all made before the first iteration.
     */
    private static List<Object> all() {
        if (!vanillaListed) {
            ensureVanilla();
            for (Object o : BlockBridge.all()) {
                if (o instanceof Block b && b.mcc$vanilla != null) {
                    try {
                        fromBlock(b);
                    } catch (RuntimeException | LinkageError e) {
                        LOG.debug("No legacy item for vanilla block {}: {}", b, e.toString());
                    }
                }
            }
            vanillaListed = true;
        }
        return snapshot();
    }

    /**
     * {@code Item.itemRegistry.addObject(id, name, item)} by a mod while it loads (Fisk's Superheroes registers its slabs' items
     * so, after {@code registerBlock} with no item class): an ItemBlock of a block that has no item yet becomes that block's
     * item, any other new mod item is registered as through GameRegistry. Returns false for writes left to the default.
     */
    static synchronized boolean addDirect(String name, Object obj) {
        if (!(obj instanceof Item item) || NAMES.containsKey(item) || name == null) return false;
        try {
            if (item instanceof ItemBlock ib && ib.mcc$block() != null && BlockBridge.nameOf(ib.mcc$block()) != null && !BLOCK_ITEMS.containsKey(ib.mcc$block())) {
                Block block = ib.mcc$block();
                registerBlockItem(ib, block, BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) block.mcc$modern), directName(name, BlockBridge.nameOf(block)));
                return true;
            }
            int colon = name.indexOf(':');
            String domain = colon < 0 ? null : name.substring(0, colon);
            if (item instanceof ItemBlock || domain != null && domain.equals("minecraft")) return false;
            // an unprefixed name written by a mod (MCreator's Item.itemRegistry.addObject(id, "Can", item)) belongs to that mod, as through GameRegistry
            if (domain == null && (LegacyModContainer1710.active() == null || byName("minecraft:" + name) != null)) return false; // a vanilla name is a swap
            register(item, name.substring(colon + 1), domain);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not register {} written directly to the item registry: {}", name, e.toString());
            return false;
        }
    }

    /**
     * The name a block's item was written under. A mod may give it another than the block's: DragonAPI gives the old blocks without an item one, as
     * {@code minecraft:wheat_technical}, and {@code minecraft:wheat} stays the item wheat (so do bed, cake, reeds and the others both had a name for).
     */
    static String directName(String name, String blockName) {
        if (name.indexOf(':') >= 0) return name;
        if (blockName.substring(blockName.indexOf(':') + 1).equalsIgnoreCase(name)) return blockName;
        LegacyModContainer1710 active = LegacyModContainer1710.active(); // FML put the running mod's id before it
        return (active != null ? active.record().contentId : "minecraft") + ":" + name;
    }

    public static List<Item> modItems() {
        return Collections.unmodifiableList(MOD_ITEMS);
    }

    // ------------------------------------------------------------------ vanilla wrappers


    /** 1.7.10 runtime classes of vanilla items whose declared type is less specific (mods cast to these). */
    static final Map<String, String> RUNTIME_CLASSES = Map.ofEntries(
            Map.entry("apple", "ItemFood"),
            Map.entry("baked_potato", "ItemFood"),
            Map.entry("bed", "ItemBed"),
            Map.entry("beef", "ItemFood"),
            Map.entry("boat", "ItemBoat"),
            Map.entry("book", "ItemBook"),
            Map.entry("bow", "ItemBow"),
            Map.entry("bread", "ItemFood"),
            Map.entry("brewing_stand", "ItemReed"),
            Map.entry("bucket", "ItemBucket"),
            Map.entry("cake", "ItemReed"),
            Map.entry("carrot", "ItemSeedFood"),
            Map.entry("carrot_on_a_stick", "ItemCarrotOnAStick"),
            Map.entry("cauldron", "ItemReed"),
            Map.entry("chainmail_boots", "ItemArmor"),
            Map.entry("chainmail_chestplate", "ItemArmor"),
            Map.entry("chainmail_helmet", "ItemArmor"),
            Map.entry("chainmail_leggings", "ItemArmor"),
            Map.entry("chest_minecart", "ItemMinecart"),
            Map.entry("chicken", "ItemFood"),
            Map.entry("coal", "ItemCoal"),
            Map.entry("command_block_minecart", "ItemMinecart"),
            Map.entry("comparator", "ItemReed"),
            Map.entry("cooked_beef", "ItemFood"),
            Map.entry("cooked_chicken", "ItemFood"),
            Map.entry("cooked_fished", "ItemFishFood"),
            Map.entry("cooked_porkchop", "ItemFood"),
            Map.entry("cookie", "ItemFood"),
            Map.entry("diamond_axe", "ItemAxe"),
            Map.entry("diamond_boots", "ItemArmor"),
            Map.entry("diamond_chestplate", "ItemArmor"),
            Map.entry("diamond_helmet", "ItemArmor"),
            Map.entry("diamond_hoe", "ItemHoe"),
            Map.entry("diamond_leggings", "ItemArmor"),
            Map.entry("diamond_pickaxe", "ItemPickaxe"),
            Map.entry("diamond_shovel", "ItemSpade"),
            Map.entry("diamond_sword", "ItemSword"),
            Map.entry("dye", "ItemDye"),
            Map.entry("egg", "ItemEgg"),
            Map.entry("enchanted_book", "ItemEnchantedBook"),
            Map.entry("ender_eye", "ItemEnderEye"),
            Map.entry("ender_pearl", "ItemEnderPearl"),
            Map.entry("experience_bottle", "ItemExpBottle"),
            Map.entry("filled_map", "ItemMap"),
            Map.entry("fire_charge", "ItemFireball"),
            Map.entry("firework_charge", "ItemFireworkCharge"),
            Map.entry("fireworks", "ItemFirework"),
            Map.entry("fish", "ItemFishFood"),
            Map.entry("fishing_rod", "ItemFishingRod"),
            Map.entry("flint_and_steel", "ItemFlintAndSteel"),
            Map.entry("flower_pot", "ItemReed"),
            Map.entry("furnace_minecart", "ItemMinecart"),
            Map.entry("glass_bottle", "ItemGlassBottle"),
            Map.entry("golden_apple", "ItemAppleGold"),
            Map.entry("golden_carrot", "ItemFood"),
            Map.entry("golden_axe", "ItemAxe"),
            Map.entry("golden_boots", "ItemArmor"),
            Map.entry("golden_chestplate", "ItemArmor"),
            Map.entry("golden_helmet", "ItemArmor"),
            Map.entry("golden_hoe", "ItemHoe"),
            Map.entry("golden_leggings", "ItemArmor"),
            Map.entry("golden_pickaxe", "ItemPickaxe"),
            Map.entry("golden_shovel", "ItemSpade"),
            Map.entry("golden_sword", "ItemSword"),
            Map.entry("hopper_minecart", "ItemMinecart"),
            Map.entry("iron_axe", "ItemAxe"),
            Map.entry("iron_boots", "ItemArmor"),
            Map.entry("iron_chestplate", "ItemArmor"),
            Map.entry("iron_door", "ItemDoor"),
            Map.entry("iron_helmet", "ItemArmor"),
            Map.entry("iron_hoe", "ItemHoe"),
            Map.entry("iron_leggings", "ItemArmor"),
            Map.entry("iron_pickaxe", "ItemPickaxe"),
            Map.entry("iron_shovel", "ItemSpade"),
            Map.entry("iron_sword", "ItemSword"),
            Map.entry("item_frame", "ItemHangingEntity"),
            Map.entry("lava_bucket", "ItemBucket"),
            Map.entry("lead", "ItemLead"),
            Map.entry("leather_boots", "ItemArmor"),
            Map.entry("leather_chestplate", "ItemArmor"),
            Map.entry("leather_helmet", "ItemArmor"),
            Map.entry("leather_leggings", "ItemArmor"),
            Map.entry("map", "ItemEmptyMap"),
            Map.entry("melon", "ItemFood"),
            Map.entry("melon_seeds", "ItemSeeds"),
            Map.entry("milk_bucket", "ItemBucketMilk"),
            Map.entry("minecart", "ItemMinecart"),
            Map.entry("mushroom_stew", "ItemSoup"),
            Map.entry("name_tag", "ItemNameTag"),
            Map.entry("nether_star", "ItemSimpleFoiled"),
            Map.entry("nether_wart", "ItemSeeds"),
            Map.entry("painting", "ItemHangingEntity"),
            Map.entry("poisonous_potato", "ItemFood"),
            Map.entry("porkchop", "ItemFood"),
            Map.entry("potato", "ItemSeedFood"),
            Map.entry("potion", "ItemPotion"),
            Map.entry("pumpkin_pie", "ItemFood"),
            Map.entry("pumpkin_seeds", "ItemSeeds"),
            Map.entry("record_11", "ItemRecord"),
            Map.entry("record_13", "ItemRecord"),
            Map.entry("record_blocks", "ItemRecord"),
            Map.entry("record_cat", "ItemRecord"),
            Map.entry("record_chirp", "ItemRecord"),
            Map.entry("record_far", "ItemRecord"),
            Map.entry("record_mall", "ItemRecord"),
            Map.entry("record_mellohi", "ItemRecord"),
            Map.entry("record_stal", "ItemRecord"),
            Map.entry("record_strad", "ItemRecord"),
            Map.entry("record_wait", "ItemRecord"),
            Map.entry("record_ward", "ItemRecord"),
            Map.entry("redstone", "ItemRedstone"),
            Map.entry("reeds", "ItemReed"),
            Map.entry("repeater", "ItemReed"),
            Map.entry("rotten_flesh", "ItemFood"),
            Map.entry("saddle", "ItemSaddle"),
            Map.entry("shears", "ItemShears"),
            Map.entry("sign", "ItemSign"),
            Map.entry("skull", "ItemSkull"),
            Map.entry("snowball", "ItemSnowball"),
            Map.entry("spawn_egg", "ItemMonsterPlacer"),
            Map.entry("spider_eye", "ItemFood"),
            Map.entry("stone_axe", "ItemAxe"),
            Map.entry("stone_hoe", "ItemHoe"),
            Map.entry("stone_pickaxe", "ItemPickaxe"),
            Map.entry("stone_shovel", "ItemSpade"),
            Map.entry("stone_sword", "ItemSword"),
            Map.entry("tnt_minecart", "ItemMinecart"),
            Map.entry("water_bucket", "ItemBucket"),
            Map.entry("wheat_seeds", "ItemSeeds"),
            Map.entry("wooden_axe", "ItemAxe"),
            Map.entry("wooden_door", "ItemDoor"),
            Map.entry("wooden_hoe", "ItemHoe"),
            Map.entry("wooden_pickaxe", "ItemPickaxe"),
            Map.entry("wooden_shovel", "ItemSpade"),
            Map.entry("wooden_sword", "ItemSword"),
            Map.entry("writable_book", "ItemWritableBook"),
            Map.entry("written_book", "ItemEditableBook"));

    /** The legacy runtime class for a vanilla item if it exists (hand-written or synthesized) and fits the declared type. */
    @SuppressWarnings("unchecked")
    private static <T extends Item> Class<? extends T> runtimeClass(String legacyName, Class<T> declared) {
        String simple = RUNTIME_CLASSES.get(legacyName);
        if (simple == null) return declared;
        for (String prefix : org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.api1710("net.minecraft.item.")) {
            try {
                Class<?> c = Class.forName(prefix + simple, false, Item.class.getClassLoader());
                if (declared.isAssignableFrom(c) && !java.lang.reflect.Modifier.isAbstract(c.getModifiers())) return (Class<? extends T>) c;
            } catch (ClassNotFoundException | LinkageError ignored) {
                // not part of this modset's API
            }
        }
        return declared;
    }

    private static final java.util.Set<String> WITHOUT_WRAPPER = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @SuppressWarnings("unchecked")
    public static <T extends Item> T vanilla(String legacyName, Class<T> type) {
        BlockBridge.ensureVanilla(); // an item may ask for its block: not under this lock, which another thread's blocks may wait for
        return vanillaLocked(legacyName, type);
    }

    private static synchronized <T extends Item> T vanillaLocked(String legacyName, Class<T> type) {
        String full = legacyName.indexOf(':') < 0 ? "minecraft:" + legacyName : legacyName;
        Item existing = BY_NAME.get(full);
        if (existing != null) return (T) existing;
        int id = VanillaFlattening.itemId(full);
        try {
            Class<? extends T> cls = runtimeClass(full.substring(full.indexOf(':') + 1), type);
            Constructor<? extends T> c;
            try {
                c = Declared.publicConstructor(cls, VanillaInfo.class);
            } catch (NoSuchMethodException e) {
                // a hand-written legacy class without the wrapper constructor must not turn into a plain Item unnoticed (mods' instanceof checks fail)
                if (cls != type && WITHOUT_WRAPPER.add(cls.getName())) LOG.warn("Vanilla item {} needs {} but it has no VanillaInfo constructor: a plain {} is used", full, cls.getName(), type.getName());
                c = Declared.publicConstructor(type, VanillaInfo.class);
            }
            T item = VanillaItemSwaps.of(full, type, c.newInstance(new VanillaInfo(full, id, null)));
            index(full, id, item);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create vanilla item wrapper " + type + " for " + legacyName, e);
        }
    }

    private static int takeId() {
        for (var world = Numbers1710.now; world != null && world.items().at(nextId) != 0; ) nextId++; // only when registered into an open world
        return nextId++;
    }

    /** The open world's number of an item that has {@code start} while no world is open. */
    private static int worldId(int start) {
        var world = Numbers1710.now;
        return world == null || start < FIRST_MOD_ID ? start : world.items().own(start);
    }

    /** Whether a number below 4096 is a modern block's item's in this world. */
    static boolean modernHas(int id) {
        var world = Numbers1710.now;
        return world != null && world.items().at(id) < 0;
    }

    /** All that has a number of its own, for {@link Numbers1710}: mods' items as they were registered, then the modern ones, first those 1.7.10 had not. */
    static List<org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry> numbered() {
        ensureVanilla();
        List<org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry> out = new ArrayList<>(), known = new ArrayList<>();
        synchronized (ItemBridge.class) {
            BY_ID.keySet().stream().filter(id -> id >= FIRST_MOD_ID).sorted().forEach(id -> out.add(new org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry(
                    String.valueOf(NAMES.get(BY_ID.get(id))), false, id, id, org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.PLAIN)));
        }
        for (var modern : BuiltInRegistries.ITEM) {
            if (modern == Items.AIR || modern instanceof LegacyItemHolder) continue;
            var id = BuiltInRegistries.ITEM.getKey(modern);
            int place = BuiltInRegistries.ITEM.getId(modern);
            boolean had = vanillaReverse(modern) != null;
            boolean low = !had && id.getNamespace().equals("minecraft") && modern instanceof net.minecraft.world.item.BlockItem;
            (had ? known : out).add(new org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry(id.toString(), true, place,
                    MODERN_ID_BASE + place, low ? org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.LOW : org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.PLAIN));
        }
        out.addAll(known);
        return out;
    }

    /** The item a {@link org.kylebeep.legacyconnector.core.numbers.WorldNumbers#at} answer means. */
    static Item ofCode(int code) {
        ensureVanilla();
        if (code < 0) return legacyOfModern(BuiltInRegistries.ITEM.byId(-code - 1));
        synchronized (ItemBridge.class) {
            return code == 0 ? null : BY_ID.get(code - 1);
        }
    }

    /** Whether 1.7.10 had this item. */
    static boolean old(net.minecraft.world.item.Item modern) {
        return vanillaReverse(modern) != null;
    }

    private static void index(String name, int id, Item item) {
        LEGACY_OF_MODERN.clear(); // a name now taken by another wrapper must not answer from the cache
        cacheGeneration++;
        BY_NAME.put(name, item);
        NAMES.put(item, name);
        if (id >= 0) {
            BY_ID.putIfAbsent(id, item);
            IDS.put(item, id);
            item.mcc$registeredIdPlusOne = id + 1;
        }
        cacheGeneration++;
        IdCache.invalidate();
    }

    /** Bumped whenever LEGACY_OF_MODERN is cleared: answers kept on modern items (perf.itemLookupCache) from before are stale. */
    private static volatile int cacheGeneration;

    /** A legacyOfModern answer kept on the modern item, valid while {@link #cacheGeneration} is unchanged. */
    private record KnownLegacy(int generation, Item item) {}

    /**
     * The modern item of a 1.7.10 vanilla name and damage: the game's own 1.12 upgrade tables, except where 1.7.10 differed from
     * 1.12 (beds had no colours and were red; 1.12 reads damage 0 as white).
     */
    public static net.minecraft.world.item.Item vanillaItem(String legacyName, int meta) {
        if ("bed".equals(legacyName) || "minecraft:bed".equals(legacyName)) return Items.RED_BED;
        return VanillaFlattening.item(legacyName, meta);
    }

    /** The item a vanilla item leaves behind when used up in crafting or fluid handling (bucket for the full buckets), null for none. */
    public static Item vanillaContainerItem(VanillaInfo info) {
        net.minecraft.world.item.Item modern = fixedModern(info, 0);
        if (modern == null) modern = vanillaItem(info.legacyName(), 0);
        if (modern == null || modern == Items.AIR) return null;
        net.minecraft.world.item.Item remainder = modern.getCraftingRemainingItem();
        if (remainder == null || remainder == Items.AIR) return null;
        return legacyItemOf(new net.minecraft.world.item.ItemStack(remainder));
    }

    public static void initVanilla(Item item, VanillaInfo info) {
        net.minecraft.world.item.Item modern = fixedModern(info, 0);
        if (modern == null) modern = vanillaItem(info.legacyName(), 0);
        boolean subtypes = info.modern() instanceof net.minecraft.world.item.Item[] split && split.length > 1;
        if (info.modern() == null && info.legacyId() >= 0) {
            net.minecraft.world.item.Item first = vanillaItem(info.legacyName(), 0);
            for (int meta = 1; meta < 16 && !subtypes; meta++) {
                net.minecraft.world.item.Item other = vanillaItem(info.legacyName(), meta);
                subtypes = other != Items.AIR && other != first;
            }
        }
        var stack = new net.minecraft.world.item.ItemStack(modern);
        // today's game has no item for some of the old blocks' items (water, fire, a lit furnace): those stacked as any block
        item.mcc$setVanillaProperties(stack.isEmpty() ? 64 : stack.getMaxStackSize(), stack.getMaxDamage(), subtypes);
    }

    private static void ensureVanilla() {
        if (vanillaReady) return;
        try {
            Class.forName("legacyconnector.v1_7_10.net.minecraft.init.Items", true, ItemBridge.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        // Class.forName cost half of the render thread's time with a minimap mod reading every block of every section (Crafting Dead, #188).
        // Ready once the generated class's last constant is assigned (a call during its own static initializer returns early, before that).
        try {
            var c = Class.forName("legacyconnector.v1_7_10.net.minecraft.init.Items", false, ItemBridge.class.getClassLoader());
            var fields = Declared.fields(c);
            if (fields.length > 0 && fields[fields.length - 1].get(null) != null) vanillaReady = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // stays on the slow path
        }
    }

    private static volatile boolean vanillaReady;

    // ------------------------------------------------------------------ mod registration

    /**
     * A legacy item standing for a modern item a bridge created natively (a Forestry backpack made by Forestry itself): its stacks are
     * that modern item's, and a later registerItem of it only adds the mod's name for it.
     */
    public static synchronized Item wrapModern(String legacyName, net.minecraft.world.item.Item modern) {
        Item item = new Item(new VanillaInfo(legacyName, -1, modern));
        initVanilla(item, item.mcc$vanilla);
        index(legacyName, takeId(), item);
        return item;
    }

    /**
     * Makes {@code item} the item of {@code block} ({@code Item.getItemFromBlock}, so {@code new ItemStack(block, 1, meta)}): for a block object a bridge
     * hands out in place of a legacy library's block, whose stacks are modern items of another mod ({@link #wrapModernSubtypes}).
     */
    public static synchronized void aliasBlockItem(Block block, Item item) {
        BLOCK_ITEMS.put(block, item);
        cacheGeneration++;
    }

    /** Modern items of subtype wrappers ({@link #wrapModernSubtypes}) to their wrapper and legacy meta. */
    private static final Map<net.minecraft.world.item.Item, Object[]> SUBTYPE_REVERSE = new IdentityHashMap<>();

    /**
     * A legacy item with subtypes standing for several modern items, one per legacy meta ({@code modernByMeta[meta]}, null entries
     * and out-of-range metas fall back to meta 0): a bridge's replacement for a legacy library's metadata item (Forestry 4's
     * {@code craftingMaterial} is Forestry CE's pulsating mesh, silk wisp, woven silk, ...). Modern stacks read back as the wrapper
     * with their meta.
     */
    public static synchronized Item wrapModernSubtypes(String legacyName, net.minecraft.world.item.Item[] modernByMeta) {
        if (java.util.Arrays.stream(modernByMeta).allMatch(java.util.Objects::isNull)) throw new IllegalArgumentException("no modern item: " + legacyName);
        Item item = new Item(new VanillaInfo(legacyName, -1, modernByMeta.clone()));
        initVanilla(item, item.mcc$vanilla);
        index(legacyName, takeId(), item);
        for (int meta = 0; meta < modernByMeta.length; meta++) {
            if (modernByMeta[meta] != null) SUBTYPE_REVERSE.putIfAbsent(modernByMeta[meta], new Object[] {item, meta});
        }
        LEGACY_OF_MODERN.clear();
        cacheGeneration++;
        return item;
    }

    /** Wrappers made by {@link #wrapLate}: their modern items by meta, filled by {@link #bindLate}. */
    private static final Map<Item, net.minecraft.world.item.Item[]> LATE = new IdentityHashMap<>();

    /**
     * A legacy item with {@code metas} subtypes whose modern items are not registered yet: a stand-in's item for a library hosted at another
     * version, whose items exist only after that version's registry events, while this version's mods look them up in preInit
     * ({@code GameRegistry.findItem}) to build stacks. Until {@link #bindLate} a subtype stands for a barrier; stacks keep the wrapper and meta.
     */
    public static synchronized Item wrapLate(String legacyName, int metas) {
        net.minecraft.world.item.Item[] slots = new net.minecraft.world.item.Item[Math.max(1, metas)];
        java.util.Arrays.fill(slots, net.minecraft.world.item.Items.BARRIER);
        Item item = new Item(new VanillaInfo(legacyName, -1, slots));
        LATE.put(item, slots);
        initVanilla(item, item.mcc$vanilla);
        index(legacyName, takeId(), item);
        return item;
    }

    /** A subtype of a {@link #wrapLate} wrapper whose modern stacks carry another version's meta. */
    private record Carried(net.minecraft.world.item.Item modern, int hostedMeta) {}

    /** Per wrapper and own meta what its stacks carry, and back; both replaced whole, and null while nothing is carried (stack reads ask). */
    private static volatile Map<Item, Map<Integer, Carried>> carried;
    private static volatile Map<Carried, Object[]> carriedReverse;

    private static void setCarried(Item wrapper, int meta, Carried value) {
        Map<Item, Map<Integer, Carried>> all = new IdentityHashMap<>();
        if (carried != null) carried.forEach((w, m) -> all.put(w, new HashMap<>(m)));
        Map<Integer, Carried> own = all.computeIfAbsent(wrapper, w -> new HashMap<>());
        if (value == null) own.remove(meta); else own.put(meta, value);
        Map<Carried, Object[]> reverse = new HashMap<>();
        all.forEach((w, m) -> m.forEach((own2, c) -> reverse.putIfAbsent(c, new Object[] {w, own2})));
        carried = all;
        carriedReverse = reverse.isEmpty() ? null : reverse;
    }

    /** {wrapper, own meta} of a stack that carries another version's meta for a {@link #wrapLate} wrapper, or null. */
    private static Object[] carriedBy(net.minecraft.world.item.ItemStack stack) {
        Map<Carried, Object[]> reverse = carriedReverse;
        if (reverse == null) return null;
        Integer meta = stack.get(CompatComponents.legacyMeta());
        return meta == null ? null : reverse.get(new Carried(stack.getItem(), meta));
    }

    /**
     * Binds subtype {@code meta} of a {@link #wrapLate} wrapper to its modern item; false when it is not such a wrapper or out of range.
     * {@code hostedMeta} is the meta the hosted version's stacks carry on that item when it lists no subtype of its own for it, or -1.
     */
    public static synchronized boolean bindLate(Item wrapper, int meta, net.minecraft.world.item.Item modern, int hostedMeta) {
        net.minecraft.world.item.Item[] slots = LATE.get(wrapper);
        if (slots == null || modern == null || meta < 0 || meta >= slots.length) return false;
        slots[meta] = modern;
        if (hostedMeta >= 0) setCarried(wrapper, meta, new Carried(modern, hostedMeta));
        else {
            if (carried != null) setCarried(wrapper, meta, null); // listed by now
            SUBTYPE_REVERSE.putIfAbsent(modern, new Object[] {wrapper, meta});
        }
        LEGACY_OF_MODERN.clear();
        cacheGeneration++;
        return true;
    }

    /** After binding: subtypes left unbound stand for the first bound one, and the stack size and damage are read again. */
    public static synchronized void finishLate(Item wrapper) {
        net.minecraft.world.item.Item[] slots = LATE.get(wrapper);
        if (slots == null) return;
        net.minecraft.world.item.Item first = null;
        for (net.minecraft.world.item.Item m : slots) if (m != net.minecraft.world.item.Items.BARRIER) {
            first = m;
            break;
        }
        if (first == null) return;
        for (int i = 0; i < slots.length; i++) if (slots[i] == net.minecraft.world.item.Items.BARRIER) slots[i] = first;
        initVanilla(wrapper, wrapper.mcc$vanilla);
        LEGACY_OF_MODERN.clear();
        cacheGeneration++;
    }

    /** The modern item a wrapper stands for at {@code meta}, or null when it has none fixed (vanilla flattening decides). */
    private static net.minecraft.world.item.Item fixedModern(VanillaInfo info, int meta) {
        if (info.modern() instanceof net.minecraft.world.item.Item m) return m;
        if (info.modern() instanceof net.minecraft.world.item.Item[] split) {
            if (meta >= 0 && meta < split.length && split[meta] != null) return split[meta];
            for (net.minecraft.world.item.Item m : split) if (m != null) return m;
        }
        return null;
    }

    public static void register(Item item, String name, String modId) {
        // a numeric-id mod's item that replaced another mod's item on its id runs in that item's modern items (ItemSwaps164), outside this lock
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.ItemSwaps164.adoptOnRegister(item)) return;
        registerLocked(item, name, modId);
    }

    private static synchronized void registerLocked(Item item, String name, String modId) {
        if (item.mcc$vanilla != null && item.mcc$vanilla.modern() != null && NAMES.containsKey(item)) {
            // a bridge's wrapper of a native modern item: only the mod's own name is new
            LegacyModContainer1710 active = LegacyModContainer1710.active();
            String domain = modId != null ? modId : active != null ? active.getModId() : "minecraft";
            BY_NAME.putIfAbsent(domain + ":" + name, item);
            return;
        }
        if (NAMES.containsKey(item)) {
            LOG.warn("Legacy item {} registered twice (as {})", item, name);
            return;
        }
        LegacyModContainer1710 owner = LegacyModContainer1710.active();
        // see BlockBridge.register: items an Immibis mod hands to Immibis Core are registered while no mod is active
        org.kylebeep.legacyconnector.core.LegacyModRecord byPackage = owner == null && modId == null ? BlockBridge.ownerByPackage(item.getClass()) : null;
        String domain = modId != null ? org.kylebeep.legacyconnector.core.LegacyMods.contentId(modId) : owner != null ? owner.record().contentId
                : byPackage != null ? byPackage.contentId : "minecraft";
        // a mod passing its own id gets its own namespace too (a copy next to another version's copy has its own, LegacyModRecord.modernId)
        String namespace = owner != null && (modId == null || modId.equalsIgnoreCase(owner.record().legacyId)) ? owner.record().modernId
                : byPackage != null ? byPackage.modernId : Ids.modernModId(domain);
        ResourceLocation derivedBase = ResourceLocation.fromNamespaceAndPath(namespace, Ids.normalizePath(name).replace('/', '_'));
        String legacyName = domain + ":" + name;
        String shared = item instanceof ItemBlock ? name : BlockBridge.ownInSharedDomain(owner, domain, name, BY_NAME::containsKey);
        if (!shared.equals(name)) {
            registerLocked(item, shared, modId);
            return;
        }
        // An ItemBlock registered under its block's name is that block's item (FML linked them by name): AE2 builds
        // its item blocks itself and registers them with registerItem.
        if (item instanceof ItemBlock ib && ib.mcc$block() != null && ib.mcc$block().mcc$modern != null
                && !BLOCK_ITEMS.containsKey(ib.mcc$block()) && legacyName.equalsIgnoreCase(String.valueOf(BlockBridge.nameOf(ib.mcc$block())))) {
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) ib.mcc$block().mcc$modern);
            registerBlockItem(ib, ib.mcc$block(), blockId, legacyName);
            return;
        }
        // a mapping list, or for a numbered id the item's own name, gives an unreadable name a readable one (blocks.names,
        // core/NameMappings); the derived ids stay aliases. After the item block case: that one takes its block's id.
        ResourceLocation base = org.kylebeep.legacyconnector.core.NameMappings.mappedOrOwnName(org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM,
                derivedBase, domain, () -> BlockBridge.ownName(item.getUnlocalizedName()),
                () -> org.kylebeep.legacyconnector.core.NameMappings.formerNameOfKey(item.getUnlocalizedName()), BlockBridge::idTaken, derivedBase.getPath(), name);
        boolean sameName = BY_NAME.containsKey(legacyName);
        index(legacyName, takeId(), item);
        MOD_ITEMS.add(item);
        if (org.kylebeep.legacyconnector.compat.backport.BackportStandIns1710.registered(item, legacyName) || VanillaEquivalents.considerItem(item, name)) {
            // its stacks are the vanilla item from now on, and that vanilla item reads back as this item: drop cached answers
            LEGACY_OF_MODERN.clear();
            cacheGeneration++;
        }
        List<Runnable> moved = new ArrayList<>();
        for (int meta : discoverMetas(item)) {
            LegacyItemAdapter adapter = new LegacyItemAdapter(item, meta, properties(item));
            int waiting = moved.size();
            item.mcc$variants.put(meta, registerKind(item, base, meta, adapter, sameName, derivedBase, moved));
            DispenserBridge.variantRegistered(item, item.mcc$variants.get(meta));
            if (meta == 0 && moved.size() > waiting) SUBTYPE_BASES.put(item, base);
        }
        moved.forEach(Runnable::run);
        Runnable growItem = () -> {
            Item runs = RUNS_AS.getOrDefault(item, item); // after a swap (adoptModItem) new variants run the replacement
            List<Runnable> late = new ArrayList<>();
            for (int meta : discoverMetas(runs)) {
                if (item.mcc$variants.containsKey(meta)) continue;
                LegacyItemAdapter adapter = new LegacyItemAdapter(runs, meta, properties(runs));
                item.mcc$variants.put(meta, registerKind(item, base, meta, adapter, sameName, derivedBase, late));
                if (runs != item) runs.mcc$variants.put(meta, item.mcc$variants.get(meta));
                DispenserBridge.variantRegistered(runs, item.mcc$variants.get(meta));
            }
            late.forEach(Runnable::run);
        };
        GROWERS.put(item, growItem);
        if (discoveryFailed) {
            discoveryFailed = false;
            retryLater(growItem);
        }
        if (listsLate(item)) lateGrow(growItem);
    }

    /**
     * Items a numeric-id mod (1.4.7 to 1.6.4) constructed with {@code new Item(id)} and never passed to a registry: before 1.7 nothing
     * required it (the constructor put the item in {@code Item.itemsList}; More Swords never registers its swords). They are registered under
     * their unlocalized name for the mod whose phase constructed them (see {@link BlockBridge#implicitOwner}).
     */
    public static synchronized int registerImplicit() {
        int[] total = {0};
        legacyconnector.v1_6_4.net.minecraft.util.Ids.inEachSpace(() -> total[0] += registerImplicitInSpace());
        return total[0];
    }

    private static int registerImplicitInSpace() {
        boolean numeric = false;
        for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) numeric |= m.version.equals("1.6.4") || m.version.equals("1.5.2") || m.version.equals("1.4.7");
        if (!numeric) return 0;
        int count = 0;
        Item[] list = legacyconnector.v1_6_4.net.minecraft.util.Ids.itemsList().clone();
        for (int id = 256; id < list.length; id++) {
            Item item = list[id];
            if (item == null || item instanceof ItemBlock || NAMES.containsKey(item) || !item.mcc$variants.isEmpty()) continue;
            var owner = BlockBridge.implicitOwner(item);
            if (owner == null) continue;
            String name = null;
            try {
                name = item.getUnlocalizedName();
            } catch (RuntimeException | LinkageError ignored) {
                // an item whose name needs state the constructor never set
            }
            name = name != null && !name.isEmpty() && !name.equals("item.null") ? name.replaceFirst("^item\\.", "") : "item" + id;
            // a second object under a name its mod already used: told apart by its class, not its number
            if (BY_NAME.containsKey(owner.contentId + ":" + name)) name = name + "_" + item.getClass().getSimpleName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
            for (int n = 2; BY_NAME.containsKey(owner.contentId + ":" + name); n++) name = name.replaceAll("_v\\d+$", "") + "_v" + n;
            try {
                register(item, name, owner.legacyId);
                count++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not register the unregistered legacy item {} (id {}): {}", item, id, e.toString());
            }
        }
        if (count > 0) LOG.info("Registered {} legacy item(s) that their mods never registered (the numeric id table had them)", count);
        return count;
    }

    /** Items whose getSubItems failed while mods were still registering (it may need content created later). */
    private static final List<Runnable> RETRY = new ArrayList<>();
    /** The mod that registered each {@link #RETRY} entry (modern id), so its subtypes are listed after its own init. */
    private static final List<String> RETRY_OWNER = new ArrayList<>();

    /**
     * An item whose own class lists its subtypes through the Forge item hook {@code addCreativeItems} from state that other code fills later (RedPower's ItemMicro asks its
     * placers, which the Wiring, Machine and Control mods register in their own init, after the micro block item exists): its subtypes are listed once more when every mod has
     * loaded. Only ever adds variants.
     */
    private static boolean listsLate(Item item) {
        try {
            if (!item.getHasSubtypes()) return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        for (Class<?> c = item.getClass(); c != null && c != Object.class && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            // also when a signature names a class of an optional API that is not installed (Applied Energistics 1.5.2: Universal Electricity)
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.name().equals("addCreativeItems"))) return true;
        }
        return false;
    }

    private static void lateGrow(Runnable r) {
        RETRY.add(r);
        RETRY_OWNER.add("\u0000late");
    }

    private static void retryLater(Runnable r) {
        var c = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        RETRY.add(r);
        RETRY_OWNER.add(c == null ? null : c.record().modernId);
    }
    private static boolean discoveryFailed;
    private static boolean deferring;
    private static boolean retrying;
    /** While {@link #retrying}: every mod has loaded, nobody asks again. */
    private static boolean lastAttempt;
    /** Set while a subtype listing skipped a block of a mod whose init has not run yet: the listing is asked again later. */
    private static boolean discoveryPartial;
    /** Mods (modern ids) whose init has run, and whether every legacy mod has finished postInit. */
    private static final java.util.Set<String> INIT_DONE = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile boolean allInitDone;
    private static final Map<Class<?>, java.util.Optional<org.kylebeep.legacyconnector.core.LegacyModRecord>> OWNERS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void markInitDone(String modernId) {
        INIT_DONE.add(modernId);
    }

    public static void markAllInitDone() {
        allInitDone = true;
    }

    /**
     * A block listed while ANOTHER item's subtypes are being discovered (Thermal Dynamics' covers list every block's subtypes): in 1.7.10 that
     * listing ran when the creative tabs were filled, after every mod's init; here it runs at the end of the listing mod's init. A block of a
     * mod whose init has not run yet is skipped, since its getSubBlocks would initialize that mod's classes out of their order (ChromatiCraft's
     * progression classes failed for the whole session), and the listing is asked again once every mod has loaded. A foreign block whose
     * listing reads its icons gets them registered first; one that still fails is left out of the listing instead of ending it.
     *
     * @return false when this is not such a listing (the caller lists the block itself)
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean listForeignSubBlocks(ItemBlock ib, Block block, Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, List list) {
        Item listing = discovering;
        if (listing == null || listing == ib || block == null) return false;
        if (!allInitDone) {
            var owner = ownerOf(block.getClass());
            if (owner != null && !INIT_DONE.contains(owner.modernId) && owner != ownerOf(listing.getClass())) {
                discoveryPartial = true;
                return true;
            }
        }
        int size = list.size();
        try {
            block.getSubBlocks(item, tab, list);
        } catch (RuntimeException | LinkageError first) {
            while (list.size() > size) list.remove(list.size() - 1);
            if (first instanceof LinkageError) return true;
            registerIconsForDiscovery(ib);
            try {
                block.getSubBlocks(item, tab, list);
            } catch (RuntimeException | LinkageError e) {
                while (list.size() > size) list.remove(list.size() - 1);
                LOG.debug("{} left out of the subtype listing of {}: {}", block, listing, e.toString());
            }
        }
        return true;
    }

    /** The legacy mod a class belongs to: the one whose main class shares at least its first two package segments. */
    private static org.kylebeep.legacyconnector.core.LegacyModRecord ownerOf(Class<?> type) {
        return OWNERS.computeIfAbsent(type, k -> {
            var o = BlockBridge.ownerOf(k);
            if (o == null || o.mainClassName == null) return java.util.Optional.empty();
            String[] a = o.mainClassName.split("\\."), b = k.getName().split("\\.");
            return a.length > 2 && b.length > 2 && a[0].equals(b[0]) && a[1].equals(b[1]) ? java.util.Optional.of(o) : java.util.Optional.empty();
        }).orElse(null);
    }

    /** Whether a subtype listing asked for now would wait. */
    public static synchronized boolean defersDiscovery() {
        return deferring;
    }

    /** While set, subtype discovery waits for {@link #retryFailedDiscovery()} (the end of the registering mod's init). */
    public static synchronized void setDeferDiscovery(boolean on) {
        deferring = on;
    }

    /** Called once every legacy mod has loaded: subtypes that could not be listed during registration. */
    public static synchronized void retryFailedDiscovery() {
        retryFailedDiscovery(null);
        findDroppedSubtypes();
        addUnlistedBlockSubtypes();
        learnSubtypeNames();
    }

    /**
     * Asks every subtype that was registered under a number ({@code <base>_<meta>}, its mod could not name it while loading) for its name
     * now, and keeps the names it gives (core/LearnedNames): from the next start on it is registered under that name, the number an alias.
     * Run once every mod has loaded and again when a world starts (the client's languages are loaded by then). English only.
     */
    public static synchronized void learnSubtypeNames() {
        if (!"en_us".equals(net.minecraft.locale.Language.getInstance().getOrDefault("language.code", "en_us"))) return;
        int learned = 0;
        Map<String, Integer> perMod = new java.util.TreeMap<>();
        for (Item item : new ArrayList<>(MOD_ITEMS)) {
            if (item.mcc$variants.size() < 2) continue;
            net.minecraft.world.item.Item first = item.mcc$variants.get(0);
            ResourceLocation base = first == null ? null : SUBTYPE_BASES.getOrDefault(item, BuiltInRegistries.ITEM.getKey(first));
            if (base == null) continue;
            String baseName = null;
            boolean asked = false;
            for (var e : item.mcc$variants.entrySet()) {
                int meta = e.getKey();
                if (meta == 0) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(e.getValue());
                ResourceLocation from = KINDS.known(item, base, meta);
                if (id == null || !id.getPath().equals(from.getPath() + "_" + meta)) continue; // named already
                String derived = org.kylebeep.legacyconnector.core.NameMappings.derived(
                        org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM, from).getPath() + "_" + meta;
                if (org.kylebeep.legacyconnector.core.LearnedNames.get(base.getNamespace(), derived) != null) continue;
                if (!asked) {
                    baseName = learnableName(item, 0);
                    asked = true;
                }
                String name = learnableName(item, meta);
                if (name == null || name.equals(baseName) || name.equals(base.getPath())) continue;
                for (String c : from.equals(base) ? new String[] {name, base.getPath() + "_" + name} : new String[] {from.getPath() + "_" + name}) {
                    if (c.length() > 96 || BlockBridge.idTaken(ResourceLocation.fromNamespaceAndPath(base.getNamespace(), c))
                            || org.kylebeep.legacyconnector.core.LearnedNames.used(base.getNamespace(), c)) continue;
                    if (org.kylebeep.legacyconnector.core.LearnedNames.learn(base.getNamespace(), derived, c)) {
                        learned++;
                        perMod.merge(base.getNamespace(), 1, Integer::sum);
                    }
                    break;
                }
            }
        }
        org.kylebeep.legacyconnector.core.LearnedNames.save();
        if (learned > 0) LOG.info("Learned the names of {} numbered item subtype(s) {}; they are registered under them from the next start on (config/legacyconnector/learned-names.txt)", learned, perMod);
    }

    /** The id path a subtype's own name gives (English name, else display name, else name key), or null. */
    private static String learnableName(Item item, int meta) {
        Item outer = discovering;
        discovering = item;
        try {
            String own = BlockBridge.subtypeOwnName(item, meta);
            return own == null ? null : org.kylebeep.legacyconnector.core.NameMappings.ownPath(own.replaceFirst("^(item|tile)\\.", ""));
        } catch (RuntimeException | LinkageError e) {
            return null;
        } finally {
            discovering = outer;
        }
    }

    /**
     * The metas each item's getSubItems listed while it was registered (not the unlisted ones the layer found itself), in the order of registration:
     * late subtypes are named in this order, and of several with the same name the first one gets it (a random order named them differently in
     * every new game folder, so on a server and its clients too).
     */
    static final Map<Item, TreeSet<Integer>> LISTED_AT_REGISTRATION = new it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap<>();
    /**
     * Items with subtypes whose getSubItems listed nothing while they were registered: a mod that gives a block its subtypes only after {@code registerBlock}
     * has none to list yet. They are asked again once every mod has loaded, after all others, so that no id an item had before moves; one that still lists nothing
     * keeps its one item.
     */
    static final java.util.Set<Item> NOTHING_LISTED = new it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet<>();
    /** Each subtype item's variant registration, run again for subtypes it lists only once every mod has loaded. */
    private static final Map<Item, Runnable> GROWERS = new java.util.IdentityHashMap<>();
    /** Variants of subtypes their item listed at registration and no longer lists once every mod has loaded. */
    private static final List<net.minecraft.world.item.Item> DROPPED_VARIANTS = new ArrayList<>();

    /**
     * 1.7.10 asked for subtypes only when the creative tabs were filled, after every mod's init; the layer asks at registration to make
     * one modern item per subtype. An item whose list shrinks in between (init replaces its tables: a book item registered with four
     * books and then given one) keeps variants the mod no longer handles, whose name, icon and tooltip index past its tables. Those (not
     * listed any more, and their name throws; never metadata 0) stay registered, since worlds may hold them, but are hidden from the
     * recipe viewers, as they were absent from 1.7.10's item lists. A subtype that is only listed differently keeps its place.
     */
    private static void findDroppedSubtypes() {
        int hidden = 0;
        int grownItems = 0;
        int before = BuiltInRegistries.ITEM.size();
        for (Item item : new ArrayList<>(LISTED_AT_REGISTRATION.keySet())) {
            java.util.Set<Integer> now = listedNow(item);
            if (now == null || now.isEmpty()) continue; // a list that fails or is empty now proves nothing
            // subtypes added after the item's mod finished init (another mod's IMC or postInit: materials sent to Tinkers' Construct make
            // part subtypes of its part items) get their own variants, as 1.7.10 listed them when the creative tabs were filled
            boolean grows = false;
            for (int meta : now) grows |= !item.mcc$variants.containsKey(meta);
            Runnable grower = grows ? GROWERS.get(item) : null;
            if (grower != null) {
                try {
                    grower.run();
                    grownItems++;
                } catch (RuntimeException | LinkageError ex) {
                    LOG.warn("Late subtypes of {} could not be registered", item, ex);
                }
            }
            for (int meta : LISTED_AT_REGISTRATION.get(item)) {
                // an item lists differently after init for many reasons (charged tools listed charged only, ores listed by config):
                // only a subtype the item can no longer even name is one it stopped handling
                if (now.contains(meta) || meta == 0 || namesSubtype(item, meta)) continue;
                net.minecraft.world.item.Item variant = item.mcc$variants.get(meta);
                if (variant != null && !DROPPED_VARIANTS.contains(variant)) {
                    DROPPED_VARIANTS.add(variant);
                    hidden++;
                }
            }
        }
        for (Item item : new ArrayList<>(NOTHING_LISTED)) {
            Runnable grower = LISTED_AT_REGISTRATION.containsKey(item) ? null : GROWERS.get(item); // listed since (the end of its mod's init): asked above
            if (grower == null) continue;
            int had = item.mcc$variants.size();
            try {
                grower.run(); // asks with the icons registered too, as the listing at registration did
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("Late subtypes of {} could not be registered", item, ex);
            }
            discoveryFailed = false; // nobody asks again
            if (item.mcc$variants.size() > had) grownItems++;
        }
        LISTED_AT_REGISTRATION.clear();
        NOTHING_LISTED.clear();
        GROWERS.clear();
        if (grownItems > 0) LOG.info("{} item(s) listed subtypes added after their mod's init: {} more item variant(s)", grownItems, BuiltInRegistries.ITEM.size() - before);
        if (hidden > 0) {
            List<String> ids = new ArrayList<>();
            for (var v : DROPPED_VARIANTS) ids.add(String.valueOf(BuiltInRegistries.ITEM.getKey(v)));
            LOG.info("{} subtype variant(s) are no longer listed by their items after init; hidden from the recipe viewers: {}", hidden, ids);
        }
    }

    /**
     * With raised metadata limits: an item for each value of a block that no item list names although it is a subtype, once one value above 15 is known: those the
     * ore dictionary holds, and those the block drops as itself (see WideIds1710.unlisted). Absent from the item lists, as before.
     */
    private static void addUnlistedBlockSubtypes() {
        if (!org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.ON) return;
        int items = 0, blocks = 0;
        Map<Item, TreeSet<Integer>> ores = oreDictionarySubtypes();
        for (Item item : new ArrayList<>(MOD_ITEMS)) {
            if (!(item instanceof ItemBlock ib) || ib.mcc$block() == null || item.mcc$variants.isEmpty() || item.mcc$damageCounter) continue;
            Block block = ib.mcc$block();
            TreeSet<Integer> known = new TreeSet<>(item.mcc$variants.keySet()), found = new TreeSet<>(ores.getOrDefault(item, new TreeSet<>()));
            known.addAll(found);
            if (known.last() <= 15) continue;
            int before = items;
            found.addAll(org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.unlisted(known, Short.MAX_VALUE,
                    m -> ib.getMetadata(block.damageDropped(m)) == m ? m : -1));
            found.removeAll(item.mcc$variants.keySet());
            for (int meta : found) {
                net.minecraft.world.item.Item made = blockVariant(ib, block, meta);
                if (made == null) break;
                UNLISTED_VARIANTS.add(made);
                items++;
                // an ore the mod leaves out of its own list is one of another world's ground: no deepslate form
                if (meta > 15 && block.mcc$modern instanceof LegacyBlockAdapter base) base.sitsInOwnRock(ib.getMetadata(meta));
            }
            if (items > before) blocks++;
        }
        if (items > 0) LOG.info("{} subtype(s) of {} block(s) are in no item list, only in the ore dictionary or what the blocks drop; each has an item of its own, hidden from the recipe viewers", items, blocks);
    }

    /** The numbered subtypes of blocks that mods entered in the ore dictionary. */
    private static Map<Item, TreeSet<Integer>> oreDictionarySubtypes() {
        Map<Item, TreeSet<Integer>> out = new java.util.IdentityHashMap<>();
        for (var stacks : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$registrations().values()) {
            for (ItemStack s : stacks) {
                if (s == null || !(s.getItem() instanceof ItemBlock)) continue;
                int meta = s.getItemDamage();
                if (meta > 0 && meta < Short.MAX_VALUE) out.computeIfAbsent(s.getItem(), k -> new TreeSet<>()).add(meta);
            }
        }
        return out;
    }

    private static final List<net.minecraft.world.item.Item> UNLISTED_VARIANTS = new ArrayList<>();

    /** Registers the item of one more metadata of a block, null when the block is not a modern one. */
    private static net.minecraft.world.item.Item blockVariant(ItemBlock item, Block block, int meta) {
        if (!(block.mcc$modern instanceof LegacyBlockAdapter adapter)) return null;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(adapter.block());
        List<Runnable> late = new ArrayList<>();
        net.minecraft.world.item.Item[] made = new net.minecraft.world.item.Item[1];
        LegacyRegistrar.lateKinds(adapter.block(), () -> {
            made[0] = registerKind(item, id, meta, new LegacyBlockItemAdapter(adapter, item, meta, properties(item)), false,
                    org.kylebeep.legacyconnector.core.NameMappings.derived(org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM, id), late);
            item.mcc$variants.put(meta, made[0]);
            late.forEach(Runnable::run);
        });
        return made[0];
    }

    /** Whether the item still names the subtype (its name lookups do not throw). */
    private static boolean namesSubtype(Item item, int meta) {
        Item outer = discovering;
        discovering = item;
        try {
            ItemStack stack = new ItemStack(item, 1, meta);
            item.getUnlocalizedName(stack); // (not the display name: some read the client player, absent at init)
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        } finally {
            discovering = outer;
        }
    }

    /** The metas the item lists now, or null when listing fails. */
    private static java.util.Set<Integer> listedNow(Item item) {
        Item outer = discovering;
        discovering = item;
        try {
            List<Object> list = new ArrayList<>();
            listKinds(item, list);
            java.util.Set<Integer> out = new java.util.HashSet<>();
            for (Object o : list) if (o instanceof ItemStack s && s.getItem() == item) out.add(s.getItemDamage() & 0x7FFF);
            return out;
        } catch (RuntimeException | LinkageError e) {
            return null;
        } finally {
            discovering = outer;
        }
    }

    /** Stacks of the variants {@link #findDroppedSubtypes} hid, for the recipe viewers. */
    public static synchronized List<net.minecraft.world.item.ItemStack> droppedVariantStacks() {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (var v : DROPPED_VARIANTS) out.add(new net.minecraft.world.item.ItemStack(v));
        for (var v : UNLISTED_VARIANTS) out.add(new net.minecraft.world.item.ItemStack(v));
        return out;
    }

    /** The damage values of a vanilla item that the game itself has an item for (a fish's 0 to 3). */
    static List<Integer> vanillaKinds(Item item) {
        List<Integer> out = new ArrayList<>();
        for (int meta = 0; meta < 16; meta++) {
            if (item.mcc$variants.containsKey(meta)) continue;
            if (meta == 0 || item.getHasSubtypes() && toModern(item, 1, meta).get(CompatComponents.legacyMeta()) == null) out.add(meta);
        }
        return out;
    }

    /**
     * The kinds a mod's own class of a vanilla item ({@link VanillaItemSwaps}) lists and the game has no item for (Mariculture's fish species beyond the four):
     * each gets a modern item, as {@code <mod>:<name>_<damage>}. Asked after the mod's init and again when every mod has loaded.
     */
    static void registerExtraKinds(Item item, String name) {
        if (!item.getHasSubtypes()) return;
        var owner = BlockBridge.ownerByPackage(item.getClass());
        String namespace = owner != null ? owner.modernId : Ids.modernModId(item.getClass().getName().replaceFirst("\\..*", ""));
        ResourceLocation base = ResourceLocation.fromNamespaceAndPath(namespace, name);
        List<Integer> own = vanillaKinds(item);
        if (MOD_ITEMS.stream().noneMatch(known -> known == item)) MOD_ITEMS.add(item); // its icons, models and colours
        List<Runnable> moved = new ArrayList<>();
        for (int meta : discoverMetas(item)) {
            if (own.contains(meta) || item.mcc$variants.containsKey(meta)) continue;
            item.mcc$variants.put(meta, registerKind(item, base, meta, new LegacyItemAdapter(item, meta, properties(item)), false, null, moved));
        }
        moved.forEach(Runnable::run);
        LEGACY_OF_MODERN.clear();
        cacheGeneration++;
    }

    /** The entries registered by one mod (its modern id), or all of them for null. */
    public static synchronized void retryFailedDiscovery(String owner) {
        List<Runnable> todo = new ArrayList<>();
        for (int i = 0; i < RETRY.size(); i++) {
            if (owner == null || owner.equals(RETRY_OWNER.get(i))) {
                todo.add(RETRY.remove(i));
                RETRY_OWNER.remove(i);
                i--;
            }
        }
        int before = BuiltInRegistries.ITEM.size();
        retrying = true;
        lastAttempt = owner == null;
        try {
            for (int i = 0; i < todo.size(); i++) {
                Runnable r = todo.get(i);
                discoveryFailed = false;
                try {
                    r.run();
                } catch (RuntimeException | LinkageError e) {
                    LOG.warn("Subtype discovery failed again", e);
                }
                // still incomplete at the end of its mod's init (content its postInit creates, a block of a mod not yet initialized):
                // asked once more when every mod has loaded
                if (discoveryFailed && owner != null) {
                    RETRY.add(r);
                    RETRY_OWNER.add(null);
                }
                discoveryFailed = false;
            }
        } finally {
            retrying = lastAttempt = false;
        }
        VanillaItemSwaps.made().forEach((item, name) -> {
            var by = BlockBridge.ownerByPackage(item.getClass());
            if (owner != null && (by == null || !owner.equals(by.modernId))) return;
            retrying = true;
            lastAttempt = owner == null;
            try {
                registerExtraKinds(item, name);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("The kinds {} adds to minecraft:{} could not be registered", item.getClass().getName(), name, e);
            } finally {
                retrying = lastAttempt = discoveryFailed = false;
            }
        });
        if (!todo.isEmpty()) LOG.debug("Late subtype discovery: {} item(s), {} more item variant(s)", todo.size(), BuiltInRegistries.ITEM.size() - before);
    }

    public static synchronized void registerBlockItem(ItemBlock item, Block block, ResourceLocation requestedId, String legacyName) {
        ResourceLocation blockId = requestedId;
        if (blockId == null || blockId.equals(BuiltInRegistries.BLOCK.getDefaultKey())) {
            // the block's modern twin is not in the block registry (getKey answers the default, air): every such item would
            // register as minecraft:air and be dropped as a duplicate. Use the legacy name the item is registered by.
            blockId = Ids.location(legacyName, "minecraft");
            LOG.warn("Block item {} ({}) of block {} has no registered modern block; registering it as {}", legacyName, item.getClass().getName(),
                    block == null ? null : block.getClass().getName(), blockId);
        }
        final ResourceLocation id = blockId;
        boolean sameName = BY_NAME.containsKey(legacyName);
        if (BLOCK_ITEMS.get(block) instanceof ItemBlock before) before.mcc$ofItsBlock = false;
        item.mcc$ofItsBlock = block != null;
        index(legacyName, takeId(), item); // its own number still finds it: worlds saved before items took their block's hold it
        MOD_ITEMS.add(item);
        BLOCK_ITEMS.put(block, item);
        ITEM_BLOCKS.put(item, block);
        LegacyBlockAdapter adapter = block == null ? null : (LegacyBlockAdapter) block.mcc$modern;
        if (adapter == null) {
            // no modern block: a BlockItem without a block breaks every mod that walks the item registry (Supplementaries'
            // fire behaviours called getBlock().defaultBlockState() and no world could load). The legacy item stays known to legacy code.
            LOG.warn("Block item {} is not registered as a modern item: its block {} has no modern block", legacyName,
                    block == null ? null : block.getClass().getName());
            return;
        }
        List<Integer> metas = new ArrayList<>(discoverMetas(item));
        Collections.reverse(metas); // meta 0 last, so it becomes the block's canonical BlockItem
        List<Runnable> moved = new ArrayList<>();
        ResourceLocation derivedId = org.kylebeep.legacyconnector.core.NameMappings.derived(org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM, id);
        for (int meta : metas) {
            int waiting = moved.size();
            LegacyBlockItemAdapter modern = new LegacyBlockItemAdapter(adapter, item, meta, properties(item));
            item.mcc$variants.put(meta, registerKind(item, id, meta, modern, sameName, derivedId, moved));
            if (meta == 0 && moved.size() > waiting) SUBTYPE_BASES.put(item, id);
        }
        runMovedBlockItems(moved, adapter, item, metas.isEmpty() ? null : metas.get(metas.size() - 1));
        Runnable growBlockItem = () -> LegacyRegistrar.lateKinds(adapter.block(), () -> {
            List<Runnable> late = new ArrayList<>();
            for (int meta : discoverMetas(item)) {
                if (item.mcc$variants.containsKey(meta)) continue;
                LegacyBlockItemAdapter modern = new LegacyBlockItemAdapter(adapter, item, meta, properties(item));
                item.mcc$variants.put(meta, registerKind(item, id, meta, modern, sameName, derivedId, late));
            }
            late.forEach(Runnable::run);
        });
        if (discoveryFailed) {
            discoveryFailed = false;
            retryLater(growBlockItem);
        }
        GROWERS.put(item, growBlockItem);
        if (listsLate(item)) lateGrow(growBlockItem);
    }

    /** Which item has the kinds of a base id. */
    private static final org.kylebeep.legacyconnector.core.registry.KindBases KINDS = new org.kylebeep.legacyconnector.core.registry.KindBases();

    /**
     * Registers the variant of a damage value under its id ({@link #variantId}), or the item's own one when another item has it.
     *
     * @param derivedBase the base id before any renaming, or null for one that never had another
     */
    private static net.minecraft.world.item.Item registerKind(Item item, ResourceLocation base, int meta, net.minecraft.world.item.Item variant, boolean sameName,
            ResourceLocation derivedBase, List<Runnable> moved) {
        ResourceLocation from = meta == 0 || sameName ? base : KINDS.of(item, base, meta);
        ResourceLocation id = variantId(item, base, from, meta);
        ResourceLocation derived = derivedBase == null ? null : derivedVariant(from.equals(base) ? derivedBase : from, meta);
        return registerVariant(id, variant, sameName, derived, moved, () -> meta == 0 ? KINDS.own(item, base) : LegacyRegistrar.ownId(id));
    }

    /** The id a moved item's subtypes are named after: its first variant has another ({@link #registerVariant}). */
    private static final Map<Item, ResourceLocation> SUBTYPE_BASES = new java.util.IdentityHashMap<>();

    /**
     * Registers a variant under {@code id} and, when {@code derived} was its id before any renaming, keeps that as an alias. When another
     * legacy item, or another metadata, holds {@code id} (names that differ only in what a modern id cannot say, or a subtype's id that is also
     * an item's name), the variant goes to {@code moved}, to be run once the item's other variants have their ids, and gets an id of its own.
     * {@code ownId} answers that one. {@code sameName}: its legacy name was registered before, the same name twice; the first then stays, as for any other holder.
     */
    static net.minecraft.world.item.Item registerVariant(ResourceLocation id, net.minecraft.world.item.Item variant, boolean sameName,
            ResourceLocation derived, List<Runnable> moved, java.util.function.Supplier<ResourceLocation> ownId) {
        if (!sameName && BuiltInRegistries.ITEM.containsKey(id) && otherLegacyContent(BuiltInRegistries.ITEM.get(id), variant)) {
            moved.add(() -> {
                ResourceLocation own = ownId.get();
                LegacyRegistrar.register(BuiltInRegistries.ITEM, own, variant);
                if (derived != null) BlockBridge.aliasRenamed(BuiltInRegistries.ITEM, derived, own);
            });
            return variant;
        }
        net.minecraft.world.item.Item kept = LegacyRegistrar.register(BuiltInRegistries.ITEM, id, variant);
        if (derived != null) BlockBridge.aliasRenamed(BuiltInRegistries.ITEM, derived, id);
        return kept;
    }

    private static boolean otherLegacyContent(net.minecraft.world.item.Item there, net.minecraft.world.item.Item variant) {
        return there instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder a
                && variant instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder b
                && (a.legacyItem() != b.legacyItem() || a.legacyMeta() != b.legacyMeta());
    }

    /** {@link #registerVariant}'s moved variants of a block's item; the one registered last would else be the block's item. */
    private static void runMovedBlockItems(List<Runnable> moved, LegacyBlockAdapter adapter, ItemBlock item, Integer canonical) {
        if (moved.isEmpty()) return;
        moved.forEach(Runnable::run);
        Object own = canonical == null ? null : item.mcc$variants.get(canonical);
        if (own instanceof net.minecraft.world.item.BlockItem b && b.getBlock() == adapter.block()) {
            net.minecraft.world.item.Item.BY_BLOCK.put(b.getBlock(), b);
        }
    }

    /** The id of an item's damage variant: its own name (English name, else name key; core/NameMappings), {@code <base>_<meta>} only without one.
     *  {@code from}: the base id this kind is named after ({@code KINDS}). */
    private static ResourceLocation variantId(Item item, ResourceLocation base, ResourceLocation from, int meta) {
        // a subtype of numbered content takes the English name of that damage value (core/NameMappings)
        return org.kylebeep.legacyconnector.core.NameMappings.subtype(org.kylebeep.legacyconnector.core.NameMappings.Kind.BLOCK_ITEM, from, meta, null,
                org.kylebeep.legacyconnector.core.registry.KindBases.named(from, base, () -> BlockBridge.subtypeOwnName(item, meta)),
                org.kylebeep.legacyconnector.core.registry.KindBases.named(from, base, () -> BlockBridge.subtypeKey(item, meta)), BlockBridge::idTaken);
    }

    /** The id the layer gave an item's damage variant before any mapping ({@code <derived base>_<meta>}): an alias of the mapped one. */
    private static ResourceLocation derivedVariant(ResourceLocation derivedBase, int meta) {
        return meta == 0 ? derivedBase : ResourceLocation.fromNamespaceAndPath(derivedBase.getNamespace(), derivedBase.getPath() + "_" + meta);
    }

    /**
     * The attack damage the legacy item declares through {@code getAttributeModifiers}/{@code getItemAttributeModifiers} (mods override
     * them to give their tools and weapons damage); falls back to the item's own damage field.
     */
    @SuppressWarnings("rawtypes")
    private static float attackDamageFromModifiers(Item item, float fallback) {
        try {
            com.google.common.collect.Multimap map = item.getAttributeModifiers(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, 0));
            if (map == null) return fallback;
            String key = legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName();
            java.util.Collection values = map.get(key);
            if (values == null || values.isEmpty()) return fallback;
            double sum = 0;
            for (Object o : values) {
                if (o instanceof legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier m && m.getOperation() == 0) sum += m.getAmount();
            }
            return sum > 0 ? (float) sum : fallback;
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    /**
     * The 1.21 attack speed of a legacy weapon (attacks per second), or NaN for none: 1.7.10 had no cooldown, so a legacy sword or tool given
     * only damage swung at the bare hand's 4.0 and the cooldown never applied. As 1.9 fitted vanilla's: swords 1.6, pickaxes 1.2, shovels and
     * axes 1.0 (and their subclasses: every mod's weapons built on them). Off with {@code items.modernCombat=false}.
     */
    public static double legacyAttackSpeed(Item item) {
        return legacyAttackSpeed(item, org.kylebeep.legacyconnector.core.LegacyConfig.modernWeaponCombat());
    }

    static double registeredAttackSpeed(Item item, boolean modern, boolean legacyAttacks) {
        return switch (LegacyCombat1710.mode(modern, legacyAttacks)) {
            case MODERN_TABLE -> legacyAttackSpeed(item, true);
            case NO_COOLDOWN -> LegacyCombat1710.NO_COOLDOWN_SPEED;
            case BARE_HAND -> Double.NaN;
        };
    }

    private static double legacyAttackSpeed(Item item, boolean modern) {
        if (!modern) return Double.NaN;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSword) return 1.6D;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe) return 1.2D;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSpade || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemAxe) return 1.0D;
        // other tools (hammers, multi-tools, mattocks) swing like the pickaxe; any other item with attack damage (mods' weapons that do not extend
        // ItemSword: daggers, scythes, battleaxes) like a sword. Asked only for items that deal damage.
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemTool) return 1.2D;
        return 1.6D;
    }

    /** Drops the attack speed line of legacy weapons that have no cooldown (the number would only say 1024). */
    public static void hideNoCooldownLine(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) {
        if (!LegacyCombat1710.hasNoCooldown(e.getItemStack())) return;
        e.getToolTip().removeIf(LegacyCombat1710::isAttackSpeedLine);
    }

    /**
     * What a legacy armour piece declares through {@code getAttributeModifiers} (1.7.10 applied them while the piece was worn): speed,
     * health and knockback resistance become modern attribute modifiers of the armour slot, so e.g. boots that double the walking speed do
     * (and the field of view that follows the speed behaves as it did).
     */
    @SuppressWarnings("rawtypes")
    private static boolean addArmorAttributeModifiers(Item item, int armorType, net.minecraft.world.item.component.ItemAttributeModifiers.Builder modifiers,
            net.minecraft.world.entity.EquipmentSlotGroup group) {
        boolean any = false;
        try {
            com.google.common.collect.Multimap map = item.getAttributeModifiers(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, 0));
            if (map == null || map.isEmpty()) return false;
            var attributes = new java.util.LinkedHashMap<String, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>>();
            attributes.put("generic.movementSpeed", net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            attributes.put("generic.maxHealth", net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            attributes.put("generic.knockbackResistance", net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
            int n = 0;
            for (var entry : attributes.entrySet()) {
                java.util.Collection values = map.get(entry.getKey());
                if (values == null) continue;
                for (Object o : values) {
                    if (!(o instanceof legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier m)) continue;
                    var op = switch (m.getOperation()) {
                        case 1 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
                        case 2 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
                        default -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
                    };
                    modifiers.add(entry.getValue(), new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_armor_attr_" + armorType + "_" + n++),
                            m.getAmount(), op), group);
                    any = true;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a mod's getAttributeModifiers that needs a world or a stack tag: leave the piece without extra modifiers
        }
        return any;
    }

    /**
     * Metadata or durability: 1.7.10 kept both in one number (the stack's damage). An item is worn by it when it is damageable in 1.7.10's sense
     * (a maximum damage and no subtypes), or when it declares subtypes but its damage is a counter: it has a maximum damage, its class draws
     * a durability bar of its own (Forge's showDurabilityBar / getDurabilityForDisplay) and its creative list holds no variant but the ends of
     * that range (full and empty). A gun that counts spent ammunition in its damage is such an item; an item whose metadata names its variants
     * lists them. Such items are one modern item with durability, the damage read and written as wear.
     */
    public static boolean wornByDamage(Item item) {
        return item.isDamageable() || item.mcc$damageCounter;
    }

    /**
     * Mod bus: an item found to count its damage ({@link #wornByDamage}) after its modern item was built (its subtypes are listed after its mod's
     * init, the modern item is registered before) gets the durability its properties would have given it.
     */
    public static void onModifyDefaultComponents(net.neoforged.neoforge.event.ModifyDefaultComponentsEvent event) {
        List<Map.Entry<Item, Item>> swapped;
        synchronized (ItemBridge.class) {
            defaultsBuilt = true;
            swapped = new ArrayList<>(SWAPPED_DEFAULTS.entrySet());
            SWAPPED_DEFAULTS.clear();
        }
        // a swapped item's stack size, durability and attribute modifiers are the replacement's, as its own properties give them (adoptModItem)
        for (var e : swapped) {
            Item original = e.getKey(), replacement = RUNS_AS.getOrDefault(e.getKey(), e.getValue());
            var own = ownComponents(replacement);
            if (own == null) continue;
            for (var modern : new java.util.LinkedHashSet<>(original.mcc$variants.values())) {
                event.modify(modern, b -> {
                    for (var type : SWAPPED_COMPONENTS) setOrRemove(b, type, own);
                });
            }
        }
        // every constructor has run and the subtypes are listed: the modern defaults follow what the finished items say
        List<Item> items;
        synchronized (ItemBridge.class) {
            items = new ArrayList<>(MOD_ITEMS);
        }
        for (Item item : items) {
            followDurability(item);
            followAttributes(item);
        }
    }

    /**
     * Attack damage, attack speed, armour points and the item's own attribute modifiers of a mod item's modern items as the finished item answers them.
     * {@link #properties} read them at registration, which a mod may do from a constructor before it sets the fields they come from (a damage value
     * assigned after {@code registerItem}, or read from a config in init); 1.7.10 asked {@code getAttributeModifiers} on use. Every legacy lifecycle
     * phase has run by now. Not for the setters' call: the getters of a half built item are not to be asked.
     */
    private static void followAttributes(Item item) {
        if (item.mcc$vanilla != null || item.mcc$variants.isEmpty()) return;
        var own = ownComponents(item);
        if (own == null) return;
        var now = own.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        for (var modern : new java.util.LinkedHashSet<>(item.mcc$variants.values())) {
            if (!(modern instanceof LegacyItemAdapter a && a.legacyItem() == item || modern instanceof LegacyBlockItemAdapter b && b.legacyItem() == item)) continue;
            var followed = withAttributes(modern.components(), now);
            if (followed == null) continue;
            modern.components = followed;
            lateSwaps = true; // a stack made before keeps the old map: it reads the item's current one
        }
    }

    /** {@code have} with the attribute modifiers given, or null when it holds them already. */
    static net.minecraft.core.component.DataComponentMap withAttributes(net.minecraft.core.component.DataComponentMap have,
            net.minecraft.world.item.component.ItemAttributeModifiers modifiers) {
        if (modifiers.equals(have.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY))) return null;
        var b = net.minecraft.core.component.DataComponentMap.builder().addAll(have);
        b.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers);
        return net.minecraft.world.item.Item.Properties.validateComponents(b.build());
    }

    /**
     * Durability and stack size of a mod item's modern items as the legacy item answers them now. {@link #properties} read them when the item was
     * registered, and mods register from a constructor before it sets them (Actually Additions' knife calls setMaxDamage(100) and setMaxStackSize(1)
     * after that: no durability, so its wear was lost and it crafted for ever). 1.7.10 read both on use, so the shim's setters call this too.
     */
    public static synchronized void followDurability(Item item) {
        if (item.mcc$vanilla != null || item.mcc$variants.isEmpty()) return;
        boolean worn;
        int max, limit;
        try {
            worn = wornByDamage(item);
            max = org.kylebeep.legacyconnector.core.LegacyDurability.modern(item.getMaxDamage());
            limit = Math.max(1, Math.min(99, item.getItemStackLimit()));
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        for (var modern : new java.util.LinkedHashSet<>(item.mcc$variants.values())) {
            if (!(modern instanceof LegacyItemAdapter a && a.legacyItem() == item || modern instanceof LegacyBlockItemAdapter b && b.legacyItem() == item)) continue;
            var followed = followed(modern.components(), worn && max > 0, max, limit);
            if (followed == null) continue;
            modern.components = followed;
            lateSwaps = true; // a stack made before keeps the old map: it reads the item's current one
        }
    }

    /** {@code have} with the durability or stack size given, or null when it holds them already. */
    static net.minecraft.core.component.DataComponentMap followed(net.minecraft.core.component.DataComponentMap have, boolean worn, int max, int limit) {
        Integer wantMax = worn ? max : null;
        int stack = worn ? 1 : limit;
        if (java.util.Objects.equals(have.get(DataComponents.MAX_DAMAGE), wantMax) && java.util.Objects.equals(have.get(DataComponents.MAX_STACK_SIZE), stack)) return null;
        var b = net.minecraft.core.component.DataComponentMap.builder().addAll(have);
        b.set(DataComponents.MAX_STACK_SIZE, stack);
        b.set(DataComponents.MAX_DAMAGE, wantMax);
        b.set(DataComponents.DAMAGE, worn ? Integer.valueOf(0) : null); // null removes
        return net.minecraft.world.item.Item.Properties.validateComponents(b.build());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setOrRemove(net.minecraft.core.component.DataComponentPatch.Builder b, net.minecraft.core.component.DataComponentType type,
            net.minecraft.core.component.DataComponentMap own) {
        Object value = own.get(type);
        if (value != null) b.set(type, value);
        else b.remove(type);
    }

    private static boolean damageCounter(Item item, java.util.Set<Integer> metas) {
        int max;
        try {
            max = item.getMaxDamage();
            if (max <= 0 || !item.getHasSubtypes()) return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        for (int meta : metas) if (meta != 0 && meta != max) return false;
        for (Class<?> c = item.getClass(); c != null && c != Object.class && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.count() == 1 && (m.name().equals("showDurabilityBar") || m.name().equals("getDurabilityForDisplay")))) return true;
        }
        return false;
    }

    private static net.minecraft.world.item.Item.Properties properties(Item item) {
        var p = org.kylebeep.legacyconnector.core.host.HostProperties.item();
        if (wornByDamage(item)) p.durability(org.kylebeep.legacyconnector.core.LegacyDurability.modern(item.getMaxDamage()));
        else p.stacksTo(Math.max(1, Math.min(99, item.getItemStackLimit())));
        float damage;
        try {
            damage = item.mcc$attackDamage();
        } catch (RuntimeException e) {
            damage = 0;
        }
        damage = attackDamageFromModifiers(item, damage);
        var modifiers = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
        boolean anyModifier = false;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor && armor.armorType >= 0 && armor.armorType < 4
                && armor.damageReduceAmount > 0) {
            var group = new net.minecraft.world.entity.EquipmentSlotGroup[] {net.minecraft.world.entity.EquipmentSlotGroup.HEAD,
                    net.minecraft.world.entity.EquipmentSlotGroup.CHEST, net.minecraft.world.entity.EquipmentSlotGroup.LEGS,
                    net.minecraft.world.entity.EquipmentSlotGroup.FEET}[armor.armorType];
            modifiers.add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_armor_" + armor.armorType),
                            armor.damageReduceAmount, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), group);
            anyModifier = true;
        }
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor && armor.armorType >= 0 && armor.armorType < 4) {
            var group = new net.minecraft.world.entity.EquipmentSlotGroup[] {net.minecraft.world.entity.EquipmentSlotGroup.HEAD,
                    net.minecraft.world.entity.EquipmentSlotGroup.CHEST, net.minecraft.world.entity.EquipmentSlotGroup.LEGS,
                    net.minecraft.world.entity.EquipmentSlotGroup.FEET}[armor.armorType];
            anyModifier |= addArmorAttributeModifiers(item, armor.armorType, modifiers, group);
        }
        if (anyModifier && damage <= 0) p.attributes(modifiers.build());
        if (damage > 0) {
            // 1.6 and 1.7.10 added the weapon's number to the player's base 1, as the modern attribute does; up to 1.5.2 it was the whole damage
            boolean whole = legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore16(item);
            double speed = registeredAttackSpeed(item, org.kylebeep.legacyconnector.core.LegacyConfig.modernWeaponCombat(),
                    org.kylebeep.legacyconnector.core.LegacyConfig.legacyAttacks());
            // only the 1.9 table takes 1 off a sword (legacy damage plus the player's base 1 is the old game's total)
            boolean sword = item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSword
                    && !Double.isNaN(legacyAttackSpeed(item));
            var weapon = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                            new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID,
                                    sword || whole ? Math.max(0, damage - 1) : damage, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                            net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
            if (!Double.isNaN(speed)) {
                weapon.add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED,
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID,
                                speed - 4.0D, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
            }
            p.attributes(weapon.build());
        }
        var songKey = Records1710.songKey(item);
        // the disc's own tooltip names the record
        if (songKey != null) p.component(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE,
                new net.minecraft.world.item.JukeboxPlayable(new net.minecraft.world.item.EitherHolder<>(songKey), false));
        if (item.hasContainerItem() && item.getContainerItem() != null && item.getContainerItem().mcc$variants.containsKey(0)) {
            p.craftRemainder(item.getContainerItem().mcc$variants.get(0));
        }
        return p;
    }

    /**
     * What a mob's hit has to add for its held weapon: up to 1.5.2 it added the item's whole number to its own damage, and the item's attribute is one
     * lower than that for the player ({@link #properties}).
     */
    public static float heldByMobBonus(net.minecraft.world.item.ItemStack tool) {
        if (!(tool.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder holder) || !(holder.legacyItem() instanceof Item item)
                || !tool.has(DataComponents.ATTRIBUTE_MODIFIERS) || !legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore16(item)) return 0.0F;
        for (var e : tool.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers()) {
            if (e.modifier().is(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID)) return 1.0F;
        }
        return 0.0F;
    }

    /** Asks the legacy item which subtypes exist ({@code getSubItems}); always includes 0. */
    private static void registerIconsForDiscovery(Item item) {
        // the maps are thrown away: what the icons subscribe is replaced by the atlas's own (ReflectiveEventBus.IconPass)
        try (var pass = org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.IconPass.detached()) {
            if (item instanceof ItemBlock ib && ib.mcc$block() != null) {
                ib.mcc$block().registerBlockIcons(new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(0, "textures/blocks"));
            }
            // an item of a mod's own atlas gets that atlas: a map made here under its sprite number would take its place for good, with the item folder
            item.registerIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.mcc$forSpriteNumber(item.getSpriteNumber(),
                    new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(0, "textures/blocks"),
                    new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items")));
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Icon registration for subtype discovery failed for {}", item, e);
        }
    }

    /** Whether a constructor of the item's own (mod) class is still running: the item registers itself before it is fully built. */
    private static boolean inOwnConstructor(Item item) {
        Class<?> type = item.getClass();
        try {
            return STACK.walk(frames -> frames.anyMatch(f -> f.getMethodName().equals("<init>") && f.getDeclaringClass() != Object.class
                    && !f.getDeclaringClass().getName().startsWith("legacyconnector.") && f.getDeclaringClass().isAssignableFrom(type)));
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static final StackWalker STACK = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private static int distinctMetas(Item item, List<Object> list) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (Object o : list) if (o instanceof ItemStack s && s.getItem() == item) out.add(s.getItemDamage() & 0x7FFF);
        return out.size();
    }

    /** The subtypes of an item; those of one that goes through every block or item for them only once every mod has loaded (facades). */
    private static List<Integer> discoverMetas(Item item) {
        if (lastAttempt || allInitDone) return listMetas(item);
        Item outer = discovering;
        boolean counted = item.mcc$damageCounter;
        List<Integer> metas = new ArrayList<>();
        if (!org.kylebeep.legacyconnector.core.RegistryWalk.asks(item, () -> metas.addAll(listMetas(item)))) return metas;
        discovering = outer;
        item.mcc$damageCounter = counted; // judged by a list that ended
        discoveryPartial = false;
        discoveryFailed = true; // asked again
        return new ArrayList<>(List.of(0));
    }

    /**
     * Every subtype the item lists, over all the creative tabs it is in. 1.7.10's {@code CreativeTabs.displayAllReleventItems} (with Forge) asked an item once
     * for each tab of {@code getCreativeTabs()}, and a mod may answer each tab with other subtypes: Mariculture's materials name two tabs, neither of which has
     * to be the item's own one, so asked for that one alone they listed nothing and all shared the first subtype's modern item, picture and ore names.
     * A stack listed for two tabs is in the list twice. When one tab's answer fails and another's does not, the item is asked again later.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void listKinds(Item item, List list) {
        java.util.Set<legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs> tabs = Collections.newSetFromMap(new IdentityHashMap<>());
        List<legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs> asked = new ArrayList<>();
        var own = item.getCreativeTab();
        tabs.add(own);
        asked.add(own);
        try {
            var named = item.getCreativeTabs();
            if (named != null) for (var tab : named) if (tab != null && tabs.add(tab)) asked.add(tab);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("The creative tabs of {} could not be read: only its own tab is asked", item, e);
        }
        Throwable failed = null;
        for (var tab : asked) {
            List<Object> answer = new ArrayList<>();
            try {
                item.getSubItems(item, tab, answer);
                list.addAll(answer);
            } catch (RuntimeException | LinkageError e) {
                if (failed == null) failed = e;
            }
        }
        if (failed == null) return;
        if (!list.isEmpty()) discoveryPartial = true;
        else if (failed instanceof LinkageError e) throw e;
        else throw (RuntimeException) failed;
    }

    private static List<Integer> listMetas(Item item) {
        TreeSet<Integer> metas = new TreeSet<>();
        metas.add(0);
        // an item registered by its own constructor is asked again after its mod's init even when it has no subtypes yet: the rest of the
        // constructor may turn them on (Botania's ItemMod registers itself before setHasSubtypes(true): every ingot, petal and rune was one item)
        if (!retrying && (item.getHasSubtypes() && deferring || inOwnConstructor(item))) {
            // Forge asked for subtypes when the creative tabs were filled, long after the mod's content existed;
            // some mods' getSubItems read content their preInit has not created yet. An item registered by its own constructor
            // lists its subtypes from fields the rest of the constructor fills (Applied Energistics 1.4.7's materials: every
            // subtype was the first one, so the ingotQuartz tag held the Conversion Matrix, #359).
            discoveryFailed = true;
        } else if (item.getHasSubtypes()) {
            List<Object> list = new ArrayList<>();
            discovering = item;
            discoveryPartial = false;
            try {
                try {
                    listKinds(item, list);
                } catch (RuntimeException firstFailure) {
                    // Many getSubItems read arrays that registerIcons fills (icons.length), which only runs on the client in
                    // 1.7.10; run it against a detached register and ask again.
                    list.clear();
                    registerIconsForDiscovery(item);
                    listKinds(item, list);
                }
                if (distinctMetas(item, list) < 2 || discoveryPartial) {
                    // No failure, but an item whose subtype list is built from arrays registerIcons fills (icons.length) answers with
                    // one stack, or none, until the icons exist: on the client those are registered before any creative tab is filled
                    // (Ars Magica 2's ore, essence and runes only got their first variant). Ask again with the icons registered.
                    List<Object> again = new ArrayList<>();
                    registerIconsForDiscovery(item);
                    discoveryPartial = false;
                    try {
                        listKinds(item, again);
                        if (distinctMetas(item, again) > distinctMetas(item, list)) {
                            list.clear();
                            list.addAll(again);
                        }
                    } catch (RuntimeException ignored) {
                        // keep the first answer
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                // asked again once the mod's init (and every mod) has run: many lists read tables init fills (machine side configs),
                // and 1.7.10 only listed subtypes for the creative tabs, long after that. Only the last attempt is worth a warning: the one after the
                // mod's own init still comes before its postInit, where some fill their tables.
                if (lastAttempt) LOG.warn("getSubItems failed for {} while discovering subtypes; registering metadata 0 only", item, e);
                else LOG.debug("getSubItems failed for {} during registration; asked again after init", item, e);
                discoveryFailed = true;
            } finally {
                discovering = null;
            }
            if (discoveryPartial) {
                discoveryPartial = false;
                discoveryFailed = true;
            }
            for (Object o : list) if (o instanceof ItemStack s && s.getItem() == item) metas.add(s.getItemDamage() & 0x7FFF);
            if (damageCounter(item, metas)) {
                // its damage counts something (spent ammunition, used charge), not variants: one modern item with durability
                if (!item.mcc$damageCounter) LOG.info("{} ({}) counts its damage as wear (max {}, listed {}): one item with durability, not a subtype per value", item.getClass().getName(), item.getUnlocalizedName(), item.getMaxDamage(), metas);
                item.mcc$damageCounter = true;
                return new ArrayList<>(List.of(0));
            }
            if (list.isEmpty()) NOTHING_LISTED.add(item);
            else LISTED_AT_REGISTRATION.computeIfAbsent(item, k -> new TreeSet<>()).addAll(metas);
            addUnlistedSubtypes(item, metas);
            // every listed one: a material item holds thousands (each part of each material), and one without an item of its own would look like the first
            if (metas.size() > 512) LOG.info("{} ({}) has {} subtypes", item.getClass().getName(), item.getUnlocalizedName(), metas.size());
        }
        return new ArrayList<>(metas);
    }

    /**
     * Subtypes a mod keeps out of its creative tab but makes in play: Witchery's bound waystone (meta 13, made by a ritual),
     * rowan berries and artichoke are hidden {@code ItemGeneral} subtypes. Without a variant of their own their stacks are the
     * item's first variant and show its icon (the candelabra). A gap between listed metas is a subtype when the item names it
     * differently from every listed one; probed only for items whose listing is nearly dense (few gaps), so items that name
     * any damage value ("item.x.37") do not grow hundreds of variants.
     */
    private static void addUnlistedSubtypes(Item item, TreeSet<Integer> metas) {
        if (metas.size() < 2) return;
        int max = metas.last();
        int gaps = max + 1 - metas.size();
        if (max > 1024 || gaps == 0 || gaps > metas.size()) return;
        java.util.Set<String> names = new java.util.HashSet<>();
        Item outer = discovering;
        discovering = item;
        try {
            for (int m : metas) {
                String n = subtypeName(item, m);
                if (n != null) names.add(n);
            }
        } finally {
            discovering = outer;
        }
        if (names.size() < metas.size() / 2) return; // listed subtypes do not have names of their own
        try {
            String base = item.getUnlocalizedName();
            if (base != null) names.add(base);
        } catch (RuntimeException | LinkageError ignored) {
        }
        discovering = item;
        try {
            for (int m = 1; m < max; m++) {
                if (metas.contains(m)) continue;
                String n = subtypeName(item, m);
                if (n != null && names.add(n)) metas.add(m);
            }
        } finally {
            discovering = outer;
        }
    }

    private static String subtypeName(Item item, int meta) {
        try {
            return item.getUnlocalizedName(new ItemStack(item, 1, meta));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ legacy <-> modern stacks

    /** The registered item whose name, compared without case, underscores and dots, is {@code namespace:path} (another version's name for it). */
    static synchronized Item byLooseName(String namespace, String path) {
        String want = loose(path);
        for (Map.Entry<String, Item> e : BY_NAME.entrySet()) {
            String n = e.getKey();
            int c = n.indexOf(':');
            if (c < 0 || !loose(n.substring(c + 1)).equals(want)) continue;
            String domain = n.substring(0, c);
            if (domain.equalsIgnoreCase(namespace) || org.kylebeep.legacyconnector.core.Ids.modernModId(domain).equals(namespace)) return e.getValue();
        }
        return null;
    }

    private static String loose(String s) {
        return s.replace("_", "").replace(".", "").toLowerCase(java.util.Locale.ROOT);
    }

    private static final java.util.Set<Item> WITHOUT_MODERN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Names an item the game has no item for, once: stacks of it exist for the mods, but nobody can hold one. */
    public static void noteNoModernItem(Item item, int meta) {
        if (WITHOUT_MODERN.add(item)) LOG.info("No modern item for {} ({}), first asked for with damage {}", Item.itemRegistry.getNameForObject(item), item.getClass().getName(), meta);
    }

    public static net.minecraft.world.item.ItemStack toModern(Item item, int count, int meta) {
        if (item == null) return net.minecraft.world.item.ItemStack.EMPTY;
        if (item == discovering) {
            var probe = new net.minecraft.world.item.ItemStack(Items.BARRIER, Math.max(count, 1));
            probe.set(CompatComponents.legacyMeta(), meta);
            return probe;
        }
        if (item.mcc$vanilla != null) {
            VanillaInfo info = item.mcc$vanilla;
            net.minecraft.world.item.Item kind = item.mcc$variants.get(meta); // a kind the mod's own class of a vanilla item adds
            if (kind != null) return new net.minecraft.world.item.ItemStack(kind, count);
            if (info.legacyId() < 0 && meta != Short.MAX_VALUE) {
                net.minecraft.world.item.Item copy = VanillaEquivalents.item(item, meta); // one item for several of the game's (compat/backport)
                if (copy != null) return new net.minecraft.world.item.ItemStack(copy, count);
            }
            if (SPAWN_EGG.equals(info.legacyName()) && meta != Short.MAX_VALUE) {
                // 1.7.10's spawn egg damage is the entity id: that entity's own egg (SpawnEggIds)
                net.minecraft.world.item.SpawnEggItem egg = SpawnEggIds.eggOf(meta);
                if (egg != null) return new net.minecraft.world.item.ItemStack(egg, count);
                // no mob with an egg has this id: 1.7.10's egg spawned nothing (named "Spawn"); the data fixers would make it a
                // working egg of one fixed mob, so it is the inert placeholder carrying its damage
                var inert = new net.minecraft.world.item.ItemStack(Items.BARRIER, Math.max(count, 1));
                inert.set(CompatComponents.legacyMeta(), meta);
                return inert;
            }
            net.minecraft.world.item.Item fixed = fixedModern(info, meta);
            net.minecraft.world.item.Item modern = fixed != null ? fixed : vanillaItem(info.legacyName(), item.getHasSubtypes() ? meta : 0);
            var stack = new net.minecraft.world.item.ItemStack(modern, count);
            Map<Item, Map<Integer, Carried>> hosted = carried;
            Carried own = hosted == null || !hosted.containsKey(item) ? null : hosted.get(item).get(meta);
            if (own != null) {
                stack.set(CompatComponents.legacyMeta(), own.hostedMeta());
                return stack;
            }
            if (modern instanceof net.minecraft.world.item.MapItem) {
                // a filled map's legacy damage is its map id; the wildcard reads back as itself
                if (meta == Short.MAX_VALUE) stack.set(CompatComponents.legacyMeta(), meta);
                else if (meta >= 0) stack.set(net.minecraft.core.component.DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(meta));
                return stack;
            }
            if (meta == Short.MAX_VALUE) {
                // The wildcard (OreDictionary.WILDCARD_VALUE) reads back as itself: the ore dictionary's own vanilla entries
                // (treeLeaves = leaves:*) and mods' registrations (Thaumcraft's aspects for wool:*, red_flower:*) are keyed by it.
                // It read back as 0, so only the first subtype (oak leaves, white wool) matched.
                if (!stack.isEmpty()) stack.set(CompatComponents.legacyMeta(), meta);
            } else if (stack.isDamageableItem() && meta > 0) {
                stack.setDamageValue(meta);
            } else if (!stack.isDamageableItem() && meta > 0) {
                // A metadata value the flattening has no item for (log2 with 2, 3) still reads back as it was given.
                Object[] reverse = vanillaReverse(modern);
                if (reverse == null || !Integer.valueOf(meta).equals(reverse[1])) stack.set(CompatComponents.legacyMeta(), meta);
            }
            return stack;
        }
        if (item instanceof ItemBlock ib && ib.mcc$block() != null) {
            var vanillaItem = VanillaEquivalents.item(ib.mcc$block(), meta);
            if (vanillaItem != null) return new net.minecraft.world.item.ItemStack(vanillaItem, count);
        }
        var equivalent = VanillaEquivalents.item(item, meta);
        if (equivalent != null) {
            var stack = new net.minecraft.world.item.ItemStack(equivalent, count);
            if (meta > 0 && meta != Short.MAX_VALUE && stack.isDamageableItem()) stack.setDamageValue(meta); // a tool's wear
            return stack;
        }
        if (item.mcc$variants.isEmpty()) {
            // an item a mod swapped in for a registered one through the registry's maps (a vanilla item replacement: a mod's own glass bottle) is
            // the replaced item's modern form, like a replaced block has its item
            if (RegistryNamespaced.replacedBy(item) instanceof Item original && original != item) return toModern(original, count, meta);
            LOG.debug("ItemStack created for unregistered legacy item {}", item);
            var probe = new net.minecraft.world.item.ItemStack(Items.BARRIER, Math.max(count, 1));
            probe.set(CompatComponents.legacyMeta(), meta);
            return probe;
        }
        if (wornByDamage(item)) {
            var stack = new net.minecraft.world.item.ItemStack(item.mcc$variants.get(0), count);
            if (meta == Short.MAX_VALUE) stack.set(CompatComponents.legacyMeta(), meta);
            else if (meta > 0) stack.setDamageValue(meta);
            return stack;
        }
        net.minecraft.world.item.Item variant = item.mcc$variants.get(meta);
        if (variant != null) return new net.minecraft.world.item.ItemStack(variant, count);
        var stack = new net.minecraft.world.item.ItemStack(item.mcc$variants.values().iterator().next(), count);
        stack.set(CompatComponents.legacyMeta(), meta);
        return stack;
    }

    /**
     * A metadata value of a mod's item with subtypes that none of its modern items stands for: the mod lists no such kind (Thaumcraft's copper nugget
     * while no mod has copper). A stack of it borrows the first kind's item, which must not be taken for it.
     */
    public static boolean missingSubtype(Item item, int meta) {
        return item != null && item.mcc$vanilla == null && meta != Short.MAX_VALUE && !item.mcc$variants.isEmpty() && !item.mcc$variants.containsKey(meta)
                && item.getHasSubtypes() && !wornByDamage(item);
    }

    public static Item legacyItemOf(net.minecraft.world.item.ItemStack stack) {
        net.minecraft.world.item.Item modern = stack.getItem();
        if (modern instanceof LegacyItemHolder h) return (Item) h.legacyItem();
        Object[] bridged = carriedBy(stack);
        if (bridged != null) return (Item) bridged[0];
        return legacyOfModern(modern);
    }

    /**
     * The answers of {@link #legacyOfModern} (modern item -> its legacy wrapper), read without the lock: every legacy view of a
     * vanilla or modern-mod stack asks (HUD overlays, tooltips and item renderers wrap stacks every frame).
     * (The cache is declared next to BY_NAME.)
     */
    private static Item legacyOfModern(net.minecraft.world.item.Item modern) {
        // (no slot: unit tests, which run without the mixins)
        if (!org.kylebeep.legacyconnector.core.perf.Perf.ITEM_LOOKUP_CACHE || !(modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot)) {
            Item known = LEGACY_OF_MODERN.get(modern);
            if (known != null) return known;
            ensureVanilla(); // before the lock: each constant takes it
            return legacyOfModernLocked(modern);
        }
        // perf.itemLookupCache: the answer kept on the modern item (asked for every equipment slot of every living entity each tick
        // and for every inventory stack DragonAPI's events wrap: the map lookup was ~1% of the ATM10 server thread)
        int generation = cacheGeneration;
        if (slot.legacyconnector$slot1710() instanceof KnownLegacy k && k.generation == generation) return k.item;
        Item known = LEGACY_OF_MODERN.get(modern);
        if (known == null) {
            ensureVanilla();
            known = legacyOfModernLocked(modern);
        }
        if (known != null) slot.legacyconnector$setSlot1710(new KnownLegacy(generation, known));
        return known;
    }

    private static synchronized Item legacyOfModernLocked(net.minecraft.world.item.Item modern) {
        Item found = legacyOfModernUncached(modern);
        if (found != null) LEGACY_OF_MODERN.put(modern, found);
        return found;
    }

    private static final String SPAWN_EGG = "minecraft:spawn_egg";

    private static Item legacyOfModernUncached(net.minecraft.world.item.Item modern) {
        // every egg with a legacy entity id is 1.7.10's spawn_egg (its damage the id: legacyDamage)
        if (modern instanceof net.minecraft.world.item.SpawnEggItem egg && SpawnEggIds.legacyId(egg) >= 0) {
            Item spawnEgg = BY_NAME.get(SPAWN_EGG);
            if (spawnEgg != null) return spawnEgg;
        }
        // a vanilla item a mod's own item stands for (a mod's mutton) is that mod item to legacy code, so the mod's own checks still match
        Item standIn = VanillaEquivalents.legacyItem(modern);
        if (standIn != null) return standIn;
        Object[] reverse = vanillaReverse(modern);
        if (reverse != null) return (Item) reverse[0];
        ResourceLocation rl = BuiltInRegistries.ITEM.getKey(modern);
        String name = rl.toString();
        Item existing = BY_NAME.get(name);
        if (existing != null && !onlyTheBlocks(existing)) return existing;
        Item wrapper;
        if (modern instanceof net.minecraft.world.item.BlockItem bi) {
            Block block = BlockBridge.legacyBlock(bi.getBlock().defaultBlockState());
            wrapper = new ItemBlock(new VanillaInfo(name, -1, modern), block);
            // the same item and block pair fromBlock makes, whichever is asked first
            if (block != null && block.mcc$vanilla != null && block.mcc$vanilla.legacyId() < 0 && !BLOCK_ITEMS.containsKey(block)) {
                BLOCK_ITEMS.put(block, wrapper);
                ITEM_BLOCKS.put(wrapper, block);
            }
        } else if (modern instanceof net.minecraft.world.item.ArmorItem) {
            // modern armor (netherite, other mods' suits) is an ItemArmor to legacy code: `instanceof ItemArmor` checks (HBM's armor table) pass
            wrapper = new legacyconnector.v1_7_10.net.minecraft.item.ItemArmor(new VanillaInfo(name, -1, modern));
        } else if (modernTool(modern, name) instanceof Item tool) {
            wrapper = tool;
        } else {
            wrapper = new Item(new VanillaInfo(name, -1, modern));
        }
        index(name, -1, wrapper);
        return wrapper;
    }

    /**
     * A modern tool 1.7.10 did not have (netherite tools, other mods' tools) as the legacy tool class of its kind, as the vanilla
     * tools are: legacy code tells tools apart with {@code instanceof ItemPickaxe} and the like (Thaumcraft's arcane bore only takes
     * an ItemPickaxe, so a netherite pickaxe was refused). Null for anything else.
     */
    private static Item modernTool(net.minecraft.world.item.Item modern, String name) {
        VanillaInfo info = new VanillaInfo(name, -1, modern);
        if (modern instanceof net.minecraft.world.item.PickaxeItem) return new legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe(info);
        if (modern instanceof net.minecraft.world.item.AxeItem) return new legacyconnector.v1_7_10.net.minecraft.item.ItemAxe(info);
        if (modern instanceof net.minecraft.world.item.ShovelItem) return new legacyconnector.v1_7_10.net.minecraft.item.ItemSpade(info);
        if (modern instanceof net.minecraft.world.item.HoeItem) return new legacyconnector.v1_7_10.net.minecraft.item.ItemHoe(info);
        if (modern instanceof net.minecraft.world.item.SwordItem) return new legacyconnector.v1_7_10.net.minecraft.item.ItemSword(info);
        if (modern instanceof net.minecraft.world.item.ShearsItem) return new legacyconnector.v1_7_10.net.minecraft.item.ItemShears(info);
        return null;
    }

    /** modern vanilla item -> {legacy wrapper, meta}; built from every vanilla legacy name at metadata 0-15. */
    /** Whether a modern vanilla item has a 1.7.10 counterpart (VanillaEquivalents: only items 1.7.10 lacked can stand for a mod's own). */
    static boolean hasLegacyVanilla(net.minecraft.world.item.Item modern) {
        return vanillaReverse(modern) != null;
    }

    /**
     * Whether a modern block and its item have one number, as 1.7.10's ItemBlocks had their block's. Not when an item 1.7.10 had, or a mod's own, stands
     * for the item (a white bed's reads as the bed, today's pumpkin's as the old one's), and not when the two have different names (sweet berries): which
     * of the two has the pair would depend on which was asked first, and a number that is saved must not.
     */
    static boolean sharesNumber(net.minecraft.world.level.block.Block modern) {
        if (!(modern.asItem() instanceof net.minecraft.world.item.BlockItem item) || item.getBlock() != modern) return false;
        ResourceLocation name = BuiltInRegistries.BLOCK.getKey(modern);
        return name.equals(BuiltInRegistries.ITEM.getKey(item)) && !BlockBridge.oldName(name.toString())
                && VanillaEquivalents.legacyItem(item) == null && vanillaReverse(item) == null;
    }

    private static Object[] vanillaReverse(net.minecraft.world.item.Item modern) {
        Map<net.minecraft.world.item.Item, Object[]> reverse = vanillaReverse;
        if (reverse == null) reverse = buildVanillaReverse();
        // an item 1.7.10 had is that item, also when a stand-in's subtype gives it out
        Object[] own = reverse.get(modern);
        return own != null || modern == Items.AIR || modern == Items.BARRIER ? own : SUBTYPE_REVERSE.get(modern);
    }

    /**
     * Builds the table into a map of its own and publishes it whole: stacks are converted on the server thread, the render thread and generation
     * threads (chest loot), and filling the shared map in place let a second thread read it half built (a vanilla item with no legacy
     * counterpart) or corrupt it. No lock: two threads arriving together each build the same table and one copy is kept.
     */
    private static Map<net.minecraft.world.item.Item, Object[]> buildVanillaReverse() {
        Map<net.minecraft.world.item.Item, Object[]> rev = new IdentityHashMap<>();
        ensureVanilla();
        BlockBridge.byId(0); // vanilla block wrappers exist
        List<String> names = new ArrayList<>();
        for (String n : BY_NAME.keySet()) if (n.startsWith("minecraft:") && BY_NAME.get(n).mcc$vanilla != null && BY_NAME.get(n).mcc$vanilla.legacyId() >= 0) names.add(n);
        for (var e : VanillaFlattening.reverseItems(names).entrySet()) {
            rev.put(e.getKey(), new Object[] {BY_NAME.get((String) e.getValue()[0]), e.getValue()[1]});
        }
        // 1.7.10 has one bed: the red one, whose damage since 1.12 is its colour
        Item bed = BY_NAME.get("minecraft:bed");
        if (bed != null) rev.put(Items.RED_BED, new Object[] {bed, 0});
        // The four dyes 1.14 split off ink sac, cocoa beans, lapis and bone meal stand for the 1.7.10 dye damages of those four
        // (Traincraft paints a train when the dye's damage is the colour's: a modern blue dye read as damage 0 painted nothing).
        Item dyeItem = BY_NAME.get("minecraft:dye");
        if (dyeItem != null) {
            rev.putIfAbsent(Items.BLACK_DYE, new Object[] {dyeItem, 0});
            rev.putIfAbsent(Items.BROWN_DYE, new Object[] {dyeItem, 3});
            rev.putIfAbsent(Items.BLUE_DYE, new Object[] {dyeItem, 4});
            rev.putIfAbsent(Items.WHITE_DYE, new Object[] {dyeItem, 15});
        }
        // Block items of vanilla blocks without an Items field ("stone", "wool", ...).
        for (int id = 1; id < 256; id++) {
            Block b = BlockBridge.byId(id);
            if (b == null || b.mcc$vanilla == null) continue;
            String n = b.mcc$vanilla.legacyName();
            for (int meta = 0; meta < 16; meta++) {
                net.minecraft.world.item.Item it = vanillaItem(n, meta);
                if (it == Items.AIR || rev.containsKey(it) || !VanillaFlattening.isOldNameOf(n, meta)) continue;
                rev.put(it, new Object[] {fromBlock(b), meta});
            }
        }
        // a deepslate ore is the stone ore to legacy code (the stack itself stays the deepslate one)
        for (var e : new ArrayList<>(rev.entrySet())) {
            net.minecraft.world.item.Item deep = VanillaFlattening.deepslateOreItem(e.getKey());
            if (deep != null) rev.put(deep, e.getValue());
        }
        Map<net.minecraft.world.item.Item, Object[]> published = vanillaReverse;
        if (published != null) return published;
        if (!rev.isEmpty()) vanillaReverse = rev; // empty: asked before the vanilla wrappers exist, built again on the next call
        return rev;
    }

    /** Whether the stack's damage is wear; an unbreakable tool keeps the damage it had, though the game no longer calls it damageable. */
    private static boolean hasDurability(net.minecraft.world.item.ItemStack stack) {
        return stack.isDamageableItem() || stack.has(DataComponents.UNBREAKABLE) && stack.has(DataComponents.MAX_DAMAGE);
    }

    /**
     * The number of a stack made before its tag or its newer components were on it (a save, a message, a mod's own record of number, damage and tag). A tool
     * whose maximum only those tell was no tool then, and its damage was kept as a value without a meaning: it came back unworn. Now that the stack is
     * whole, that value is its wear. The wildcard stays.
     */
    public static void numberAsWear(net.minecraft.world.item.ItemStack stack) {
        Integer number = stack.get(CompatComponents.legacyMeta());
        if (number == null || number <= 0 || number == Short.MAX_VALUE || stack.getItem() instanceof LegacyItemHolder
                || !hasDurability(stack) && !stack.has(DataComponents.MAX_DAMAGE)) return; // a save of an earlier version kept the maximum alone
        stack.remove(CompatComponents.legacyMeta());
        stack.setDamageValue(number);
    }

    /**
     * The number is what 1.7.10 mods see and change. A stack with a durability of its own has its wear among the components that travel beside it too, and
     * those do not know of a mod that repaired the saved tool. Wear too large for the saved number is the same wear when the number is what is left of it.
     */
    public static void numberCounts(net.minecraft.world.item.ItemStack stack, int number) {
        if (number != Short.MAX_VALUE && !(stack.getItem() instanceof LegacyItemHolder) && stack.has(DataComponents.DAMAGE)
                && org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.wornByItself(stack)
                && (short) stack.getDamageValue() != (short) number) stack.setDamageValue(number);
    }

    public static int legacyDamage(Item item, net.minecraft.world.item.ItemStack stack) {
        Integer explicit = stack.get(CompatComponents.legacyMeta());
        if (explicit != null) {
            Object[] bridged = carriedBy(stack);
            return bridged != null && bridged[0] == item ? (Integer) bridged[1] : explicit;
        }
        if (item == null) return 0;
        if (stack.getItem() instanceof net.minecraft.world.item.PotionItem && !(stack.getItem() instanceof LegacyItemHolder)) {
            // a vanilla potion is its 1.7.10 brewing value (a water bottle 0)
            int value = Brewing1710.damageOf(stack);
            if (value >= 0) return value;
        }
        if (stack.getItem() instanceof net.minecraft.world.item.MapItem) {
            var id = stack.get(net.minecraft.core.component.DataComponents.MAP_ID);
            return id == null ? 0 : id.id();
        }
        if (stack.getItem() instanceof LegacyItemHolder h) {
            return wornByDamage(item) ? stack.getDamageValue() : h.legacyMeta();
        }
        if (hasDurability(stack)) return stack.getDamageValue();
        if (stack.getItem() instanceof net.minecraft.world.item.SpawnEggItem egg && item.mcc$vanilla != null && SPAWN_EGG.equals(item.mcc$vanilla.legacyName())) {
            int id = SpawnEggIds.legacyId(egg);
            if (id >= 0) return id;
        }
        int readAs = VanillaEquivalents.damageOf(item, stack.getItem());
        if (readAs >= 0) return readAs;
        Object[] reverse = vanillaReverse(stack.getItem());
        return reverse != null ? (Integer) reverse[1] : 0;
    }

    /** The legacy item of a vanilla item. */
    public static Item legacyOfVanilla(net.minecraft.world.item.Item vanilla) {
        return legacyOfModern(vanilla);
    }

    /** An item now stands for vanilla ones that read back as it ({@link VanillaEquivalents#standFor}): drop cached answers. */
    public static synchronized void standInAdded() {
        LEGACY_OF_MODERN.clear();
        cacheGeneration++;
    }

    /**
     * A stack made for a subtype before the item's subtypes were registered is the item's first variant carrying the metadata as
     * a component: mods build stacks of their subtypes in preInit/init while subtype discovery waits for the end of their init
     * (Witchery's rituals, kettle and brew recipes keep {@code itemWaystoneBound.createStack()} and copy it on use, so bound
     * waystones, charged attuned stones and brews showed the meta 0 icon, the candelabra). Once the subtype exists the stack
     * becomes that variant; anything else comes back unchanged.
     */
    public static net.minecraft.world.item.ItemStack upgradeVariant(Item item, net.minecraft.world.item.ItemStack stack) {
        if (item == null || stack.isEmpty()) return stack;
        if (item.mcc$vanilla != null) {
            // a kind a mod's own class of the vanilla item lists: a stack made or saved before the kind had an item is the vanilla item with its damage
            Integer damage = item.mcc$variants.isEmpty() || stack.getItem() instanceof LegacyItemHolder ? null : stack.get(CompatComponents.legacyMeta());
            net.minecraft.world.item.Item kind = damage == null ? null : item.mcc$variants.get(damage);
            if (kind == null) return stack;
            net.minecraft.world.item.ItemStack moved = stack.transmuteCopy(kind, stack.getCount());
            moved.remove(CompatComponents.legacyMeta());
            return moved;
        }
        if (stack.is(Items.BARRIER) && item != discovering && !item.mcc$variants.isEmpty()) {
            // A stack made before the item was registered (a crop's seed prototype, built while the mod initialises) was a
            // placeholder: it becomes the real item once the item has its modern counterparts (Witchery's crops dropped barriers).
            Integer pm = stack.get(CompatComponents.legacyMeta());
            net.minecraft.world.item.ItemStack real = toModern(item, stack.getCount(), pm == null ? 0 : pm);
            if (real.is(Items.BARRIER) || real.isEmpty()) return stack;
            net.minecraft.world.item.ItemStack moved = stack.transmuteCopy(real.getItem(), stack.getCount());
            Integer rm = real.get(CompatComponents.legacyMeta());
            if (rm != null) moved.set(CompatComponents.legacyMeta(), rm);
            else moved.remove(CompatComponents.legacyMeta());
            return moved;
        }
        if (!(stack.getItem() instanceof LegacyItemHolder holder)) return stack;
        var standsFor = VanillaEquivalents.item(item, holder.legacyMeta());
        if (standsFor != null) {
            // a stack made before the item was found to stand for a vanilla item (saved inventories too) becomes that item
            net.minecraft.world.item.ItemStack moved = stack.transmuteCopy(standsFor, stack.getCount());
            moved.remove(CompatComponents.legacyMeta());
            return moved;
        }
        if (item instanceof ItemBlock ib && ib.mcc$block() != null) {
            // a stack of a mod's 1.8 stone built before the mod named it (Botania's recipes, made before its ore dictionary entries) becomes
            // the vanilla stone it stands for, as stacks made later do
            Integer pm = stack.get(CompatComponents.legacyMeta());
            var vanilla = VanillaEquivalents.item(ib.mcc$block(), pm != null ? pm : holder.legacyMeta());
            if (vanilla != null) {
                net.minecraft.world.item.ItemStack moved = stack.transmuteCopy(vanilla, stack.getCount());
                moved.remove(CompatComponents.legacyMeta());
                return moved;
            }
        }
        Integer meta = stack.get(CompatComponents.legacyMeta());
        if (meta == null) return stack;
        net.minecraft.world.item.Item variant = item.mcc$variants.get(meta);
        if (variant == null || variant == stack.getItem()) return stack;
        net.minecraft.world.item.ItemStack moved = stack.transmuteCopy(variant, stack.getCount());
        moved.remove(CompatComponents.legacyMeta());
        return moved;
    }

    /**
     * Makes {@code target} (a modern stack some other holder keeps, such as a slot's) the item and components of {@code source}, in
     * place: 1.7.10's {@code ItemStack.setItem} changed the stack the slot holds, and mods swap an item that way (IC2's batteries between
     * their empty and charged items, so a wrapped view that kept a replacement copy lost the charge). Count is left alone.
     */
    public static void adoptInPlace(net.minecraft.world.item.ItemStack target, net.minecraft.world.item.ItemStack source) {
        if (target == source || target.isEmpty() || source.isEmpty()) return;
        var access = (org.kylebeep.legacyconnector.mixin.ItemStackItemAccess) (Object) target;
        net.minecraft.world.item.Item newItem = source.getItem();
        var patch = source.getComponentsPatch();
        access.legacyconnector$setItem(newItem);
        access.legacyconnector$setComponents(net.minecraft.core.component.PatchedDataComponentMap.fromPatch(newItem.components(), patch));
    }

    public static net.minecraft.world.item.ItemStack withLegacyDamage(Item item, net.minecraft.world.item.ItemStack stack, int damage) {
        if (item != null && item.mcc$vanilla != null && !stack.isEmpty() && damage != Short.MAX_VALUE && damage != legacyDamage(item, stack)
                && (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION))) {
            return Brewing1710.withValue(stack, damage);
        }
        Integer mapMeta = stack.getItem() instanceof net.minecraft.world.item.MapItem ? stack.get(CompatComponents.legacyMeta()) : null;
        if (stack.getItem() instanceof net.minecraft.world.item.MapItem && (mapMeta == null || mapMeta == Short.MAX_VALUE)) {
            if (damage == Short.MAX_VALUE) {
                stack.set(CompatComponents.legacyMeta(), damage); // the wildcard reads back as itself
                return stack;
            }
            stack.remove(CompatComponents.legacyMeta());
            stack.set(net.minecraft.core.component.DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(Math.max(0, damage)));
            return stack;
        }
        if (hasDurability(stack)) {
            if (damage == Short.MAX_VALUE) {
                stack.set(CompatComponents.legacyMeta(), damage);
                return stack;
            }
            stack.remove(CompatComponents.legacyMeta()); // no longer the wildcard
            stack.setDamageValue(Math.max(0, damage));
            return stack;
        }
        if (item == null || legacyDamage(item, stack) == damage) return stack;
        // A different subtype is a different modern item: transmute, keeping count and components.
        net.minecraft.world.item.ItemStack replacement = toModern(item, stack.getCount(), damage);
        if (replacement.getItem() == stack.getItem()) {
            // Same modern item (an item without subtypes keeps its damage as the meta component): change the stack in place, so
            // a view of a slot's stack changes the slot. Witchery's taglock kit becomes "full" with setItemDamage(1) on the held
            // stack; a copy left the slot's kit empty and the Rite of Transposition never found a bound taglock.
            Integer meta = replacement.get(CompatComponents.legacyMeta());
            if (meta != null) stack.set(CompatComponents.legacyMeta(), meta);
            else stack.remove(CompatComponents.legacyMeta());
            return stack;
        }
        net.minecraft.world.item.ItemStack moved = stack.transmuteCopy(replacement.getItem(), stack.getCount());
        Integer meta = replacement.get(CompatComponents.legacyMeta());
        if (meta != null) moved.set(CompatComponents.legacyMeta(), meta);
        else moved.remove(CompatComponents.legacyMeta());
        return moved;
    }

    // ------------------------------------------------------------------ legacy NBT format

    /** 1.7.10 layout {id:short, Count:byte, Damage:short, tag:{}} plus the modern item name for portability. */
    public static void writeLegacyNBT(ItemStack stack, NBTTagCompound nbt) {
        int numeric = idOf(stack.getItem());
        if (legacyconnector.v1_6_4.net.minecraft.util.Ids.modVersionOnStack() != null) {
            // an id-era mod (1.4.7 to 1.6.4) reads the number back with new ItemStack(id, ...): the id of its own numeric space, not the host's
            int own = legacyconnector.v1_6_4.net.minecraft.util.Ids.claimedItemId(stack.getItem());
            if (own > 0) numeric = own;
        }
        nbt.setShort("id", (short) numeric);
        nbt.setByte("Count", (byte) stack.mcc$count());
        nbt.setShort("Damage", (short) stack.mcc$legacyDamage()); // the field, as 1.7.10's writeToNBT
        // a stack of size 0 keeps its item (its modern stack is empty and names air: read back, the stack was air)
        nbt.setString("mcc:item", BuiltInRegistries.ITEM.getKey(stack.mcc$displayStack().getItem()).toString());
        String legacyName = nameOf(stack.getItem());
        if (legacyName != null) nbt.setString("mcc:legacy", legacyName);
        if (stack.hasTagCompound()) nbt.setTag("tag", stack.getTagCompound().copy());
        writeNewer(stack, nbt);
    }

    /** Beside the entry: what a newer mod keeps in the stack, for which 1.7.10 has no word. */
    private static final String NEWER = "mcc:components";

    /** What the entry says itself is left out: a mod that takes a name or an enchantment out of the saved tag means it. */
    private static void writeNewer(ItemStack stack, NBTTagCompound nbt) {
        var entry = nbt.mcc$modern();
        if (entry.contains(NEWER)) entry.remove(NEWER); // a mod writes into a tag it read
        if (stack.mcc$count() <= 0) return;
        try {
            var newer = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.modernOnly(stack.mcc$modern());
            if (newer == null) return;
            ItemStack read = readLegacyNBT(new NBTTagCompound(entry.copy()));
            if (read == null) return;
            var said = read.mcc$modern().getComponentsPatch();
            var rest = newer.forget(type -> said.get(type) != null);
            if (!rest.isEmpty()) org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.encode(net.minecraft.core.component.DataComponentPatch.CODEC, rest).result()
                    .ifPresent(t -> entry.put(NEWER, t));
        } catch (RuntimeException | LinkageError e) {
            // the stack is saved with what 1.7.10 knew
        }
    }

    private static void readNewer(NBTTagCompound nbt, ItemStack stack) {
        var saved = nbt.mcc$modern().get(NEWER);
        if (saved == null || stack.mcc$count() <= 0) return;
        try {
            var ops = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
            var modern = stack.mcc$modern();
            var said = modern.getComponentsPatch();
            net.minecraft.core.component.DataComponentPatch.CODEC.parse(ops, saved).result()
                    .ifPresent(newer -> modern.applyComponents(newer.forget(type -> said.get(type) != null)));
            numberAsWear(modern);
            numberCounts(modern, nbt.getShort("Damage"));
        } catch (RuntimeException | LinkageError e) {
            // item, number and tag stay
        }
    }

    public static ItemStack readLegacyNBT(NBTTagCompound nbt) {
        // the present game's shape: a mod reads the save of one of the game's entities or chests
        var present = org.kylebeep.legacyconnector.core.OldStackTags.present(nbt.mcc$modern(), org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext::provider);
        if (present != null) return present.isEmpty() ? null : ItemStack.mcc$wrap(present);
        var foreign = org.kylebeep.legacyconnector.core.OldStackTags.foreign(nbt.mcc$modern(), "1.7.10");
        if (foreign != null) return foreign.isEmpty() ? null : ItemStack.mcc$wrap(foreign);
        ItemStack copy = org.kylebeep.legacyconnector.compat.backport.BackportItems.legacy(nbt, org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext::registries);
        if (copy != null) {
            readNewer(nbt, copy);
            return copy;
        }
        Item item = null;
        if (nbt.hasKey("mcc:legacy")) item = byName(nbt.getString("mcc:legacy"));
        // "minecraft:air": a stack of size 0 written before its item was kept (see writeLegacyNBT); the numeric id still names it
        if (item == null && nbt.hasKey("mcc:item") && !"minecraft:air".equals(nbt.getString("mcc:item"))) {
            ResourceLocation rl = ResourceLocation.tryParse(nbt.getString("mcc:item"));
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) item = legacyOfModern(org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, rl));
        }
        if (item == null && nbt.getTagId("id") == 8) item = byName(nbt.getString("id"));
        if (item == null) {
            // a tag a mod wrote itself, with only its number: an id-era mod's is one of its own numeric space, as writeLegacyNBT writes it (AE1's cells)
            int id = nbt.getShort("id");
            item = legacyconnector.v1_6_4.net.minecraft.util.Ids.modVersionOnStack() != null ? legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id) : byId(id);
        }
        if (item == null) return null;
        ItemStack stack = new ItemStack(item, nbt.getByte("Count"), Math.max(0, nbt.getShort("Damage")));
        var was = sameLook(item, stack, nbt);
        if (was != null) stack = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(was, nbt.getByte("Count")));
        if (nbt.hasKey("tag", 10)) stack.setTagCompound((NBTTagCompound) nbt.getCompoundTag("tag").copy());
        readNewer(nbt, stack);
        return stack;
    }

    /**
     * The item a stack was saved as, when old mods see it as another one: a deepslate ore as the stone one, today's stone stairs as the old game's, which
     * were the cobblestone ones. By name and damage alone it came back as that other. Null when it is the same, or a mod changed what the tag says.
     */
    private static net.minecraft.world.item.Item sameLook(Item item, ItemStack stack, NBTTagCompound nbt) {
        if (nbt.getByte("Count") <= 0 || !nbt.hasKey("mcc:item")) return null;
        ResourceLocation id = ResourceLocation.tryParse(nbt.getString("mcc:item"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return null;
        var was = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id);
        if (was == Items.AIR || was == ItemStack.mcc$toModern(stack).getItem() || legacyOfModern(was) != item) return null;
        return legacyDamage(item, new net.minecraft.world.item.ItemStack(was)) == nbt.getShort("Damage") ? was : null;
    }

    // ------------------------------------------------------------------ lookups

    private static final AbsentNames<String> ABSENT = new AbsentNames<>(() -> BY_NAME.changes() + BlockBridge.nameChanges());

    public static Item byName(String name) {
        String full = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        if (vanillaReady && AbsentNames.closed()) {
            Item known = BY_NAME.published(full);
            if (known != null && !onlyTheBlocks(known)) return known;
        }
        if (ABSENT.has(full)) return null;
        ensureVanilla(); // before the lock: each constant takes it
        synchronized (ItemBridge.class) {
            Object asked = ABSENT.asking();
            Item found = search(full);
            if (found == null) ABSENT.add(full, asked);
            return found;
        }
    }

    /**
     * The item 1.7.10 had for a block that has none today (or another block's): named as the block, and so also as an item of its own the block's mod may
     * have under that name. It never stands for that one: which of the two was asked for first would decide what the item is.
     */
    private static boolean onlyTheBlocks(Item item) {
        if (!(item instanceof ItemBlock) || item.mcc$vanilla == null || item.mcc$vanilla.legacyId() >= 0) return false;
        Object modern = item.mcc$vanilla.modern();
        return modern == null || modern instanceof net.minecraft.world.item.Item m && !BuiltInRegistries.ITEM.getKey(m).toString().equals(item.mcc$vanilla.legacyName());
    }

    /** What the name finds: the item that has it today, before a block's that only shares it. */
    private static Item itsOwn(String full, Item found) {
        if (found == null || !onlyTheBlocks(found)) return found;
        ResourceLocation rl = ResourceLocation.tryParse(full.toLowerCase(java.util.Locale.ROOT));
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return found;
        Item own = legacyOfModern(org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, rl));
        return own != null ? own : found;
    }

    private static Item search(String full) {
        Item i = BY_NAME.get(full);
        if (i != null) return itsOwn(full, i);
        Item ci = BY_NAME.getIgnoreCase(full);
        if (ci != null) return itsOwn(full, ci);
        Item copy = org.kylebeep.legacyconnector.compat.backport.BackportStandIns1710.item(full); // a copy of the game's item its mod no longer registers
        if (copy != null) return copy;
        String content = org.kylebeep.legacyconnector.core.LegacyMods.contentName(full);
        if (content != null) return byName(content);
        Block b = BlockBridge.byName(full);
        if (b != null) return itsOwn(full, fromBlock(b));
        ResourceLocation rl = ResourceLocation.tryParse(full.toLowerCase(java.util.Locale.ROOT));
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) return legacyOfModern(org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, rl));
        return null;
    }

    public static String nameOf(Item item) {
        if (AbsentNames.closed()) return nameOf(item, NAMES.published(item));
        synchronized (ItemBridge.class) {
            return nameOf(item, NAMES.get(item));
        }
    }

    private static String nameOf(Item item, String registered) {
        if (registered != null) return registered;
        return item != null && item.mcc$vanilla != null ? item.mcc$vanilla.legacyName() : null;
    }

    /**
     * The legacy id of an item. Registered ids live on the item too (written with IDS, never removed), and a modern-only item's id is
     * remembered on it until ids or registries change ({@link IdCache}), so the common cases take no lock. Same answers as
     * {@link #idOfLocked}, in the same order: the item's own id, its block's registered id, then the modern-only id.
     */
    public static int idOf(Item item) {
        if (item == null) return idOfLocked(null);
        int registered = item.mcc$registeredIdPlusOne;
        if (registered != 0) {
            int block = numberOfItsBlock(item);
            return block >= 0 ? block : worldId(registered - 1);
        }
        if (item instanceof ItemBlock ib && !onlyLikeOld(item, ib)) {
            int block = BlockBridge.registeredIdOf(ib.mcc$block());
            if (block >= 0) return block;
        }
        int gen = IdCache.generation();
        int cached = IdCache.read(item.mcc$modernIdCache, gen);
        if (cached != Integer.MIN_VALUE) return cached;
        boolean modernOnly = item.mcc$vanilla != null && item.mcc$vanilla.legacyId() < 0;
        if (modernOnly) ensureVanilla(); // before the lock: its block may be asked for
        int id = idOfLocked(item);
        // only a modern wrapper's answer depends on nothing but the registries and the name tables (IdCache's generation)
        if (modernOnly) item.mcc$modernIdCache = IdCache.pack(gen, id);
        return id;
    }

    /**
     * An item 1.7.10 had not whose block reads as an old one (oak wood as a log): with the old block's number, what a mod saved by number came back as
     * the old block's item.
     */
    private static boolean onlyLikeOld(Item item, ItemBlock ib) {
        return item.mcc$vanilla != null && item.mcc$vanilla.legacyId() < 0 && item.mcc$vanilla.modern() instanceof net.minecraft.world.item.Item m && m != Items.AIR
                && ib.mcc$block() != null && ib.mcc$block().mcc$vanilla != null && ib.mcc$block().mcc$vanilla.legacyId() >= 0;
    }

    /** The number of a mod's block for its item (GameData.registerItem gave an ItemBlock its block's), or -1: above 4095 it may be another item's. */
    private static int numberOfItsBlock(Item item) {
        if (!item.mcc$ofItsBlock || !(item instanceof ItemBlock ib)) return -1;
        int block = BlockBridge.registeredIdOf(ib.mcc$block());
        return block < FIRST_MOD_ID ? block : -1;
    }

    /** The name of a block's item that has the block's number, for the event about numbers that moved. */
    static boolean hasItsBlocksNumber(String name) {
        Item item = byName(name);
        return item != null && numberOfItsBlock(item) >= 0;
    }

    private static synchronized int idOfLocked(Item item) {
        Integer id = IDS.get(item);
        if (id != null) {
            int block = numberOfItsBlock(item);
            return block >= 0 ? block : worldId(id);
        }
        if (item instanceof ItemBlock ib && !onlyLikeOld(item, ib)) {
            int block = BlockBridge.registeredIdOf(ib.mcc$block());
            if (block >= 0) return block;
        }
        int modernOnly = modernOnlyId(item);
        if (modernOnly < 0 && item instanceof ItemBlock ib && ib.mcc$block() != null && ib.mcc$block().mcc$vanilla != null
                && ib.mcc$block().mcc$vanilla.legacyId() < 0) {
            // the item of a modern block that has none (frosted ice, end gateway, flowing kelp): the block's own modern-only id, which
            // byId resolves back to this item; -1 made Thaumcraft's Thaumometer look up a null item and poison its aspect table
            return BlockBridge.idOf(ib.mcc$block());
        }
        return modernOnly;
    }

    /** The world's number, without one {@link #MODERN_ID_BASE} plus the modern registry id, for a wrapper of a modern-only item, else -1. */
    private static int modernOnlyId(Item item) {
        if (item == null || item.mcc$vanilla == null || item.mcc$vanilla.legacyId() >= 0) return -1;
        if (!(item.mcc$vanilla.modern() instanceof net.minecraft.world.item.Item modern) || modern == Items.AIR) return -1;
        int raw = BuiltInRegistries.ITEM.getId(modern);
        var world = Numbers1710.now;
        return raw < 0 ? -1 : world == null ? MODERN_ID_BASE + raw : world.items().modern(raw);
    }

    /**
     * The id of a modern-only block. Like a 1.7.10 ItemBlock and its block, it is its item's id when that item resolves back to
     * the block (beehive, bee nest); blocks that share another block's item or have none (wall signs and banners, coloured
     * beds whose item is the legacy bed, bubble columns) get {@link BlockBridge#MODERN_BLOCK_ID_BASE} plus the modern block
     * registry id, so Block.getBlockById returns the same block.
     */
    static int modernOnlyBlockId(Block block) {
        ensureVanilla(); // before the lock: each constant takes it
        return modernOnlyBlockIdLocked(block);
    }

    private static synchronized int modernOnlyBlockIdLocked(Block block) {
        if (!(block.mcc$vanilla.modern() instanceof net.minecraft.world.level.block.Block modern)) return -1;
        int id = sharesNumber(modern) ? modernOnlyId(fromBlock(block)) : -1;
        if (id >= 0 && blockOf(byId(id)) == block) return id;
        int raw = BuiltInRegistries.BLOCK.getId(modern);
        return raw < 0 ? -1 : BlockBridge.modernNumber(raw);
    }

    public static Item byId(int id) {
        ensureVanilla(); // before the lock: each constant takes it
        return byIdLocked(id);
    }

    private static synchronized Item byIdLocked(int id) {
        if (id < -1 && id >= Short.MIN_VALUE) id += 65536; // a number above 32767 that went through a short; -1 is no item
        var world = Numbers1710.now;
        if (world != null) {
            int at = world.items().at(id);
            if (at < 0) {
                net.minecraft.world.item.Item modern = BuiltInRegistries.ITEM.byId(-at - 1);
                return modern == Items.AIR ? null : legacyOfModern(modern);
            }
            // nobody has the number in this world: neither has who had it at the start
            Item own = at > 0 ? BY_ID.get(at - 1) : id >= FIRST_MOD_ID && world.items().knows(id) || world.items().kept(id) ? null : BY_ID.get(id);
            return own != null ? own : fromBlock(BlockBridge.registeredById(id));
        }
        Item i = BY_ID.get(id);
        if (i != null) return i;
        Block b = BlockBridge.registeredById(id);
        if (b != null) return fromBlock(b);
        if (id >= MODERN_ID_BASE && id < BlockBridge.MODERN_BLOCK_ID_BASE) {
            net.minecraft.world.item.Item modern = BuiltInRegistries.ITEM.byId(id - MODERN_ID_BASE);
            if (modern != null && modern != Items.AIR && !(modern instanceof LegacyItemHolder)) {
                Item wrapper = legacyOfModern(modern);
                if (modernOnlyId(wrapper) == id) return wrapper;
            }
        }
        return null;
    }

    public static Item fromBlock(Block block) {
        if (block == null) return null;
        Item known = AbsentNames.closed() ? BLOCK_ITEMS.published(block) : null;
        if (known != null) return known;
        // before the lock. Only what the modern game alone has asks for the items: an old block may ask for its own while the blocks are made
        if (block.mcc$vanilla != null && block.mcc$vanilla.legacyId() < 0) ensureVanilla();
        return fromBlockLocked(block);
    }

    /** An item of today that has a block's name and places another one. */
    private static boolean placesAnother(Item item, Block block) {
        return block.mcc$vanilla.legacyId() < 0 && block.mcc$vanilla.modern() instanceof net.minecraft.world.level.block.Block own
                && item.mcc$vanilla != null && item.mcc$vanilla.modern() instanceof net.minecraft.world.item.BlockItem placing && placing.getBlock() != own;
    }

    private static synchronized Item fromBlockLocked(Block block) {
        Item i = BLOCK_ITEMS.get(block);
        if (i != null) return i;
        if (block.mcc$vanilla == null) {
            // a block a mod swapped in for a registered one (HEE's dragon egg) has the replaced block's item
            return RegistryNamespaced.replacedBy(block) instanceof Block original && original != block ? fromBlock(original) : null;
        }
        String name = block.mcc$vanilla.legacyName();
        Item existing = BY_NAME.get(name);
        if (existing instanceof ItemBlock && !placesAnother(existing, block)) {
            BLOCK_ITEMS.put(block, existing);
            return existing;
        }
        BlockStateHolder probe = new BlockStateHolder(block);
        // 1.7.10 has an ItemBlock for every block but air, including the ones modern Minecraft has no item for
        // (water, lava, fire, portals); mods enumerate them and reject a null item.
        if (probe.modernItem() == Items.AIR && name.equals("minecraft:air")) return null;
        // a block only the modern game has: its item, whatever that is called (sweet berries), and not a second one beside it
        if (block.mcc$vanilla.legacyId() < 0 && probe.modernItem() != Items.AIR && legacyOfModern(probe.modernItem()) instanceof ItemBlock own && own.mcc$block() == block) {
            BLOCK_ITEMS.put(block, own);
            ITEM_BLOCKS.put(own, block);
            return own;
        }
        VanillaInfo info = new VanillaInfo(name, block.mcc$vanilla.legacyId(), block.mcc$vanilla.legacyId() < 0 ? probe.modernItem() : null);
        // the class 1.7.10 gave the block's item: mods cast to it and read or edit its fields (a flower subtype renamed "rose")
        ItemBlock wrapper = vanillaItemBlock(name, info, block);
        BLOCK_ITEMS.put(block, wrapper);
        ITEM_BLOCKS.put(wrapper, block);
        if (!BY_NAME.containsKey(name)) index(name, block.mcc$vanilla.legacyId(), wrapper);
        return wrapper;
    }

    /** A vanilla block's item as an instance of the class 1.7.10 registered for it (Item.registerItems), else a plain ItemBlock. */
    private static ItemBlock vanillaItemBlock(String name, VanillaInfo info, Block block) {
        String[] subtypes = multiTextureNames(name);
        if (subtypes != null) return new legacyconnector.v1_7_10.net.minecraft.item.ItemMultiTexture(info, block, subtypes);
        return switch (name) {
            case "minecraft:vine" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemColored(info, block, null);
            case "minecraft:tallgrass" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemColored(info, block, new String[] {"shrub", "grass", "fern"});
            case "minecraft:waterlily" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemLilyPad(info, block);
            case "minecraft:leaves", "minecraft:leaves2" -> block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves leaves
                    ? new legacyconnector.v1_7_10.net.minecraft.item.ItemLeaves(info, leaves) : new ItemBlock(info, block);
            case "minecraft:double_plant" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemDoublePlant(info, block,
                    legacyconnector.v1_7_10.net.minecraft.block.BlockDoublePlant.field_149892_a);
            case "minecraft:wool", "minecraft:carpet", "minecraft:stained_hardened_clay", "minecraft:stained_glass", "minecraft:stained_glass_pane" ->
                    new legacyconnector.v1_7_10.net.minecraft.item.ItemCloth(info, block);
            case "minecraft:stone_slab", "minecraft:double_stone_slab", "minecraft:wooden_slab", "minecraft:double_wooden_slab" ->
                    new legacyconnector.v1_7_10.net.minecraft.item.ItemSlab(info, block);
            case "minecraft:anvil" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemAnvilBlock(info, block);
            case "minecraft:piston", "minecraft:sticky_piston" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemPiston(info, block);
            case "minecraft:snow_layer" -> new legacyconnector.v1_7_10.net.minecraft.item.ItemSnow(info, block);
            default -> new ItemBlock(info, block);
        };
    }

    /**
     * The subtype names of a vanilla block whose 1.7.10 item was an ItemMultiTexture (Item.registerItems), else null. The flowers share the
     * block's own name arrays, as in 1.7.10, so a mod that renames a subtype in one sees it in the other.
     */
    private static String[] multiTextureNames(String name) {
        String[] woods = {"oak", "spruce", "birch", "jungle", "acacia", "big_oak"};
        return switch (name) {
            case "minecraft:dirt" -> new String[] {"default", "default", "podzol"};
            case "minecraft:planks", "minecraft:sapling" -> woods;
            case "minecraft:sand" -> new String[] {"default", "red"};
            case "minecraft:log" -> new String[] {"oak", "spruce", "birch", "jungle"};
            case "minecraft:log2" -> new String[] {"acacia", "big_oak"};
            case "minecraft:sandstone" -> new String[] {"default", "chiseled", "smooth"};
            case "minecraft:yellow_flower" -> legacyconnector.v1_7_10.net.minecraft.block.BlockFlower.field_149858_b;
            case "minecraft:red_flower" -> legacyconnector.v1_7_10.net.minecraft.block.BlockFlower.field_149859_a;
            case "minecraft:stonebrick" -> new String[] {"default", "mossy", "cracked", "chiseled"};
            case "minecraft:monster_egg" -> new String[] {"stone", "cobble", "brick", "mossybrick", "crackedbrick", "chiseledbrick"};
            case "minecraft:cobblestone_wall" -> new String[] {"normal", "mossy"};
            case "minecraft:quartz_block" -> new String[] {"default", "chiseled", "lines"};
            default -> null;
        };
    }

    private record BlockStateHolder(Block block) {
        net.minecraft.world.item.Item modernItem() {
            return BlockBridge.toModern(block, 0).getBlock().asItem();
        }
    }

    /**
     * A registry swap put {@code replacement} in {@code original}'s place: the original's item (its modern item unchanged) is the
     * replacement's, and its item block points at the replacement unless the mod already pointed it elsewhere. Answers the item, or null.
     */
    public static synchronized Item adoptBlock(Block original, Block replacement) {
        Item item = BLOCK_ITEMS.get(original);
        if (item == null) return null;
        BLOCK_ITEMS.put(replacement, item);
        if (ITEM_BLOCKS.get(item) == original) ITEM_BLOCKS.put(item, replacement);
        if (item instanceof ItemBlock ib && ib.mcc$block() == original) ib.mcc$setBlock(replacement);
        cacheGeneration++;
        return item;
    }

    /** Replaced mod items (registry or id-table swaps) to the item that runs in their place: {@link #adoptModItem}. */
    private static final Map<Item, Item> RUNS_AS = new IdentityHashMap<>();
    /** Swapped items whose default components follow the replacement at {@link #onModifyDefaultComponents}. */
    private static final Map<Item, Item> SWAPPED_DEFAULTS = new IdentityHashMap<>();
    /** Set once NeoForge has built the items' default components: a later swap keeps the original's. */
    private static volatile boolean defaultsBuilt;

    /**
     * Makes {@code replacement} run in place of {@code original}, a mod item already hosted by modern items: a mod wrote its own item object over
     * another mod's (a 1.7.10 registry write, a 1.6.4 {@code Item.itemsList} store or construct on a cleared id), and the game then ran the new
     * object everywhere. Every modern item of the original (its variants, a deepslate ore's item) is rebound to the replacement
     * ({@link LegacyItemAdapter#rebind}); the name, id, block and lookup tables answer the replacement. The modern items, their ids and every stack
     * stay, so worlds are unaffected. What the replacement's constructor set that the modern item fixed at registration (stack size, durability)
     * follows it while the default components are still open (they are built after common setup); attack and armor modifiers stay the original's.
     * False when there is nothing to rebind (the original has no modern item, or the replacement has its own).
     */
    public static boolean adoptModItem(Item replacement, Item original) {
        List<net.minecraft.world.item.Item> hosts = new ArrayList<>();
        String name;
        synchronized (ItemBridge.class) {
            if (replacement == original || original.mcc$vanilla != null || replacement.mcc$vanilla != null || !replacement.mcc$variants.isEmpty()) return false;
            java.util.Set<net.minecraft.world.item.Item> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            seen.addAll(original.mcc$variants.values());
            for (var modern : BuiltInRegistries.ITEM) if (modern instanceof LegacyItemHolder h && h.legacyItem() == original) seen.add(modern);
            for (var modern : seen) {
                if (modern instanceof LegacyItemAdapter a && a.legacyItem() == original) a.rebind(replacement);
                else if (modern instanceof LegacyBlockItemAdapter a && a.legacyItem() == original) a.rebind(replacement);
                else continue;
                hosts.add(modern);
            }
            if (hosts.isEmpty()) return false;
            replacement.mcc$variants.putAll(original.mcc$variants);
            RUNS_AS.replaceAll((from, to) -> to == original ? replacement : to);
            RUNS_AS.put(original, replacement);
            name = NAMES.get(original);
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
            int at = MOD_ITEMS.indexOf(original);
            if (at >= 0) MOD_ITEMS.set(at, replacement);
            Block block = ITEM_BLOCKS.get(original);
            if (block != null) {
                ITEM_BLOCKS.put(replacement, block);
                if (BLOCK_ITEMS.get(block) == original) {
                    BLOCK_ITEMS.put(block, replacement);
                    replacement.mcc$ofItsBlock = original.mcc$ofItsBlock; // the block's number goes with it
                    original.mcc$ofItsBlock = false;
                }
            }
            Runnable grow = GROWERS.get(original);
            if (grow != null) GROWERS.put(replacement, grow);
            if (!defaultsBuilt) {
                SWAPPED_DEFAULTS.put(original, replacement);
            } else {
                // NeoForge built the defaults already: rebuild them as Item.modifyDefaultComponentsFrom does; stacks made before read the item's
                // current defaults through the adapters (ItemCallbacks.currentDefault, onAttributeModifiers)
                for (var modern : hosts) modern.components = swappedDefaults(modern.components(), replacement);
                lateSwaps = true;
            }
            LEGACY_OF_MODERN.clear();
            cacheGeneration++;
            IdCache.invalidate();
        }
        var active = LegacyModContainer1710.active();
        String by = active != null ? active.getModId() : String.valueOf(BlockBridge.modIdOf(replacement.getClass()));
        LOG.info("Registry swap: item {} now runs {} in place of {} (by {}; {} modern item(s){})", name != null ? name : "(unnamed)",
                replacement.getClass().getName(), original.getClass().getName(), by, hosts.size(),
                original.getClass().isInstance(replacement) ? "" : "; not a subclass: every hook was read again from its class");
        if (defaultsBuilt && wornByDamage(original) != wornByDamage(replacement)) {
            // ItemStack.isDamageableItem reads the stack's own component map, whose defaults are fixed when the stack is made
            LOG.warn("Registry swap of item {}: stacks made before the swap keep whether they wear by damage (the swap came after the items' default"
                    + " components were built)", name != null ? name : original.getClass().getName());
        }
        return true;
    }

    /** The default components a swap moves: what {@link #properties} derives from the legacy item itself. */
    private static final List<net.minecraft.core.component.DataComponentType<?>> SWAPPED_COMPONENTS = List.of(DataComponents.MAX_STACK_SIZE,
            DataComponents.MAX_DAMAGE, DataComponents.DAMAGE, DataComponents.ATTRIBUTE_MODIFIERS);
    /** Set by a swap after the default components were built: stacks made before it answer from the item's current defaults. */
    private static volatile boolean lateSwaps;

    /** The components {@code replacement}'s own properties give, or null when they cannot be read (the defaults then stay). */
    private static net.minecraft.core.component.DataComponentMap ownComponents(Item replacement) {
        try {
            return properties(replacement).buildAndValidateComponents();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The default components of {} could not be read: {}", replacement.getClass().getName(), e.toString());
            return null;
        }
    }

    /** {@code current} with the stack size, durability and attribute modifiers {@code replacement}'s properties give. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.core.component.DataComponentMap swappedDefaults(net.minecraft.core.component.DataComponentMap current, Item replacement) {
        var own = ownComponents(replacement);
        if (own == null) return current;
        var b = net.minecraft.core.component.DataComponentMap.builder().addAll(current);
        for (var type : SWAPPED_COMPONENTS) b.set((net.minecraft.core.component.DataComponentType) type, own.get(type)); // null removes
        return net.minecraft.world.item.Item.Properties.validateComponents(b.build());
    }

    /**
     * A default component of a legacy item's stack as the item holds it now: a stack made before a late swap ({@link #adoptModItem}) keeps the
     * defaults of its time in its own map, so what the stack itself does not set is read from the item. Before any late swap, the stack's own answer.
     */
    public static <T> T currentDefault(net.minecraft.world.item.ItemStack stack, net.minecraft.core.component.DataComponentType<T> type, T fallback) {
        if (!lateSwaps) return stack.getOrDefault(type, fallback);
        var patched = stack.getComponentsPatch().get(type);
        if (patched != null) return patched.isPresent() ? patched.get() : fallback;
        return stack.getItem().components().getOrDefault(type, fallback);
    }

    /**
     * Game bus: a stack of a legacy item made before a late swap still holds the original's attack and armor modifiers in its own map; it answers
     * the item's current defaults, unless the stack sets modifiers of its own.
     */
    public static void onAttributeModifiers(net.neoforged.neoforge.event.ItemAttributeModifierEvent event) {
        if (!lateSwaps) return;
        var stack = event.getItemStack();
        if (!(stack.getItem() instanceof LegacyItemHolder) || stack.getComponentsPatch().get(DataComponents.ATTRIBUTE_MODIFIERS) != null) return;
        var now = stack.getItem().components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        if (now.equals(stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY))) return;
        event.clearModifiers();
        for (var entry : now.modifiers()) event.addModifier(entry.attribute(), entry.modifier(), entry.slot());
    }

    /** The item running in place of {@code item} after swaps ({@link #adoptModItem}), or {@code item} itself. */
    public static synchronized Item runningAs(Item item) {
        return RUNS_AS.getOrDefault(item, item);
    }

    public static Block blockOf(Item item) {
        if (AbsentNames.closed()) return ITEM_BLOCKS.published(item);
        synchronized (ItemBridge.class) {
            return ITEM_BLOCKS.get(item);
        }
    }

    /** Stacks mods publish by name (FML's customItemStacks table), keyed "modid:name". */
    public static synchronized void registerCustomStack(String name, ItemStack stack) {
        var owner = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        CUSTOM_STACKS.put((owner != null ? owner.getModId() : "minecraft") + ":" + name, stack);
        if (name != null && stack != null) legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameData.mcc$customItemStack(owner != null ? owner.getModId() : "minecraft", name, stack);
    }

    public static synchronized ItemStack customStack(String modId, String name, int size) {
        ItemStack found = CUSTOM_STACKS.get(modId + ":" + name);
        if (found == null) {
            String wanted = (modId + ":" + name).toLowerCase(java.util.Locale.ROOT);
            for (var e : CUSTOM_STACKS.entrySet()) {
                if (e.getKey().toLowerCase(java.util.Locale.ROOT).equals(wanted)) {
                    found = e.getValue();
                    break;
                }
            }
        }
        if (found == null) return null;
        ItemStack copy = found.copy();
        copy.mcc$setCount(size);
        return copy;
    }

    /** Ensures custom data components exist before stacks are serialized with the legacy tag. */
    static CustomData data(NBTTagCompound tag) {
        return CustomData.of(tag.mcc$modern());
    }
}
