package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.core.tags.StartTags;

/**
 * Ore dictionary names <-> modern item tags. {@code ingotCopper} is {@code c:ingots/copper}, the NeoForge common
 * tag convention, so legacy recipes accept copper from vanilla and from modern mods, and legacy items become
 * usable in modern recipes that use the tag.
 */
public final class OreDictBridge {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/OreDictionary");
    private static final Map<String, String> PREFIXES = new LinkedHashMap<>();
    private static final Map<String, String> SPECIAL = new LinkedHashMap<>();
    /** The colours of the ore names, by dye metadata. */
    private static final String[] ORE_COLORS = {"Black", "Red", "Green", "Brown", "Blue", "Purple", "Cyan", "LightGray", "Gray", "Pink", "Lime", "Yellow",
            "LightBlue", "Magenta", "Orange", "White"};

    static {
        PREFIXES.put("ingot", "c:ingots/");
        PREFIXES.put("nugget", "c:nuggets/");
        PREFIXES.put("ore", "c:ores/");
        PREFIXES.put("dust", "c:dusts/");
        PREFIXES.put("gem", "c:gems/");
        PREFIXES.put("block", "c:storage_blocks/");
        PREFIXES.put("plate", "c:plates/");
        PREFIXES.put("gear", "c:gears/");
        PREFIXES.put("rod", "c:rods/");
        PREFIXES.put("dye", "c:dyes/");
        PREFIXES.put("crop", "c:crops/");
        PREFIXES.put("seed", "c:seeds/");
        PREFIXES.put("raw", "c:raw_materials/");
        SPECIAL.put("logWood", "minecraft:logs");
        SPECIAL.put("plankWood", "minecraft:planks");
        SPECIAL.put("slabWood", "minecraft:wooden_slabs");
        SPECIAL.put("stairWood", "minecraft:wooden_stairs");
        SPECIAL.put("stickWood", "c:rods/wooden");
        SPECIAL.put("treeSapling", "minecraft:saplings");
        SPECIAL.put("treeLeaves", "minecraft:leaves");
        SPECIAL.put("blockWool", "minecraft:wool");
        SPECIAL.put("stone", "c:stones");
        SPECIAL.put("cobblestone", "c:cobblestones");
        SPECIAL.put("sand", "c:sands");
        SPECIAL.put("sandstone", "c:sandstone/blocks");
        SPECIAL.put("blockGlass", "c:glass_blocks");
        SPECIAL.put("paneGlass", "c:glass_panes");
        SPECIAL.put("chestWood", "c:chests/wooden");
        SPECIAL.put("slimeball", "c:slime_balls");
        SPECIAL.put("enderpearl", "c:ender_pearls");
        SPECIAL.put("string", "c:strings");
        SPECIAL.put("gunpowder", "c:gunpowders");
        SPECIAL.put("leather", "c:leathers");
        SPECIAL.put("feather", "c:feathers");
        SPECIAL.put("bone", "c:bones");
        SPECIAL.put("egg", "c:eggs");
        SPECIAL.put("obsidian", "c:obsidians");
        SPECIAL.put("glowstone", "c:storage_blocks/glowstone");
        SPECIAL.put("record", "c:music_discs"); // 1.21 dropped minecraft:music_discs
        SPECIAL.put("craftingTableWood", "c:player_workstations/crafting_tables");
        // vanilla names the prefix rule cannot reach; from Retromod's forge-ore-dictionary.tsv (MIT), every tag checked in NeoForge 21.1 / vanilla 1.21.1
        SPECIAL.put("doorWood", "minecraft:wooden_doors");
        SPECIAL.put("fenceWood", "c:fences/wooden");
        SPECIAL.put("fenceGateWood", "c:fence_gates/wooden");
        SPECIAL.put("wool", "minecraft:wool");
        SPECIAL.put("ingotBrick", "c:bricks/normal");
        SPECIAL.put("ingotBrickNether", "c:bricks/nether");
        SPECIAL.put("sugarcane", "c:crops/sugar_cane");
        SPECIAL.put("blockCactus", "c:crops/cactus");
        SPECIAL.put("dye", "c:dyes");
        SPECIAL.put("netherStar", "c:nether_stars");
        SPECIAL.put("gravel", "c:gravels");
        SPECIAL.put("netherrack", "c:netherracks");
        SPECIAL.put("endstone", "c:end_stones");
        SPECIAL.put("workbench", "c:player_workstations/crafting_tables");
        SPECIAL.put("blockGlassColorless", "c:glass_blocks/colorless");
        SPECIAL.put("paneGlassColorless", "c:glass_panes/colorless");
        SPECIAL.put("chest", "c:chests");
        SPECIAL.put("chestEnder", "c:chests/ender");
        SPECIAL.put("chestTrapped", "c:chests/trapped");
        // stained glass is no storage block, which the prefix rule would make it
        for (String color : ORE_COLORS) SPECIAL.put("blockGlass" + color, "legacyconnector:oredict/block_glass_" + snake(color));
    }

    private OreDictBridge() {}

    /** Tag for an ore dictionary name; unknown conventions get a private {@code legacyconnector:oredict/...} tag. */
    /** Item ids the generated logWood tag adds for legacy blocks that say they are wood (RecipeBridge.generateTags), beyond the registrations. */
    public static java.util.Set<String> woodLogItems() {
        return BlockTagMirror.itemsOf(BlockTagMirror.woodBlocks());
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, ResourceLocation> TAG_FOR = new java.util.concurrent.ConcurrentHashMap<>();

    /** The tag of an ore name (a fixed answer: remembered, since recipes and lookups ask for the same names over and over). */
    public static ResourceLocation tagFor(String oreName) {
        ResourceLocation known = TAG_FOR.get(oreName);
        if (known != null) return known;
        ResourceLocation tag = computeTagFor(oreName);
        TAG_FOR.putIfAbsent(oreName, tag);
        return tag;
    }

    private static ResourceLocation computeTagFor(String oreName) {
        String special = SPECIAL.get(oreName);
        if (special != null) return ResourceLocation.parse(special);
        for (var e : PREFIXES.entrySet()) {
            String p = e.getKey();
            if (oreName.length() > p.length() && oreName.startsWith(p) && Character.isUpperCase(oreName.charAt(p.length()))) {
                return ResourceLocation.parse(e.getValue() + snake(oreName.substring(p.length())));
            }
        }
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "oredict/" + snake(oreName));
    }

    static String snake(String camel) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < camel.length(); i++) {
            char c = camel.charAt(i);
            if (Character.isUpperCase(c) && i > 0 && camel.charAt(i - 1) != '_') sb.append('_');
            sb.append(Character.toLowerCase(c));
        }
        return sb.toString().replaceAll("[^a-z0-9_./-]", "_");
    }

    private static volatile Map<String, String> tagNames = Map.of();
    private static volatile int tagNamesFor = -1;

    /**
     * The display name of an item tag made from an ore dictionary name, by its translation key ({@code tag.item.c.dusts.magnesium},
     * {@code tag.item.legacyconnector.oredict.trapdoor_wood}), or null. Recipe viewers (EMI) name a tag by that key and list every tag
     * without one as a warning; the ore dictionary had names only, so the name is made from the ore name: the material first for a
     * prefix name ({@code dustMagnesium}: "Magnesium Dust"), the words of the name otherwise ({@code trapdoorWood}: "Trapdoor Wood").
     * Asked only on a language miss, so tags another mod or NeoForge names keep that name.
     */
    public static String tagTranslation(String key) {
        if (key == null || !key.startsWith("tag.item.")) return null;
        String[] names;
        try {
            names = OreDictionary.getOreNames();
        } catch (RuntimeException e) {
            return null;  // the dictionary is being written
        }
        if (names.length != tagNamesFor) {
            Map<String, String> map = new java.util.HashMap<>();
            for (String name : names) {
                if (name == null || name.isEmpty()) continue;
                ResourceLocation tag;
                try {
                    tag = tagFor(name);
                } catch (RuntimeException e) {
                    continue;
                }
                map.putIfAbsent("tag.item." + tag.getNamespace() + "." + tag.getPath().replace('/', '.'), displayName(name));
            }
            tagNames = map;
            tagNamesFor = names.length;
        }
        String named = tagNames.get(key);
        return named != null ? named : derivedTagName(key.substring("tag.item.".length()));
    }

    /**
     * A tag the generated data pack writes by the ore dictionary's conventions although no mod of this pack registered that ore
     * name ({@code legacyconnector:oredict/dirt}, {@code c:glass_blocks/black}): named from the tag itself.
     */
    private static String derivedTagName(String id) {
        int dot = id.indexOf('.');
        if (dot <= 0) return null;
        String ns = id.substring(0, dot), path = id.substring(dot + 1).replace('.', '/');
        if (ns.equals("legacyconnector") && path.startsWith("oredict/") && path.length() > "oredict/".length()) {
            return words(path.substring("oredict/".length()));
        }
        if (!ns.equals("c")) return null;
        ResourceLocation tag = ResourceLocation.tryBuild(ns, path);
        String ore = tag == null ? null : oreNameFor(tag);
        return ore == null ? null : displayName(ore);
    }

    /** "Magnesium Dust" for {@code dustMagnesium}, "Trapdoor Wood" for {@code trapdoorWood}. */
    static String displayName(String oreName) {
        for (String p : PREFIXES.keySet()) {
            if (oreName.length() > p.length() && oreName.startsWith(p) && Character.isUpperCase(oreName.charAt(p.length()))) {
                return words(oreName.substring(p.length())) + " " + words(p);
            }
        }
        return words(oreName);
    }

    private static String words(String camel) {
        StringBuilder sb = new StringBuilder(camel.length() + 4);
        for (int i = 0; i < camel.length(); i++) {
            char c = camel.charAt(i);
            if (c == '_' || c == '-') {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') sb.append(' ');
                continue;
            }
            boolean start = sb.length() == 0 || sb.charAt(sb.length() - 1) == ' ';
            if (!start && Character.isUpperCase(c) && !Character.isUpperCase(camel.charAt(i - 1))) {
                sb.append(' ');
                start = true;
            }
            sb.append(start ? Character.toUpperCase(c) : c);
        }
        return sb.toString().trim();
    }

    /** Reverse of {@link #tagFor} for tags that follow a known convention. */
    private static final java.util.concurrent.ConcurrentHashMap<ResourceLocation, String> ORE_NAME_FOR = new java.util.concurrent.ConcurrentHashMap<>();

    public static String oreNameFor(ResourceLocation tag) {
        String known = ORE_NAME_FOR.get(tag);
        if (known == null) {
            String name = computeOreNameFor(tag);
            known = name == null ? "" : name;
            ORE_NAME_FOR.putIfAbsent(tag, known);
        }
        return known.isEmpty() ? null : known;
    }

    private static String computeOreNameFor(ResourceLocation tag) {
        for (var e : SPECIAL.entrySet()) if (e.getValue().equals(tag.toString())) return e.getKey();
        String s = tag.toString();
        for (var e : PREFIXES.entrySet()) {
            if (s.startsWith(e.getValue()) && s.length() > e.getValue().length()) {
                String rest = s.substring(e.getValue().length());
                if (rest.contains("/")) return null;
                StringBuilder sb = new StringBuilder(e.getKey());
                for (String part : rest.split("_")) if (!part.isEmpty()) sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                return sb.toString();
            }
        }
        return null;
    }

    public static void onRegister(String name, ItemStack stack) {
    }

    /**
     * Once tags are bound: the blocks of the game and of modern mods tagged as an ore ({@code c:ores/copper}) are registered under
     * the legacy ore names mods already use. {@code getOres} answered them all along, but a mod that keeps its own list from
     * {@code OreRegisterEvent} (and the names it replayed at init) never heard of them: IC2's scanner and miner passed by copper ore.
     */
    public static synchronized void publishModernOres() {
        if (org.kylebeep.legacyconnector.core.LegacyMods.ordered().stream()
                .noneMatch(m -> m.version.equals("1.7.10") || m.version.equals("1.6.4") || m.version.equals("1.5.2") || m.version.equals("1.4.7"))) return;
        int added = 0;
        for (String name : OreDictionary.getOreNames()) {
            if (!name.startsWith("ore") || name.length() < 4 || !Character.isUpperCase(name.charAt(3))) continue;
            try {
                added += publishModernOres(name);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Modern ores could not be registered as {}", name, e);
            }
        }
        if (added > 0) LOG.info("Registered {} modern ore block(s) in the legacy ore dictionary", added);
    }

    /** Registers the ore blocks of one name's tag; one a script took out of the name stays out. */
    static int publishModernOres(String name) {
        var tagged = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tagFor(name)));
        if (tagged.isEmpty()) return 0;
        int added = 0;
        for (var holder : tagged.get()) {
            // legacy mods register their own items themselves
            if (!(holder.value() instanceof net.minecraft.world.item.BlockItem)
                    || holder.value() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder || isolated(holder.value())) continue;
            ItemStack stack = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(holder.value()));
            if (stack == null || registered(name, stack) || OreDictionary.mcc$refuses(name, stack)) continue;
            OreDictionary.registerOre(name, stack);
            added++;
        }
        return added;
    }

    /** Item namespaces kept out of the legacy ore names ({@code legacyconnector/oredict-isolated-namespaces.txt}). */
    private static final Set<String> ISOLATED = loadIsolated();

    private static Set<String> loadIsolated() {
        Set<String> out = new java.util.HashSet<>();
        try (var in = OreDictBridge.class.getResourceAsStream("/legacyconnector/oredict-isolated-namespaces.txt")) {
            if (in == null) return Set.of();
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                line = line.strip();
                if (!line.isEmpty() && !line.startsWith("#")) out.add(line);
            }
        } catch (java.io.IOException e) {
            LOG.warn("The isolated ore dictionary namespaces could not be read", e);
        }
        return Set.copyOf(out);
    }

    /** The item namespaces of {@code legacyconnector/oredict-isolated-namespaces.txt} (mods whose materials are never shared with other mods'). */
    public static Set<String> isolatedNamespaces() {
        return ISOLATED;
    }

    /** Whether a modern item stays out of the legacy ore names whatever it is tagged with (its mod keeps its materials to itself). */
    public static boolean isolated(Item item) {
        return !ISOLATED.isEmpty() && ISOLATED.contains(BuiltInRegistries.ITEM.getKey(item).getNamespace());
    }

    private static boolean registered(String name, ItemStack stack) {
        for (ItemStack s : OreDictionary.mcc$registrations(name)) if (OreDictionary.itemMatches(s, stack, false)) return true;
        return false;
    }

    private record ModernItems(int generation, List<ItemStack> items) {}

    private static final java.util.concurrent.ConcurrentHashMap<String, ModernItems> MODERN_ITEMS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile int tagGeneration;

    /** How often the tags were bound again (see {@link #tagsChanged}). */
    public static int tagGeneration() {
        return tagGeneration;
    }

    private static int generation() {
        return tagGeneration + StartTags.changes();
    }

    /** Tags were (re)bound: what {@link #modernItemsCached} remembered is out of date. */
    public static void tagsChanged() {
        StartTags.end();
        tagGeneration++;
        MODERN_ITEMS.clear();
    }

    /**
     * {@link #modernItemsFor}, remembered per name until the tags are bound again (OreDictionary.getOres asks for every ore slot of every
     * recipe a legacy machine or crafting grid checks). The list is shared and unmodifiable; getOres copies it into its result.
     */
    public static List<ItemStack> modernItemsCached(String oreName) {
        if (oreName == null) return List.of();
        int generation = generation();
        ModernItems known = MODERN_ITEMS.get(oreName);
        if (known != null && known.generation() == generation) return known.items();
        List<ItemStack> items = List.copyOf(modernItemsFor(oreName));
        if (generation == generation()) MODERN_ITEMS.put(oreName, new ModernItems(generation, items));
        return items;
    }

    /** Modern items carrying the tag for {@code oreName}: the tag files' while old mods load ({@link StartTags}), the game's own once tags are bound. */
    public static List<ItemStack> modernItemsFor(String oreName) {
        List<ItemStack> out = new ArrayList<>();
        for (Item item : tagged(tagFor(oreName))) {
            ItemStack s = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
            if (s != null) out.add(s);
        }
        return out;
    }

    /** The items of a tag that legacy ore names may show. */
    public static List<Item> tagged(ResourceLocation tag) {
        List<Item> out = new ArrayList<>();
        var start = StartTags.items(tag);
        if (start != null) out.addAll(start);
        else BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tag)).ifPresent(set -> set.forEach(holder -> out.add(holder.value())));
        out.removeIf(OreDictBridge::isolated);
        return out;
    }

    /** The ore names of the tags of an item. */
    public static Set<String> taggedNames(net.minecraft.world.item.ItemStack modern) {
        Set<String> out = new LinkedHashSet<>();
        if (modern.isEmpty() || isolated(modern.getItem())) return out;
        // an old mod names its items itself
        if (StartTags.answering() && org.kylebeep.legacyconnector.core.CraftedItems.hosted(modern.getItem())) return out;
        var start = StartTags.tags(modern.getItem());
        (start != null ? start.stream() : modern.getTags().map(TagKey::location)).forEach(tag -> {
            String name = oreNameFor(tag);
            if (name != null) out.add(name);
        });
        return out;
    }

    public static Set<String> modernNamesFor(ItemStack stack) {
        return taggedNames(stack.mcc$modern());
    }

    /** Registers an item 1.7.10 did not have under an ore name. */
    private static void modern(String name, Item item) {
        try {
            ItemStack s = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
            if (s != null && s.getItem() != null) OreDictionary.registerOre(name, s);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("{} could not be registered as {}", item, name, e);
        }
    }

    /** The default vanilla entries Forge 1.7.10 registered itself, so legacy lookups during init see vanilla items. */
    public static void registerVanillaDefaults() {
        int w = OreDictionary.WILDCARD_VALUE;
        reg("logWood", new ItemStack(Blocks.log, 1, w), new ItemStack(Blocks.log2, 1, w));
        reg("plankWood", new ItemStack(Blocks.planks, 1, w));
        // logs newer than 1.7.10 (cherry, mangrove, stripped, wood): mods derive recipes from this list while they load, before tags are bound
        try {
            for (String tag : new String[] {"minecraft:logs", "minecraft:bamboo_blocks"}) {
                for (var item : org.kylebeep.legacyconnector.core.ModernCrafting.vanillaTagItems(tag)) {
                    ItemStack s = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
                    if (s != null && !registered("logWood", s)) OreDictionary.registerOre("logWood", s);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The modern logs could not be added to logWood", e);
        }
        reg("slabWood", new ItemStack(Blocks.wooden_slab, 1, w));
        reg("stairWood", new ItemStack(Blocks.oak_stairs), new ItemStack(Blocks.spruce_stairs), new ItemStack(Blocks.birch_stairs),
                new ItemStack(Blocks.jungle_stairs), new ItemStack(Blocks.acacia_stairs), new ItemStack(Blocks.dark_oak_stairs));
        reg("stickWood", new ItemStack(Items.stick));
        reg("treeSapling", new ItemStack(Blocks.sapling, 1, w));
        reg("treeLeaves", new ItemStack(Blocks.leaves, 1, w), new ItemStack(Blocks.leaves2, 1, w));
        reg("oreGold", new ItemStack(Blocks.gold_ore));
        reg("oreIron", new ItemStack(Blocks.iron_ore));
        reg("oreLapis", new ItemStack(Blocks.lapis_ore));
        reg("oreDiamond", new ItemStack(Blocks.diamond_ore));
        reg("oreRedstone", new ItemStack(Blocks.redstone_ore));
        reg("oreEmerald", new ItemStack(Blocks.emerald_ore));
        reg("oreQuartz", new ItemStack(Blocks.quartz_ore));
        reg("oreCoal", new ItemStack(Blocks.coal_ore));
        reg("ingotIron", new ItemStack(Items.iron_ingot));
        reg("ingotGold", new ItemStack(Items.gold_ingot));
        reg("gemDiamond", new ItemStack(Items.diamond));
        reg("gemEmerald", new ItemStack(Items.emerald));
        reg("gemQuartz", new ItemStack(Items.quartz));
        reg("gemLapis", new ItemStack(Items.dye, 1, 4));
        reg("dustRedstone", new ItemStack(Items.redstone));
        reg("dustGlowstone", new ItemStack(Items.glowstone_dust));
        reg("glowstone", new ItemStack(Blocks.glowstone));
        reg("cropWheat", new ItemStack(Items.wheat));
        reg("cropPotato", new ItemStack(Items.potato));
        reg("cropCarrot", new ItemStack(Items.carrot));
        reg("stone", new ItemStack(Blocks.stone));
        reg("cobblestone", new ItemStack(Blocks.cobblestone));
        reg("sandstone", new ItemStack(Blocks.sandstone, 1, w));
        reg("sand", new ItemStack(Blocks.sand, 1, w));
        reg("slimeball", new ItemStack(Items.slime_ball));
        reg("blockIron", new ItemStack(Blocks.iron_block));
        reg("blockGold", new ItemStack(Blocks.gold_block));
        reg("blockDiamond", new ItemStack(Blocks.diamond_block));
        reg("blockEmerald", new ItemStack(Blocks.emerald_block));
        reg("blockRedstone", new ItemStack(Blocks.redstone_block));
        // Copper is a vanilla metal now. Its tags bind long after mods look for ingotCopper while they load, and a mod that found none left its copper
        // recipes out (a pickaxe's copper cluster could not be smelted, #721); as 1.12.2's dictionary has it (VanillaOres).
        modern("oreCopper", net.minecraft.world.item.Items.COPPER_ORE);
        modern("oreCopper", net.minecraft.world.item.Items.DEEPSLATE_COPPER_ORE);
        if (org.kylebeep.legacyconnector.core.LegacyConfig.rawOresAsOres()) modern("oreCopper", net.minecraft.world.item.Items.RAW_COPPER);
        modern("ingotCopper", net.minecraft.world.item.Items.COPPER_INGOT);
        modern("blockCopper", net.minecraft.world.item.Items.COPPER_BLOCK);
        reg("blockLapis", new ItemStack(Blocks.lapis_block));
        reg("blockQuartz", new ItemStack(Blocks.quartz_block));
        reg("blockCoal", new ItemStack(Blocks.coal_block));
        reg("blockGlassColorless", new ItemStack(Blocks.glass));
        reg("blockGlass", new ItemStack(Blocks.glass), new ItemStack(Blocks.stained_glass, 1, w));
        reg("paneGlassColorless", new ItemStack(Blocks.glass_pane));
        reg("paneGlass", new ItemStack(Blocks.glass_pane), new ItemStack(Blocks.stained_glass_pane, 1, w));
        reg("ingotBrick", new ItemStack(Items.brick));
        reg("ingotBrickNether", new ItemStack(Items.netherbrick));
        reg("nuggetGold", new ItemStack(Items.gold_nugget));
        reg("dye", new ItemStack(Items.dye, 1, w));
        reg("record", new ItemStack(Items.record_13), new ItemStack(Items.record_cat), new ItemStack(Items.record_blocks), new ItemStack(Items.record_chirp),
                new ItemStack(Items.record_far), new ItemStack(Items.record_mall), new ItemStack(Items.record_mellohi), new ItemStack(Items.record_stal),
                new ItemStack(Items.record_strad), new ItemStack(Items.record_ward), new ItemStack(Items.record_11), new ItemStack(Items.record_wait));
        reg("chestWood", new ItemStack(Blocks.chest));
        for (int i = 0; i < 16; i++) {
            reg("dye" + ORE_COLORS[i], new ItemStack(Items.dye, 1, i));
            reg("blockGlass" + ORE_COLORS[i], new ItemStack(Blocks.stained_glass, 1, 15 - i));
            reg("paneGlass" + ORE_COLORS[i], new ItemStack(Blocks.stained_glass_pane, 1, 15 - i));
        }
    }

    private static void reg(String name, ItemStack... stacks) {
        for (ItemStack s : stacks) OreDictionary.registerOre(name, s);
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
