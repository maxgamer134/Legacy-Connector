package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.IdentityHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Content that old mods added because 1.7.10 lacked it but modern vanilla has (the 1.8 stones of Chisel, Botania and Gany's Surface; mods'
 * own plain items of later vanilla, such as mutton or rabbit hide, see {@link #considerItem}).
 * A mod block that is one of them stands for the vanilla block: placing, world generation, drops and recipe ingredients/results use the
 * vanilla block and item, so the mod's recipes take and give vanilla stone (its own bricks and chiseled forms are crafted from vanilla
 * andesite) and the world holds one kind of each stone. Its other metadata values (bricks, chiseled, basalt, ...) stay the mod's own.
 * <p>
 * A block is recognized two ways: by the registry name of a block that is only that stone (Chisel's {@code andesite}, metadata 0), and by
 * the ore dictionary name a mod gives one metadata value ({@code stoneAndesite}, {@code stoneGranitePolished}, ...), the shared name every
 * 1.8-stone mod used.
 */
public final class VanillaEquivalents {
    private VanillaEquivalents() {}

    /** Block registry name (without domain) -> modern vanilla block id; the block's metadata 0. */
    private static final Map<String, String> BY_NAME = Map.of(
            "andesite", "minecraft:andesite",
            "diorite", "minecraft:diorite",
            "granite", "minecraft:granite");

    /** Ore dictionary name of one block metadata value -> modern vanilla block id. */
    private static final Map<String, String> BY_ORE = Map.of(
            "stoneAndesite", "minecraft:andesite",
            "stoneDiorite", "minecraft:diorite",
            "stoneGranite", "minecraft:granite",
            "stoneAndesitePolished", "minecraft:polished_andesite",
            "stoneDioritePolished", "minecraft:polished_diorite",
            "stoneGranitePolished", "minecraft:polished_granite");

    /**
     * Copy on write: a few entries, written only as mods register blocks and ore names, read on every legacy block placement (world
     * generation threads too), so reads take no lock. Indexed by metadata (0-15).
     */
    private static volatile Map<Block, net.minecraft.world.level.block.state.BlockState[]> blocks = Map.of();

    /** Called when a mod registers a block; {@code legacyName} is "domain:name". */
    static synchronized void consider(Block block, String legacyName) {
        int colon = legacyName.indexOf(':');
        if (colon < 0 || legacyName.startsWith("minecraft:")) return;
        put(block, 0, BY_NAME.get(legacyName.substring(colon + 1).toLowerCase(java.util.Locale.ROOT)));
    }

    /** Stone names a block registered so far, by metadata, until it has two (then it is a 1.8-stone block and all of them apply). */
    private static final Map<Block, Map<Integer, String>> CANDIDATES = new IdentityHashMap<>();

    /**
     * Called when a mod registers an ore dictionary name for one metadata value of its block (a wildcard registration is not one stone).
     * Only a block that back-ports the 1.8 stone set (two or more of these names on its metadata values: Botania's and Gany's Surface's
     * stone blocks) stands for vanilla: a rock block that only calls itself granite (GeoStrata's granite family, its own look and hardness)
     * stays its own.
     */
    public static synchronized void considerOre(String oreName, Block block, int meta) {
        if (block == null || meta < 0 || meta > 15 || block.mcc$vanilla != null || !BY_ORE.containsKey(oreName)) return;
        Map<Integer, String> names = CANDIDATES.computeIfAbsent(block, k -> new java.util.TreeMap<>());
        names.putIfAbsent(meta, oreName);
        if (new java.util.HashSet<>(names.values()).size() < 2) return;
        for (var e : names.entrySet()) put(block, e.getKey(), BY_ORE.get(e.getValue()));
    }

    private static void put(Block block, int meta, String vanilla) {
        if (vanilla == null) return;
        var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, ResourceLocation.parse(vanilla));
        if (modern == null) return;
        Map<Block, net.minecraft.world.level.block.state.BlockState[]> next = new IdentityHashMap<>(blocks);
        var byMeta = next.get(block);
        byMeta = byMeta == null ? new net.minecraft.world.level.block.state.BlockState[16] : byMeta.clone();
        if (byMeta[meta] != null) return; // the first name wins (a block registered under two stone names)
        byMeta[meta] = modern.defaultBlockState();
        next.put(block, byMeta);
        blocks = next;
    }

    /**
     * {@code block} stands for these exact vanilla states, by metadata (a table that compared them says so; compat/backport): placing, world generation, drops
     * and recipes use them.
     */
    public static synchronized void standFor(Block block, net.minecraft.world.level.block.state.BlockState[] byMeta) {
        Map<Block, net.minecraft.world.level.block.state.BlockState[]> next = new IdentityHashMap<>(blocks);
        next.put(block, byMeta.clone());
        blocks = next;
    }

    /** Whether 1.7.10 had this state itself (its last block id is 175; the table of old states goes on to 1.12's). */
    public static boolean in1710(net.minecraft.world.level.block.state.BlockState state) {
        if (state.is(net.minecraft.world.level.block.Blocks.PUMPKIN)) return false; // it only reads as the carved one; a mod that brought it says so itself
        int key = org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.legacyKey(state);
        return key >= 0 && key >> 4 <= 175;
    }

    /** What legacy code reads for a vanilla state: a block and its metadata. */
    private record Read(Block block, int meta) {}

    /** Vanilla state to {@link Read}, and vanilla block to the read of its first state (for a state no metadata names). Copy on write. */
    private static volatile Map<net.minecraft.world.level.block.state.BlockState, Read> reads = Map.of();
    private static volatile Map<net.minecraft.world.level.block.Block, Read> blockReads = Map.of();

    /** These vanilla states read as {@code block} with their metadata from now on; a state or block that already reads as another one keeps that. */
    public static synchronized void readAs(Block block, net.minecraft.world.level.block.state.BlockState[] byMeta) {
        Map<net.minecraft.world.level.block.state.BlockState, Read> states = new IdentityHashMap<>(reads);
        Map<net.minecraft.world.level.block.Block, Read> firsts = new IdentityHashMap<>(blockReads);
        for (int m = 0; m < byMeta.length; m++) {
            var state = byMeta[m];
            if (state == null || in1710(state)) continue;
            Read read = new Read(block, m);
            states.putIfAbsent(state, read);
            firsts.putIfAbsent(state.getBlock(), read);
        }
        blockReads = firsts;
        reads = states;
    }

    private static Read read(net.minecraft.world.level.block.state.BlockState state) {
        var now = reads;
        if (now.isEmpty()) return null;
        Read r = now.get(state);
        return r != null ? r : blockReads.get(state.getBlock());
    }

    /** The legacy block a vanilla state reads as through {@link #readAs}, or null. */
    static Block readBlock(net.minecraft.world.level.block.state.BlockState state) {
        Read r = read(state);
        return r == null ? null : r.block();
    }

    /** The metadata a vanilla state reads as through {@link #readAs}, or -1. */
    static int readMeta(net.minecraft.world.level.block.state.BlockState state) {
        Read r = read(state);
        return r == null ? -1 : r.meta();
    }

    /** The vanilla block a mod block with this metadata stands for, or null. */
    public static net.minecraft.world.level.block.Block block(Block block, int meta) {
        var state = state(block, meta);
        return state == null ? null : state.getBlock();
    }

    /** The vanilla state a mod block with this metadata stands for, or null. */
    public static net.minecraft.world.level.block.state.BlockState state(Block block, int meta) {
        if (meta < 0 || meta > 15) return null;
        Map<Block, net.minecraft.world.level.block.state.BlockState[]> now = blocks;
        if (now.isEmpty()) return null;
        var byMeta = now.get(block);
        return byMeta == null ? null : byMeta[meta];
    }

    public static Item item(Block block, int meta) {
        var modern = block(block, meta);
        return modern == null ? null : modern.asItem();
    }

    // ---- items: plain items 1.7.10 lacked that mods added themselves (mutton, rabbit hide, prismarine shards, copper ingots, ...) ----

    /** Copy on write like {@link #blocks}: legacy item -> vanilla item, and vanilla item -> the first legacy item standing for it. */
    private static volatile Map<legacyconnector.v1_7_10.net.minecraft.item.Item, Item> items = Map.of();
    private static volatile Map<Item, legacyconnector.v1_7_10.net.minecraft.item.Item> legacyItems = Map.of();

    /** Legacy item -> the vanilla item of each damage value ({@link #standFor}); vanilla item -> its damage value. */
    private static volatile Map<legacyconnector.v1_7_10.net.minecraft.item.Item, java.util.function.IntFunction<Item>> byDamage = Map.of();
    private static volatile Map<Item, Integer> damageOf = Map.of();

    /**
     * {@code item} with each damage value stands for the vanilla item {@code modern} gives (null: none). The vanilla items of {@code readAs} read back as
     * {@code item} with that damage. The caller drops the item bridge's cached answers.
     */
    public static synchronized void standFor(legacyconnector.v1_7_10.net.minecraft.item.Item item, java.util.function.IntFunction<Item> modern, Map<Item, Integer> readAs) {
        Map<legacyconnector.v1_7_10.net.minecraft.item.Item, java.util.function.IntFunction<Item>> next = new IdentityHashMap<>(byDamage);
        next.put(item, modern);
        byDamage = next;
        if (readAs.isEmpty()) return;
        Map<Item, legacyconnector.v1_7_10.net.minecraft.item.Item> back = new IdentityHashMap<>(legacyItems);
        Map<Item, Integer> damages = new IdentityHashMap<>(damageOf);
        readAs.forEach((vanilla, damage) -> {
            if (back.containsKey(vanilla) || ItemBridge.hasLegacyVanilla(vanilla)) return;
            back.put(vanilla, item);
            damages.put(vanilla, damage);
        });
        damageOf = damages;
        legacyItems = back;
    }

    /** The vanilla item a legacy item with this damage stands for, or null. */
    public static Item item(legacyconnector.v1_7_10.net.minecraft.item.Item item, int damage) {
        var now = byDamage;
        var modern = now.isEmpty() ? null : now.get(item);
        return modern != null && damage != Short.MAX_VALUE ? modern.apply(damage) : modern != null ? modern.apply(0) : item(item);
    }

    /** The damage value under which a vanilla item reads back as {@code item} ({@link #standFor}), else the lowest one {@code item} stands for it with, or -1. */
    static int damageOf(legacyconnector.v1_7_10.net.minecraft.item.Item item, Item modern) {
        Map<Item, Integer> now = damageOf;
        Integer damage = now.isEmpty() ? null : now.get(modern);
        if (damage != null && legacyItems.get(modern) == item) return damage;
        // a stack its mod made of a subtype: the mod asks it which one it is (its name, its picture, what a machine saves)
        var each = byDamage.get(item);
        if (each != null) {
            for (int d = 0; d < 16; d++) if (each.apply(d) == modern) return d;
        } else if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib && ib.mcc$block() != null) {
            var byMeta = blocks.get(ib.mcc$block());
            for (int m = 0; byMeta != null && m < byMeta.length; m++) if (byMeta[m] != null && byMeta[m].getBlock().asItem() == modern) return m;
        }
        return -1;
    }

    /** Normalized name (lower case, no underscores) -> plain vanilla item that 1.7.10 did not have; built on first use. */
    private static Map<String, Item> newVanilla;

    /**
     * Methods a mod item may declare and still be the plain vanilla item: looks, names, tooltips, creative listing, and eating (a vanilla
     * food is eaten by the game itself). Anything else (right click, use on blocks, ticking in the inventory, ...) is the mod's own
     * behaviour, and the item stays the mod's.
     */
    private static final java.util.Set<String> COSMETIC = java.util.Set.of("registerIcons", "getIconFromDamage", "getIcon", "getIconIndex",
            "getUnlocalizedName", "getItemStackDisplayName", "addInformation", "getSubItems", "getCreativeTab", "getCreativeTabs", "getRarity",
            "hasEffect", "getColorFromItemStack", "requiresMultipleRenderPasses", "getRenderPasses", "getSpriteNumber", "getIconFromDamageForRenderPass",
            "onEaten", "onFoodEaten", "getMaxItemUseDuration", "getItemUseAction", "toString");

    /**
     * Called when a mod registers an item under {@code name}; true when it now stands for a vanilla item. The item must be plain (no
     * subtypes, no damage, a food without a potion effect, only {@link #COSMETIC} methods of its own), and its name must be the name of a
     * plain modern vanilla item that 1.7.10 did not have ({@code muttonRaw}, {@code cookedMutton}, {@code rabbit_hide},
     * {@code prismarineShard}); then the mod's item is the vanilla item, so every vanilla use (smoker and campfire recipes, wolves, other
     * mods' recipes and tags) takes it and the world holds one kind of it.
     */
    static synchronized boolean considerItem(legacyconnector.v1_7_10.net.minecraft.item.Item item, String name) {
        if (item == null || name == null || item.mcc$vanilla != null || items.containsKey(item)) return false;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock || item.getHasSubtypes() || item.isDamageable()) return false;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemFood food && food.mcc$hasPotionEffect()) return false;
        Item modern = null;
        for (String key : nameKeys(name)) {
            modern = newVanilla().get(key);
            if (modern != null) break;
        }
        if (modern == null || !plain(item.getClass())) return false;
        Map<legacyconnector.v1_7_10.net.minecraft.item.Item, Item> next = new IdentityHashMap<>(items);
        next.put(item, modern);
        items = next;
        if (!legacyItems.containsKey(modern)) {
            Map<Item, legacyconnector.v1_7_10.net.minecraft.item.Item> back = new IdentityHashMap<>(legacyItems);
            back.put(modern, item);
            legacyItems = back;
        }
        return true;
    }

    /** The registry name as keys: "lotr:item.muttonRaw" -> muttonraw, mutton; cooked forms also as cooked + name. */
    private static java.util.List<String> nameKeys(String name) {
        String key = name.toLowerCase(java.util.Locale.ROOT);
        int colon = key.indexOf(':');
        if (colon >= 0) key = key.substring(colon + 1);
        if (key.startsWith("item.")) key = key.substring("item.".length());
        key = key.replace("_", "").replace(".", "");
        java.util.List<String> out = new java.util.ArrayList<>(4);
        out.add(key);
        if (key.startsWith("item") && key.length() > 4) out.add(key.substring(4));
        for (String k : java.util.List.copyOf(out)) {
            if (k.endsWith("raw") && k.length() > 3) out.add(k.substring(0, k.length() - 3));
            if (k.startsWith("raw") && k.length() > 3) out.add(k.substring(3));
            if (k.endsWith("cooked") && k.length() > 6) out.add("cooked" + k.substring(0, k.length() - 6));
        }
        return out;
    }

    private static Map<String, Item> newVanilla() {
        if (newVanilla != null) return newVanilla;
        Map<String, Item> out = new java.util.HashMap<>();
        for (var e : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation id = e.getKey().location();
            Item modern = e.getValue();
            // plain items only (no block, tool, armour or item with code of its own), and only ones 1.7.10 had no counterpart of
            if (!"minecraft".equals(id.getNamespace()) || modern.getClass() != Item.class) continue;
            if (ItemBridge.hasLegacyVanilla(modern)) continue;
            out.put(id.getPath().replace("_", ""), modern);
        }
        newVanilla = out;
        return out;
    }

    /** True when the mod's classes between the item and the layer's own item classes declare only cosmetic methods. */
    private static boolean plain(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.")) return true; // the layer's own Item/ItemFood
            try {
                for (java.lang.reflect.Method m : Declared.methods(c)) {
                    if (m.isSynthetic() || m.isBridge() || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                    if (m.getName().startsWith("mcc$")) continue;
                    if (!COSMETIC.contains(m.getName())) return false;
                }
            } catch (LinkageError e) {
                return false;
            }
        }
        return true;
    }

    /** The vanilla item a mod item stands for, or null. */
    public static Item item(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        Map<legacyconnector.v1_7_10.net.minecraft.item.Item, Item> now = items;
        return now.isEmpty() ? null : now.get(item);
    }

    /** The mod item legacy code sees for a vanilla item one stands for (the first registered), or null. */
    public static legacyconnector.v1_7_10.net.minecraft.item.Item legacyItem(Item modern) {
        Map<Item, legacyconnector.v1_7_10.net.minecraft.item.Item> now = legacyItems;
        return now.isEmpty() ? null : now.get(modern);
    }
}
