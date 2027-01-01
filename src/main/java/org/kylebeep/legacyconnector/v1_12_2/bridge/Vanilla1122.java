package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * 1.12.2 vanilla blocks and items as legacy objects over the modern ones. A field name maps to a modern registry name (mostly its
 * lower case; the 1.13 flattening renamed the rest, and variants selected by metadata become their first variant).
 */
public final class Vanilla1122 {
    private static final Map<String, String> BLOCK_NAMES = new HashMap<>();
    private static final Map<String, String> ITEM_NAMES = new HashMap<>();
    private static final Map<net.minecraft.world.item.Item, Item> ITEM_REVERSE = new IdentityHashMap<>();
    private static final Map<net.minecraft.world.level.block.Block, Block> BLOCK_REVERSE = new IdentityHashMap<>();

    static {
        String[] blocks = {"GRASS", "grass_block", "LOG", "oak_log", "LOG2", "acacia_log", "PLANKS", "oak_planks", "LEAVES", "oak_leaves",
                "LEAVES2", "acacia_leaves", "SAPLING", "oak_sapling", "WOOL", "white_wool", "STAINED_GLASS", "white_stained_glass",
                "STAINED_GLASS_PANE", "white_stained_glass_pane", "STAINED_HARDENED_CLAY", "white_terracotta", "HARDENED_CLAY", "terracotta",
                "STONEBRICK", "stone_bricks", "BRICK_BLOCK", "bricks", "MOB_SPAWNER", "spawner", "WEB", "cobweb", "TALLGRASS", "short_grass",
                "DEADBUSH", "dead_bush", "YELLOW_FLOWER", "dandelion", "RED_FLOWER", "poppy", "LIT_FURNACE", "furnace", "REEDS", "sugar_cane",
                "FENCE", "oak_fence", "FENCE_GATE", "oak_fence_gate", "WOODEN_DOOR", "oak_door", "WOODEN_SLAB", "oak_slab", "DOUBLE_WOODEN_SLAB",
                "oak_slab", "STONE_SLAB", "smooth_stone_slab", "DOUBLE_STONE_SLAB", "smooth_stone_slab", "WOODEN_BUTTON", "oak_button",
                "WOODEN_PRESSURE_PLATE", "oak_pressure_plate", "FLOWING_WATER", "water", "FLOWING_LAVA", "lava", "SNOW_LAYER", "snow", "SNOW",
                "snow_block", "QUARTZ_ORE", "nether_quartz_ore", "LIT_REDSTONE_LAMP", "redstone_lamp", "LIT_REDSTONE_ORE", "redstone_ore",
                "UNLIT_REDSTONE_TORCH", "redstone_torch", "POWERED_REPEATER", "repeater", "UNPOWERED_REPEATER", "repeater", "POWERED_COMPARATOR",
                "comparator", "UNPOWERED_COMPARATOR", "comparator", "DAYLIGHT_DETECTOR_INVERTED", "daylight_detector", "STANDING_SIGN", "oak_sign",
                "WALL_SIGN", "oak_wall_sign", "FROSTED_ICE", "frosted_ice", "PISTON_EXTENSION", "moving_piston", "WATERLILY", "lily_pad",
                "MELON_BLOCK", "melon", "GOLDEN_RAIL", "powered_rail", "NOTEBLOCK", "note_block", "TRAPDOOR", "oak_trapdoor", "END_BRICKS",
                "end_stone_bricks", "GRASS_PATH", "dirt_path", "CONCRETE", "white_concrete", "CONCRETE_POWDER", "white_concrete_powder",
                "CARPET", "white_carpet", "RED_SANDSTONE_STAIRS", "red_sandstone_stairs", "OAK_STAIRS", "oak_stairs", "BREWING_STAND",
                "brewing_stand", "COBBLESTONE_WALL", "cobblestone_wall", "SKULL", "skeleton_skull", "BED", "red_bed", "FLOWER_POT", "flower_pot",
                "PUMPKIN", "carved_pumpkin", "LIT_PUMPKIN", "jack_o_lantern", "MONSTER_EGG", "infested_stone", "SILVER_SHULKER_BOX", "light_gray_shulker_box",
                "PURPLE_SHULKER_BOX", "purple_shulker_box"};
        for (int i = 0; i < blocks.length; i += 2) BLOCK_NAMES.put(blocks[i], blocks[i + 1]);
        String[] items = {"REEDS", "sugar_cane", "NETHERBRICK", "nether_brick", "SPECKLED_MELON", "glistering_melon_slice", "MELON", "melon_slice",
                "SKULL", "skeleton_skull", "FIREWORK_CHARGE", "firework_star", "FIREWORKS", "firework_rocket", "COOKED_FISH", "cooked_cod",
                "FISH", "cod", "EMPTY_MAP", "map", "EYE_OF_ENDER", "ender_eye", "POTIONITEM", "potion", "SIGN", "oak_sign", "BED", "red_bed",
                "BOAT", "oak_boat", "OAK_DOOR", "oak_door", "WOODEN_DOOR", "oak_door", "DYE", "bone_meal", "COMMAND_BLOCK_MINECART", "command_block_minecart",
                "CHORUS_FRUIT_POPPED", "popped_chorus_fruit", "BANNER", "white_banner", "BOOK", "book", "WRITABLE_BOOK", "writable_book",
                "RECORD_13", "music_disc_13", "RECORD_CAT", "music_disc_cat", "RECORD_BLOCKS", "music_disc_blocks", "RECORD_CHIRP", "music_disc_chirp",
                "RECORD_FAR", "music_disc_far", "RECORD_MALL", "music_disc_mall", "RECORD_MELLOHI", "music_disc_mellohi", "RECORD_STAL", "music_disc_stal",
                "RECORD_STRAD", "music_disc_strad", "RECORD_WARD", "music_disc_ward", "RECORD_11", "music_disc_11", "RECORD_WAIT", "music_disc_wait",
                "SPAWN_EGG", "pig_spawn_egg", "MUTTON", "mutton", "BEEF", "beef", "CHICKEN", "chicken", "PORKCHOP", "porkchop", "REDSTONE", "redstone",
                "COMPARATOR", "comparator", "REPEATER", "repeater", "TOTEM_OF_UNDYING", "totem_of_undying", "ENCHANTED_BOOK", "enchanted_book",
                "MILK_BUCKET", "milk_bucket", "SKELETON_SKULL", "skeleton_skull"};
        for (int i = 0; i < items.length; i += 2) ITEM_NAMES.put(items[i], items[i + 1]);
    }

    /** 1.12 registry paths that are not the lower-case field name (and the reverse, for lookups by name). */
    private static final Map<String, String> LEGACY_PATHS = Map.of("POTIONITEM", "potion", "EMPTY_MAP", "map",
            "OAK_DOOR", "wooden_door", "OAK_FENCE", "fence", "OAK_FENCE_GATE", "fence_gate", "SLIME_BLOCK", "slime");
    private static final Map<String, String> LEGACY_FIELDS = new HashMap<>();

    static {
        // more 1.13 flattening renames (legacy field -> modern id of the first variant)
        String[] more = {"DOUBLE_PLANT", "sunflower", "STONE_SLAB2", "red_sandstone_slab", "DOUBLE_STONE_SLAB2", "red_sandstone_slab",
                "PURPUR_DOUBLE_SLAB", "purpur_slab", "RED_NETHER_BRICK", "red_nether_bricks", "MAGMA", "magma_block", "PORTAL", "nether_portal",
                "STONE_STAIRS", "cobblestone_stairs", "NETHER_BRICK", "nether_bricks", "SLIME_BLOCK", "slime_block", "STANDING_BANNER", "white_banner",
                "WALL_BANNER", "white_wall_banner", "SILVER_GLAZED_TERRACOTTA", "light_gray_glazed_terracotta", "QUARTZ_BLOCK", "quartz_block",
                "RED_MUSHROOM_BLOCK", "red_mushroom_block", "BROWN_MUSHROOM_BLOCK", "brown_mushroom_block", "WEB", "cobweb",
                "END_PORTAL", "end_portal", "LIT_PUMPKIN", "jack_o_lantern", "UNLIT_REDSTONE_TORCH", "redstone_torch", "PISTON_HEAD", "piston_head",
                "SPONGE", "sponge", "STONE", "stone", "DIRT", "dirt", "SAND", "sand", "SANDSTONE", "sandstone", "RED_SANDSTONE", "red_sandstone",
                "PRISMARINE", "prismarine", "COBBLESTONE_WALL", "cobblestone_wall", "ANVIL", "anvil", "QUARTZ_ORE", "nether_quartz_ore"};
        for (int i = 0; i < more.length; i += 2) BLOCK_NAMES.putIfAbsent(more[i], more[i + 1]);
        LEGACY_PATHS.forEach((field, path) -> LEGACY_FIELDS.put(path, field));
        // 1.12 Items.MAP is the empty map (ItemEmptyMap, "map") and Items.FILLED_MAP the drawn one; ITEM_NAMES once swapped them
        ITEM_NAMES.put("MAP", "map");
    }

    private static String legacyPath(String field) {
        return LEGACY_PATHS.getOrDefault(field, field.toLowerCase(java.util.Locale.ROOT));
    }

    private static String fieldOf(String legacyPath) {
        return LEGACY_FIELDS.getOrDefault(legacyPath, legacyPath.toUpperCase(java.util.Locale.ROOT));
    }

    private Vanilla1122() {}

    private static ResourceLocation find(net.minecraft.core.Registry<?> registry, String path) {
        ResourceLocation id = ResourceLocation.withDefaultNamespace(path);
        if (registry.containsKey(id)) return id;
        for (String prefix : new String[] {"oak_", "white_"}) {
            id = ResourceLocation.withDefaultNamespace(prefix + path);
            if (registry.containsKey(id)) return id;
        }
        return null;
    }

    public static Block block(String field) {
        return block(field, field.endsWith("_STAIRS") ? new VanillaStairs() : PLAIN.contains(field) ? new PlainBlock() : new VanillaBlock(Material.ROCK));
    }

    /**
     * The blocks 1.12.2 made of its class {@code Block} itself ({@code Block.registerBlocks}): one state without a property. Mods write a state's text into
     * worlds and configs, and there it is the bare name ({@code minecraft:gold_block}).
     */
    public static final java.util.Set<String> PLAIN = java.util.Set.of("BRICK_BLOCK", "COAL_BLOCK", "COBBLESTONE", "DIAMOND_BLOCK", "EMERALD_BLOCK", "END_BRICKS", "END_STONE",
            "GOLD_BLOCK", "IRON_BLOCK", "LAPIS_BLOCK", "MOSSY_COBBLESTONE", "NETHER_WART_BLOCK", "PURPUR_BLOCK");

    /** A vanilla block as the instance {@code Blocks} made of its 1.12.2 class (a mod asks {@code getBlock() instanceof BlockFence}). */
    public static Block block(String field, Block b) {
        String legacy = legacyPath(field);
        b.setRegistryName("minecraft", legacy);
        ResourceLocation id = find(BuiltInRegistries.BLOCK, BLOCK_NAMES.getOrDefault(field, legacy));
        if (id != null) {
            var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, id);
            VanillaBlocks1122.bind(b, modern);
            synchronized (Vanilla1122.class) {
                BLOCK_REVERSE.putIfAbsent(modern, b);
            }
        }
        // 1.12.2's own answers of the block (after the binding: its hardness, resistance and light are 1.12.2's, not the modern block's)
        b.mcc$vanilla(VanillaTable1122.block(legacy));
        Registries1122.BLOCKS.registerVanilla(b);
        return b;
    }

    private static final Map<net.minecraft.world.item.Item, Item> STAND_INS = new IdentityHashMap<>();

    /**
     * A legacy stand-in for a modern item 1.12.2 never had (copper ingot, a modern mod's item): an unregistered legacy {@code Item} named like
     * the modern one, mapping back to it (stack conversions, the addon API). It joins the legacy item registry, as the wrapper, the first time
     * its number is asked for ({@link #adoptStandIn}).
     */
    public static Item standIn(net.minecraft.world.item.Item modern) {
        ensureLoaded(); // before the lock, see there
        return standInLocked(modern);
    }

    private static synchronized Item standInLocked(net.minecraft.world.item.Item modern) {
        Item existing = STAND_INS.get(modern);
        if (existing != null) return existing;
        // the same legacy object as the registered wrapper, once there is one: two objects for one modern item never compare equal
        // (a Thermal furnace's output check, ItemStack.isItemEqual, compares Item identity)
        Item registered = ITEM_REVERSE.get(modern);
        if (registered != null) return registered;
        ensureLoaded();
        // Loading vanilla constants may have installed the canonical wrapper reentrantly.
        registered = ITEM_REVERSE.get(modern);
        if (registered != null) return registered;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
        Item i = wrapForeign(modern);
        i.setRegistryName(id.getNamespace(), id.getPath());
        i.mcc$modern = modern;
        i.mcc$vanillaModern = modern;
        i.mcc$later = oldName(modern) == null;
        STAND_INS.put(modern, i);
        return i;
    }

    /** Registers a stand-in made by {@link #standIn} as the item's legacy wrapper (the same object); anything else stays as it is. */
    static void adoptStandIn(Item item) {
        ensureLoaded(); // before the lock, see there
        adoptStandInLocked(item);
    }

    private static synchronized void adoptStandInLocked(Item item) {
        if (item.mcc$vanillaModern instanceof net.minecraft.world.item.Item m && STAND_INS.get(m) == item) itemForModern(m);
    }

    /** The legacy wrapper of a modern vanilla item (made on first use). */
    public static Item itemForModern(net.minecraft.world.item.Item modern) {
        ensureLoaded(); // before the lock, see there
        return itemForModernLocked(modern);
    }

    private static synchronized Item itemForModernLocked(net.minecraft.world.item.Item modern) {
        Item existing = ITEM_REVERSE.get(modern);
        if (existing != null) return existing;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
        Item stand = STAND_INS.get(modern);
        Item i = stand != null ? stand : wrapForeign(modern);
        // Wrapping a seed can initialize Items, which may have installed its canonical object reentrantly.
        if ((isVanillaSeed(modern) || isBlockPlacer(modern)) && (existing = ITEM_REVERSE.get(modern)) != null) return existing;
        if (i.getRegistryName() == null) i.setRegistryName(id.getNamespace(), id.getPath()); // a stand-in is named already
        i.mcc$modern = modern;
        i.mcc$vanillaModern = modern;
        ITEM_REVERSE.put(modern, i);
        // the modern layer of snow is "snow", which was 1.12.2's block of it: that name stays free for the block
        String old = oldName(modern);
        i.mcc$later = old == null;
        boolean others = old != null && !old.equals(id.getPath()) && VanillaNumbers1122.ITEMS.containsKey(id.getPath())
                && Registries1122.ITEMS.mcc$has(i.getRegistryName()) == null;
        if (others) {
            Registries1122.ITEMS.mcc$registerAs(old, i);
            Registries1122.ITEMS.mcc$shared(i.getRegistryName());
        } else {
            // today's stone stairs have the name the cobblestone stairs had: the old name is the old item's, whichever of the two is asked for first. A saved
            // stack of today's says which one it is only while the name is not its own (SavedItems1122).
            if (old == null && "minecraft".equals(id.getNamespace()) && VanillaNumbers1122.ITEMS.containsKey(id.getPath())
                    && Registries1122.ITEMS.mcc$has(i.getRegistryName()) == null) Registries1122.ITEMS.getValue(i.getRegistryName());
            Registries1122.ITEMS.registerVanilla(i);
        }
        return i;
    }

    /** Bind a legacy API-compatible item wrapper to its native replacement for both stack directions; an item of the game itself keeps reading as its own. */
    public static synchronized void aliasItem(Item legacy, net.minecraft.world.item.Item modern) {
        if (legacy == null || modern == null) return;
        legacy.mcc$modern = modern;
        legacy.mcc$vanillaModern = modern;
        if ("minecraft".equals(BuiltInRegistries.ITEM.getKey(modern).getNamespace())) return;
        STAND_INS.put(modern, legacy);
        ITEM_REVERSE.put(modern, legacy);
    }

    public static Item item(String field) {
        ensureLoaded(); // before the lock, see there
        return itemLocked(field);
    }

    private static synchronized Item itemLocked(String field) {
        String legacy = legacyPath(field);
        ResourceLocation id = find(BuiltInRegistries.ITEM, ITEM_NAMES.getOrDefault(field, BLOCK_NAMES.getOrDefault(field, legacy)));
        var modern = id == null ? null : org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id);
        // a double slab, a lit lamp: 1.12.2 had no item of that name, and the one asked for first named the item of the slab or lamp for good
        if (modern != null && !VanillaNumbers1122.ITEMS.containsKey(legacy) && VanillaNumbers1122.BLOCKS.containsKey(legacy)) {
            String its = oldName(modern);
            Item named = its == null || its.equals(legacy) ? null : itemOfOldName(its);
            if (named != null && named.mcc$vanillaModern == modern) {
                // (a seed never had an entry of its block's name; the repeater and its like had one in builds from before the tables, which counted the entries)
                if (isBlockPlacer(modern)) Registries1122.ITEMS.mcc$onlyCounted(legacy);
                else if (!isVanillaSeed(modern)) Registries1122.ITEMS.mcc$registerAs(legacy, named);
                return named;
            }
        }
        if (modern == null || modern == net.minecraft.world.item.Items.AIR) lacking("item", legacy);
        // a stand-in made earlier for this modern item (a stack converted before the name was looked up) is the wrapper: one object per item
        Item stand = modern == null ? null : STAND_INS.get(modern);
        boolean its = modern != null && legacy.equals(oldName(modern));
        // a wrapper made from the modern item without a stand-in is the one object too, also under today's name (a world of an earlier build may have that)
        Item wrapped = stand == null && (its || modern != null && !VanillaNumbers1122.ITEMS.containsKey(legacy) && id.getPath().equals(legacy)) ? ITEM_REVERSE.get(modern) : null;
        Item i = stand != null ? stand : wrapped != null ? wrapped : wrap(modern);
        Item existing = isVanillaSeed(modern) || isBlockPlacer(modern) || modern != null && modern == net.minecraft.world.item.Items.ENCHANTED_BOOK
                ? ITEM_REVERSE.get(modern) : null;
        if (existing != null) return existing;
        if (i.getRegistryName() == null) i.setRegistryName("minecraft", legacy);
        if (hasVanillaItemSubtypes(legacy)) i.setHasSubtypes(true);
        if (i.mcc$vanilla == null) i.mcc$vanilla(VanillaTable1122.item(legacy));
        if (modern != null) {
            i.mcc$modern = modern;
            ITEM_REVERSE.putIfAbsent(modern, i);
            i.mcc$vanillaModern = modern;
        }
        // Under the old name, whatever the wrapper is called. One entry as before, or a second one, where builds from before the number tables made a
        // second object: they counted the entries (Reg.mcc$earlier).
        if (wrapped == null && (!its || stand != null && Registries1122.ITEMS.containsValue(i))) Registries1122.ITEMS.registerVanilla(i);
        else Registries1122.ITEMS.mcc$registerAs(legacy, i);
        return i;
    }

    private static Item itemOfOldName(String path) {
        // asked for by its other name only: under this one it had no number yet in builds from before the tables
        return Registries1122.ITEMS.mcc$unasked(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", path));
    }

    private static final java.util.Set<String> LACKING = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Says once that the game had a block or item under this name and there is none today: mods get air for it, those for 1.8 to 1.10.2 null. */
    private static void lacking(String kind, String path) {
        var had = kind.equals("item") ? VanillaNumbers1122.ITEMS : VanillaNumbers1122.BLOCKS;
        if (path.equals("air") || !had.containsKey(path) || !LACKING.add(kind + " " + path)) return;
        com.mojang.logging.LogUtils.getLogger().warn("1.12.2: no {} of today stands for minecraft:{}, mods that ask for it get nothing", kind, path);
    }

    private static volatile Map<net.minecraft.world.item.Item, String> oldNames;

    /** The name 1.12.2 had for a modern item (magma for the magma block's; the one with the lowest number where several are one item today), null for none. */
    static String oldName(net.minecraft.world.item.Item modern) {
        Map<net.minecraft.world.item.Item, String> names = oldNames;
        if (names == null) {
            Map<net.minecraft.world.item.Item, String> all = new IdentityHashMap<>();
            VanillaNumbers1122.ITEMS.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> {
                var item = modernOfName(e.getKey());
                if (item != null && item != net.minecraft.world.item.Items.AIR) all.putIfAbsent(item, e.getKey());
            });
            oldNames = names = all;
        }
        return names.get(modern);
    }

    /** The modern item {@link #itemByName} takes for a name. */
    private static net.minecraft.world.item.Item modernOfName(String legacyPath) {
        String field = fieldOf(legacyPath);
        // a block's item has the block's legacy name (minecraft:double_plant)
        ResourceLocation id = findByName(BuiltInRegistries.ITEM, field, ITEM_NAMES.getOrDefault(field, BLOCK_NAMES.getOrDefault(field, legacyPath)));
        return id == null ? null : org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id);
    }

    private static boolean isVanillaSeed(net.minecraft.world.item.Item modern) {
        return modern != null && (modern == net.minecraft.world.item.Items.CARROT || modern == net.minecraft.world.item.Items.POTATO
                || modern == net.minecraft.world.item.Items.WHEAT_SEEDS || modern == net.minecraft.world.item.Items.PUMPKIN_SEEDS
                || modern == net.minecraft.world.item.Items.MELON_SEEDS || modern == net.minecraft.world.item.Items.BEETROOT_SEEDS
                || modern == net.minecraft.world.item.Items.NETHER_WART);
    }

    /** Vanilla 1.12 seeds and edible seeds were not ItemBlocks, although their modern equivalents are BlockItems. */
    private static Item vanillaSeed(net.minecraft.world.item.Item modern) {
        if (!isVanillaSeed(modern)) return null;
        ensureLoaded();
        var farmland = legacyconnector.v1_12_2.net.minecraft.init.Blocks.FARMLAND;
        if (modern == net.minecraft.world.item.Items.CARROT)
            return new legacyconnector.v1_12_2.net.minecraft.item.ItemSeedFood(3, 0.6F, legacyconnector.v1_12_2.net.minecraft.init.Blocks.CARROTS, farmland);
        if (modern == net.minecraft.world.item.Items.POTATO)
            return new legacyconnector.v1_12_2.net.minecraft.item.ItemSeedFood(1, 0.3F, legacyconnector.v1_12_2.net.minecraft.init.Blocks.POTATOES, farmland);
        Block crop = modern == net.minecraft.world.item.Items.WHEAT_SEEDS ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.WHEAT
                : modern == net.minecraft.world.item.Items.PUMPKIN_SEEDS ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN_STEM
                : modern == net.minecraft.world.item.Items.MELON_SEEDS ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.MELON_STEM
                : modern == net.minecraft.world.item.Items.BEETROOT_SEEDS ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEETROOTS
                : legacyconnector.v1_12_2.net.minecraft.init.Blocks.NETHER_WART;
        Block soil = modern == net.minecraft.world.item.Items.NETHER_WART ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.SOUL_SAND : farmland;
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemSeeds(crop, soil);
    }

    /** The items 1.12 had as {@code ItemBlockSpecial}: no block item, but one that places a block of another name or state. */
    static boolean isBlockPlacer(net.minecraft.world.item.Item modern) {
        return modern != null && (modern == net.minecraft.world.item.Items.SUGAR_CANE || modern == net.minecraft.world.item.Items.CAKE
                || modern == net.minecraft.world.item.Items.REPEATER || modern == net.minecraft.world.item.Items.COMPARATOR
                || modern == net.minecraft.world.item.Items.BREWING_STAND || modern == net.minecraft.world.item.Items.CAULDRON
                || modern == net.minecraft.world.item.Items.FLOWER_POT || modern == net.minecraft.world.item.Items.STRING);
    }

    /** Mods find the block of such an item through its class (a nutrition mod asks {@code ItemBlockSpecial.getBlock()} for a cake to know it is eaten). */
    private static Item blockPlacer(net.minecraft.world.item.Item modern) {
        if (!isBlockPlacer(modern)) return null;
        ensureLoaded();
        Block block = modern == net.minecraft.world.item.Items.SUGAR_CANE ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.REEDS
                : modern == net.minecraft.world.item.Items.CAKE ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.CAKE
                : modern == net.minecraft.world.item.Items.REPEATER ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.UNPOWERED_REPEATER
                : modern == net.minecraft.world.item.Items.COMPARATOR ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.UNPOWERED_COMPARATOR
                : modern == net.minecraft.world.item.Items.BREWING_STAND ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.BREWING_STAND
                : modern == net.minecraft.world.item.Items.CAULDRON ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.CAULDRON
                : modern == net.minecraft.world.item.Items.FLOWER_POT ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWER_POT
                : legacyconnector.v1_12_2.net.minecraft.init.Blocks.TRIPWIRE;
        return block == null ? null : new VanillaBlockPlacer(block); // null while Blocks is being made
    }

    /**
     * {@link #wrap}, for an item found through its modern one: another version's mod item with subtypes says so here too. Without it 1.12.2 code that
     * compares the metadata only of items with subtypes took every subtype for the first one (a machine's recipe for one ingot refused all other metals').
     */
    private static Item wrapForeign(net.minecraft.world.item.Item modern) {
        Item i = wrap(modern);
        if (org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignSubtypes("1.12.2", modern)) i.setHasSubtypes(true);
        return i;
    }

    /**
     * The key another version's mod gave its item with this metadata, as 1.12.2 code uses it (without the {@code .name} it adds itself), or null for
     * any other item. A made up one is in no language file, and mods ask whether a name can be translated before they use an ore.
     */
    public static String foreignKey(net.minecraft.world.item.Item modern, int damage) {
        var stack = new net.minecraft.world.item.ItemStack(modern);
        if (org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignDamage("1.12.2", stack) < 0) return null;
        if (damage > 0 && damage != legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE)
            stack = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.withForeignDamage("1.12.2", stack, damage);
        return withoutName(stack.getDescriptionId());
    }

    /** The same for a stack with data of its own, which its mod may name it by. */
    public static String foreignKey(net.minecraft.world.item.Item modern, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignDamage("1.12.2", new net.minecraft.world.item.ItemStack(modern)) < 0) return null;
        var named = Stacks1122.toModern(stack);
        return named.isEmpty() ? null : withoutName(named.getDescriptionId());
    }

    /** The key another version's mod gave its block, or null for any other block. */
    public static String foreignKey(net.minecraft.world.level.block.Block modern) {
        if (org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignMeta("1.12.2", modern.defaultBlockState()) < 0) return null;
        return withoutName(modern.getDescriptionId());
    }

    private static String withoutName(String key) {
        return key != null && key.endsWith(".name") ? key.substring(0, key.length() - ".name".length()) : null;
    }

    /** Block items become {@code ItemBlock}s over the legacy block (mods cast them: Thermal Expansion's tapper). */
    private static Item wrap(net.minecraft.world.item.Item modern) {
        // Legacy mods cast the vanilla book before calling its enchantment helpers.
        if (modern != null && modern == net.minecraft.world.item.Items.ENCHANTED_BOOK)
            return new legacyconnector.v1_12_2.net.minecraft.item.ItemEnchantedBook().setMaxStackSize(1);
        Item seed = vanillaSeed(modern);
        if (seed != null) return seed;
        Item placer = blockPlacer(modern);
        if (placer != null) return placer;
        Item registered = asRegistered(modern);
        if (registered != null) return registered;
        if (modern instanceof net.minecraft.world.item.BlockItem blockItem) {
            ensureLoaded(); // the Blocks constants first, so the item shares their legacy block
            Block block = blockOf(blockItem);
            // an edible block item (sweet and glow berries) is food that plants, as 1.12's carrots and potatoes were: legacy code that
            // tests instanceof ItemFood (a mod's food-eating machine) sees it as food
            var edible = modern.components().get(net.minecraft.core.component.DataComponents.FOOD);
            if (block != null && edible != null) {
                int nutrition = edible.nutrition();
                return new VanillaSeedFood(nutrition, nutrition == 0 ? 0F : edible.saturation() / (nutrition * 2F), block);
            }
            if (block != null) return new VanillaItemBlock(block);
        }
        if (modern instanceof net.minecraft.world.item.TieredItem tiered) {
            // mods test vanilla tools with instanceof ItemTool/ItemSword and read their material (EpicFight's weapon capabilities)
            var m = toolMaterial(tiered.getTier());
            if (modern instanceof net.minecraft.world.item.SwordItem) return new VanillaSword(m);
            if (modern instanceof net.minecraft.world.item.AxeItem) return new VanillaAxe(m);
            if (modern instanceof net.minecraft.world.item.PickaxeItem) return new VanillaPickaxe(m);
            if (modern instanceof net.minecraft.world.item.ShovelItem) return new VanillaSpade(m);
            if (modern instanceof net.minecraft.world.item.HoeItem) return new VanillaHoe(m);
        }
        if (modern instanceof net.minecraft.world.item.ArmorItem armor && armor.getType() != net.minecraft.world.item.ArmorItem.Type.BODY) {
            // vanilla armor as ItemArmor with its 1.12 material (EpicFight reads the damage reduction of each piece)
            var mat = armor.getMaterial();
            legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial m =
                    mat.is(net.minecraft.world.item.ArmorMaterials.LEATHER) ? legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.LEATHER
                    : mat.is(net.minecraft.world.item.ArmorMaterials.CHAIN) ? legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.CHAIN
                    : mat.is(net.minecraft.world.item.ArmorMaterials.IRON) ? legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.IRON
                    : mat.is(net.minecraft.world.item.ArmorMaterials.GOLD) ? legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.GOLD
                    : legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.DIAMOND; // diamond, netherite, turtle
            var slot = switch (armor.getType()) {
                case HELMET -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD;
                case CHESTPLATE -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST;
                case LEGGINGS -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.LEGS;
                default -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.FEET;
            };
            return new VanillaArmor(m, slot, armor);
        }
        // bows cast their ammunition to ItemArrow, falling back to Items.ARROW (Cavern's bow: "ammo instanceof ItemArrow ? ammo : Items.ARROW");
        // the plain one is ItemArrow itself (Forge's isInfinite tests the exact class), the tipped and the spectral one are subclasses
        if (modern instanceof net.minecraft.world.item.ArrowItem) return new legacyconnector.v1_12_2.net.minecraft.item.ItemArrow();
        // a spawn egg is an ItemMonsterPlacer to legacy code (Sync's treadmill tests the held item's class and reads the entity it names)
        if (modern instanceof net.minecraft.world.item.SpawnEggItem egg) return new VanillaSpawnEgg(egg);
        Item typed = typedVanilla(modern);
        if (typed != null) return typed;
        var food = modern == null ? null : modern.components().get(net.minecraft.core.component.DataComponents.FOOD);
        if (food != null) {
            // mods cast vanilla food to ItemFood (Project Vibrant Journeys); 1.12 kept the modifier, 1.21 the absolute saturation
            int nutrition = food.nutrition();
            return new VanillaFood(nutrition, nutrition == 0 ? 0F : food.saturation() / (nutrition * 2F),
                    isWolfMeat(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern)));
        }
        var id = modern == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern);
        return id != null && id.getNamespace().equals("minecraft") && PLAIN_ITEMS.contains(id.getPath()) ? new PlainItem() : new VanillaItem();
    }

    /**
     * The class {@code Item.registerItems} of 1.12.2 made the item with. Mods ask for it ({@code instanceof ItemRedstone}, a cast to {@code ItemSkull}), and the
     * item's own answers come with it: a block item's {@code getMetadata(int)} is the damage for wool, planks or stone and 0 for the base class, so that a mod
     * placing or painting with orange wool took white. Null for items with no class of their own, or that 1.12.2 had not.
     */
    private static Item asRegistered(net.minecraft.world.item.Item modern) {
        String old = modern == null ? null : oldName(modern);
        if (old == null) return null;
        ensureLoaded();
        Block block = modern instanceof net.minecraft.world.item.BlockItem blockItem ? blockOf(blockItem) : null;
        Item item = block == null ? null : blockItemAsRegistered(old, block);
        if (item == null) item = itemAsRegistered(old, modern);
        // the tab is the one the table names (the class's own is only what registerItems started from)
        if (item != null && VanillaTable1122.item(old) != null) item.setCreativeTab(null);
        return item;
    }

    /** A block's item by the block's old name; null when it was a plain {@code ItemBlock}, or while the {@code Blocks} constants are still being made. */
    private static Item blockItemAsRegistered(String old, Block block) {
        return switch (old) {
            case "stone", "dirt", "planks", "sapling", "sand", "log", "log2", "sponge", "sandstone", "yellow_flower", "red_flower", "monster_egg", "stonebrick",
                    "cobblestone_wall", "quartz_block", "double_plant", "prismarine", "red_sandstone" ->
                    new legacyconnector.v1_12_2.net.minecraft.item.ItemMultiTexture(block, block, stack -> subtypeName(old, stack));
            case "wool", "stained_hardened_clay", "carpet", "stained_glass", "stained_glass_pane", "concrete", "concrete_powder" ->
                    new legacyconnector.v1_12_2.net.minecraft.item.ItemCloth(block);
            case "grass", "vine" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemColored(block, false);
            case "tallgrass" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemColored(block, true).setSubtypeNames(new String[] {"shrub", "grass", "fern"});
            case "leaves", "leaves2" -> block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves leaves
                    ? new legacyconnector.v1_12_2.net.minecraft.item.ItemLeaves(leaves) : null;
            case "piston", "sticky_piston" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemPiston(block);
            case "snow_layer" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSnow(block);
            case "waterlily" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemLilyPad(block);
            case "anvil" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemAnvilBlock(block);
            case "stone_slab" -> slab(block, legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE_SLAB, legacyconnector.v1_12_2.net.minecraft.init.Blocks.DOUBLE_STONE_SLAB);
            case "stone_slab2" -> slab(block, legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE_SLAB2, legacyconnector.v1_12_2.net.minecraft.init.Blocks.DOUBLE_STONE_SLAB2);
            case "wooden_slab" -> slab(block, legacyconnector.v1_12_2.net.minecraft.init.Blocks.WOODEN_SLAB, legacyconnector.v1_12_2.net.minecraft.init.Blocks.DOUBLE_WOODEN_SLAB);
            case "purpur_slab" -> slab(block, legacyconnector.v1_12_2.net.minecraft.init.Blocks.PURPUR_SLAB, legacyconnector.v1_12_2.net.minecraft.init.Blocks.PURPUR_DOUBLE_SLAB);
            default -> old.endsWith("_shulker_box") ? new legacyconnector.v1_12_2.net.minecraft.item.ItemShulkerBox(block) : null;
        };
    }

    private static Item slab(Block block, legacyconnector.v1_12_2.net.minecraft.block.BlockSlab single, legacyconnector.v1_12_2.net.minecraft.block.BlockSlab full) {
        return single == null || full == null ? null : new legacyconnector.v1_12_2.net.minecraft.item.ItemSlab(block, single, full);
    }

    /** The last part of the key the table has for a stack ({@code tile.wood.spruce}: spruce). */
    private static String subtypeName(String old, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var row = VanillaTable1122.item(old);
        String key = row == null ? null : row.get(stack.mcc$rawDamage() & 15, "name");
        return key == null ? "" : key.substring(key.lastIndexOf('.') + 1);
    }

    private static Item itemAsRegistered(String old, net.minecraft.world.item.Item modern) {
        var food = modern.components().get(net.minecraft.core.component.DataComponents.FOOD);
        int hunger = food == null ? 0 : food.nutrition();
        float saturation = hunger == 0 ? 0F : food.saturation() / (hunger * 2F); // 1.12 kept the modifier, 1.21 the absolute saturation
        return switch (old) {
            case "air" -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR == null ? null
                    : new legacyconnector.v1_12_2.net.minecraft.item.ItemAir(legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR);
            case "coal" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemCoal();
            case "mushroom_stew", "rabbit_stew", "beetroot_soup" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSoup(hunger);
            case "golden_apple" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemAppleGold(hunger, saturation, false).setAlwaysEdible();
            case "chorus_fruit" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemChorusFruit(hunger, saturation).setAlwaysEdible();
            case "fish" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFishFood(false);
            case "cooked_fish" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFishFood(true);
            case "painting" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemHangingEntity(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.class);
            case "item_frame" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemHangingEntity(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame.class);
            case "sign" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSign();
            case "wooden_door", "iron_door", "spruce_door", "birch_door", "jungle_door", "acacia_door", "dark_oak_door" ->
                    modern instanceof net.minecraft.world.item.BlockItem door && blockOf(door) != null ? new legacyconnector.v1_12_2.net.minecraft.item.ItemDoor(blockOf(door)) : null;
            case "minecart" -> cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type.RIDEABLE);
            case "chest_minecart" -> cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type.CHEST);
            case "furnace_minecart" -> cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type.FURNACE);
            case "tnt_minecart" -> cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type.TNT);
            case "hopper_minecart" -> cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type.HOPPER);
            case "command_block_minecart" -> cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type.COMMAND_BLOCK);
            case "redstone" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemRedstone();
            case "boat" -> boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type.OAK);
            case "spruce_boat" -> boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type.SPRUCE);
            case "birch_boat" -> boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type.BIRCH);
            case "jungle_boat" -> boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type.JUNGLE);
            case "acacia_boat" -> boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type.ACACIA);
            case "dark_oak_boat" -> boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type.DARK_OAK);
            case "milk_bucket" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemBucketMilk();
            case "book" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemBook();
            case "egg" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemEgg();
            case "clock" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemClock();
            case "dye" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemDye();
            case "bed" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemBed();
            case "ender_pearl" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemEnderPearl();
            case "ender_eye" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemEnderEye();
            case "experience_bottle" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemExpBottle();
            case "fire_charge" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFireball();
            case "skull" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSkull();
            case "nether_star" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSimpleFoiled();
            case "fireworks" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFirework();
            case "firework_charge" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFireworkCharge();
            case "banner" -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.STANDING_BANNER == null ? null : new legacyconnector.v1_12_2.net.minecraft.item.ItemBanner();
            case "end_crystal" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemEndCrystal();
            case "tipped_arrow" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemTippedArrow();
            case "spectral_arrow" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSpectralArrow();
            case "knowledge_book" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemKnowledgeBook();
            default -> null;
        };
    }

    private static Item cart(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.Type type) {
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemMinecart(type);
    }

    private static Item boat(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Type type) {
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemBoat(type);
    }

    /**
     * 1.8-1.12 declared every {@code Items} constant as {@code Item}, but mods cast the ones they know the class of ({@code (ItemRecord) Items.record_13},
     * {@code (ItemBow) Items.bow}, {@code (ItemPotion) Items.potionitem}): the wrapper of such an item is an instance of that class.
     */
    private static Item typedVanilla(net.minecraft.world.item.Item modern) {
        if (modern == null) return null;
        var id = BuiltInRegistries.ITEM.getKey(modern);
        if (id == null || !"minecraft".equals(id.getNamespace())) return null;
        String path = id.getPath();
        try {
            if (path.startsWith("music_disc_")) {
                String name = path.substring("music_disc_".length());
                legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound = null;
                try {
                    sound = sound("RECORD_" + name.toUpperCase(java.util.Locale.ROOT));
                } catch (RuntimeException e) {
                    // a disc 1.12 did not have: no sound
                }
                return new VanillaRecord(name, sound);
            }
            return switch (path) {
                case "bow" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemBow();
                case "shears" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemShears();
                case "fishing_rod" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFishingRod();
                case "carrot_on_a_stick" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemCarrotOnAStick();
                case "saddle" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSaddle();
                case "flint_and_steel" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemFlintAndSteel();
                case "lead" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemLead();
                case "name_tag" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemNameTag();
                case "snowball" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemSnowball();
                case "written_book" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemWrittenBook();
                case "writable_book" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemWritableBook();
                case "potion" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemPotion();
                case "elytra" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemElytra();
                case "shield" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemShield();
                case "compass" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemCompass();
                case "glass_bottle" -> new legacyconnector.v1_12_2.net.minecraft.item.ItemGlassBottle();
                case "map" -> new VanillaEmptyMap();
                case "filled_map" -> new VanillaMap();
                default -> null;
            };
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A vanilla music disc as 1.12's {@code ItemRecord}. */
    public static final class VanillaRecord extends legacyconnector.v1_12_2.net.minecraft.item.ItemRecord {
        VanillaRecord(String name, legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound) {
            super(name, sound);
        }
    }

    /** Vanilla's empty map as {@code ItemEmptyMap}. */
    public static final class VanillaEmptyMap extends legacyconnector.v1_12_2.net.minecraft.item.ItemEmptyMap {
        VanillaEmptyMap() {
            super();
        }
    }

    /** Vanilla's filled map as {@code ItemMap}. */
    public static final class VanillaMap extends legacyconnector.v1_12_2.net.minecraft.item.ItemMap {
        VanillaMap() {
            super();
        }
    }

    /**
     * The block 1.12.2's item placed: the one of the item's own name. Two blocks of 1.12.2 are often one today (single and double slab, unlit and lit lamp), and
     * the modern block leads back to the one made first: the stone slab item was the double slab's, and tall grass the block of no constant.
     */
    private static Block blockOf(net.minecraft.world.item.BlockItem item) {
        String old = oldName(item);
        if (old != null && VanillaNumbers1122.BLOCKS.containsKey(old)) {
            Block named = Registries1122.BLOCKS.mcc$has(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", old));
            if (named != null) return named;
        }
        return blockForModern(item.getBlock());
    }

    /** The legacy wrapper of a modern vanilla block (made on first use, named after the modern block). */
    public static Block blockForModern(net.minecraft.world.level.block.Block modern) {
        ensureLoaded(); // before the lock, see there
        return blockForModernLocked(modern);
    }

    private static synchronized Block blockForModernLocked(net.minecraft.world.level.block.Block modern) {
        Block existing = BLOCK_REVERSE.get(modern);
        if (existing != null) return existing;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(modern);
        if (!"minecraft".equals(id.getNamespace())) return null;
        Block b = standInBlock(modern); // the object a mod may have read from the world before: two for one block never compare equal
        BLOCK_REVERSE.put(modern, b);
        Registries1122.BLOCKS.registerVanilla(b);
        return b;
    }

    private static final Map<net.minecraft.world.level.block.Block, Block> STAND_IN_BLOCKS = new IdentityHashMap<>();

    /**
     * An unregistered legacy block standing for a modern block 1.12.2 never had (a barrel, a modern mod's block), mapping back to it: legacy code
     * reads a solid block there instead of air. A named registry lookup may expose the same wrapper.
     */
    public static Block standInBlock(net.minecraft.world.level.block.Block modern) {
        ensureLoaded(); // before the lock, see there
        return standInBlockLocked(modern);
    }

    private static synchronized Block standInBlockLocked(net.minecraft.world.level.block.Block modern) {
        Block existing = BLOCK_REVERSE.get(modern); // the registered one, once there is one
        if (existing != null || (existing = STAND_IN_BLOCKS.get(modern)) != null) return existing;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(modern);
        Block b = switch (org.kylebeep.legacyconnector.core.LaterBlocks.kind(modern)) {
            case PLANT -> new LaterPlant1122(modern);
            case SHEARED_PLANT -> new LaterPlant1122.Sheared(modern);
            case LEAVES -> new LaterLeaves(standInMaterial(modern));
            case OTHER -> new VanillaBlock(standInMaterial(modern));
        };
        b.setRegistryName(id.getNamespace(), id.getPath());
        VanillaBlocks1122.bind(b, modern);
        STAND_IN_BLOCKS.put(modern, b);
        return b;
    }

    /**
     * The 1.12 material of a modern block 1.12.2 never had, from its class and sound (block tags are not bound while mods load): mods test
     * materials (leaves for leaf eaters and tree fellers, plants, wood for axes), which every stand-in answered as rock.
     */
    static Material standInMaterial(net.minecraft.world.level.block.Block modern) {
        if (modern instanceof net.minecraft.world.level.block.AirBlock) return Material.AIR;
        if (modern instanceof net.minecraft.world.level.block.LeavesBlock) return Material.LEAVES;
        if (modern instanceof net.minecraft.world.level.block.LiquidBlock liquid)
            return liquid.fluid.is(net.minecraft.tags.FluidTags.LAVA) ? Material.LAVA : Material.WATER;
        if (modern instanceof net.minecraft.world.level.block.VineBlock) return Material.VINE;
        if (modern instanceof net.minecraft.world.level.block.CarpetBlock || modern instanceof net.minecraft.world.level.block.WoolCarpetBlock) return Material.CARPET;
        if (modern instanceof net.minecraft.world.level.block.CactusBlock) return Material.CACTUS;
        if (modern instanceof net.minecraft.world.level.block.BushBlock || modern instanceof net.minecraft.world.level.block.SugarCaneBlock
                || modern instanceof net.minecraft.world.level.block.BambooStalkBlock) return Material.PLANTS;
        var state = modern.defaultBlockState();
        var sound = state.getSoundType();
        if (sound == net.minecraft.world.level.block.SoundType.GLASS) return Material.GLASS;
        if (sound == net.minecraft.world.level.block.SoundType.WOOL) return Material.CLOTH;
        if (sound == net.minecraft.world.level.block.SoundType.SAND) return Material.SAND;
        if (sound == net.minecraft.world.level.block.SoundType.GRAVEL) return Material.GROUND;
        if (sound == net.minecraft.world.level.block.SoundType.SNOW) return Material.CRAFTED_SNOW;
        if (sound == net.minecraft.world.level.block.SoundType.GRASS) return Material.GRASS;
        if (sound == net.minecraft.world.level.block.SoundType.METAL || sound == net.minecraft.world.level.block.SoundType.COPPER
                || sound == net.minecraft.world.level.block.SoundType.CHAIN) return Material.IRON;
        if (state.ignitedByLava() || sound == net.minecraft.world.level.block.SoundType.WOOD || sound == net.minecraft.world.level.block.SoundType.CHERRY_WOOD
                || sound == net.minecraft.world.level.block.SoundType.BAMBOO_WOOD || sound == net.minecraft.world.level.block.SoundType.NETHER_WOOD) return Material.WOOD;
        return Material.ROCK;
    }

    /** A vanilla sound: the field name (BLOCK_STONE_BREAK) is the sound id with dots (block.stone.break), or underscores inside a word. */
    public static legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound(String field) {
        String[] words = field.toLowerCase(java.util.Locale.ROOT).split("_");
        String id = joinSound(words, 1, words[0]);
        if (id == null) id = renamedSound(words);
        String oldId = VanillaSoundIds1122.IDS.get(field);
        var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", oldId == null ? field.toLowerCase(java.util.Locale.ROOT).replace('_', '.') : oldId);
        var sound = new legacyconnector.v1_12_2.net.minecraft.util.SoundEvent(name);
        sound.setRegistryName(name);
        if (id != null) sound.mcc$modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.SOUND_EVENT, ResourceLocation.withDefaultNamespace(id));
        return sound;
    }

    /** 1.12's vanilla sound names to today's, only those that differ, and back. Built on first use: the game's sounds are registered long before. */
    private static final class SoundNames {
        static final java.util.Map<String, ResourceLocation> MODERN = new java.util.HashMap<>();
        static final java.util.Map<ResourceLocation, ResourceLocation> LEGACY = new java.util.HashMap<>();

        static {
            for (var e : VanillaSoundIds1122.IDS.entrySet()) {
                if (BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.withDefaultNamespace(e.getValue()))) continue;
                var modern = sound(e.getKey()).mcc$modern;
                if (modern == null) continue;
                MODERN.put(e.getValue(), modern.getLocation());
                if (!VanillaSoundIds1122.IDS.containsValue(modern.getLocation().getPath())) {
                    LEGACY.putIfAbsent(modern.getLocation(), ResourceLocation.withDefaultNamespace(e.getValue()));
                }
            }
        }
    }

    /** The id the game plays a sound by: today's name of a vanilla sound 1.13 or later renamed, every other id as it is. */
    public static ResourceLocation soundId(ResourceLocation id) {
        if (!"minecraft".equals(id.getNamespace())) return id;
        return SoundNames.MODERN.getOrDefault(id.getPath(), id);
    }

    /** The other way: the 1.12 name of a vanilla sound, for mods that compare names; every other id as it is. */
    public static ResourceLocation legacySoundId(ResourceLocation id) {
        if (!"minecraft".equals(id.getNamespace())) return id;
        return SoundNames.LEGACY.getOrDefault(id, id);
    }

    /** The game's sound event with this 1.12 (or today's) name; null for a name the game does not have. */
    public static net.minecraft.sounds.SoundEvent vanillaSound(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        if (name == null || !"minecraft".equals(name.getNamespace())) return null;
        ResourceLocation id = ResourceLocation.tryBuild("minecraft", name.getPath().toLowerCase(java.util.Locale.ROOT));
        return id == null ? null : org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.SOUND_EVENT, soundId(id));
    }

    /** 1.12 sound names (prefix) that 1.13 and later renamed, with their modern prefix; the first rule that gives an existing sound wins. */
    private static final String[][] SOUND_RENAMES = {
        {"block.cloth.", "block.wool."}, {"block.slime.", "block.slime_block."}, {"block.enderchest.", "block.ender_chest."},
        {"block.metal.pressplate.", "block.metal_pressure_plate."}, {"block.stone.pressplate.", "block.stone_pressure_plate."},
        {"block.wood.pressplate.", "block.wooden_pressure_plate."}, {"block.wood.button.", "block.wooden_button."},
        {"block.note.", "block.note_block."}, {"block.waterlily.", "block.lily_pad."},
        {"entity.armorstand.", "entity.armor_stand."}, {"entity.bobber.", "entity.fishing_bobber."},
        {"entity.enderdragon.fireball.epld", "entity.dragon_fireball.explode"}, {"entity.enderdragon.", "entity.ender_dragon."},
        {"entity.endermen.", "entity.enderman."}, {"entity.endereye.", "entity.ender_eye."}, {"entity.enderpearl.", "entity.ender_pearl."},
        {"entity.firework.", "entity.firework_rocket."}, {"entity.irongolem.", "entity.iron_golem."}, {"entity.itemframe.", "entity.item_frame."},
        {"entity.leashknot.", "entity.leash_knot."}, {"entity.lingeringpotion.", "entity.lingering_potion."},
        {"entity.magmacube.", "entity.magma_cube."},
        {"entity.small_magmacube.death", "entity.magma_cube.death_small"}, {"entity.small_magmacube.hurt", "entity.magma_cube.hurt_small"},
        {"entity.small_magmacube.squish", "entity.magma_cube.squish_small"},
        {"entity.small_slime.death", "entity.slime.death_small"}, {"entity.small_slime.hurt", "entity.slime.hurt_small"},
        {"entity.small_slime.jump", "entity.slime.jump_small"}, {"entity.small_slime.squish", "entity.slime.squish_small"},
        {"entity.snowman.", "entity.snow_golem."}, {"entity.zombie.attack.door_wood", "entity.zombie.attack_wooden_door"},
        {"entity.zombie.break.door_wood", "entity.zombie.break_wooden_door"}, {"entity.zombie_pig.", "entity.zombified_piglin."},
        {"entity.lightning.", "entity.lightning_bolt."}, {"entity.polar_bear.baby.ambient", "entity.polar_bear.ambient_baby"},
        {"entity.villager.trading", "entity.villager.trade"}, {"entity.evocation_illager.", "entity.evoker."},
        {"entity.illusion_illager.", "entity.illusioner."}, {"entity.vindication_illager.", "entity.vindicator."},
        {"entity.elderguardian.ambientland", "entity.elder_guardian.ambient_land"}, {"entity.elderguardian.", "entity.elder_guardian."},
        {"evocation.fangs.attack", "entity.evoker_fangs.attack"}, {"evocation.illager.cast.spell", "entity.evoker.cast_spell"},
        {"evocation.illager.death", "entity.evoker.death"}, {"evocation.illager.prepare.attack", "entity.evoker.prepare_attack"},
        {"evocation.illager.prepare.summon", "entity.evoker.prepare_summon"}, {"evocation.illager.prepare.wololo", "entity.evoker.prepare_wololo"},
        {"vindication.illager.", "entity.vindicator."}, {"entity.illager.cast", "entity.illusioner.cast"}, {"entity.illager.death", "entity.illusioner.death"},
        {"entity.illager.mirror", "entity.illusioner.mirror"},
        {"entity.illager.prepare", "entity.illusioner.prepare"}, {"item.armor.eqiip.elytra", "item.armor.equip_elytra"},
        {"music.nether", "music.nether.nether_wastes"}, {"record.", "music_disc."},
        {"e.parrot.im.enderdragon", "entity.parrot.imitate.ender_dragon"}, {"e.parrot.im.evocation.illager", "entity.parrot.imitate.evoker"},
        {"e.parrot.im.illusion.illager", "entity.parrot.imitate.illusioner"}, {"e.parrot.im.vindication.illager", "entity.parrot.imitate.vindicator"},
        {"e.parrot.im.magmacube", "entity.parrot.imitate.magma_cube"}, {"e.parrot.im.zombie.pigman", "entity.parrot.imitate.zombified_piglin"},
        {"e.parrot.im.", "entity.parrot.imitate."},
    };

    /** The modern sound a renamed 1.12 sound is (block.cloth.* became block.wool.*, block.slime.* block.slime_block.*), or null. */
    private static String renamedSound(String[] words) {
        java.util.List<String> candidates = new java.util.ArrayList<>(java.util.List.of(words[0]));
        for (int i = 1; i < words.length; i++) {
            java.util.List<String> next = new java.util.ArrayList<>();
            for (String c : candidates) {
                next.add(c + "." + words[i]);
                next.add(c + "_" + words[i]);
            }
            candidates = next;
        }
        for (String c : candidates) {
            for (String[] rule : SOUND_RENAMES) {
                if (!c.startsWith(rule[0])) continue;
                String id = rule[1] + c.substring(rule[0].length());
                if (BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.withDefaultNamespace(id))) return id;
            }
        }
        return null;
    }

    /** Tries "." and "_" between the remaining words until the result is a sound that exists. */
    private static String joinSound(String[] words, int index, String soFar) {
        if (index == words.length) {
            return BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.withDefaultNamespace(soFar)) ? soFar : null;
        }
        String r = joinSound(words, index + 1, soFar + "." + words[index]);
        return r != null ? r : joinSound(words, index + 1, soFar + "_" + words[index]);
    }

    /** Modern effect id = 1.12 potion name without its "effect." (its language key, and the name of the attribute modifiers it makes). */
    private static final java.util.Map<String, String> EFFECT_NAMES = new java.util.HashMap<>();

    static {
        for (String pair : ("speed=moveSpeed slowness=moveSlowdown haste=digSpeed mining_fatigue=digSlowDown strength=damageBoost instant_health=heal instant_damage=harm jump_boos"
                + "t=jump nausea=confusion regeneration=regeneration resistance=resistance fire_resistance=fireResistance water_breathing=waterBreathing invisibility=inv"
                + "isibility blindness=blindness night_vision=nightVision hunger=hunger weakness=weakness poison=poison wither=wither health_boost=healthBoost absorption"
                + "=absorption saturation=saturation glowing=glowing levitation=levitation luck=luck unluck=unluck").split(" ")) {
            EFFECT_NAMES.put(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
        }
    }

    /** The modern language key of a 1.12 vanilla potion name ("effect.moveSpeed"), or null. */
    public static String modernEffectKey(String legacyKey) {
        for (var e : EFFECT_NAMES.entrySet()) if (legacyKey.equals("effect." + e.getValue())) return "effect.minecraft." + e.getKey();
        return null;
    }

    public static legacyconnector.v1_12_2.net.minecraft.potion.Potion effect(String field) {
        String path = field.toLowerCase(java.util.Locale.ROOT), name = "effect." + EFFECT_NAMES.getOrDefault(path, path);
        var p = PLAIN_EFFECTS.contains(path) ? new VanillaPotion(name) : new SpecialPotion(name);
        p.setRegistryName("minecraft", path);
        Registries1122.POTIONS.registerVanilla(p);
        return p;
    }

    /** A native mod's effect as a 1.12.2 potion (registered once under its modern id), or null when no effect has that id. */
    public static synchronized legacyconnector.v1_12_2.net.minecraft.potion.Potion effectForModern(net.minecraft.resources.ResourceLocation id) {
        if (id == null || !BuiltInRegistries.MOB_EFFECT.containsKey(id)) return null;
        var key = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath());
        var known = Registries1122.POTIONS.find(key);
        if (known != null) return known;
        var p = new SpecialPotion(BuiltInRegistries.MOB_EFFECT.get(id).getDescriptionId());
        p.setRegistryName(id.getNamespace(), id.getPath());
        Registries1122.POTIONS.registerVanilla(p);
        return p;
    }

    public static legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment(String field) {
        var e = new VanillaEnchantment1122(field);
        e.setRegistryName("minecraft", field.toLowerCase(java.util.Locale.ROOT));
        Registries1122.ENCHANTMENTS.registerVanilla(e);
        return e;
    }

    /** The effects 1.12.2 made of its class {@code Potion} itself ({@code Potion.registerPotions}). */
    private static final java.util.Set<String> PLAIN_EFFECTS = java.util.Set.of("speed", "slowness", "haste", "mining_fatigue", "jump_boost", "nausea", "regeneration",
            "resistance", "fire_resistance", "water_breathing", "invisibility", "blindness", "night_vision", "hunger", "poison", "wither", "glowing", "levitation", "luck",
            "unluck");

    /** An effect of a class of its own in 1.12.2 (strength and weakness, healing, harm and saturation, health boost, absorption), a later one or a native mod's. */
    private static final class SpecialPotion extends VanillaPotion implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        SpecialPotion(String name) {
            super(name);
        }
    }

    /** A vanilla potion effect as a legacy object. */
    public static sealed class VanillaPotion extends legacyconnector.v1_12_2.net.minecraft.potion.Potion {
        /** 1.12.2's own values: the colour, the cell of the icon (-1 none), and the attribute change (its amount per level where the modifier says 0). */
        private record Own(int color, int icon, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute attribute, String id, double amount, int operation, double perLevel) {
            Own(int color, int icon) {
                this(color, icon, null, null, 0, 0, 0);
            }
        }

        private static Own own(String name) {
            return switch (name) {
                case "effect.moveSpeed" -> new Own(8171462, 0, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.MOVEMENT_SPEED, "91AEAA56-376B-4498-935B-2F7F68070635", 0.20000000298023224D, 2, 0);
                case "effect.moveSlowdown" -> new Own(5926017, 1, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.MOVEMENT_SPEED, "7107DE5E-7CE8-4030-940E-514C1F160890", -0.15000000596046448D, 2, 0);
                case "effect.digSpeed" -> new Own(14270531, 2, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ATTACK_SPEED, "AF8B6E3F-3328-4C0A-AA36-5BA2BB9DBEF3", 0.10000000149011612D, 2, 0);
                case "effect.digSlowDown" -> new Own(4866583, 3, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ATTACK_SPEED, "55FCED67-E92A-486E-9800-B47F202C4386", -0.10000000149011612D, 2, 0);
                case "effect.damageBoost" -> new Own(9643043, 4, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE, "648D7064-6A60-4F59-8ABE-C2C23A6DD7A9", 0, 0, 3);
                case "effect.heal", "effect.saturation" -> new Own(16262179, -1);
                case "effect.harm" -> new Own(4393481, -1);
                case "effect.jump" -> new Own(2293580, 10);
                case "effect.confusion" -> new Own(5578058, 11);
                case "effect.regeneration" -> new Own(13458603, 7);
                case "effect.resistance" -> new Own(10044730, 14);
                case "effect.fireResistance" -> new Own(14981690, 15);
                case "effect.waterBreathing" -> new Own(3035801, 16);
                case "effect.invisibility" -> new Own(8356754, 8);
                case "effect.blindness" -> new Own(2039587, 13);
                case "effect.nightVision" -> new Own(2039713, 12);
                case "effect.hunger" -> new Own(5797459, 9);
                case "effect.weakness" -> new Own(4738376, 5, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE, "22653B89-116E-49DC-9B6B-9971489B5BE5", 0, 0, -4);
                case "effect.poison" -> new Own(5149489, 6);
                case "effect.wither" -> new Own(3484199, 17);
                case "effect.healthBoost" -> new Own(16284963, 23, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH, "5D6F0BA2-1186-46AC-B896-C61C5CEE99CC", 4, 0, 0);
                case "effect.absorption" -> new Own(2445989, 18);
                case "effect.glowing" -> new Own(9740385, 20);
                case "effect.levitation" -> new Own(13565951, 19);
                case "effect.luck" -> new Own(3381504, 21, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.LUCK, "03C3C89D-7037-4B42-869F-B146BCB64D2E", 1, 0, 0);
                case "effect.unluck" -> new Own(12624973, 22, legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.LUCK, "CC5AF142-2BD2-4215-B636-2605AED11727", -1, 0, 0);
                default -> null; // a native mod's effect
            };
        }

        private final Own own;

        VanillaPotion(String name) {
            super(false, 0);
            setPotionName(name);
            own = own(name);
            if (own != null && own.attribute != null) registerPotionAttributeModifier(own.attribute, own.id, own.amount, own.operation);
        }

        @Override
        public int getStatusIconIndex() {
            return own == null ? super.getStatusIconIndex() : own.icon;
        }

        @Override
        public boolean hasStatusIcon() {
            return getStatusIconIndex() >= 0;
        }

        /** The game's own objects put their attribute changes on a living entity themselves; this list is for those who read it (tooltips). */
        @Override
        public double getAttributeModifierAmount(int amplifier, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier modifier) {
            return own != null && own.perLevel != 0 ? own.perLevel * (amplifier + 1) : super.getAttributeModifierAmount(amplifier, modifier);
        }

        @Override
        public boolean isReady(int duration, int amplifier) {
            if (own == null) return super.isReady(duration, amplifier);
            int every;
            switch (getName()) {
                case "effect.regeneration": every = 50 >> amplifier; break;
                case "effect.poison": every = 25 >> amplifier; break;
                case "effect.wither": every = 40 >> amplifier; break;
                case "effect.hunger": return true;
                default: return isInstant() && duration >= 1;
            }
            return every <= 0 || duration % every == 0;
        }

        @Override
        public int getLiquidColor() {
            if (own != null) return own.color;
            var modern = mcc$modern();
            return modern == null ? 0 : modern.value().getColor();
        }

        @Override
        public boolean isBadEffect() {
            var modern = mcc$modern();
            return modern != null && modern.value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL;
        }

        @Override
        public boolean isBeneficial() {
            if (getName().equals("effect.harm")) return true; // as 1.12.2 had it
            var modern = mcc$modern();
            return modern != null && modern.value().isBeneficial();
        }

        @Override
        public boolean isInstant() {
            var modern = mcc$modern();
            return modern != null && modern.value().isInstantenous();
        }
    }

    /**
     * Vanilla constants typed with a class only the synthesizer provides (Blocks.GRASS is a BlockGrass): an instance of that class,
     * made like the plain wrappers. Called by the synthesized static-field accessor on first read.
     */
    public static Object resolveStatic(String key, Class<?> accessor) {
        // the accessor classes of the other legacy versions share these keys
        if (!accessor.getName().startsWith("legacyconnector_synth.v1_12_2.")) return null;
        boolean blocks = key.startsWith("net.minecraft.init.Blocks.");
        boolean items = key.startsWith("net.minecraft.init.Items.");
        String field = key.substring(key.lastIndexOf('.') + 1);
        java.lang.reflect.Method getter = null;
        for (var m : Declared.methods(accessor)) if (m.getName().equals("sget$" + field)) getter = m;
        if (getter == null) return null;
        Class<?> type = getter.getReturnType();
        // the compiler's own array of an enum's constants, which mods' class patches read by its name
        if (field.equals("$VALUES") && type.isArray() && type.getComponentType().isEnum()) return type.getComponentType().getEnumConstants();
        if (field.equals("REGISTRY") && key.equals("net.minecraft.potion.PotionType.REGISTRY")) return Registries1122.view(Registries1122.POTION_TYPES, "empty");
        if (type == legacyconnector.v1_12_2.net.minecraft.potion.PotionType.class && key.startsWith("net.minecraft.init.PotionTypes.")) {
            return legacyconnector.v1_12_2.net.minecraft.potion.PotionType.mcc$vanilla(field.toLowerCase(java.util.Locale.ROOT));
        }
        if (type.getSuperclass() == Enum.class && type.getName().startsWith("legacyconnector_synth.v1_12_2.")) return enumConstant(type, field);
        if (accessor.getName().equals(type.getName() + "$$Missing") && !blocks && !items && type.getName().startsWith("legacyconnector_synth.v1_12_2.")
                && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
            // a constant of its own class (BiomeDictionary.Type.FOREST, ...): an instance per name keeps identity and equality working
            return enumConstant(type, field);
        }
        if (!blocks && !items && key.startsWith("net.minecraft.init.") && type.getName().startsWith("legacyconnector_synth.v1_12_2.")
                && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
            // Biomes.PLAINS, PotionTypes.WATER, ...: a distinct inert object per name
            return enumConstant(type, field);
        }
        if (!blocks && !items) {
            // a state property of a vanilla block class (BlockFarmland.MOISTURE): mods read these from the states of their own blocks
            String name = field.toLowerCase(java.util.Locale.ROOT);
            if (key.startsWith("net.minecraft.block.")) {
                if (type == legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.class) {
                    return legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.create(name, 0, 15);
                }
                if (type == legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool.class) {
                    return legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool.create(name);
                }
                if (type == legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyDirection.class) {
                    return legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyDirection.create(name);
                }
            }
            return null;
        }
        Object o = instantiate(type);
        String legacy = legacyPath(field); // POTIONITEM is minecraft:potion
        if (o instanceof Block b) {
            b.setRegistryName("minecraft", legacy);
            ResourceLocation id = find(BuiltInRegistries.BLOCK, BLOCK_NAMES.getOrDefault(field, legacy));
            if (id != null) {
                var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, id);
                b.mcc$modern = modern;
                synchronized (Vanilla1122.class) {
                    BLOCK_REVERSE.putIfAbsent(modern, b);
                }
            }
            Registries1122.BLOCKS.registerVanilla(b);
        } else if (o instanceof Item i) {
            i.setRegistryName("minecraft", legacy);
            ResourceLocation id = find(BuiltInRegistries.ITEM, ITEM_NAMES.getOrDefault(field, legacy));
            if (id != null) {
                var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id);
                i.mcc$modern = modern;
                i.mcc$vanillaModern = modern;
                synchronized (Vanilla1122.class) {
                    ITEM_REVERSE.putIfAbsent(modern, i);
                }
            }
            Registries1122.ITEMS.registerVanilla(i);
        }
        return o;
    }

    private static final Map<Class<?>, Map<String, Object>> ENUM_CONSTANTS = new HashMap<>();
    private static Map<String, java.util.List<String>> enumFieldNames;

    /** All constants of a synthesized enum: the static fields of its own type that the legacy field list names. */
    @SuppressWarnings("unchecked")
    public static synchronized <T> T[] enumValues(Class<T> type) {
        if (enumFieldNames == null) {
            enumFieldNames = new HashMap<>();
            for (ClassLoader loader : new ClassLoader[] {Vanilla1122.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
                if (loader == null) continue;
                try (var in = loader.getResourceAsStream("legacyconnector/legacy/1.12.2/fields.txt")) {
                    if (in == null) continue;
                    var reader = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String[] p = line.split(" ");
                        if (p.length >= 4 && p[3].equals("L" + p[1] + ";")) {
                            var names = enumFieldNames.computeIfAbsent(p[1], k -> new java.util.ArrayList<>());
                            if (!names.contains(p[2])) names.add(p[2]);
                        }
                    }
                    break;
                } catch (java.io.IOException e) {
                    // no constants known
                }
            }
        }
        String internal = type.getName().replace("legacyconnector_synth.v1_12_2.", "").replace('.', '/');
        var names = SynthMethods1122.enumOrder(internal.replace('/', '.'));
        if (names == null) names = enumFieldNames.get(internal);
        if (names == null) return (T[]) java.lang.reflect.Array.newInstance(type, 0);
        T[] out = (T[]) java.lang.reflect.Array.newInstance(type, names.size());
        for (int i = 0; i < out.length; i++) out[i] = (T) enumConstant(type, names.get(i));
        return out;
    }


    /** A constant of a synthesized enum (BlockPlanks.EnumType.ACACIA): created without a constructor, named and numbered in first-use order. */
    private static final String[] POTION_TYPE_NAMES = {"EMPTY", "WATER", "MUNDANE", "THICK", "AWKWARD", "NIGHT_VISION", "LONG_NIGHT_VISION", "INVISIBILITY",
            "LONG_INVISIBILITY", "LEAPING", "LONG_LEAPING", "STRONG_LEAPING", "FIRE_RESISTANCE", "LONG_FIRE_RESISTANCE", "SWIFTNESS", "LONG_SWIFTNESS",
            "STRONG_SWIFTNESS", "SLOWNESS", "LONG_SLOWNESS", "WATER_BREATHING", "LONG_WATER_BREATHING", "HEALING", "STRONG_HEALING", "HARMING",
            "STRONG_HARMING", "POISON", "LONG_POISON", "STRONG_POISON", "REGENERATION", "LONG_REGENERATION", "STRONG_REGENERATION", "STRENGTH",
            "LONG_STRENGTH", "STRONG_STRENGTH", "WEAKNESS", "LONG_WEAKNESS", "LUCK"};

    /** Whether 1.12.2 itself had a potion type of that name. */
    public static boolean isPotionType(String path) {
        for (String name : POTION_TYPE_NAMES) if (name.equalsIgnoreCase(path)) return true;
        return false;
    }

    /**
     * The vanilla potion types as entries of PotionType.REGISTRY (mods look them up by name, e.g. EnderIO's recipes). They are the same objects
     * {@code PotionTypes.NIGHT_VISION} reads give.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerPotionTypes(Class<?> type) {
        if (type == null) return;
        for (String name : POTION_TYPE_NAMES) {
            Object o = type == legacyconnector.v1_12_2.net.minecraft.potion.PotionType.class
                    ? legacyconnector.v1_12_2.net.minecraft.potion.PotionType.mcc$vanilla(name.toLowerCase(java.util.Locale.ROOT)) : enumConstant(type, name);
            if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl impl) {
                if (impl.getRegistryName() == null) impl.setRegistryName("minecraft", name.toLowerCase(java.util.Locale.ROOT));
                ((Registries1122.Reg) Registries1122.POTION_TYPES).registerVanilla(impl);
            }
        }
    }

    /** 1.12 vanilla items whose metadata selects a different modern item (wool:14 is red_wool, dye:4 lapis_lazuli). */
    private static final String[] VARIANT_ITEMS = {"wool", "stained_glass", "stained_glass_pane", "stained_hardened_clay", "carpet", "concrete",
            "concrete_powder", "dye", "stone", "dirt", "planks", "sapling", "sand", "log", "log2", "leaves", "leaves2", "sponge", "sandstone",
            "red_sandstone", "red_flower", "double_plant", "tallgrass", "stone_slab", "stone_slab2", "wooden_slab", "stonebrick", "quartz_block",
            "prismarine", "coal", "golden_apple", "fish", "cooked_fish", "skull", "banner", "bed", "monster_egg", "cobblestone_wall", "anvil",
            "red_mushroom_block", "brown_mushroom_block", "shulker_box", "glazed_terracotta"};
    private static Map<net.minecraft.world.item.Item, Object[]> variantReverse;
    private static final java.util.Set<String> VARIANT_NAMES = java.util.Set.of(VARIANT_ITEMS);

    /** The modern item of a vanilla legacy item and metadata (the 1.13 flattening, through the game's own data fixers). */
    public static net.minecraft.world.item.Item modernVariant(Item item, int meta) {
        net.minecraft.world.item.Item base = item.mcc$vanillaModern;
        if (meta < 0 || meta == 32767 || base.components().has(net.minecraft.core.component.DataComponents.MAX_DAMAGE)) return base;
        var name = item.getRegistryName();
        if (name == null || !"minecraft".equals(name.getNamespace())) return base;
        // metadata 0 is the base item only where the base is that subtype: the dye's base is bone meal (15) and 0 is the ink sac, so dyeBlack
        // (dye:0) was bone meal (#695); the variant items ask the flattening for 0 too
        if (meta == 0 && !VARIANT_NAMES.contains(name.getPath())) return base;
        // the stand-in of an item of today that has taken the name of another one: today's stone slab is not 1.12.2's (the smooth stone slab)
        if (meta == 0 && BuiltInRegistries.ITEM.getKey(base).toString().equals(name.toString())) return base;
        var flat = org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.item(name.getPath(), meta);
        return flat == net.minecraft.world.item.Items.AIR ? base : flat;
    }

    /** {legacy item, meta} of the modern items that {@link ItemBridge1122#bindVariants} bound. */
    private static final Map<net.minecraft.world.item.Item, Object[]> BOUND_VARIANTS = new IdentityHashMap<>();

    /** The modern item reads as this legacy item with the metadata (the first one bound counts). */
    static synchronized void aliasVariant(Item legacy, int meta, net.minecraft.world.item.Item modern) {
        BOUND_VARIANTS.putIfAbsent(modern, new Object[] {legacy, meta});
    }

    /** {legacy item, meta} of a modern item that is a metadata variant of a 1.12 vanilla item or of a bound one, or null. */
    public static Object[] legacyVariant(net.minecraft.world.item.Item modern) {
        ensureLoaded(); // before the lock, see there
        return legacyVariantLocked(modern);
    }

    private static synchronized Object[] legacyVariantLocked(net.minecraft.world.item.Item modern) {
        Object[] bound = BOUND_VARIANTS.get(modern);
        if (bound != null) return bound;
        if (variantReverse == null) {
            variantReverse = org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.reverseItems(java.util.List.of(VARIANT_ITEMS));
        }
        Object[] v = variantReverse.get(modern);
        if (v == null) return null;
        ensureLoaded();
        Item legacy = Registries1122.ITEMS.getValue(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", (String) v[0]));
        return legacy == null ? null : new Object[] {legacy, v[1]};
    }

    /** Static methods of synthesized vanilla classes answered from the legacy registries. */
    public static void registerStaticMethods() {
        // PotionType.getPotionTypeForName("minecraft:night_vision" or "night_vision"): EnderIO's recipe files
        org.kylebeep.legacyconnector.core.synth.Synth.addStaticMethod("net.minecraft.potion.PotionType.getPotionTypeForName", args -> {
            if (!(args[0] instanceof String name)) return null;
            ensureLoaded();
            return Registries1122.POTION_TYPES.getValue(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
        });
    }

    static synchronized Object enumConstant(Class<?> type, String name) {
        Map<String, Object> constants = ENUM_CONSTANTS.computeIfAbsent(type, k -> new java.util.LinkedHashMap<>());
        Object existing = constants.get(name);
        if (existing != null) return existing;
        try {
            // the class's own constant when the synthesizer generated one (BlockPlanks.EnumType.OAK read directly), so identity holds
            Field own = type.getDeclaredField(name);
            if (java.lang.reflect.Modifier.isStatic(own.getModifiers()) && own.getType() == type) {
                own.setAccessible(true);
                Object v = own.get(null);
                if (v != null) {
                    constants.put(name, v);
                    return v;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // not declared: made below
        }
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
            Object constant = unsafe.allocateInstance(type);
            if (Enum.class.isAssignableFrom(type)) {
                unsafe.putObject(constant, unsafe.objectFieldOffset(Enum.class.getDeclaredField("name")), name);
                unsafe.putInt(constant, unsafe.objectFieldOffset(Enum.class.getDeclaredField("ordinal")), constants.size());
            }
            constants.put(name, constant);
            return constant;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static final Map<Class<?>, Class<?>> CONCRETE = new HashMap<>();

    /** A concrete subclass of an abstract synthesized class (Blocks.LEAVES is a BlockLeaves, which is abstract), defined next to it. */
    private static synchronized Class<?> concreteSubclass(Class<?> parent) {
        Class<?> existing = CONCRETE.get(parent);
        if (existing != null) return existing;
        try {
            java.lang.reflect.Constructor<?>[] ctors = Declared.constructors(parent);
            java.lang.reflect.Constructor<?> smallest = null;
            for (var c : ctors) {
                if (!java.lang.reflect.Modifier.isPrivate(c.getModifiers()) && (smallest == null || c.getParameterCount() < smallest.getParameterCount())) smallest = c;
            }
            if (smallest == null) return null;
            String name = parent.getName().replace('.', '/') + "$Concrete";
            String superName = parent.getName().replace('.', '/');
            org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES | org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
            cw.visit(org.objectweb.asm.Opcodes.V21, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_SUPER, name, null, superName, null);
            var mv = cw.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            mv.visitCode();
            mv.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
            for (Class<?> p : smallest.getParameterTypes()) {
                if (p == boolean.class || p == int.class || p == short.class || p == byte.class || p == char.class) mv.visitInsn(org.objectweb.asm.Opcodes.ICONST_0);
                else if (p == long.class) mv.visitInsn(org.objectweb.asm.Opcodes.LCONST_0);
                else if (p == float.class) mv.visitInsn(org.objectweb.asm.Opcodes.FCONST_0);
                else if (p == double.class) mv.visitInsn(org.objectweb.asm.Opcodes.DCONST_0);
                else mv.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
            }
            mv.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, superName, "<init>", org.objectweb.asm.Type.getConstructorDescriptor(smallest), false);
            mv.visitInsn(org.objectweb.asm.Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
            // abstract methods of the class chain answer defaults: real shim classes call theirs from the constructor (BlockSlab.isDouble)
            for (java.lang.reflect.Method m : abstractClassMethods(parent)) {
                var am = cw.visitMethod(m.getModifiers() & (org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PROTECTED),
                        m.getName(), org.objectweb.asm.Type.getMethodDescriptor(m), null, null);
                am.visitCode();
                org.objectweb.asm.Type r = org.objectweb.asm.Type.getReturnType(m);
                switch (r.getSort()) {
                    case org.objectweb.asm.Type.VOID -> am.visitInsn(org.objectweb.asm.Opcodes.RETURN);
                    case org.objectweb.asm.Type.LONG -> { am.visitInsn(org.objectweb.asm.Opcodes.LCONST_0); am.visitInsn(org.objectweb.asm.Opcodes.LRETURN); }
                    case org.objectweb.asm.Type.FLOAT -> { am.visitInsn(org.objectweb.asm.Opcodes.FCONST_0); am.visitInsn(org.objectweb.asm.Opcodes.FRETURN); }
                    case org.objectweb.asm.Type.DOUBLE -> { am.visitInsn(org.objectweb.asm.Opcodes.DCONST_0); am.visitInsn(org.objectweb.asm.Opcodes.DRETURN); }
                    case org.objectweb.asm.Type.OBJECT, org.objectweb.asm.Type.ARRAY -> { am.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL); am.visitInsn(org.objectweb.asm.Opcodes.ARETURN); }
                    default -> { am.visitInsn(org.objectweb.asm.Opcodes.ICONST_0); am.visitInsn(org.objectweb.asm.Opcodes.IRETURN); }
                }
                am.visitMaxs(0, 0);
                am.visitEnd();
            }
            cw.visitEnd();
            Class<?> defined = java.lang.invoke.MethodHandles.privateLookupIn(parent, java.lang.invoke.MethodHandles.lookup()).defineClass(cw.toByteArray());
            CONCRETE.put(parent, defined);
            return defined;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The public or protected abstract methods declared by {@code type} and its superclasses that no class below implements. */
    private static java.util.List<java.lang.reflect.Method> abstractClassMethods(Class<?> type) {
        java.util.Set<String> implemented = new java.util.HashSet<>();
        java.util.List<java.lang.reflect.Method> out = new java.util.ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (var m : Declared.methods(c)) {
                int mod = m.getModifiers();
                if (java.lang.reflect.Modifier.isStatic(mod) || m.isSynthetic()) continue;
                String key = m.getName() + org.objectweb.asm.Type.getMethodDescriptor(m);
                if (!java.lang.reflect.Modifier.isAbstract(mod)) implemented.add(key);
                else if ((java.lang.reflect.Modifier.isPublic(mod) || java.lang.reflect.Modifier.isProtected(mod)) && implemented.add(key)) out.add(m);
            }
        }
        return out;
    }

    /** A new instance of a synthesized class: its smallest constructor with default arguments, or an uninitialized object. */
    private static Object instantiate(Class<?> type) {
        if (java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
            Class<?> concrete = concreteSubclass(type);
            if (concrete == null) return null;
            type = concrete;
        }
        var ctors = Declared.constructors(type);
        java.util.Arrays.sort(ctors, java.util.Comparator.comparingInt(java.lang.reflect.Constructor::getParameterCount));
        for (var c : ctors) {
            try {
                Class<?>[] p = c.getParameterTypes();
                Object[] args = new Object[p.length];
                for (int k = 0; k < p.length; k++) {
                    if (p[k] == boolean.class) args[k] = false;
                    else if (p[k] == float.class) args[k] = 0F;
                    else if (p[k] == double.class) args[k] = 0D;
                    else if (p[k] == long.class) args[k] = 0L;
                    else if (p[k].isPrimitive()) args[k] = (byte) 0;
                    else args[k] = null;
                }
                if (p.length > 0) {
                    for (int k = 0; k < p.length; k++) {
                        if (p[k] == int.class) args[k] = 0;
                        if (p[k] == short.class) args[k] = (short) 0;
                        if (p[k] == byte.class) args[k] = (byte) 0;
                        if (p[k] == char.class) args[k] = (char) 0;
                    }
                }
                c.setAccessible(true);
                return c.newInstance(args);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // try the next constructor
            }
        }
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            Object o = ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
            if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl<?> impl) impl.mcc$initDelegate();
            return o;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static final java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome> GAME_BIOMES = new java.util.concurrent.ConcurrentHashMap<>();

    /** A vanilla biome as a legacy object: its class and heights by its field, with its 1.12.2 climate. {@code DEFAULT} is the ocean itself. */
    public static legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome(String field) {
        if (field.equals("DEFAULT")) return biome("OCEAN");
        var known = GAME_BIOMES.get(field);
        if (known != null) return known;
        var b = legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$game(field);
        b.setRegistryName("minecraft", VanillaBiomeNames1122.registryPath(field));
        b.mcc$vanillaClimate(VanillaClimates1122.of(field));
        b.mcc$noteFlowers();
        GAME_BIOMES.put(field, b);
        Registries1122.BIOMES.registerVanilla(b);
        return b;
    }

    /** Whether a mod changed the flowers of one of the game's biomes. */
    static boolean flowersChanged() {
        for (var b : GAME_BIOMES.values()) if (b.mcc$flowersChanged()) return true;
        return false;
    }

    private static volatile boolean loaded;

    /**
     * Creates the generated Blocks/Items wrappers once (they register themselves by name). To be called before this class's or a registry's lock is
     * taken: each constant takes them, so whoever holds one and waits for another thread's initializer waits for good. Each class's last constant
     * is null while the initializer of that class is what calls, and the thread goes on with it.
     */
    public static void ensureLoaded() {
        if (loaded) return;
        try {
            // the blocks first: the items need them
            if (legacyconnector.v1_12_2.net.minecraft.init.Blocks.YELLOW_SHULKER_BOX == null) return;
            if (legacyconnector.v1_12_2.net.minecraft.init.Items.WRITTEN_BOOK == null) return;
        } catch (LinkageError e) {
            // the lookups simply find nothing
        }
        loaded = true;
    }

    /**
     * The vanilla enchantments and potions go into their registries before the first mod is made, as {@code Bootstrap.register} did: a mod that walks
     * {@code Enchantment.REGISTRY} or {@code Potion.REGISTRY} found only what others had asked for. Called outside the registries' locks, because the
     * constants register themselves while their holder class loads.
     */
    public static void loadEffectsAndEnchantments() {
        for (String holder : new String[] {"Enchantments", "MobEffects"}) {
            try {
                Class.forName("legacyconnector.v1_12_2.net.minecraft.init." + holder, true, Vanilla1122.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** A vanilla block by its 1.12 registry path (stone, grass, log...). */
    public static Block blockByName(String legacyPath) {
        String field = fieldOf(legacyPath);
        ResourceLocation modern = findByName(BuiltInRegistries.BLOCK, field, BLOCK_NAMES.getOrDefault(field, legacyPath));
        if (modern == null || org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, modern) == net.minecraft.world.level.block.Blocks.AIR && !legacyPath.equals("air")) {
            lacking("block", legacyPath);
            return null;
        }
        return block(field);
    }

    public static Item itemByName(String legacyPath) {
        var modern = modernOfName(legacyPath);
        if (modern == null || modern == net.minecraft.world.item.Items.AIR && !legacyPath.equals("air")) {
            lacking("item", legacyPath);
            return null;
        }
        return item(fieldOf(legacyPath));
    }

    /**
     * {@link #find} for a name looked up in a registry. Only a 1.12 vanilla name (a field of Blocks or Items) may take the modern
     * "oak_"/"white_" prefix: any other name must exist as it is. Otherwise {@code minecraft:button}, which 1.12 never had, answered as
     * oak_button, and OpenComputers' recipes took that stray item instead of the stone button that 1.12 found by its "tile.button" name.
     */
    private static ResourceLocation findByName(net.minecraft.core.Registry<?> registry, String field, String path) {
        if (legacyFields().contains(field)) return find(registry, path);
        ResourceLocation id = ResourceLocation.tryBuild("minecraft", path);
        return id != null && registry.containsKey(id) ? id : null;
    }

    private static volatile java.util.Set<String> legacyFields;

    /** The names of the static fields of the 1.12 Blocks and Items classes (read without initializing them). */
    private static java.util.Set<String> legacyFields() {
        var s = legacyFields;
        if (s != null) return s;
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String c : new String[] {"legacyconnector.v1_12_2.net.minecraft.init.Blocks", "legacyconnector.v1_12_2.net.minecraft.init.Items"}) {
            try {
                for (Field f : Declared.fields(Class.forName(c, false, Vanilla1122.class.getClassLoader()))) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) out.add(f.getName());
                }
            } catch (ClassNotFoundException | LinkageError e) {
                // no fields known: names are only found as they are
            }
        }
        return legacyFields = java.util.Set.copyOf(out);
    }

    public static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState airState() {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
    }

    public static synchronized Block legacyBlockOf(net.minecraft.world.level.block.Block modern) {
        return BLOCK_REVERSE.get(modern);
    }

    /** The legacy wrapper of a modern vanilla item, or null. */
    public static synchronized Item legacyOf(net.minecraft.world.item.Item modern) {
        return ITEM_REVERSE.get(modern);
    }

    /** A block that stands for one of the game and has no class of 1.12.2's own. */
    public interface StandIn extends org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {}

    /** Leaves 1.12.2 never had (cherry, mangrove, a modern mod's): shears and mowers take them as they took the old ones. */
    private static final class LaterLeaves extends VanillaBlock implements legacyconnector.v1_12_2.net.minecraftforge.common.IShearable {
        LaterLeaves(Material material) {
            super(material);
        }

        @Override
        public boolean isShearable(legacyconnector.v1_12_2.net.minecraft.item.ItemStack item, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return true;
        }

        @Override
        public java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_12_2.net.minecraft.item.ItemStack item,
                legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int fortune) {
            return java.util.List.of(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(this));
        }
    }

    /** One of {@link #PLAIN}: no property, every metadata is the one state, as 1.12.2's {@code Block} answers. */
    private static final class PlainBlock extends VanillaBlock implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Exactly {
        PlainBlock() {
            super(Material.ROCK);
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getStateFromMeta(int meta) {
            return getDefaultState();
        }
    }

    /** A vanilla block as a legacy object. */
    public static sealed class VanillaBlock extends Block implements StandIn permits LaterLeaves, PlainBlock {
        /**
         * The block's 1.12 metadata (facing, open, colour, age...), kept as is: this stand-in has none of the vanilla class's properties, so
         * without it getStateFromMeta answered the default state and a generator's open trapdoor, wall torch or east-facing ladder came out
         * as the block's default. The modern state is the 1.13 flattening of the block and this metadata.
         */
        public static final legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger META =
                legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.create("meta", 0, 15);

        VanillaBlock(Material material) {
            super(material);
        }

        /** A block 1.12.2 never had (seagrass, crimson roots, a modern mod's grass) gives way as the game says; its material here is a guess. */
        @Override
        public boolean isReplaceable(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            if (mcc$vanilla == null && mcc$modern instanceof net.minecraft.world.level.block.Block modern
                    && !(modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return modern.defaultBlockState().canBeReplaced();
            return super.isReplaceable(world, pos);
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this, META);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(META, meta & 15);
        }

        @Override
        public int getMetaFromState(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return state.getPropertyKeys().contains(META) ? state.getValue(META) : 0;
        }

        /**
         * The 1.12 class of this block (BlockTorch for minecraft:torch, named after the registry path), made once to read its properties: a
         * mod writing {@code TORCH.getDefaultState().withProperty(BlockTorch.FACING, EAST)} meant that class's metadata for the value. This stand-in
         * has only {@link #META}, so the property was dropped and every such torch faced the default way. Null when the shim has no such class
         * or the class does not carry the property.
         */
        private volatile Object prototype;

        private Block prototype() {
            Object p = prototype;
            if (p == null) {
                p = Boolean.FALSE;
                var id = getRegistryName();
                if (id != null && "minecraft".equals(id.getNamespace()) && id.getPath().endsWith("command_block")) {
                    // three blocks of one class, which takes its map colour: a chain runs on along each block's FACING
                    p = new legacyconnector.v1_12_2.net.minecraft.block.BlockCommandBlock(legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.BROWN);
                } else if (id != null && "minecraft".equals(id.getNamespace())) {
                    StringBuilder name = new StringBuilder("legacyconnector.v1_12_2.net.minecraft.block.Block");
                    for (String part : id.getPath().split("_")) {
                        if (!part.isEmpty()) name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                    try {
                        Class<?> c = Class.forName(name.toString(), true, VanillaBlock.class.getClassLoader());
                        if (Block.class.isAssignableFrom(c) && !java.lang.reflect.Modifier.isAbstract(c.getModifiers())) {
                            var ctor = Declared.constructor(c);
                            ctor.setAccessible(true);
                            p = ctor.newInstance();
                        }
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                        // no shim class of that name, or one that cannot be made without arguments: the property stays unknown
                    }
                }
                prototype = p;
            }
            return p instanceof Block b ? b : null;
        }

        /** {@code state.withProperty(property, value)} for a property of the block's 1.12 class, through that class's metadata; null if unknown. */
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState mcc$withClassProperty(
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty<?> property, Comparable<?> value) {
            Block proto = prototype();
            if (proto == null || !proto.getBlockState().getProperties().contains(property)) return null;
            try {
                @SuppressWarnings({"unchecked", "rawtypes"})
                var protoState = proto.getStateFromMeta(getMetaFromState(state)).withProperty((legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty) property, (Comparable) value);
                return getStateFromMeta(proto.getMetaFromState(protoState));
            } catch (RuntimeException e) {
                return null;
            }
        }

        /** {@code state.getValue(property)} for a property of the block's 1.12 class; null if unknown. */
        public Comparable<?> mcc$classValue(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty<?> property) {
            Block proto = prototype();
            if (proto == null || !proto.getBlockState().getProperties().contains(property)) return null;
            try {
                return proto.getStateFromMeta(getMetaFromState(state)).getValue(property);
            } catch (RuntimeException e) {
                return null;
            }
        }

        // Preserve the published wrapper and metadata state while answering the old vanilla ore API.
        private boolean legacyOre() {
            var id = getRegistryName();
            if (id == null || !"minecraft".equals(id.getNamespace())) return false;
            return switch (id.getPath()) {
                case "coal_ore", "iron_ore", "gold_ore", "diamond_ore", "lapis_ore", "emerald_ore", "quartz_ore", "nether_quartz_ore" -> true;
                default -> false;
            };
        }

        private boolean redstoneOre() {
            var id = getRegistryName();
            return id != null && "minecraft".equals(id.getNamespace())
                    && ("redstone_ore".equals(id.getPath()) || "lit_redstone_ore".equals(id.getPath()));
        }

        @Override public Item getItemDropped(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, java.util.Random random, int fortune) {
            if (redstoneOre()) return legacyconnector.v1_12_2.net.minecraft.init.Items.REDSTONE;
            return legacyOre() ? legacyconnector.v1_12_2.net.minecraft.block.BlockOre.mcc$oreItem(this) : super.getItemDropped(state, random, fortune);
        }
        @Override public int quantityDropped(java.util.Random random) {
            if (redstoneOre()) return 4 + random.nextInt(2);
            return legacyOre() ? legacyconnector.v1_12_2.net.minecraft.block.BlockOre.mcc$oreQuantity(this, random) : super.quantityDropped(random);
        }
        @Override public int quantityDroppedWithBonus(int fortune, java.util.Random random) {
            if (redstoneOre()) return quantityDropped(random) + random.nextInt(fortune + 1);
            if (legacyOre()) return legacyconnector.v1_12_2.net.minecraft.block.BlockOre.mcc$vanillaGemOre(this)
                    ? legacyconnector.v1_12_2.net.minecraft.block.BlockOre.mcc$gemOreQuantityWithBonus(this, fortune, random) : quantityDropped(random);
            return super.quantityDroppedWithBonus(fortune, random);
        }
        @Override public int damageDropped(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return legacyOre() && mcc$named(this, "lapis_ore") ? 4 : super.damageDropped(state);
        }
        @Override public int getExpDrop(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int fortune) {
            if (redstoneOre()) {
                java.util.Random random = world instanceof legacyconnector.v1_12_2.net.minecraft.world.World w ? w.rand : new java.util.Random();
                return 1 + random.nextInt(5);
            }
            if (legacyOre()) {
                java.util.Random random = world instanceof legacyconnector.v1_12_2.net.minecraft.world.World w ? w.rand : new java.util.Random();
                return legacyconnector.v1_12_2.net.minecraft.block.BlockOre.mcc$vanillaOreExp(this, random);
            }
            return super.getExpDrop(state, world, pos, fortune);
        }

        @Override protected legacyconnector.v1_12_2.net.minecraft.item.ItemStack getSilkTouchDrop(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            if (redstoneOre()) return new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_ORE);
            return super.getSilkTouchDrop(state);
        }

        /**
         * 1.12's vanilla blocks turned their own states (BlockStairs, BlockLog, BlockDoor... override withRotation / withMirror), which
         * structure pieces call for every block they place (StructureComponent.setBlockState). This stand-in has none of those classes
         * and answered the state unchanged, so every vanilla stair, log, door and ladder of a rotated piece kept the unrotated facing
         * (Immersive Engineering's engineer's house). The flattened modern state turns itself the way vanilla does, and maps back.
         */
        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState withRotation(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                legacyconnector.v1_12_2.net.minecraft.util.Rotation rot) {
            if (rot == null || rot.name().equals("NONE")) return state;
            return turnModern(state, m -> m.rotate(net.minecraft.world.level.block.Rotation.valueOf(rot.name())));
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState withMirror(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                legacyconnector.v1_12_2.net.minecraft.util.Mirror mirror) {
            if (mirror == null || mirror.name().equals("NONE")) return state;
            return turnModern(state, m -> m.mirror(net.minecraft.world.level.block.Mirror.valueOf(mirror.name())));
        }

        private static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState turnModern(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                java.util.function.UnaryOperator<net.minecraft.world.level.block.state.BlockState> turn) {
            try {
                var modern = StatesBridge1122.toModern(state);
                if (modern == null) return state;
                var turned = turn.apply(modern);
                if (turned == modern) return state;
                var back = StatesBridge1122.toLegacy(turned);
                return back != null ? back : state;
            } catch (RuntimeException | LinkageError e) {
                return state;
            }
        }

        /** The default state of the modern block this one stands for (vanilla states map to it), or null. */
        private net.minecraft.world.level.block.state.BlockState modernState() {
            return mcc$modern instanceof net.minecraft.world.level.block.Block b ? b.defaultBlockState() : null;
        }

        @Override
        public int getLightValue(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            var t = mcc$vanilla == null ? null : mcc$vanilla.integer(mcc$vmeta(state), "light");
            if (t != null) return t;
            var m = modernState();
            return m == null ? super.getLightValue(state) : m.getLightEmission();
        }

        /** A lever, button or other signal source: doors and the like close again only when the neighbour that changed says it can give power. */
        @Override
        public boolean canProvidePower(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            var m = modernState();
            return m != null && m.isSignalSource();
        }

        /**
         * 1.12: air, plants and fluids have no collision box (null), air is not collidable and a fluid only when the trace asks for liquids.
         * The wrapper answered the full cube for all of them, so a mod's own ray tracer (iChunUtil's EntityHelper.rayTraceBlocks, copied from
         * vanilla) took the air in front of a Portal Gun's projectile for a hit and the projectile never landed.
         */
        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            var m = modernState();
            if (m != null && m.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty()) return NULL_AABB;
            return super.getCollisionBoundingBox(state, world, pos);
        }

        @Override
        public boolean canCollideCheck(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, boolean hitIfLiquid) {
            var m = modernState();
            if (m == null) return super.canCollideCheck(state, hitIfLiquid);
            if (m.isAir()) return false;
            if (!m.getFluidState().isEmpty() && m.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return hitIfLiquid;
            return super.canCollideCheck(state, hitIfLiquid);
        }

        @Override
        public boolean isOpaqueCube(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            var t = mcc$vanilla == null ? null : mcc$vanilla.bool(mcc$vmeta(state), "opaque");
            if (t != null) return t;
            var m = modernState();
            return m == null ? super.isOpaqueCube(state)
                    : m.canOcclude() && m.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
        }

        /**
         * The light the vanilla block stops, in 1.12 terms (opaque cubes 255). The constructor's answer was 255 for every wrapper, air included
         * (the modern block is bound later): mod grass under a tree "was covered by an opaque block" and died as soon as it got dark.
         */
        @Override
        public int getLightOpacity(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            var t = mcc$vanilla == null ? null : mcc$vanilla.integer(mcc$vmeta(state), "opacity");
            if (t != null) return t;
            var m = modernState();
            if (m == null) return super.getLightOpacity(state);
            if (m.is(net.minecraft.world.level.block.Blocks.WATER) || m.is(net.minecraft.world.level.block.Blocks.ICE)) return 3;
            int block = m.getLightBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
            return block >= 15 ? 255 : block;
        }

        @Override
        public boolean isFullCube(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            var t = mcc$vanilla == null ? null : mcc$vanilla.bool(mcc$vmeta(state), "full");
            if (t != null) return t;
            var m = modernState();
            return m == null ? super.isFullCube(state) : m.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
        }

        @Override
        public float getExplosionResistance(legacyconnector.v1_12_2.net.minecraft.entity.Entity exploder) {
            if (mcc$vanilla != null && mcc$vanilla.get("resist") != null) return super.getExplosionResistance(exploder); // 1.12.2's resistance field
            return mcc$modern instanceof net.minecraft.world.level.block.Block b ? b.getExplosionResistance() : super.getExplosionResistance(exploder);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType getRenderType(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            var t = mcc$vanilla == null ? null : mcc$vanilla.constant(mcc$vmeta(state), "render", legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.class);
            if (t != null) return t;
            var m = modernState();
            if (m == null) return super.getRenderType(state);
            if (m.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.LIQUID;
            return switch (m.getRenderShape()) {
                case INVISIBLE -> legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.INVISIBLE;
                case ENTITYBLOCK_ANIMATED -> legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.ENTITYBLOCK_ANIMATED;
                default -> legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.MODEL;
            };
        }
    }

    /** A vanilla stairs block: mods check vanilla blocks with {@code instanceof BlockStairs} (EnderIO's painted stairs). */
    public static final class VanillaStairs extends legacyconnector.v1_12_2.net.minecraft.block.BlockStairs {
        VanillaStairs() {
            super(new VanillaBlock(Material.ROCK).getDefaultState());
        }
    }

    /** The items 1.12.2 made of its class {@code Item} itself ({@code Item.registerItems}), by the names of today. */
    private static final java.util.Set<String> PLAIN_ITEMS = java.util.Set.of("diamond", "iron_ingot", "gold_ingot", "stick", "bowl", "feather", "gunpowder", "wheat", "flint",
            "leather", "brick", "clay_ball", "paper", "slime_ball", "glowstone_dust", "bone", "sugar", "blaze_rod", "ghast_tear", "gold_nugget", "fermented_spider_eye",
            "blaze_powder", "magma_cream", "glistering_melon_slice", "emerald", "nether_brick", "quartz", "prismarine_shard", "prismarine_crystals", "rabbit_foot",
            "rabbit_hide", "iron_horse_armor", "golden_horse_armor", "diamond_horse_armor", "popped_chorus_fruit", "dragon_breath", "totem_of_undying", "shulker_shell",
            "iron_nugget");

    /** One of {@link #PLAIN_ITEMS}. */
    private static final class PlainItem extends VanillaItem implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Exactly {}

    /** A vanilla item as a legacy object. Save for {@link PlainItem} it was of a class of its own (coal, a clock) or is a later one. */
    public static sealed class VanillaItem extends Item implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass permits PlainItem {
    }

    /**
     * A vanilla spawn egg as 1.12's {@code ItemMonsterPlacer}. 1.12 stored the entity in the stack's {@code EntityTag}; the modern egg is one
     * item per entity, so {@code getNamedIdFrom} falls back to the item's own entity.
     */
    public static final class VanillaSpawnEgg extends legacyconnector.v1_12_2.net.minecraft.item.ItemMonsterPlacer {
        private final net.minecraft.world.item.SpawnEggItem egg;

        VanillaSpawnEgg(net.minecraft.world.item.SpawnEggItem egg) {
            this.egg = egg;
        }

        @Override
        public ResourceLocation mcc$namedEntity() {
            return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(egg.getType(new net.minecraft.world.item.ItemStack(egg)));
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial toolMaterial(net.minecraft.world.item.Tier tier) {
        if (tier == net.minecraft.world.item.Tiers.WOOD) return legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.WOOD;
        if (tier == net.minecraft.world.item.Tiers.STONE) return legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.STONE;
        if (tier == net.minecraft.world.item.Tiers.IRON) return legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.IRON;
        if (tier == net.minecraft.world.item.Tiers.GOLD) return legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.GOLD;
        return legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.DIAMOND; // diamond and netherite
    }

    /** Vanilla tools as the legacy tool classes, with their 1.12 material. */
    public static final class VanillaSword extends legacyconnector.v1_12_2.net.minecraft.item.ItemSword {
        VanillaSword(legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial m) {
            super(m);
        }
    }

    public static final class VanillaAxe extends legacyconnector.v1_12_2.net.minecraft.item.ItemAxe {
        VanillaAxe(legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial m) {
            super(m);
        }
    }

    public static final class VanillaPickaxe extends legacyconnector.v1_12_2.net.minecraft.item.ItemPickaxe {
        VanillaPickaxe(legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial m) {
            super(m);
        }
    }

    public static final class VanillaSpade extends legacyconnector.v1_12_2.net.minecraft.item.ItemSpade {
        VanillaSpade(legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial m) {
            super(m);
        }
    }

    public static final class VanillaHoe extends legacyconnector.v1_12_2.net.minecraft.item.ItemHoe {
        VanillaHoe(legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial m) {
            super(m);
        }
    }

    public static final class VanillaArmor extends legacyconnector.v1_12_2.net.minecraft.item.ItemArmor {
        private final net.minecraft.world.item.ArmorItem worn;

        VanillaArmor(legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial m, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot,
                net.minecraft.world.item.ArmorItem worn) {
            super(m, m == legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.LEATHER ? 0 : 1, slot);
            this.worn = worn;
        }

        public net.minecraft.world.item.ArmorItem mcc$worn() {
            return worn;
        }

        /** The modern item's own armour texture, or null when its material has none. */
        public String mcc$texture(boolean legs, boolean overlay) {
            var layers = worn.getMaterial().value().layers();
            int layer = overlay ? 1 : 0;
            return layer < layers.size() ? layers.get(layer).texture(legs).toString() : null;
        }
    }

    /** The foods 1.12.2's {@code Item.registerItems} made with {@code isWolfFood}. */
    private static boolean isWolfMeat(net.minecraft.resources.ResourceLocation name) {
        return name.getNamespace().equals("minecraft") && switch (name.getPath()) {
            case "porkchop", "cooked_porkchop", "beef", "cooked_beef", "chicken", "cooked_chicken", "rabbit", "cooked_rabbit", "mutton", "cooked_mutton", "rotten_flesh" -> true;
            default -> false;
        };
    }

    /** A vanilla food item as a legacy {@code ItemFood}. */
    public static final class VanillaFood extends legacyconnector.v1_12_2.net.minecraft.item.ItemFood {
        VanillaFood(int amount, float saturation, boolean wolfMeat) {
            super(amount, saturation, wolfMeat);
            // ItemFood's constructor files it under food; 1.12's registration then moved some (golden carrot: brewing, chorus fruit:
            // miscellaneous). Without a tab of its own the item answers the table's.
            setCreativeTab(null);
        }
    }

    /** Item registrations whose 1.12 constructors set the subtype flag, independent of modern flattening. */
    private static boolean hasVanillaItemSubtypes(String path) {
        return switch (path) {
            case "stone", "dirt", "planks", "sapling", "sand", "log", "log2", "leaves", "leaves2", "sponge",
                    "sandstone", "tallgrass", "wool", "yellow_flower", "red_flower", "stone_slab", "purpur_slab",
                    "monster_egg", "stonebrick", "wooden_slab", "cobblestone_wall", "quartz_block", "stained_hardened_clay",
                    "carpet", "double_plant", "stained_glass", "stained_glass_pane", "prismarine", "red_sandstone",
                    "stone_slab2", "concrete", "concrete_powder", "coal", "golden_apple", "fish", "cooked_fish", "dye",
                    "bed", "skull", "banner" -> true;
            default -> false;
        };
    }

    /** An edible vanilla block item (sweet berries, glow berries) as a legacy {@code ItemSeedFood}; it plants the way the modern item does. */
    public static final class VanillaSeedFood extends legacyconnector.v1_12_2.net.minecraft.item.ItemSeedFood {
        VanillaSeedFood(int amount, float saturation, Block plant) {
            super(amount, saturation, plant, null);
            setCreativeTab(null);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
                legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY,
                float hitZ) {
            var r = VanillaItemBlock.placeModern(player, world, pos, hand, facing, hitX, hitY, hitZ);
            return r != null ? r : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL;
        }

        /** Not a farmland crop: the modern block decides where it stands (berry bushes on dirt, glow berries under a block). */
        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType getPlantType(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Plains;
        }
    }

    /** A vanilla item of 1.12's {@code ItemBlockSpecial} (cake, sugar cane, repeater); it places the way the modern item does. */
    public static final class VanillaBlockPlacer extends legacyconnector.v1_12_2.net.minecraft.item.ItemBlockSpecial {
        VanillaBlockPlacer(Block block) {
            super(block);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
                legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY,
                float hitZ) {
            var r = VanillaItemBlock.placeModern(player, world, pos, hand, facing, hitX, hitY, hitZ);
            return r != null ? r : super.onItemUse(player, world, pos, hand, facing, hitX, hitY, hitZ);
        }
    }

    /** A vanilla block item as a legacy object. */
    public static final class VanillaItemBlock extends legacyconnector.v1_12_2.net.minecraft.item.ItemBlock {
        VanillaItemBlock(Block block) {
            super(block);
            var id = block.getRegistryName();
            if (id != null && "minecraft".equals(id.getNamespace()) && hasVanillaItemSubtypes(id.getPath())) {
                setHasSubtypes(true);
            }
        }

        /**
         * A vanilla block item used by legacy code (an arrow placing a torch where it hits, a mod's builder) places the way the modern item
         * does, which knows the vanilla block's placement states (wall torches, ladders, signs, slabs); the legacy wrapper block only has its
         * default state, so a torch stood upright on a wall. 1.12 placed against the face the code names, whatever the player looks at, so
         * the placement context puts that face first where the modern block asks for the looking direction.
         */
        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
                legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY,
                float hitZ) {
            var r = placeModern(player, world, pos, hand, facing, hitX, hitY, hitZ);
            return r != null ? r : super.onItemUse(player, world, pos, hand, facing, hitX, hitY, hitZ);
        }

        /** The held modern block item placed against the named face; null when there is no modern player, level or block item to place with. */
        public static legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult placeModern(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
                legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY,
                float hitZ) {
            var p = player == null ? null : player.mcc$player();
            var level = world == null ? null : world.mcc$level();
            if (p == null || level == null || pos == null) return null;
            var mh = hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND
                    : net.minecraft.world.InteractionHand.MAIN_HAND;
            var stack = p.getItemInHand(mh);
            if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem)) return null;
            var mp = pos.mcc$modern();
            var dir = facing == null ? net.minecraft.core.Direction.UP : facing.mcc$modern();
            // hit offsets inside the block (some callers pass the absolute hit vector)
            var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(mp.getX() + within(hitX, mp.getX()),
                    mp.getY() + within(hitY, mp.getY()), mp.getZ() + within(hitZ, mp.getZ())), dir, mp, false);
            var r = blockItem.place(new FacePlaceContext(level, p, mh, stack, hit));
            if (r.consumesAction()) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
            return r == net.minecraft.world.InteractionResult.FAIL ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL
                    : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        }

        private static double within(float hit, int block) {
            return hit >= 0.0F && hit <= 1.0F ? hit : Math.min(1.0, Math.max(0.0, hit - block));
        }
    }

    /** A placement against a named face: the direction into that face comes first among the "looking" directions the modern block asks. */
    static final class FacePlaceContext extends net.minecraft.world.item.context.BlockPlaceContext {
        FacePlaceContext(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                net.minecraft.world.item.ItemStack stack, net.minecraft.world.phys.BlockHitResult hit) {
            super(level, player, hand, stack, hit);
        }

        @Override
        public net.minecraft.core.Direction[] getNearestLookingDirections() {
            net.minecraft.core.Direction into = getClickedFace().getOpposite();
            net.minecraft.core.Direction[] looking = super.getNearestLookingDirections();
            net.minecraft.core.Direction[] out = new net.minecraft.core.Direction[looking.length];
            out[0] = into;
            int i = 1;
            for (var d : looking) if (d != into && i < out.length) out[i++] = d;
            return out;
        }
    }
}
