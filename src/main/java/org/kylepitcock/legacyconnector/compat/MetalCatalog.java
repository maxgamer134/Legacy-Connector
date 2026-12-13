package org.kylepitcock.legacyconnector.compat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The metals and gems the mods of a pack bring, for the bridges that turn them into another mod's materials (Tetra, Tinkers' Construct 1.7.10):
 * legacy ore dictionary names {@code ingotX}/{@code gemX} of every hosted mod, modern items named {@code x_ingot}, {@code ingot_x}, {@code x_gem},
 * {@code gem_x}, and (on request) every Tinkers' Construct 1.7.10 tool material with its own stats and colour. Each metal holds every mod's
 * item of that name (minecraft's own items left out), stats from its own tool tier (a 1.7.10 {@code ToolMaterial} repaired with it or named
 * after it, else the tier of a modern tool of that metal, else a copper-like or mid-gem default), and a colour from its texture.
 */
public final class MetalCatalog {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MetalCatalog");
    /**
     * Mods whose materials are never shared with other mods' (no common ore dictionary or tag material): their items get a material of
     * their own, keyed {@code <namespace>_<name>}. The list is legacyconnector/oredict-isolated-namespaces.txt, the one OreDictBridge
     * reads (its parsed set, {@code OreDictBridge.isolatedNamespaces()}); it holds Pastel, whose topaz must not become Middle-earth's or a {@code gemTopaz}.
     */
    public static final Set<String> OWN_MATERIALS = org.kylepitcock.legacyconnector.v1_7_10.bridge.OreDictBridge.isolatedNamespaces();

    /** Whether the item belongs to a mod whose materials stay its own ({@link #OWN_MATERIALS}). */
    public static boolean ownMaterial(Item item) {
        return OWN_MATERIALS.contains(BuiltInRegistries.ITEM.getKey(item).getNamespace());
    }

    private static final Pattern SUFFIX = Pattern.compile("^([a-z][a-z0-9]*(?:_[a-z0-9]+)*?)_(ingot|gem)$");
    private static final Pattern PREFIX = Pattern.compile("^(ingot|gem)_([a-z][a-z0-9]*(?:_[a-z0-9]+)*)$");
    private static final Pattern VALID = Pattern.compile("^[a-z][a-z0-9_]{1,31}$");

    private MetalCatalog() {}

    /** A tool tier: durability, mining speed, attack bonus, enchantability, harvest level name (wood, gold, stone, iron, diamond, netherite). */
    public record Stats(int uses, float speed, float damage, int enchantability, String level, String source) {
        /** 0 wood/gold, 1 stone, 2 iron, 3 diamond, 4 netherite (1.7.10's harvest levels). */
        public int harvestLevel() {
            return switch (level) {
                case "stone" -> 1;
                case "iron" -> 2;
                case "diamond" -> 3;
                case "netherite" -> 4;
                default -> 0;
            };
        }
    }

    public static final class Metal {
        public final String name;
        /** A gem (by its items' ore dictionary names when they say so): Tetra's gem category and gem stats. */
        public boolean gem;
        /** What the items are: "ingot", "gem", or "other" (wood, slime, paper: Tinkers' non-metal materials). */
        public String kind = "other";
        public final Set<Item> items = new LinkedHashSet<>();
        final List<Supplier<byte[]>> legacyIcons = new ArrayList<>();
        /** The legacy stacks (item, metadata) of the ore dictionary entries: their icons are the ingot's own texture. */
        final List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> legacyStacks = new ArrayList<>();
        public Stats stats;
        public Integer color;
        /** Traits the source mod gives the material (Tinkers: reinforced levels, stonebound (negative: jagged), ability name), by name. */
        public final Map<String, String> traits = new java.util.LinkedHashMap<>();

        Metal(String name, boolean gem) {
            this.name = name;
            this.gem = gem;
        }
    }

    /**
     * Every metal and gem found now (a fresh map, name -> metal, sorted). {@code tinkers}: include Tinkers' Construct 1.7.10's materials (they
     * come first and keep their own stats). Colours are filled in by {@link #color}.
     */
    public static Map<String, Metal> collect(boolean tinkers) {
        Map<String, Metal> found = new TreeMap<>();
        try {
            if (tinkers) fromTinkers(found);
            fromOreDictionary(found);
            fromRegistry(found);
            if (tinkers) fromTinkers1122(found);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not collect the pack's metals", e);
        }
        Map<String, Metal> out = new TreeMap<>();
        for (Metal m : found.values()) {
            m.items.removeIf(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("minecraft"));
            if (m.items.isEmpty()) continue;
            if (m.stats == null) m.stats = stats(m);
            m.kind = kind(m);
            if (!m.kind.equals("other")) m.gem = m.kind.equals("gem");
            out.put(m.name, m);
        }
        return out;
    }

    /** Lowest durability a material needs to be offered as a tool material (iron's 250 uses). */
    public static final int MIN_TOOL_USES = 250;

    /**
     * Whether the metal is worth a tool material of its own: an ingot or gem with real tool stats (a legacy tool material, a modern tier or
     * a Tinkers' material, not the defaults guessed for a plain ingot) of at least iron's durability. Plain crafting ingots (tin, lead,
     * signalum) and weak materials stay out of the material lists.
     */
    public static boolean toolWorthy(Metal m) {
        return m.stats != null && !m.kind.equals("other") && !m.stats.source().startsWith("default") && m.stats.uses() >= MIN_TOOL_USES;
    }

    /** "ingot" or "gem" by the items' ore dictionary names (else their ids), "other" when neither. */
    static String kind(Metal m) {
        boolean ingot = false, gem = false;
        for (Item item : m.items) {
            try {
                var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
                if (legacy != null && legacy.getItem() != null) {
                    for (int id : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreIDs(legacy)) {
                        String name = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreName(id);
                        ingot |= name.startsWith("ingot");
                        gem |= name.startsWith("gem");
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
                // not a legacy item
            }
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            ingot |= path.contains("ingot");
            gem |= path.contains("gem");
            // a mod's ingot without an ore dictionary name (ChromatiCraft's Chromastone ingot): its legacy name says what it is
            try {
                var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
                if (legacy != null && legacy.getItem() != null) {
                    String name = String.valueOf(legacy.getItem().getUnlocalizedName(legacy)).toLowerCase(Locale.ROOT);
                    ingot |= name.contains("ingot");
                    gem |= name.contains("gem");
                }
            } catch (RuntimeException | LinkageError ignored) {
                // no legacy name
            }
        }
        for (var stack : m.legacyStacks) {
            try {
                for (int id : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreIDs(stack)) {
                    String name = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreName(id);
                    ingot |= name.startsWith("ingot");
                    gem |= name.startsWith("gem");
                }
            } catch (RuntimeException | LinkageError ignored) {
                // next
            }
        }
        return ingot ? "ingot" : gem ? "gem" : "other";
    }

    /** Reads the colour again (after the client registered the legacy icons). */
    public static int recolor(Metal m, Map<String, Supplier<byte[]>> out) {
        m.color = null;
        return colorOf(m, out);
    }

    /** Fills in the colour of a metal once (generated pack files in {@code out} are searched first). */
    public static int colorOf(Metal m, Map<String, Supplier<byte[]>> out) {
        if (m.color == null) m.color = color(m, out);
        return m.color;
    }

    public static Metal metal(Map<String, Metal> found, String name, boolean gem) {
        if (!VALID.matcher(name).matches()) return null;
        Metal m = found.get(name);
        if (m == null) found.put(name, m = new Metal(name, gem));
        return m.gem == gem ? m : null;
    }

    /** Legacy ore dictionary names {@code ingotTin}, {@code gemRuby} of every hosted 1.7.10-era mod. */
    static void fromOreDictionary(Map<String, Metal> found) {
        String[] names;
        try {
            names = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreNames();
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        for (String ore : names) {
            boolean gem;
            String rest;
            if (ore.startsWith("ingot") && ore.length() > 5 && Character.isUpperCase(ore.charAt(5))) {
                gem = false;
                rest = ore.substring(5);
            } else if (ore.startsWith("gem") && ore.length() > 3 && Character.isUpperCase(ore.charAt(3))) {
                gem = true;
                rest = ore.substring(3);
            } else continue;
            Metal m = metal(found, snake(rest), gem);
            if (m == null) continue;
            try {
                for (var stack : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(ore)) {
                    if (stack == null || stack.getItem() == null) continue;
                    var single = stack.getItemDamage() == 32767 ? new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(stack.getItem(), 1, 0) : stack;
                    var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(single);
                    // an own-material mod's item that a tag bridge put under a shared name stays out of it
                    if (!modern.isEmpty() && ownMaterial(modern.getItem())) continue;
                    if (!modern.isEmpty()) m.items.add(modern.getItem());
                    legacyIcon(m, stack.getItem());
                    m.legacyStacks.add(single);
                }
            } catch (RuntimeException | LinkageError e) {
                // an entry that cannot be resolved is left out
            }
        }
    }

    /** The texture a 1.7.10 item names ({@code iconString} "domain:name" -> assets/domain/textures/items/name.png in its own jar). */
    static void legacyIcon(Metal m, legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        try {
            Object icon = field(item, "iconString");
            if (!(icon instanceof String s) || s.isEmpty()) return;
            int colon = s.indexOf(':');
            String path = "assets/" + (colon < 0 ? "minecraft" : s.substring(0, colon).toLowerCase(Locale.ROOT)) + "/textures/items/" + (colon < 0 ? s : s.substring(colon + 1)) + ".png";
            ClassLoader loader = item.getClass().getClassLoader();
            m.legacyIcons.add(() -> {
                try (InputStream in = loader == null ? null : loader.getResourceAsStream(path)) {
                    return in == null ? read(path, Map.of()) : in.readAllBytes();
                } catch (java.io.IOException e) {
                    return null;
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // no icon name
        }
    }

    /** Modern items (and legacy items of versions without an ore dictionary here) named {@code tin_ingot}, {@code ingot_tin}, {@code ruby_gem}. */
    static void fromRegistry(Map<String, Metal> found) {
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (id.getNamespace().equals("minecraft")) continue;
            String path = id.getPath();
            String name;
            boolean gem;
            Matcher s = SUFFIX.matcher(path);
            Matcher p = PREFIX.matcher(path);
            if (s.matches()) {
                name = s.group(1);
                gem = s.group(2).equals("gem");
            } else if (p.matches()) {
                name = p.group(2);
                gem = p.group(1).equals("gem");
            } else continue;
            if (name.startsWith("raw_") || name.contains("nugget") || name.contains("block") || name.contains("dust")) continue;
            if (OWN_MATERIALS.contains(id.getNamespace())) name = id.getNamespace() + "_" + name;
            Metal m = metal(found, name, gem);
            if (m != null) m.items.add(item);
        }
    }

    /**
     * Tinkers' Construct 1.7.10 tool materials (its own and every add-on's: ChromatiCraft's Chromastone, Thaumcraft's Thaumium...), read from
     * {@code TConstructRegistry.toolMaterials} with their Tinkers stats and colour; their items are the ones {@code PatternBuilder} turns into
     * parts of that material. They come first: an ingot of the same name only adds its items.
     */
    static void fromTinkers(Map<String, Metal> found) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class<?> registry = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
            Map<?, ?> tools = (Map<?, ?>) registry.getField("toolMaterials").get(null);
            Map<Integer, Set<Item>> items = tinkersItems(loader);
            int added = 0;
            for (Map.Entry<?, ?> e : tools.entrySet()) {
                Object tm = e.getValue();
                String name = snake(String.valueOf(field(tm, "materialName"))).replaceAll("[^a-z0-9_]", "");
                Set<Item> its = items.getOrDefault(((Number) e.getKey()).intValue(), Set.of());
                if (its.isEmpty()) continue;
                boolean gem = its.stream().anyMatch(i -> BuiltInRegistries.ITEM.getKey(i).getPath().contains("gem"));
                Metal m = metal(found, name, gem);
                if (m == null) continue;
                m.items.addAll(its);
                int harvest = intField(tm, "harvestLevel", 2);
                String level = harvest <= 0 ? "wood" : harvest == 1 ? "stone" : harvest == 2 ? "iron" : harvest == 3 ? "diamond" : "netherite";
                // Tinkers: mining speed in hundredths (iron 600), attack as the head's damage bonus (iron 2); no enchantability (a mid value)
                m.stats = new Stats(uses(intField(tm, "durability", 250), level), intField(tm, "miningspeed", 600) / 100.0F, intField(tm, "attack", 2), 12, level,
                        "Tinkers material " + field(tm, "materialName") + unbreakableNote(intField(tm, "durability", 250)));
                int color = intField(tm, "primaryColor", 0);
                if (color != 0) m.color = color & 0xFFFFFF;
                int reinforced = intField(tm, "reinforced", 0);
                if (reinforced > 0) m.traits.put("reinforced", String.valueOf(reinforced));
                try {
                    float stonebound = ((Number) field(tm, "stonebound")).floatValue();
                    if (stonebound != 0) m.traits.put("stonebound", String.valueOf(stonebound));
                } catch (RuntimeException | ReflectiveOperationException ignored) {
                    // no stonebound field
                }
                Object ability = field(tm, "ability");
                if (ability != null && !String.valueOf(ability).isBlank()) m.traits.put("ability", String.valueOf(ability));
                m.traits.put("source", String.valueOf(field(tm, "materialName")));
                added++;
            }
            LOG.info("Read {} Tinkers' Construct materials for Tetra", added);
        } catch (ClassNotFoundException ignored) {
            // Tinkers' Construct 1.7.10 is not installed
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read the Tinkers' Construct materials", e);
        }
    }

    /**
     * Tinkers' Construct 1.12.2 tool materials (its add-ons': TAIGA's, PlusTiC's...), read from the original {@code TinkerRegistry} with
     * their head stats and text colour. They give stats to the ingots and gems already found under the same name (TAIGA's
     * {@code tiberium_ingot}); a metal that has stats of its own (a 1.7.10 Tinkers material, a tool material) keeps them.
     */
    static void fromTinkers1122(Map<String, Metal> found) {
        String api = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.library.";
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class<?> registry = Class.forName(api + "TinkerRegistry", false, loader);
            Class<?> material = Class.forName(api + "materials.Material", false, loader);
            java.lang.reflect.Method stats = material.getMethod("getStats", String.class);
            java.lang.reflect.Method identifier = material.getMethod("getIdentifier");
            var entries = registry.getDeclaredField("materials");
            entries.setAccessible(true);
            int added = 0;
            // values may hold null aliases (see FoundryMaterials1122), so the map is read, not getAllMaterials()
            for (Object value : new LinkedHashSet<>(((Map<?, ?>) entries.get(null)).values())) {
                if (value == null) continue;
                Object head = stats.invoke(value, "head");
                if (head == null) continue;
                String name = snake(String.valueOf(identifier.invoke(value))).replaceAll("[^a-z0-9_]", "");
                Metal m = found.get(name);
                if (m == null || m.items.isEmpty() || m.stats != null) continue;
                int harvest = head.getClass().getField("harvestLevel").getInt(head);
                String level = harvest <= 0 ? "wood" : harvest == 1 ? "stone" : harvest == 2 ? "iron" : harvest == 3 ? "diamond" : "netherite";
                int durability = head.getClass().getField("durability").getInt(head);
                m.stats = new Stats(uses(durability, level), head.getClass().getField("miningspeed").getFloat(head),
                        head.getClass().getField("attack").getFloat(head), 12, level,
                        "Tinkers material " + identifier.invoke(value) + unbreakableNote(durability));
                try {
                    int color = material.getField("materialTextColor").getInt(value);
                    if ((color & 0xFFFFFF) != 0) m.color = color & 0xFFFFFF;
                } catch (ReflectiveOperationException ignored) {
                    // no text colour: the item texture's average
                }
                m.traits.put("source", String.valueOf(identifier.invoke(value)));
                added++;
            }
            if (added > 0) LOG.info("Read {} Tinkers' Construct 1.12.2 materials for Tetra", added);
        } catch (ClassNotFoundException ignored) {
            // Tinkers' Construct 1.12.2 is not installed
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read the Tinkers' Construct 1.12.2 materials", e);
        }
    }

    /** Tinkers material id -> the items PatternBuilder makes its parts from. */
    public static Map<Integer, Set<Item>> tinkersItems(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> builderClass = Class.forName("tconstruct.library.crafting.PatternBuilder", true, loader);
        Object builder = builderClass.getField("instance").get(null);
        List<?> keys = (List<?>) builderClass.getField("materials").get(builder);
        Map<?, ?> sets = (Map<?, ?>) builderClass.getField("materialSets").get(builder);
        Map<Integer, Set<Item>> out = new java.util.HashMap<>();
        for (Object key : keys) {
            Object set = sets.get(field(key, "key"));
            Object item = field(key, "item");
            if (set == null || !(item instanceof legacyconnector.v1_7_10.net.minecraft.item.Item legacy)) continue;
            // one ingot's worth (value 2): the material's own ingot, gem or plank, not its shards (1), rods or blocks
            if (intField(key, "value", 2) != 2) continue;
            int damage = intField(key, "damage", 0);
            var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(
                    new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacy, 1, damage == 32767 ? 0 : damage));
            if (modern.isEmpty()) continue;
            out.computeIfAbsent(intField(set, "materialID", -1), k -> new LinkedHashSet<>()).add(modern.getItem());
        }
        return out;
    }

    public static Object field(Object o, String name) throws ReflectiveOperationException {
        Class<?> c = o.getClass();
        while (c != null) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    public static int intField(Object o, String name, int fallback) {
        try {
            Object v = field(o, name);
            return v instanceof Number n ? n.intValue() : fallback;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------ stats

    static Stats stats(Metal m) {
        Stats legacy = legacyToolMaterial(m);
        if (legacy != null) return legacy;
        Stats modern = modernTier(m);
        if (modern != null) return modern;
        return m.gem ? new Stats(800, 7.0F, 2.0F, 12, "iron", "default gem") : new Stats(180, 5.0F, 1.0F, 13, "iron", "default metal");
    }

    /** A 1.7.10 {@code Item.ToolMaterial} repaired with one of the metal's items, or named after the metal ({@code TIN}, {@code MOD_TIN}). */
    static Stats legacyToolMaterial(Metal m) {
        legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial[] all;
        try {
            all = legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial.values();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        String letters = m.name.replace("_", "");
        legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial byName = null;
        for (var tm : all) {
            if (tm.ordinal() < 5) continue;
            try {
                var repair = tm.customCraftingMaterial;
                // a repair item with subtypes (Botania's mana resources: manasteel, terrasteel, elementium) names no metal by itself, since
                // a tool material holds only the item: those are matched by name (Alfheim's rune axe gave manasteel its stats)
                if (repair != null && !repair.getHasSubtypes()) {
                    var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(repair, 1, 0));
                    if (!modern.isEmpty() && m.items.contains(modern.getItem())) return legacy(tm, "legacy tool material " + tm.name());
                }
            } catch (RuntimeException | LinkageError ignored) {
                // a repair item that cannot be resolved does not match
            }
            String n = tm.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (byName == null && (n.equals(letters) || (n.endsWith(letters) && n.length() - letters.length() <= 16))) byName = tm;
        }
        return byName == null ? null : legacy(byName, "legacy tool material " + byName.name());
    }

    static Stats legacy(legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial tm, String source) {
        int h = tm.getHarvestLevel();
        String level = h <= 0 ? "wood" : h == 1 ? "stone" : h == 2 ? "iron" : h == 3 ? "diamond" : "netherite";
        return new Stats(uses(tm.getMaxUses(), level), tm.getEfficiencyOnProperMaterial(), tm.getDamageVsEntity(), tm.getEnchantability(), level,
                source + unbreakableNote(tm.getMaxUses()));
    }

    /** Marks a source whose own uses were "unbreakable" (Tetra gives such a material the Unbreaking trait). */
    static String unbreakableNote(int uses) {
        return uses > UNBREAKABLE_USES ? ", unbreakable" : "";
    }

    /** Above this, a material's uses mean "never wears out" (energy tools: Integer.MAX_VALUE), not a durability. */
    static final int UNBREAKABLE_USES = 100_000;

    /**
     * The uses a generated material (Tetra, Tinkers) gets: the material's own, or for a material marked unbreakable, which wears its energy
     * and not its durability in its own mod, twice the vanilla durability of its mining tier (netherite: 4062).
     */
    static int uses(int uses, String level) {
        if (uses <= UNBREAKABLE_USES) return uses;
        int tier = switch (level) {
            case "wood", "gold" -> 59;
            case "stone" -> 131;
            case "iron" -> 250;
            case "diamond" -> 1561;
            default -> 2031;
        };
        return tier * 2;
    }

    /** The tier of a modern tool made of the metal: {@code <metal>_pickaxe} first, then the other tools. */
    static Stats modernTier(Metal m) {
        List<String> paths = List.of(m.name + "_pickaxe", "pickaxe_" + m.name, m.name + "_sword", "sword_" + m.name, m.name + "_axe", m.name + "_shovel");
        for (String path : paths) {
            for (String ns : namespaces(m)) {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(ns, path));
                if (item instanceof TieredItem tiered) return modern(tiered.getTier(), "tier of " + ns + ":" + path);
            }
        }
        // any mod's tool of that name
        Set<String> wanted = new HashSet<>(paths);
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof TieredItem tiered && wanted.contains(BuiltInRegistries.ITEM.getKey(item).getPath())) {
                return modern(tiered.getTier(), "tier of " + BuiltInRegistries.ITEM.getKey(item));
            }
        }
        return null;
    }

    static Set<String> namespaces(Metal m) {
        Set<String> out = new LinkedHashSet<>();
        for (Item i : m.items) out.add(BuiltInRegistries.ITEM.getKey(i).getNamespace());
        return out;
    }

    static Stats modern(Tier tier, String source) {
        String tag = tier.getIncorrectBlocksForDrops().location().getPath();
        String level;
        if (tag.contains("wooden")) level = "wood";
        else if (tag.contains("gold")) level = "gold";
        else if (tag.contains("stone")) level = "stone";
        else if (tag.contains("iron")) level = "iron";
        else if (tag.contains("diamond")) level = "diamond";
        else if (tag.contains("netherite")) level = "netherite";
        else level = tier.getUses() >= 2000 ? "netherite" : tier.getUses() >= 1000 ? "diamond" : tier.getUses() >= 200 ? "iron" : "stone";
        return new Stats(uses(tier.getUses(), level), tier.getSpeed(), tier.getAttackDamageBonus(), tier.getEnchantmentValue(), level, source + unbreakableNote(tier.getUses()));
    }

    // ------------------------------------------------------------------ colour

    /**
     * Average colour of the opaque pixels of the ingot's texture: a legacy stack's own icon (per metadata, once the client registered the
     * icons), else layer0 of an item's model, else the texture a legacy item names; a grey from the name otherwise.
     */
    static int color(Metal m, Map<String, Supplier<byte[]>> out) {
        for (var stack : m.legacyStacks) {
            try {
                var icon = stack.getItem().getIconFromDamage(stack.getItemDamage());
                String name = icon == null ? null : icon.mcc$modernName();
                int colon = name == null ? -1 : name.indexOf(':');
                if (colon <= 0) continue;
                String ns = name.substring(0, colon), path = name.substring(colon + 1);
                byte[] png = read("assets/" + ns + "/textures/" + path + ".png", out);
                if (png == null) png = read("assets/" + ns.toLowerCase(Locale.ROOT) + "/textures/" + path + ".png", out);
                Integer avg = png == null ? null : average(png);
                if (avg != null) return avg;
            } catch (RuntimeException | LinkageError ignored) {
                // no icon yet (a dedicated server, or before the client registered icons)
            }
        }
        for (Item item : m.items) {
            try {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                String texture = layer0(id, out);
                if (texture == null) continue;
                ResourceLocation tex = ResourceLocation.parse(texture);
                byte[] png = read("assets/" + tex.getNamespace() + "/textures/" + tex.getPath() + ".png", out);
                if (png == null) continue;
                Integer avg = average(png);
                if (avg != null) return avg;
            } catch (RuntimeException | LinkageError ignored) {
                // next item
            }
        }
        for (Supplier<byte[]> icon : m.legacyIcons) {
            try {
                byte[] png = icon.get();
                Integer avg = png == null ? null : average(png);
                if (avg != null) return avg;
            } catch (RuntimeException | LinkageError ignored) {
                // next icon
            }
        }
        Integer named = byFileName(m);
        if (named != null) return named;
        int h = m.name.hashCode();
        int base = 0x90 + (h & 0x3F);
        return (base << 16) | ((base - ((h >> 6) & 0x1F)) << 8) | (base - ((h >> 11) & 0x2F));
    }

    /** Item texture files of every mod file, by normalised file name (lower case, letters and digits): built once, on either side. */
    private static volatile Map<String, List<Path>> textureIndex;

    private static Map<String, List<Path>> textureIndex() {
        Map<String, List<Path>> index = textureIndex;
        if (index != null) return index;
        synchronized (MetalCatalog.class) {
            if (textureIndex != null) return textureIndex;
            Map<String, List<Path>> out = new java.util.HashMap<>();
            for (var info : ModList.get().getModFiles()) {
                try {
                    Path assets = info.getFile().findResource("assets");
                    if (assets == null || !Files.isDirectory(assets)) continue;
                    try (var walk = Files.walk(assets, 8)) {
                        walk.filter(f -> {
                            String p = f.toString().replace('\\', '/');
                            return p.endsWith(".png") && (p.contains("/textures/items/") || p.contains("/textures/item/"));
                        }).forEach(f -> {
                            String file = f.getFileName().toString();
                            out.computeIfAbsent(normal(file.substring(0, file.length() - 4)), k -> new ArrayList<>()).add(f);
                        });
                    }
                } catch (RuntimeException | java.io.IOException ignored) {
                    // a mod file that cannot be listed
                }
            }
            textureIndex = out;
            return out;
        }
    }

    private static String normal(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /**
     * The ingot's or gem's texture found by its usual file names ({@code ingotTin.png}, {@code tin_ingot.png}, {@code gemRuby.png},
     * {@code ruby.png}), preferring the files of the metal's own items' namespaces: no icons needed, so it works on a dedicated server and
     * before the client registered the legacy icons.
     */
    private static Integer byFileName(Metal m) {
        String n = normal(m.name);
        String kind = m.gem ? "gem" : "ingot";
        List<String> keys = m.gem ? List.of(kind + n, n + kind, n) : List.of(kind + n, n + kind);
        Set<String> namespaces = new HashSet<>();
        for (Item i : m.items) namespaces.add(normal(BuiltInRegistries.ITEM.getKey(i).getNamespace()));
        Map<String, List<Path>> index = textureIndex();
        Path fallback = null;
        for (String key : keys) {
            for (Path p : index.getOrDefault(key, List.of())) {
                String path = p.toString().replace('\\', '/');
                int a = path.indexOf("assets/");
                String ns = a < 0 ? "" : path.substring(a + 7, Math.max(a + 7, path.indexOf('/', a + 7)));
                if (namespaces.contains(normal(ns))) {
                    Integer avg = averageOf(p);
                    if (avg != null) return avg;
                } else if (fallback == null) {
                    fallback = p;
                }
            }
        }
        return fallback == null ? null : averageOf(fallback);
    }

    private static Integer averageOf(Path p) {
        try {
            return average(Files.readAllBytes(p));
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    static String layer0(ResourceLocation id, Map<String, Supplier<byte[]>> out) {
        String model = id.getNamespace() + ":item/" + id.getPath();
        for (int depth = 0; depth < 4 && model != null; depth++) {
            ResourceLocation rl = ResourceLocation.parse(model);
            byte[] json = read("assets/" + rl.getNamespace() + "/models/" + rl.getPath() + ".json", out);
            if (json == null) return null;
            JsonObject o = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
            if (o.has("textures") && o.getAsJsonObject("textures").has("layer0")) return o.getAsJsonObject("textures").get("layer0").getAsString();
            model = o.has("parent") ? o.get("parent").getAsString() : null;
            if (model != null && !model.contains(":")) model = "minecraft:" + model;
        }
        return null;
    }

    public static byte[] read(String path, Map<String, Supplier<byte[]>> out) {
        Supplier<byte[]> generated = out.get(path);
        if (generated != null) {
            try {
                return generated.get();
            } catch (RuntimeException e) {
                return null;
            }
        }
        for (var info : ModList.get().getModFiles()) {
            try {
                Path p = info.getFile().findResource(path);
                if (p != null && Files.isRegularFile(p)) return Files.readAllBytes(p);
            } catch (RuntimeException | java.io.IOException ignored) {
                // not in this file
            }
        }
        return null;
    }

    static Integer average(byte[] png) {
        try (InputStream in = new ByteArrayInputStream(png)) {
            BufferedImage img = javax.imageio.ImageIO.read(in);
            if (img == null) return null;
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int argb = img.getRGB(x, y);
                    if ((argb >>> 24) < 128) continue;
                    r += (argb >> 16) & 0xFF;
                    g += (argb >> 8) & 0xFF;
                    b += argb & 0xFF;
                    n++;
                }
            }
            if (n == 0) return null;
            int ar = (int) (r / n), ag = (int) (g / n), ab = (int) (b / n);
            // Tetra's metal textures are light grey before the tint: lift dark averages so the part keeps its shading
            int max = Math.max(ar, Math.max(ag, ab));
            if (max > 0 && max < 0xB0) {
                float k = 0xB0 / (float) max;
                ar = Math.min(255, Math.round(ar * k));
                ag = Math.min(255, Math.round(ag * k));
                ab = Math.min(255, Math.round(ab * k));
            }
            return (ar << 16) | (ag << 8) | ab;
        } catch (java.io.IOException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ helpers

    public static String snake(String camel) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < camel.length(); i++) {
            char c = camel.charAt(i);
            if (Character.isUpperCase(c) && i > 0 && !Character.isUpperCase(camel.charAt(i - 1))) sb.append('_');
            sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    public static String title(String snake) {
        StringBuilder sb = new StringBuilder();
        for (String w : snake.split("_")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
