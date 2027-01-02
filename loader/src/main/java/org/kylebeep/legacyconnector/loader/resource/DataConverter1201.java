package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The data and resource side of Forge 1.20.1 to NeoForge 1.21.1: the pack formats changed between the two (1.20.2 to 1.21 renamed the data
 * folders to singular, recipe results and item predicates became item stacks and data components, Forge's {@code forge:} ids are
 * {@code neoforge:}, Forge's tags are the convention tags {@code c:}...). Everything here is a pure function of one file (path and bytes), so a
 * jar translation can run it over every resource entry; the legacy formats it understands are documented per method.
 *
 * <p>Item NBT is migrated structurally ({@link ItemComponents1201}, {@link Snbt1201}): the keys Minecraft owns become data components, the rest goes
 * to {@code minecraft:custom_data}. What cannot be converted exactly (unparsable NBT, a key only some items read on an item we cannot name) is dropped
 * and counted ({@code nbt_dropped}) rather than left in a form 1.21.1 would reject and discard the whole recipe or table for.
 *
 * <p>Portions adapted from Retromod (https://github.com/Bownlux/Retromod), MIT License, Copyright (c) 2026 Bownlux: the loot entry item scope of
 * {@code set_nbt}, the killer to attacker entity target renames and the item predicate rules ({@code resources/ItemStackDataMigrator.java}); the
 * convention tag pairs are read from NeoForge's own tag definitions ({@code tools/dev/gen_c_tag_pairs.py}), with Retromod's table as a cross-check only.
 */
public final class DataConverter1201 {
    private DataConverter1201() {
    }

    /** One output file of a conversion (a conditional recipe can become several). */
    public record Out(String path, byte[] data) {
    }

    /** Counts per category: how many files were changed by which conversion. */
    public static final class Stats {
        public final Map<String, Integer> counts = new TreeMap<>();

        void add(String category) {
            counts.merge(category, 1, Integer::sum);
        }

        public int total() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }

        @Override
        public String toString() {
            return counts.toString();
        }
    }

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    /** The path of {@code minecraft:empty} as a loot table file: 1.21.1 registers that table itself (BuiltInLootTables.EMPTY). */
    static final String BUILTIN_EMPTY_LOOT_TABLE = "data/minecraft/loot_table/empty.json";

    /** Data folders that became singular in 1.21 (1.20.2 to 1.21 renamed them). */
    private static final Map<String, String> PLURAL_DIRS = Map.of(
            "recipes", "recipe", "loot_tables", "loot_table", "advancements", "advancement", "structures", "structure",
            "functions", "function", "item_modifiers", "item_modifier", "predicates", "predicate");
    /**
     * {@code data/<ns>/tags/<type>/}: the registries that were pluralised before 1.21 (newer ones were singular already), and the folders Forge 36
     * (1.16.5) gave three vanilla registries with {@code RegistryBuilder.tagFolder} in {@code GameData.init} (potions, enchantments, tile entity
     * types). From 1.18 on a vanilla registry's tag folder is its own path ({@code TagManager.getTagDir}: {@code tags/block_entity_type}), so those
     * names only ever meant Forge 36's folders.
     */
    private static final Map<String, String> PLURAL_TAGS = Map.of(
            "blocks", "block", "items", "item", "fluids", "fluid", "entity_types", "entity_type", "game_events", "game_event",
            "functions", "function", "tile_entity_types", "block_entity_type", "potions", "potion", "enchantments", "enchantment");
    /**
     * Ids that were renamed between 1.13.2 and 1.21.1 and appear in data (JSON data is not run through the data fixers). The runtime's {@code ForgeIds1201}
     * keeps the same names for code, and {@code minecraft:sign} (oak_sign since 1.14), which is not here because it is still a block entity type's id.
     */
    static final Map<String, String> RENAMED_IDS = Map.ofEntries(
            Map.entry("minecraft:grass", "minecraft:short_grass"), Map.entry("minecraft:sweeping", "minecraft:sweeping_edge"),
            Map.entry("minecraft:scute", "minecraft:turtle_scute"),
            // 1.17 renamed the grass path (block and item); 1.16 data names the old id
            Map.entry("minecraft:grass_path", "minecraft:dirt_path"),
            // 1.14 gave the dyes made of plants names of their own, and the oak sign and the village loot theirs
            Map.entry("minecraft:rose_red", "minecraft:red_dye"), Map.entry("minecraft:dandelion_yellow", "minecraft:yellow_dye"),
            Map.entry("minecraft:cactus_green", "minecraft:green_dye"), Map.entry("minecraft:wall_sign", "minecraft:oak_wall_sign"),
            Map.entry("minecraft:chests/village_blacksmith", "minecraft:chests/village/village_weaponsmith"),
            Map.entry("minecraft:entities/mushroom_cow", "minecraft:entities/mooshroom"),
            // 1.16: the zombie pigman became the zombified piglin
            Map.entry("minecraft:zombie_pigman", "minecraft:zombified_piglin"), Map.entry("minecraft:zombie_pigman_spawn_egg", "minecraft:zombified_piglin_spawn_egg"),
            Map.entry("minecraft:entities/zombie_pigman", "minecraft:entities/zombified_piglin"),
            Map.entry("minecraft:blocks/grass", "minecraft:blocks/short_grass"), Map.entry("minecraft:blocks/grass_path", "minecraft:blocks/dirt_path"),
            Map.entry("minecraft:blocks/sign", "minecraft:blocks/oak_sign"), Map.entry("minecraft:play_one_minute", "minecraft:play_time"));
    /** Attribute ids whose identifiers changed after Forge 1.20.1 / Minecraft 1.20.1. */
    private static final Map<String, String> ATTRIBUTE_IDS = Map.ofEntries(
            Map.entry("forge:step_height_addition", "legacyconnector:step_height_addition"),
            Map.entry("forge:entity_gravity", "minecraft:generic.gravity"),
            Map.entry("forge:swim_speed", "neoforge:swim_speed"),
            Map.entry("forge:block_reach", "minecraft:player.block_interaction_range"),
            Map.entry("forge:entity_reach", "minecraft:player.entity_interaction_range"),
            // Forge 1.19.2's names of the reach attributes (1.20 renamed them block_reach / entity_reach)
            Map.entry("forge:reach_distance", "minecraft:player.block_interaction_range"),
            Map.entry("forge:attack_range", "minecraft:player.entity_interaction_range"),
            Map.entry("forge:nametag_distance", "neoforge:nametag_distance"),
            Map.entry("generic.movement_speed", "minecraft:generic.movement_speed"),
            // 1.16 renamed the camel case names (mods kept writing them: Forge 1.20.1 read them through the data fixer, 1.21.1 does not); 1.20.5 renamed the horse one
            Map.entry("generic.maxHealth", "minecraft:generic.max_health"), Map.entry("generic.followRange", "minecraft:generic.follow_range"),
            Map.entry("generic.knockbackResistance", "minecraft:generic.knockback_resistance"), Map.entry("generic.movementSpeed", "minecraft:generic.movement_speed"),
            Map.entry("generic.flyingSpeed", "minecraft:generic.flying_speed"), Map.entry("generic.attackDamage", "minecraft:generic.attack_damage"),
            Map.entry("generic.attackKnockback", "minecraft:generic.attack_knockback"), Map.entry("generic.attackSpeed", "minecraft:generic.attack_speed"),
            Map.entry("generic.armorToughness", "minecraft:generic.armor_toughness"), Map.entry("horse.jumpStrength", "minecraft:generic.jump_strength"),
            Map.entry("horse.jump_strength", "minecraft:generic.jump_strength"), Map.entry("minecraft:horse.jump_strength", "minecraft:generic.jump_strength"),
            Map.entry("zombie.spawnReinforcements", "minecraft:zombie.spawn_reinforcements"));
    /** First segment of a Forge tag path to its convention-tag spelling in NeoForge 1.21.1 ({@code c:}); the rest of the path is kept. */
    private static final Map<String, String> TAG_SEGMENTS = Map.ofEntries(
            Map.entry("stone", "stones"), Map.entry("cobblestone", "cobblestones"), Map.entry("sand", "sands"),
            Map.entry("gravel", "gravels"), Map.entry("glass", "glass_blocks"), Map.entry("stained_glass", "glass_blocks"),
            Map.entry("obsidian", "obsidians"), Map.entry("netherrack", "netherracks"), Map.entry("leather", "leathers"),
            Map.entry("string", "strings"), Map.entry("gunpowder", "gunpowders"), Map.entry("concrete", "concretes"),
            Map.entry("glazed_terracotta", "glazed_terracottas"), Map.entry("heads", "skulls"), Map.entry("shears", "tools/shear"));
    /** Tags whose whole path is spelled differently in NeoForge's 1.21 convention tags (tool types went singular). */
    private static final Map<String, String> TAG_PATHS = Map.of(
            "tools/shields", "tools/shield", "tools/bows", "tools/bow", "tools/crossbows", "tools/crossbow",
            "tools/fishing_rods", "tools/fishing_rod", "tools/tridents", "tools/spear", "tools/shears", "tools/shear");
    /**
     * Forge's own tags NeoForge 21.1 kept under its own name ({@code neoforge:}, {@code Tags.Blocks} and {@code Tags.Items} constants made with
     * {@code neoforgeTag}): the game and mods read them there, no convention tag exists.
     */
    private static final Set<String> NEOFORGE_TAGS = Set.of("needs_wood_tool", "needs_gold_tool", "needs_netherite_tool", "enderman_place_on_blacklist", "enchanting_fuels");
    /** The layer's item sub-predicate type that keeps a custom (Forge-registered) item predicate's JSON (runtime LegacyItemSubPredicate). */
    static final String LEGACY_ITEM_PREDICATE = "legacyconnector:legacy_item_predicate";
    private static final Set<String> ITEM_PRED_HOLDERS = Set.of("item", "tool", "weapon", "mainhand", "offhand", "head", "chest", "legs", "feet", "held_item");
    private static final JsonPrimitive PATCHOULI_GUIDE = new JsonPrimitive("patchouli:guide_book");

    /**
     * Whether a mod is installed as its native 1.21.1 build (true) or not (then a legacy build of it, if any, is hosted by the layer). A data
     * component of a mod's own (not {@code minecraft:}) exists only in its native build: legacy NBT is written as that component only when the
     * native build is installed; for a hosted legacy build it stays the stack's custom data, which the legacy code reads as the stack's tag.
     * The answer is recorded for the per-jar translation cache ({@code native-modid}, as the other native-build checks). Tests replace it.
     */
    static volatile java.util.function.Predicate<String> nativeBuild = DataConverter1201::nativeBuildInstalled;

    /**
     * The legacy mods being loaded, by modern id, to the Minecraft version of their hosted build ({@code "1.16.5"}), or {@code "-"}: for the
     * Patchouli book layout. Recorded for the per-jar translation cache ({@code hosted-version}). Tests replace it.
     */
    static volatile java.util.function.Function<String, String> hostedVersion = DataConverter1201::hostedVersionAnswer;

    private static String hostedVersionAnswer(String modId) {
        String v = org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator.hostedVersionAnswer(modId);
        if (org.kylebeep.legacyconnector.loader.transform.TranslationDeps.active()) {
            org.kylebeep.legacyconnector.loader.transform.TranslationDeps.record("hosted-version", modId, () -> v);
        }
        return v;
    }

    /** Which book layout the Patchouli that will read this jar's books loads. */
    enum PatchouliReader {
        /** No Patchouli: nothing reads the books, they are left as they are. */
        NONE,
        /** Patchouli 1.16: contents only from {@code data/} in the mod's jar. */
        DATA_ONLY,
        /** Patchouli 1.17 to 1.19.2: {@code data/} in the jar, or {@code assets/} with {@code use_resource_pack}. */
        BOTH,
        /** Patchouli 1.20 and later (the native 1.21.1 build, a hosted 1.20.1 one): contents only from {@code assets/}. */
        ASSETS_ONLY
    }

    /** The native Patchouli when it is installed (it is the one that loads), else the hosted legacy build's era. */
    static PatchouliReader patchouliReader() {
        if (nativeBuild.test("patchouli")) return PatchouliReader.ASSETS_ONLY;
        String v = hostedVersion.apply("patchouli");
        if (v == null || v.equals("-")) return PatchouliReader.NONE;
        return switch (v) {
            case "1.16.1", "1.16.5" -> PatchouliReader.DATA_ONLY;
            case "1.20.1" -> PatchouliReader.ASSETS_ONLY;
            default -> PatchouliReader.BOTH;
        };
    }

    private static boolean nativeBuildInstalled(String modId) {
        boolean has = org.kylebeep.legacyconnector.loader.LibraryBridges.installedModernIds().contains(modId);
        if (org.kylebeep.legacyconnector.loader.transform.TranslationDeps.active()) {
            org.kylebeep.legacyconnector.loader.transform.TranslationDeps.record("native-modid", modId, () -> String.valueOf(has));
        }
        return has;
    }
    private static final Pattern POTION = Pattern.compile("Potion\\s*:\\s*[\"']([^\"']+)[\"']");
    private static final Pattern ENCHANT_ENTRY = Pattern.compile("\\{\\s*(?:id\\s*:\\s*[\"']([^\"']+)[\"']\\s*,\\s*lvl\\s*:\\s*(\\d+)\\s*[sS]?|lvl\\s*:\\s*(\\d+)\\s*[sS]?\\s*,\\s*id\\s*:\\s*[\"']([^\"']+)[\"'])\\s*\\}");

    // ---- paths -----------------------------------------------------------------------------------------------------------------

    /** The 1.21.1 path of a pack entry: singular data folders, Forge's namespace folders moved to NeoForge's. Other paths are returned as they are. */
    public static String mapPath(String path) {
        if (!path.startsWith("data/")) return path;
        String[] p = path.split("/", 4);
        if (p.length < 4) return path;
        String ns = p[1];
        String dir = p[2];
        String rest = p[3];
        if (ns.equals("forge") && dir.equals("loot_modifiers")) return "data/neoforge/loot_modifiers/" + rest;
        if (ns.equals("forge") && dir.equals("tags")) {
            // data/forge/tags/<type>/<path>.json -> data/c/tags/<type>/<convention path>.json
            int slash = rest.indexOf('/');
            if (slash < 0) return path;
            String type = rest.substring(0, slash);
            type = PLURAL_TAGS.getOrDefault(type, type);
            String tail = rest.substring(slash + 1);
            if (type.equals("worldgen")) {
                if (tail.startsWith("biome/")) return "data/c/tags/worldgen/biome/" + tagPairs().getOrDefault(tail.substring(6, tail.length() - (tail.endsWith(".json") ? 5 : 0)), tail.substring(6, tail.length() - (tail.endsWith(".json") ? 5 : 0))) + (tail.endsWith(".json") ? ".json" : "");
                return "data/c/tags/worldgen/" + tail;
            }
            if (tail.endsWith(".json") && NEOFORGE_TAGS.contains(tail.substring(0, tail.length() - 5))) return "data/neoforge/tags/" + type + "/" + tail;
            return "data/c/tags/" + type + "/" + conventionTagPath(tail);
        }
        if (dir.equals("forge")) return "data/" + ns + "/neoforge/" + rest;
        String plural = PLURAL_DIRS.get(dir);
        if (plural != null) {
            if (ns.equals("minecraft") && plural.equals("loot_table") && rest.endsWith(".json")) {
                // a mod's replacement of a vanilla table whose id changed
                String now = RENAMED_IDS.get("minecraft:" + rest.substring(0, rest.length() - 5));
                if (now != null) rest = now.substring("minecraft:".length()) + ".json";
            }
            return "data/" + ns + "/" + plural + "/" + rest;
        }
        if (dir.equals("tags")) {
            int slash = rest.indexOf('/');
            if (slash > 0) {
                String type = rest.substring(0, slash);
                String single = PLURAL_TAGS.get(type);
                if (single != null) return "data/" + ns + "/tags/" + single + rest.substring(slash);
            }
        }
        return path;
    }

    private static String pathCategory(String path) {
        String[] p = path.split("/", 4);
        if (p.length >= 3 && (p[2].equals("forge") || p[1].equals("forge"))) return "forge_dir";
        return "plural_dir";
    }

    private static volatile Map<String, String> tagPairs;

    /**
     * {@code forge-c-tag-pairs.tsv}: the Forge tag paths NeoForge's own convention tags replace under another name, read from the {@code #forge:}
     * entries of its {@code data/c/tags} by {@code tools/dev/gen_c_tag_pairs.py}. Wins over the segment rules below.
     */
    private static Map<String, String> tagPairs() {
        Map<String, String> r = tagPairs;
        if (r != null) return r;
        r = new java.util.HashMap<>();
        try (var in = org.kylebeep.legacyconnector.loader.transform.ForwardStage.D_1201.open("forge-c-tag-pairs.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] a = line.strip().split("\t");
                    if (a.length == 2) r.put(a[0], a[1]);
                }
            }
        } catch (java.io.IOException e) {
            // no table: the segment rules alone
        }
        tagPairs = r;
        return r;
    }

    /** A tag path (without namespace, possibly with a {@code .json} suffix) of the {@code forge:} tags in the {@code c:} spelling. */
    static String conventionTagPath(String path) {
        String suffix = "";
        if (path.endsWith(".json")) {
            suffix = ".json";
            path = path.substring(0, path.length() - 5);
        }
        String paired = tagPairs().get(path);
        if (paired != null) return paired + suffix;
        int slash = path.indexOf('/');
        String first = slash < 0 ? path : path.substring(0, slash);
        if (first.equals("is_coniferous")) first = "is_tree/coniferous"; // biome tags: forge:is_coniferous
        else if (first.equals("is_deciduous")) first = "is_tree/deciduous";
        if (first.contains("/")) return first + (slash < 0 ? "" : path.substring(slash)) + suffix;
        String whole = TAG_PATHS.get(path);
        if (whole != null) return whole + suffix;
        String mapped = TAG_SEGMENTS.get(first);
        if (mapped != null) path = mapped + (slash < 0 ? "" : path.substring(slash));
        return path + suffix;
    }

    /**
     * {@code forge:ingots/iron} or {@code #forge:ingots/iron} to {@code c:...} ({@code neoforge:...} for the few NeoForge kept); anything else unchanged. Public: the runtime's {@code ConventionTags1201}
     * maps the tag keys a legacy mod builds in code with the same table.
     */
    /**
     * A 1.16 configured feature a mod decodes at run time (its own JSON, read with the configured feature codec), in 1.21.1's form, or null when it is
     * no 1.16 form. The runtime calls it reflectively ({@code Features1165}).
     */
    public static String configuredFeature1165(String json) {
        return Worldgen1165.configuredFeature(json);
    }

    /** A 1.16/1.17 configured decorator JSON as the JSON array of its 1.21.1 placement modifiers, null when it is not one (runtime codec). */
    public static String configuredDecorator1165(String json) {
        return Worldgen1165.configuredDecorator(json);
    }

    /**
     * The tag paths under {@code prefix} (no namespace, {@code ingots/}) whose {@code c:} path is not the category rule applied to them (a paired or
     * renamed whole path, {@code ingots/brick} -> {@code bricks/normal}), each with that path. The runtime's pack script rewriter asks it for a tag a
     * script builds from a fixed category and a value ({@code `#forge:ingots/${m}`}).
     */
    public static Map<String, String> tagPathsUnder(String prefix) {
        Map<String, String> out = new java.util.TreeMap<>();
        if (prefix == null) return out;
        java.util.Set<String> keys = new java.util.HashSet<>(tagPairs().keySet());
        keys.addAll(TAG_PATHS.keySet());
        int slash = prefix.indexOf('/');
        String probe = conventionTagPath(prefix + "lcprobe");
        String mappedPrefix = probe.endsWith("lcprobe") ? probe.substring(0, probe.length() - 7) : null;
        for (String k : keys) {
            if (!k.startsWith(prefix) || slash < 0) continue;
            String mapped = conventionTagPath(k);
            if (mappedPrefix == null || !mapped.equals(mappedPrefix + k.substring(prefix.length()))) out.put(k, mapped);
        }
        return out;
    }

    public static String mapTag(String s) {
        boolean hash = s.startsWith("#");
        String id = hash ? s.substring(1) : s;
        if (!id.startsWith("forge:")) return s;
        if (NEOFORGE_TAGS.contains(id.substring(6))) return (hash ? "#" : "") + "neo" + id;
        return (hash ? "#" : "") + "c:" + conventionTagPath(id.substring(6));
    }

    static String mapForgeId(String s) {
        String rest = s.substring(6);
        return "neoforge:" + switch (rest) {
            case "bucket" -> "fluid_container";
            case "item-layers" -> "item_layers";
            case "separate-transforms" -> "separate_transforms";
            case "separate-perspective" -> "separate_transforms"; // Forge 1.16 to 1.18's name (same "base" and "perspectives")
            case "can_tool_perform_action" -> "can_item_perform_ability";
            default -> rest;
        };
    }

    /** Attribute id migration shared by JSON data and binary structure entity NBT. */
    static String mapAttributeId(String id) {
        return ATTRIBUTE_IDS.getOrDefault(id, id);
    }

    /**
     * 1.20.1 read textures with STB, which takes any image format whatever the file name says (a GIF or JPEG saved as {@code .png}, as mods
     * ship them); 1.21.1 checks the PNG signature first and rejects the file ("Bad PNG Signature", missing texture). Such a file is re-encoded
     * as a real PNG (first frame of a GIF). Returns the same array when it already is a PNG or cannot be decoded.
     */
    static byte[] asRealPng(byte[] data) {
        if (data.length < 8 || (data[0] == (byte) 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G')) return data;
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
            if (img == null) return data;
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(img, "png", out)) return data;
            return out.toByteArray();
        } catch (java.io.IOException | RuntimeException e) {
            return data;
        }
    }

    // ---- entry point ------------------------------------------------------------------------------------------------------------

    /** Converts one resource entry. Apart from binary structure NBT, entries other than data/assets JSON keep their bytes and mapped path. */
    public static List<Out> convert(String path, byte[] data, Stats stats) {
        String np = mapPath(path);
        // 1.20.1's loot data manager put the built-in empty table over a pack's minecraft:empty, so the file never counted; 1.21.1 registers both and
        // fails the world load on the duplicate key (Occultism ships one). Dropped: the table stays the built-in empty one, as in 1.20.1
        if (np.equals(BUILTIN_EMPTY_LOOT_TABLE)) {
            stats.add("builtin_empty_loot_table");
            return List.of();
        }
        boolean dataJson = path.startsWith("data/") && path.endsWith(".json");
        boolean model = path.startsWith("assets/") && path.endsWith(".json") && path.contains("/models/");
        int namespaceEnd = path.startsWith("assets/") ? path.indexOf('/', "assets/".length()) : -1;
        // Patchouli book contents (assets/<ns>/patchouli_books or data/<ns>/patchouli_books): legacy potion stack strings
        boolean patchouli = path.endsWith(".json") && (namespaceEnd > 0 && path.startsWith("/patchouli_books/", namespaceEnd)
                || dataJson && path.startsWith("/patchouli_books/", path.indexOf('/', "data/".length())));
        if (namespaceEnd > "assets/".length() && path.startsWith("/shaders/", namespaceEnd) && (path.endsWith(".vsh") || path.endsWith(".fsh"))) {
            // GLSL 150 shaders that still call texture2D (removed from the core profile); core shaders calling the 1.20.1 fog_distance(mat4, vec3, int)
            byte[] shader = LegacyShaderConverter.replaceRemovedTexture2D(data);
            if (shader != data) stats.add("shader_texture2d");
            if (path.startsWith("/shaders/core/", namespaceEnd)) {
                byte[] withFog = LegacyShaderConverter.restoreLegacyFog(shader);
                if (withFog != shader) stats.add("shader_fog");
                shader = withFog;
            }
            return List.of(new Out(np, shader));
        }
        if (namespaceEnd > "assets/".length() && path.startsWith("/shaders/core/", namespaceEnd) && path.endsWith(".json")) {
            List<Out> shader = LegacyShaderConverter.restoreRemovedVanillaPrograms(path.substring("assets/".length(), namespaceEnd), np, data);
            if (shader != null) {
                stats.add("shader_removed_vanilla_program");
                return shader;
            }
        }
        if (namespaceEnd > "assets/".length() && path.startsWith("/shaders/post/", namespaceEnd) && path.endsWith(".json")) {
            List<Out> post = LegacyShaderConverter.restoreRemovedPostPrograms(path.substring("assets/".length(), namespaceEnd), np, data);
            if (post != null) {
                stats.add("shader_removed_post_program");
                return post;
            }
        }
        if (path.startsWith("assets/") && path.endsWith(".json") && path.contains("/animations/")) {
            byte[] fixed = GeckoAnimations1201.fix(data);
            if (fixed != null) stats.add("geckolib_easing_vector");
            return List.of(new Out(np, fixed != null ? fixed : data));
        }
        if (!dataJson && !model && !patchouli) {
            if (!np.equals(path)) stats.add(pathCategory(path));
            if (path.startsWith("assets/") && path.endsWith(".png")) {
                byte[] png = asRealPng(data);
                if (png != data) {
                    stats.add("texture_not_png");
                    return List.of(new Out(np, png));
                }
            }
            if (path.startsWith("data/") && path.endsWith(".nbt") && np.contains("/structure/")) {
                StructureNbtConverter1201.Result converted = StructureNbtConverter1201.convert(data);
                if (converted.changed()) stats.add("structure_nbt_attribute_ids");
                if (converted.malformed()) stats.add("structure_nbt_unparsable");
                return List.of(new Out(np, converted.data()));
            }
            return List.of(new Out(np, data));
        }
        Ctx c = new Ctx();
        if (!np.equals(path)) c.hit(pathCategory(path));
        JsonElement root;
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setLenient(true);
            root = JsonParser.parseReader(reader);
        } catch (RuntimeException e) {
            stats.add("unparsable");
            if (!np.equals(path)) stats.add(pathCategory(path));
            return List.of(new Out(np, data));
        }
        if (root == null || !root.isJsonObject() && !root.isJsonArray()) {
            c.flush(stats);
            return List.of(new Out(np, data));
        }
        List<Out> outs = new ArrayList<>();
        String[] parts = np.split("/", 4);
        String dir = parts.length > 2 ? parts[2] : "";
        if (!model && np.startsWith("data/") && root.isJsonObject()) {
            globalConditions(root.getAsJsonObject(), c);
            fabricConditions(root.getAsJsonObject().get("fabric:load_conditions"), c);
            fabricConditionsInOrder(root.getAsJsonObject(), c);
        }
        if (!model && np.startsWith("data/")) componentShapes1206(root, c);
        // a loot table has no top-level conditions of its own (vanilla's sit on pools and entries); a library's list there guarded the whole table
        if (!model && dir.equals("loot_table") && root.isJsonObject()) conditionList(root.getAsJsonObject(), "conditions", c);
        if (model) {
            if (root.isJsonObject()) vanillaTextureRenames(root.getAsJsonObject(), c);
            if (root.isJsonObject()) multiLayerToComposite(root.getAsJsonObject(), c);
            if (root.isJsonObject()) compositeParts(root.getAsJsonObject(), c);
            generic(root, c, true);
            outs.add(new Out(np, bytes(root)));
        } else if (patchouli) {
            // only the native Patchouli reads stack strings with components; a hosted legacy build parses the {Potion:...} tag it was written with
            if (nativeBuild.test("patchouli")) patchouliBookContents(root, c);
            outs.add(new Out(np, c.categories.contains("patchouli_potion_stack") ? bytes(root) : data));
        } else if (dir.equals("recipe") && root.isJsonObject()) {
            outs.addAll(recipe(np, root.getAsJsonObject(), c));
        } else if (dir.equals("advancement") && root.isJsonObject()) {
            outs.addAll(advancement(np, root.getAsJsonObject(), c));
        } else {
            if (dir.equals("item_modifier")) {
                // Forge 1.20.1 accepted a single item-modifier object; 1.21.1 dispatches a list of functions.
                if (root.isJsonObject()) {
                    JsonArray functions = new JsonArray();
                    functions.add(root);
                    root = functions;
                    c.hit("item_modifier_array");
                }
                itemModifier(root, c);
                loot(root, c); // the remaining function renames (copy_nbt, looting_enchant, ...) are the loot table ones
            }
            if (!dir.isEmpty() && parts.length == 4 && parts[3].indexOf('/') > 0) ModData1201.registryFile(dir, root, c);
            if (np.contains("/palladium/powers/") && root.isJsonObject()) {
                palladiumPower(root.getAsJsonObject(), c);
            }
            if (np.contains("/modifiers/advancements/") && root.isJsonObject()) advancementModifierGroup(root.getAsJsonObject(), c);
            if (dir.equals("loot_modifiers") && root.isJsonObject() && !root.getAsJsonObject().has("type") && !root.getAsJsonObject().has("entries")) {
                // Forge 36 (1.16) read a modifier without a type with the serializer registered under the modifier's own id; NeoForge requires the type
                if (parts.length == 4 && parts[3].endsWith(".json")) {
                    root.getAsJsonObject().addProperty("type", parts[1] + ":" + parts[3].substring(0, parts[3].length() - 5));
                    c.hit("loot_modifier_type");
                }
            }
            if (dir.equals("loot_table") || dir.equals("loot_modifiers") || dir.equals("predicate")) loot(root, c);
            if (dir.equals("dimension_type") && root.isJsonObject()) dimensionType(root.getAsJsonObject(), c);
            // a dimension may give its type inline (1.16's dimension files often did): the same fields
            if (dir.equals("dimension") && root.isJsonObject() && root.getAsJsonObject().get("type") instanceof JsonObject inlineType) dimensionType(inlineType, c);
            if (dir.equals("damage_type") && root.isJsonObject()) damageType(root.getAsJsonObject(), c);
            if (np.contains("/worldgen/structure_set/") && root.isJsonObject()) structureSet(root.getAsJsonObject(), c);
            if (np.contains("/worldgen/template_pool/") && root.isJsonObject()) templatePool(root.getAsJsonObject(), c);
            if (tagShapedRegistryFile(np, root)) {
                // a tag written into a data pack registry folder (no tag directory of that name in 1.20.1, so the layer's reader ignored it): 1.21.1 would try to decode it as the registry's element and fail the whole load
                stats.add("registry_tag_shaped");
                return List.of();
            }
            if (np.contains("/worldgen/noise_settings/") && root.isJsonObject() && NoiseSettings1165.isOld(root.getAsJsonObject())) {
                // 1.16/1.17 noise configuration: no exact 1.21 form; a look-alike router, reported as an approximation
                root = NoiseSettings1165.approximate(root.getAsJsonObject());
                c.hit("noise_settings_approximated");
            }
            if (np.contains("/worldgen/noise_settings/") && root.isJsonObject() && NoiseSettings1182.is1182(root.getAsJsonObject())) {
                // 1.18.2: the router read slides and sampling from the settings, and there was no spawn target
                c.hit(NoiseSettings1182.convert(root.getAsJsonObject()) ? "noise_settings_1182_spline" : "noise_settings_1182");
            }
            if (np.contains("/worldgen/") || dir.equals("dimension")) {
                // 1.18.2 shapes 1.19 changed: disks, leave vines, a dimension's inline noise settings
                for (int i = Worldgen1182.convert(root); i > 0; i--) c.hit("worldgen_1182");
            }
            if (np.contains("/worldgen/") || dir.equals("dimension_type")) worldgenShapes(root, c);
            else if (!np.contains("/tags/")) numberProviders(root, c);
            if (dir.equals("trim_material") && root.isJsonObject()) trimMaterial(root.getAsJsonObject(), c);
            if (np.contains("/biome_modifier/") && root.isJsonObject()) modifierSpawners(root.getAsJsonObject(), c);
            if (np.contains("/lithostitched/worldgen_modifier/") && root.isJsonObject()) modLoadedPredicate(root.getAsJsonObject(), c);
            // a tag file with "replace": "false" (a string; 1.20.1 read it leniently) is a boolean in 1.21
            if (np.contains("/tags/") && root.isJsonObject() && root.getAsJsonObject().has("replace") && root.getAsJsonObject().get("replace").isJsonPrimitive()
                    && root.getAsJsonObject().get("replace").getAsJsonPrimitive().isString()) {
                root.getAsJsonObject().addProperty("replace", Boolean.parseBoolean(root.getAsJsonObject().get("replace").getAsString()));
                c.hit("forge_tags");
            }
            if (np.contains("/tags/") && root.isJsonObject()) booleanTagRequired(root.getAsJsonObject(), c);
            generic(root, c, false);
            // a mod's additions to a tag others share (vanilla's, the conventional c: ones, NeoForge's): one entry that names a missing object (an optional block of another mod, a
            // block the layer does not register) fails the tag's WHOLE merged list in 1.21.1, which takes the entries of the game, NeoForge and other mods with it
            if (root.isJsonObject() && (np.startsWith("data/minecraft/tags/") || np.startsWith("data/c/tags/") || np.startsWith("data/neoforge/tags/"))) optionalTagEntries(root.getAsJsonObject(), c);
            outs.add(new Out(np, bytes(root)));
        }
        c.flush(stats);
        return outs;
    }

    /**
     * The shapes 1.20.5 and 1.20.6 wrote that 1.21 renamed. An attribute modifier of the {@code attribute_modifiers} component was known by a uuid and a
     * name: 1.21.1 wants an id and refuses the recipe or loot table without one (the same ids as for modifiers read from old NBT). An enchantment test named
     * {@code enchantment}: 1.21.1 ignores the key and matches any enchantment, so a Silk Touch condition passed with every enchanted tool.
     */
    static void componentShapes1206(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) componentShapes1206(x, c);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        JsonElement component = o.get("minecraft:attribute_modifiers");
        if (component instanceof JsonObject wrapped) component = wrapped.get("modifiers");
        if (component instanceof JsonArray modifiers) {
            for (JsonElement x : modifiers) {
                if (!(x instanceof JsonObject m) || m.has("id")) continue;
                java.util.UUID uuid = ItemComponents1201.jsonUuid(m.get("uuid"));
                if (uuid == null) continue;
                m.remove("uuid");
                m.remove("name");
                m.addProperty("id", ItemComponents1201.modifierId(uuid));
                c.hit("component_attribute_ids");
            }
        }
        if (o.get("predicates") instanceof JsonObject predicates) {
            for (String key : new String[] {"minecraft:enchantments", "minecraft:stored_enchantments"}) {
                if (!(predicates.get(key) instanceof JsonArray tests)) continue;
                for (JsonElement x : tests) {
                    if (!(x instanceof JsonObject test) || !test.has("enchantment") || test.has("enchantments")) continue;
                    test.add("enchantments", test.remove("enchantment"));
                    c.hit("enchantment_predicate");
                }
            }
        }
        for (var child : o.entrySet()) componentShapes1206(child.getValue(), c);
    }

    /**
     * A damage type whose "effects" / "scaling" / "death_message_type" is not one of the 1.21.1 enum names (a mod wrote "effects": "none"): 1.20.1
     * read these optional fields leniently and fell back to the default, 1.21.1 rejects the whole damage type, and with it the registry load (no world opens).
     */
    static void damageType(JsonObject o, Ctx c) {
        String[][] enums = {
            {"effects", "hurt,thorns,drowning,burning,poking,freezing"},
            {"scaling", "never,when_caused_by_living_non_player,always"},
            {"death_message_type", "default,fall_variants,intentional_game_design"}};
        for (String[] e : enums) {
            if (!o.has(e[0])) continue;
            JsonElement v = o.get(e[0]);
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && java.util.Arrays.asList(e[1].split(",")).contains(v.getAsString())) continue;
            o.remove(e[0]);
            c.hit("damage_type_enum");
        }
    }

    /**
     * A tag entry with {@code "required": "false"} (a string): 1.20.1 ignored a value of the wrong type in an optional field, 1.21.1 rejects the whole tag file.
     * The string's meaning is what the author wrote it for.
     */
    static void booleanTagRequired(JsonObject tag, Ctx c) {
        if (!tag.has("values") || !tag.get("values").isJsonArray()) return;
        for (JsonElement v : tag.getAsJsonArray("values")) {
            if (!v.isJsonObject()) continue;
            JsonElement required = v.getAsJsonObject().get("required");
            if (required != null && required.isJsonPrimitive() && required.getAsJsonPrimitive().isString()) {
                v.getAsJsonObject().addProperty("required", Boolean.parseBoolean(required.getAsString()));
                c.hit("forge_tags");
            }
        }
    }

    /** Turns the plain entries of a tag file's {@code values} into optional ones ({@code {"id": ..., "required": false}}). */
    static void optionalTagEntries(JsonObject tag, Ctx c) {
        if (!tag.has("values") || !tag.get("values").isJsonArray()) return;
        JsonArray values = tag.getAsJsonArray("values");
        for (int i = 0; i < values.size(); i++) {
            JsonElement v = values.get(i);
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                JsonObject o = new JsonObject();
                o.addProperty("id", v.getAsString());
                o.addProperty("required", false);
                values.set(i, o);
                c.hit("tag_optional_entries");
            }
        }
    }

    /**
     * A dimension that gives its type inline (1.16's dimension files often did) gets it as a dimension type file of the same id, named by the
     * dimension: 1.21.1 loads an inline type, but the game sends a player's dimension type by its registry id (the respawn and login packets), so a
     * player entering the dimension is disconnected. The file is then converted as any dimension type ({@link #dimensionType}). A type file of the
     * same id the jar already has is not overwritten: the type goes to {@code <name>_inline}.
     */
    static Map<String, byte[]> inlineDimensionTypes(Map<String, byte[]> entries, Stats stats) {
        Map<String, byte[]> out = null;
        for (var e : entries.entrySet()) {
            String name = e.getKey();
            java.util.regex.Matcher m = INLINE_DIMENSION.matcher(name);
            if (!m.matches()) continue;
            JsonElement root;
            try {
                root = JsonParser.parseString(new String(e.getValue(), StandardCharsets.UTF_8));
            } catch (RuntimeException ex) {
                continue;
            }
            if (!(root instanceof JsonObject dim) || !(dim.get("type") instanceof JsonObject type)) continue;
            if (out == null) out = new LinkedHashMap<>(entries);
            String ns = m.group(1);
            String path = m.group(2);
            String typePath = "data/" + ns + "/dimension_type/" + path + ".json";
            String typeId = ns + ":" + path;
            if (entries.containsKey(typePath) || out.containsKey(typePath)) {
                typePath = "data/" + ns + "/dimension_type/" + path + "_inline.json";
                typeId = ns + ":" + path + "_inline";
            }
            type.remove("name");
            out.put(typePath, GSON.toJson(type).getBytes(StandardCharsets.UTF_8));
            dim.addProperty("type", typeId);
            out.put(name, GSON.toJson(dim).getBytes(StandardCharsets.UTF_8));
            stats.add("dimension_type_inline_extracted");
        }
        return out == null ? entries : out;
    }

    private static final java.util.regex.Pattern INLINE_DIMENSION = java.util.regex.Pattern.compile("data/([^/]+)/dimension/(.+)\\.json");

    /** Set while the jar of a mod from before 1.17 is converted ({@link #convertJar(Map, Stats, boolean)}). */
    private static final ThreadLocal<Boolean> BEFORE_RAW_ORES = ThreadLocal.withInitial(() -> false);

    /** {@link #convertJar(Map, Stats)} for a mod written for {@code beforeRawOres} versions: its recipes' ore inputs take the raw metal too. */
    public static Map<String, byte[]> convertJar(Map<String, byte[]> entries, Stats stats, boolean beforeRawOres) {
        BEFORE_RAW_ORES.set(beforeRawOres);
        try {
            return convertJar(entries, stats);
        } finally {
            BEFORE_RAW_ORES.set(false);
        }
    }

    /**
     * {@link #convertAll} for a whole jar: its own pack and every pack inside it ({@link JarPacks}). The Forge tags the jar's own pack ships count for the
     * packs inside it too.
     */
    public static Map<String, byte[]> convertJar(Map<String, byte[]> entries, Stats stats) {
        Set<String> outer = OWN_FORGE_TAGS.get();
        OWN_FORGE_TAGS.set(forgeTagNames(entries.keySet()));
        try {
            return JarPacks.convertEach(entries, pack -> convertAll(pack, stats));
        } finally {
            OWN_FORGE_TAGS.set(outer);
        }
    }

    /** Converts a whole set of entries (a jar's resources);{@code pack.mcmeta} is brought to the 1.21.1 formats, using what the set contains. */
    public static Map<String, byte[]> convertAll(Map<String, byte[]> entries, Stats stats) {
        entries = applyOverlays(entries, stats);
        // Patchouli books go where the Patchouli that will read them looks (patchouliReader): the native one and a hosted 1.20.1 one read contents
        // only from assets/ and throw on the pre-1.20 forms (PatchouliBooks1201.apply); a hosted 1.17 to 1.19.2 one reads both layouts; a hosted
        // 1.16 one reads only data/ in the jar (PatchouliBooks1201.toDataLayout)
        switch (patchouliReader()) {
            case ASSETS_ONLY -> entries = PatchouliBooks1201.apply(entries, stats);
            case DATA_ONLY -> entries = PatchouliBooks1201.toDataLayout(entries, stats);
            default -> { }
        }
        entries = inlineDimensionTypes(entries, stats);
        // 1.16 noise settings with the biomes of the dimensions that use them (an approximation: NoiseSettings1165)
        entries = NoiseSettings1165.applyAll(entries, stats);
        // 1.16 configured features (decorated chains) as configured + placed features, biomes listing placed ones
        entries = Worldgen1165.applyAll(entries, stats);
        boolean hasAssets = false;
        boolean hasData = false;
        for (String n : entries.keySet()) {
            if (n.startsWith("assets/")) hasAssets = true;
            else if (n.startsWith("data/")) hasData = true;
        }
        Map<String, byte[]> out = new LinkedHashMap<>();
        Set<String> outerTags = OWN_FORGE_TAGS.get();
        Set<String> ownTags = forgeTagNames(entries.keySet());
        ownTags.addAll(outerTags);
        OWN_FORGE_TAGS.set(ownTags);
        try {
        for (var e : entries.entrySet()) {
            String name = e.getKey();
            if (name.equals("pack.mcmeta")) {
                byte[] converted = packMcmeta(new String(e.getValue(), StandardCharsets.UTF_8), hasAssets, hasData);
                if (!java.util.Arrays.equals(converted, e.getValue())) stats.add("pack_format");
                out.put(name, converted);
                continue;
            }
            if (name.endsWith("/pack.mcmeta")) {   // a pack inside the jar (a built-in resource or data pack the mod adds through a pack finder)
                byte[] converted = packDescription(e.getValue());
                if (converted != e.getValue()) stats.add("pack_description");
                out.put(name, converted);
                continue;
            }
            if (name.startsWith("data/") || name.startsWith("assets/")) {
                List<Out> converted;
                try {
                    converted = convert(name, e.getValue(), stats);
                } catch (RuntimeException ex) {
                    // one file the converter cannot handle must not cost the pack: it keeps its bytes (and its mapped path), the count is reported
                    stats.add("convert_failed");
                    converted = List.of(new Out(mapPath(name), e.getValue()));
                }
                for (Out o : converted) {
                    if (o.path().equals(BUILTIN_EMPTY_LOOT_TABLE)) {
                        // 1.18.2-1.20.1 ignored a pack's minecraft:empty loot table ("Datapack tried to redefine ... ignoring"); 1.21.1 registers its own
                        // after the pack's tables and throws on the duplicate key, which stops the server's data pack load
                        stats.add("empty_loot_table_dropped");
                        continue;
                    }
                    byte[] previous = out.get(o.path());
                    out.put(o.path(), previous != null && o.path().contains("/tags/") ? mergeTags(previous, o.data()) : o.data());
                }
            } else {
                out.put(name, e.getValue());
            }
        }
        } finally {
            OWN_FORGE_TAGS.set(outerTags);
        }
        copyRemovedVanillaTags(out, stats);
        dropSelfTagReferences(out, stats);
        emptyTagsForUnknownReferences(out, stats);
        bannerPatternsOfMods(out, stats);
        removedVanillaModels(out, stats);
        return out;
    }

    /** The vanilla models these files name (a variant, a parent, an override) that 1.21.1 no longer has, as files of the jar ({@link VanillaModelShims}). */
    private static void removedVanillaModels(Map<String, byte[]> out, Stats stats) {
        Set<String> refs = new java.util.LinkedHashSet<>();
        for (var e : out.entrySet()) {
            String n = e.getKey();
            if (n.startsWith("assets/") && n.endsWith(".json") && (n.contains("/models/") || n.contains("/blockstates/"))) VanillaModelShims.collect(e.getValue(), refs);
        }
        for (int i = VanillaModelShims.add(refs, true, out); i > 0; i--) stats.add("vanilla_models");
    }

    /**
     * The {@code forge:} tag names (paths) the jar being converted ships ({@code data/forge/tags/<type>/<path>.json}), while {@link #convertAll} runs;
     * empty otherwise. A {@code "type": "forge:x"} value naming one of them is that tag (a mod's own data keyed by item tags), not a Forge id.
     */
    private static final ThreadLocal<Set<String>> OWN_FORGE_TAGS = ThreadLocal.withInitial(Set::of);

    static Set<String> forgeTagNames(java.util.Collection<String> entryNames) {
        Set<String> out = new java.util.HashSet<>();
        for (String n : entryNames) {
            if (!n.startsWith("data/forge/tags/") || !n.endsWith(".json")) continue;
            int type = n.indexOf('/', "data/forge/tags/".length());
            if (type > 0) out.add(n.substring(type + 1, n.length() - 5));
        }
        return out;
    }

    /**
     * Banner patterns were a static registry in 1.20.1 (a mod registered {@code new BannerPattern("hash")} in code) and are a data pack registry in 1.21.1, so a
     * mod's patterns do not exist there and every tag naming them (Botania's {@code pattern_item/*}) fails to load. The patterns of a mod are the banner textures
     * it ships ({@code assets/<ns>/textures/entity/banner/<name>.png}) and the entries of its {@code banner_pattern} tags: each one without a file of its own gets
     * {@code data/<ns>/banner_pattern/<name>.json} (the texture under the same id, the translation key the 1.20.1 language files used).
     */
    private static void bannerPatternsOfMods(Map<String, byte[]> out, Stats stats) {
        Set<String> wanted = new TreeSet<>();
        for (var e : out.entrySet()) {
            String n = e.getKey();
            if (n.startsWith("assets/") && n.endsWith(".png")) {
                String[] p = n.split("/", 3);
                String tail = p.length == 3 ? p[2] : "";
                if (p[1].equals("minecraft") || !tail.startsWith("textures/entity/banner/")) continue;
                wanted.add(p[1] + ":" + tail.substring("textures/entity/banner/".length(), tail.length() - 4));
            } else if (n.startsWith("data/") && n.endsWith(".json") && n.contains("/tags/banner_pattern/")) {
                try {
                    JsonElement values = JsonParser.parseString(new String(e.getValue(), StandardCharsets.UTF_8)).getAsJsonObject().get("values");
                    if (values == null || !values.isJsonArray()) continue;
                    for (JsonElement v : values.getAsJsonArray()) {
                        String id = v.isJsonPrimitive() ? v.getAsString() : v.isJsonObject() && v.getAsJsonObject().has("id") ? v.getAsJsonObject().get("id").getAsString() : null;
                        if (id != null && !id.startsWith("#") && id.contains(":") && !id.startsWith("minecraft:")) wanted.add(id);
                    }
                } catch (RuntimeException ex) {
                    // a tag file the game will reject by itself
                }
            }
        }
        for (String id : wanted) {
            int colon = id.indexOf(':');
            String ns = id.substring(0, colon), path = id.substring(colon + 1);
            String file = "data/" + ns + "/banner_pattern/" + path + ".json";
            if (out.containsKey(file)) continue;
            JsonObject o = new JsonObject();
            o.addProperty("asset_id", id);
            o.addProperty("translation_key", "block.minecraft.banner." + ns + "." + path.replace('/', '.'));
            out.put(file, bytes(o));
            stats.add("banner_patterns");
        }
    }

    /**
     * Pack overlays ({@code overlays.entries} of pack.mcmeta, 1.20.2+): directories whose files replace the pack's own for the pack formats they name. A pack
     * written for 1.20.x declares its newest format (Terralith: supported_formats [15, 41]) and ships the files that changed in the newer versions as overlays
     * (the particle, carver and block predicate formats of 1.20.5); 1.21.1 runs at format 48, outside every range, so none would apply. The overlays that
     * apply at the newest format the pack declares are merged into the pack here (a later entry wins) and the overlay directories and entries are removed;
     * the conversions above then bring the result to 1.21.1.
     */
    static Map<String, byte[]> applyOverlays(Map<String, byte[]> entries, Stats stats) {
        byte[] mcmeta = entries.get("pack.mcmeta");
        if (mcmeta == null) return entries;
        JsonObject root;
        try {
            JsonReader reader = new JsonReader(new StringReader(new String(mcmeta, StandardCharsets.UTF_8)));
            reader.setLenient(true);
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return entries;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            return entries;
        }
        if (!root.has("overlays") || !root.get("overlays").isJsonObject() || !root.getAsJsonObject("overlays").has("entries")
                || !root.getAsJsonObject("overlays").get("entries").isJsonArray()) return entries;
        JsonObject pack = root.has("pack") && root.get("pack").isJsonObject() ? root.getAsJsonObject("pack") : new JsonObject();
        int top = -1;
        if (pack.has("supported_formats")) top = formatRange(pack.get("supported_formats"))[1];
        if (top < 0 && pack.has("pack_format") && pack.get("pack_format").isJsonPrimitive()) top = pack.get("pack_format").getAsInt();
        if (top < 0) return entries;
        List<String> dirs = new ArrayList<>();
        List<String> applying = new ArrayList<>();
        for (JsonElement el : root.getAsJsonObject("overlays").getAsJsonArray("entries")) {
            if (!el.isJsonObject() || !el.getAsJsonObject().has("directory")) continue;
            JsonObject entry = el.getAsJsonObject();
            String dir = entry.get("directory").getAsString();
            if (dir.isEmpty()) continue;
            dirs.add(dir);
            int[] range = entry.has("formats") ? formatRange(entry.get("formats")) : new int[] {0, Integer.MAX_VALUE};
            if (range[0] <= top && top <= range[1]) applying.add(dir);
        }
        Map<String, byte[]> out = new LinkedHashMap<>();
        for (var e : entries.entrySet()) {
            boolean inOverlay = false;
            for (String d : dirs) if (e.getKey().startsWith(d + "/")) inOverlay = true;
            if (!inOverlay) out.put(e.getKey(), e.getValue());
        }
        for (String d : applying) {
            for (var e : entries.entrySet()) {
                if (!e.getKey().startsWith(d + "/")) continue;
                out.put(e.getKey().substring(d.length() + 1), e.getValue());
                stats.add("overlay_files");
            }
        }
        root.remove("overlays");
        pack.remove("supported_formats");
        out.put("pack.mcmeta", GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        return out;
    }

    /** {@code [min, max]} of a pack format range as pack.mcmeta writes it: a number, {@code [min, max]} or {@code {min_inclusive, max_inclusive}}. */
    private static int[] formatRange(JsonElement e) {
        if (e.isJsonPrimitive()) return new int[] {e.getAsInt(), e.getAsInt()};
        if (e.isJsonArray() && e.getAsJsonArray().size() == 2) return new int[] {e.getAsJsonArray().get(0).getAsInt(), e.getAsJsonArray().get(1).getAsInt()};
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            int lo = o.has("min_inclusive") ? o.get("min_inclusive").getAsInt() : o.has("min") ? o.get("min").getAsInt() : 0;
            int hi = o.has("max_inclusive") ? o.get("max_inclusive").getAsInt() : o.has("max") ? o.get("max").getAsInt() : Integer.MAX_VALUE;
            return new int[] {lo, hi};
        }
        return new int[] {-1, -1};
    }

    private static volatile Set<String> neoForgeTags;
    private static final Pattern TAG_KEY_REF = Pattern.compile("\"tag\"\\s*:\\s*\"#?c:([a-z0-9_./-]+)\"");
    private static final Pattern HASH_REF = Pattern.compile("\"#c:([a-z0-9_./-]+)\"");

    /** The {@code c:} tags NeoForge 1.21.1 ships ({@code <type>/<path>}), listed in {@code c-tags.txt}. */
    private static Set<String> neoForgeTags() {
        Set<String> r = neoForgeTags;
        if (r != null) return r;
        r = new java.util.HashSet<>();
        try (var in = org.kylebeep.legacyconnector.loader.transform.ForwardStage.D_1201.open("c-tags.txt")) {
            if (in != null) for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) if (!line.isBlank()) r.add(line.trim());
        } catch (java.io.IOException e) {
            // no list: every referenced tag gets an (empty) file, which merges with the real one
        }
        neoForgeTags = r;
        return r;
    }

    /**
     * A recipe, loot table or advancement that names a tag nobody defines does not load (the recipe fails to parse). Every {@code c:} tag the converted data
     * references that neither NeoForge nor this pack defines gets an empty tag file; a pack that does define it adds its values on top (tags merge).
     */
    private static void emptyTagsForUnknownReferences(Map<String, byte[]> out, Stats stats) {
        Map<String, Set<String>> wanted = new TreeMap<>();
        Set<String> defined = new java.util.HashSet<>();
        for (var e : out.entrySet()) {
            String n = e.getKey();
            if (!n.startsWith("data/") || !n.endsWith(".json")) continue;
            String[] p = n.split("/", 5);
            if (p.length < 5) continue;
            if (p[1].equals("c") && p[2].equals("tags")) {
                String rest = n.substring("data/c/tags/".length());
                defined.add(rest.substring(0, rest.length() - 5));
            }
            String kind = p[2];
            String[] types;
            if (kind.equals("recipe")) types = new String[] {"item"};
            else if (kind.equals("loot_table") || kind.equals("advancement")) types = new String[] {"item", "block"};
            else if (kind.equals("tags") && !p[3].equals("worldgen")) types = new String[] {p[3]};
            else continue;
            String text = new String(e.getValue(), StandardCharsets.UTF_8);
            if (text.indexOf("c:") < 0) continue;
            for (Pattern pat : new Pattern[] {TAG_KEY_REF, HASH_REF}) {
                Matcher m = pat.matcher(text);
                while (m.find()) {
                    boolean entryOfTag = kind.equals("tags");
                    // a "tag" key in a tag file is not a reference of that spelling; only "#c:" strings are
                    if (entryOfTag && pat == TAG_KEY_REF) continue;
                    for (String t : types) wanted.computeIfAbsent(t, k -> new java.util.TreeSet<>()).add(m.group(1));
                }
            }
        }
        Set<String> known = neoForgeTags();
        int added = 0;
        for (var e : wanted.entrySet()) {
            for (String path : e.getValue()) {
                String key = e.getKey() + "/" + path;
                if (known.contains(key) || defined.contains(key)) continue;
                out.put("data/c/tags/" + key + ".json", "{\"values\":[]}".getBytes(StandardCharsets.UTF_8));
                added++;
            }
        }
        for (int i = 0; i < added; i++) stats.add("empty_tags");
    }

    /**
     * A tag that names itself: the Forge tag {@code forge:claws} becomes {@code c:claws}, so a mod's {@code c:claws} that included {@code #forge:claws} (both
     * spellings, as 1.20.1 packs commonly wrote them) now includes itself. 1.21.1 sorts tags by their references and recurses without end on such an entry
     * (a StackOverflowError: the data packs fail and no world opens). The entry adds nothing, so it goes. Runs after tag files of one path were merged.
     */
    static void dropSelfTagReferences(Map<String, byte[]> out, Stats stats) {
        for (Map.Entry<String, byte[]> e : out.entrySet()) {
            String n = e.getKey();
            if (!n.startsWith("data/") || !n.endsWith(".json")) continue;
            int tags = n.indexOf("/tags/");
            if (tags < 0 || n.indexOf('/', 5) != tags) continue; // data/<ns>/tags/...
            String ns = n.substring(5, tags);
            String rest = n.substring(tags + 6, n.length() - 5);
            int typeEnd = rest.startsWith("worldgen/") ? rest.indexOf('/', 9) : rest.indexOf('/');
            if (typeEnd < 0) continue;
            String self = "#" + ns + ":" + rest.substring(typeEnd + 1);
            String text = new String(e.getValue(), StandardCharsets.UTF_8);
            if (!text.contains(self)) continue;
            try {
                JsonObject root = JsonParser.parseString(text).getAsJsonObject();
                if (!root.has("values") || !root.get("values").isJsonArray()) continue;
                JsonArray kept = new JsonArray();
                boolean dropped = false;
                for (JsonElement v : root.getAsJsonArray("values")) {
                    String id = v.isJsonPrimitive() ? v.getAsString()
                            : v.isJsonObject() && v.getAsJsonObject().has("id") ? v.getAsJsonObject().get("id").getAsString() : null;
                    if (self.equals(id)) dropped = true;
                    else kept.add(v);
                }
                if (!dropped) continue;
                root.add("values", kept);
                e.setValue(bytes(root));
                stats.add("self_tag_reference");
            } catch (RuntimeException ignored) {
                // not a tag object: left as it is
            }
        }
    }

    /**
     * Vanilla tags 1.21 removed whose contents NeoForge's convention tag holds ({@code minecraft:music_discs}: 1.21 has jukebox songs, NeoForge keeps
     * the discs in {@code c:music_discs}). A legacy mod's read of the old tag goes to the convention tag (the field and tag key rows), so the entries a
     * hosted jar's data adds to the old tag are added to the convention tag too. Keys: the 1.21.1 paths after {@link #mapPath}. Public: the runtime's
     * {@code ConventionTags1201} maps a key a mod builds by name with the same table. Also the vanilla tags that later versions only renamed.
     */
    public static final Map<String, String> REMOVED_VANILLA_TAGS = Map.of(
            "data/minecraft/tags/item/music_discs.json", "data/c/tags/item/music_discs.json",
            "data/minecraft/tags/item/tools.json", "data/c/tags/item/tools.json",
            "data/minecraft/tags/item/axolotl_tempt_items.json", "data/minecraft/tags/item/axolotl_food.json",
            "data/minecraft/tags/item/carpets.json", "data/minecraft/tags/item/wool_carpets.json",
            "data/minecraft/tags/block/carpets.json", "data/minecraft/tags/block/wool_carpets.json",
            "data/minecraft/tags/item/occludes_vibration_signals.json", "data/minecraft/tags/item/dampens_vibrations.json",
            "data/minecraft/tags/block/polar_bears_spawnable_on_in_frozen_ocean.json", "data/minecraft/tags/block/polar_bears_spawnable_on_alternate.json",
            "data/minecraft/tags/block/dirt_like.json", "data/minecraft/tags/block/dirt.json");

    /** {@link #REMOVED_VANILLA_TAGS} as references in data: {@code #minecraft:music_discs} to {@code #c:music_discs}. */
    private static final Map<String, String> RENAMED_TAGS = tagReferences();

    private static Map<String, String> tagReferences() {
        Map<String, String> out = new java.util.HashMap<>();
        for (var e : REMOVED_VANILLA_TAGS.entrySet()) out.put(tagReference(e.getKey()), tagReference(e.getValue()));
        return Map.copyOf(out);
    }

    private static String tagReference(String path) {
        String[] p = path.split("/", 5); // data, ns, tags, type, path.json
        return "#" + p[1] + ":" + p[4].substring(0, p[4].length() - ".json".length());
    }

    /**
     * Each converted file of a {@link #REMOVED_VANILLA_TAGS} tag also adds its entries to the convention tag: {@code replace} is false there (the old
     * tag's {@code replace: true} cleared vanilla's own entries of it, which the convention tag must keep), merged with a convention tag file of the jar.
     */
    static void copyRemovedVanillaTags(Map<String, byte[]> out, Stats stats) {
        for (var e : REMOVED_VANILLA_TAGS.entrySet()) {
            byte[] old = out.get(e.getKey());
            if (old == null) continue;
            JsonObject root;
            try {
                root = JsonParser.parseString(new String(old, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException notATag) {
                continue;
            }
            JsonObject copy = new JsonObject();
            copy.addProperty("replace", false);
            copy.add("values", root.has("values") && root.get("values").isJsonArray() ? root.getAsJsonArray("values").deepCopy() : new JsonArray());
            byte[] previous = out.get(e.getValue());
            out.put(e.getValue(), previous != null ? mergeTags(previous, bytes(copy)) : bytes(copy));
            stats.add("removed_vanilla_tag_copied");
        }
    }

    /** Two tag files that landed on one path (data/forge/tags/items/glass.json and data/forge/tags/items/glass_blocks.json both become c:glass_blocks): their values add up. */
    private static byte[] mergeTags(byte[] a, byte[] b) {
        try {
            JsonObject x = JsonParser.parseString(new String(a, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject y = JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray values = x.has("values") && x.get("values").isJsonArray() ? x.getAsJsonArray("values") : new JsonArray();
            if (y.has("values") && y.get("values").isJsonArray()) values.addAll(y.getAsJsonArray("values"));
            x.add("values", values);
            return bytes(x);
        } catch (RuntimeException e) {
            return b;
        }
    }

    /**
     * {@code pack.mcmeta}: 1.21.1 reads format 34 for resources and 48 for data. A mod pack that has both declares the data format and the whole
     * range as supported, which is what NeoForge's own pack does; the Forge-only {@code forge:*_pack_format} keys go.
     */
    public static byte[] packMcmeta(String json, boolean hasAssets, boolean hasData) {
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) return json.getBytes(StandardCharsets.UTF_8);
            JsonObject o = root.getAsJsonObject();
            JsonObject pack = o.has("pack") && o.get("pack").isJsonObject() ? o.getAsJsonObject("pack") : new JsonObject();
            pack.addProperty("pack_format", hasData ? 48 : 34);
            JsonArray range = new JsonArray();
            range.add(0);
            range.add(Integer.MAX_VALUE);
            pack.add("supported_formats", range);
            if (pack.has("description")) pack.add("description", lenientColors(pack.get("description")));
            pack.remove("forge:resource_pack_format");
            pack.remove("forge:data_pack_format");
            o.remove("forge:resource_pack_format");
            o.remove("forge:data_pack_format");
            o.add("pack", pack);
            return GSON.toJson(o).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            // lenient JSON with comments: a plain replacement of the number
            return json.replaceAll("(\"pack_format\"\\s*:\\s*)\\d+", "$1" + (hasData ? 48 : 34)).getBytes(StandardCharsets.UTF_8);
        }
    }

    /** The 16 named text colours; 1.20.1 also took {@code #RRGGBB}. */
    private static final Set<String> COLOR_NAMES = Set.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white");

    /**
     * The description of a pack inside the jar, read leniently as 1.20.1 did: an unknown colour name ({@code "grey"}) left the text uncoloured there, while
     * 1.21.1 rejects the whole pack metadata (the pack is missing, and a pack finder that hands the repository its null pack stops the game). The same
     * bytes come back when nothing changes.
     */
    static byte[] packDescription(byte[] data) {
        try {
            JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            if (!root.isJsonObject() || !root.getAsJsonObject().has("pack") || !root.getAsJsonObject().get("pack").isJsonObject()) return data;
            JsonObject pack = root.getAsJsonObject().getAsJsonObject("pack");
            if (!pack.has("description")) return data;
            JsonElement before = pack.get("description").deepCopy();
            JsonElement after = lenientColors(pack.get("description"));
            if (after.equals(before)) return data;
            pack.add("description", after);
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    /** A text component without the {@code color} values 1.20.1 ignored (neither a named colour nor {@code #RRGGBB}); changes objects in place. */
    static JsonElement lenientColors(JsonElement text) {
        if (text.isJsonArray()) {
            for (JsonElement part : text.getAsJsonArray()) lenientColors(part);
        } else if (text.isJsonObject()) {
            JsonObject o = text.getAsJsonObject();
            if (o.has("color") && o.get("color").isJsonPrimitive()) {
                String color = o.get("color").getAsString();
                if (!COLOR_NAMES.contains(color) && !color.matches("#[0-9a-fA-F]{6}")) o.remove("color");
            }
            for (String key : new String[] {"extra", "with"}) if (o.has(key)) lenientColors(o.get(key));
        }
        return text;
    }

    // ---- the file-level state ---------------------------------------------------------------------------------------------------

    public static final class Ctx {
        final Set<String> categories = new LinkedHashSet<>();
        /** The item of the loot entry being walked (its functions say whose NBT they set), or null when it is not one item. */
        String entryItem;

        public void hit(String category) {
            categories.add(category);
        }

        void flush(Stats stats) {
            for (String c : categories) stats.add(c);
        }
    }

    private static byte[] bytes(JsonElement e) {
        return GSON.toJson(e).getBytes(StandardCharsets.UTF_8);
    }

    // ---- generic pass: ids, tags, renamed ids -------------------------------------------------------------------------------------

    private static volatile Set<String> vanillaBlocks;

    /** The ids of the vanilla blocks of 1.21.1 (the lower-cased fields of Blocks); null when the member index is not available. */
    private static Set<String> vanillaBlocks() {
        Set<String> v = vanillaBlocks;
        if (v == null) {
            var m = org.kylebeep.legacyconnector.loader.transform.McMembers1201.get("net/minecraft/world/level/block/Blocks");
            if (m == null) return null;
            v = new java.util.HashSet<>();
            for (String f : m.fields()) {
                int colon = f.indexOf(':');
                if (colon > 0 && f.startsWith("L", colon + 1) && f.endsWith("Block;")) v.add("minecraft:" + f.substring(0, colon).toLowerCase(java.util.Locale.ROOT));
            }
            vanillaBlocks = v;
        }
        return v.isEmpty() ? null : v;
    }

    /**
     * A structure processor predicate naming a {@code minecraft:} block that does not exist: 1.20.1's block registry is a defaulted one and decoded the unknown
     * id to air; 1.21.1 fails the whole registry load (the server does not start). The id becomes air, as it was read.
     */
    private static void unknownVanillaBlockPredicate(JsonObject o, Ctx c) {
        if (!o.has("predicate_type") || !o.has("block") || !o.get("block").isJsonPrimitive()) return;
        String type = o.get("predicate_type").getAsString();
        if (!type.equals("minecraft:block_match") && !type.equals("minecraft:random_block_match")) return;
        String block = o.get("block").getAsString();
        if (!block.startsWith("minecraft:")) return;
        Set<String> known = vanillaBlocks();
        if (known == null || known.contains(block)) return;
        o.addProperty("block", "minecraft:air");
        c.hit("unknown_blocks");
    }

    /**
     * Vanilla parent models a 1.13 to 1.19.2 model may name that 1.19.3 split: the door templates became per-hinge ones (the old {@code door_bottom}
     * is {@code door_bottom_left}'s geometry, {@code _rh} the right hinge), with the same {@code bottom}/{@code top} texture slots; the mod's
     * blockstate keeps choosing the hinge and rotation as before.
     */
    private static final Map<String, String> VANILLA_PARENTS = Map.of("block/door_bottom", "block/door_bottom_left", "block/door_bottom_rh",
            "block/door_bottom_right", "block/door_top", "block/door_top_left", "block/door_top_rh", "block/door_top_right");

    /**
     * Vanilla textures a model may name that 1.20.2 to 1.21.1 moved (1.21.1 has no texture under the old name); keys are paths without namespace. The
     * player skin moved under {@code entity/player/wide/} in 1.20.2.
     */
    private static final Map<String, String> VANILLA_TEXTURES = Map.ofEntries(Map.entry("block/grass", "block/short_grass"),
            Map.entry("entity/steve", "entity/player/wide/steve"), Map.entry("item/scute", "item/turtle_scute"), Map.entry("item/sign", "item/oak_sign"),
            Map.entry("item/cactus_green", "item/green_dye"), Map.entry("item/rose_red", "item/red_dye"), Map.entry("item/dandelion_yellow", "item/yellow_dye"),
            Map.entry("item/ruby", "item/emerald"),
            // 1.13.2 (the smooth stone slab was the stone slab) and up to 1.16.5 (the dirt path was the grass path)
            Map.entry("block/stone_slab_top", "block/smooth_stone"), Map.entry("block/stone_slab_side", "block/smooth_stone_slab_side"),
            Map.entry("block/grass_path_top", "block/dirt_path_top"), Map.entry("block/grass_path_side", "block/dirt_path_side"));
    /** Forge's textures that NeoForge ships under its own namespace ({@code forge:white}, the plain white sprite, is {@code neoforge:white}). */
    private static final java.util.Set<String> LOADER_TEXTURES = java.util.Set.of("white", "block/milk_still", "block/milk_flowing", "item/mask/bucket_fluid",
            "item/mask/bucket_fluid_cover", "item/mask/bucket_fluid_drip", "item/mask/bucket_fluid_cover_drip");

    /** The 1.21.1 name of a texture reference a 1.20.1-or-older model may use ({@code block/grass}, {@code minecraft:entity/steve}, {@code forge:white}), or null. */
    public static String renamedTexture(String ref) {
        if (ref.startsWith("forge:") && LOADER_TEXTURES.contains(ref.substring(6))) return "neoforge:" + ref.substring(6);
        boolean prefixed = ref.startsWith("minecraft:");
        String renamed = VANILLA_TEXTURES.get(prefixed ? ref.substring(10) : ref);
        return renamed == null ? null : prefixed ? "minecraft:" + renamed : renamed;
    }

    /** A model's {@code textures} entries (also those of its loader's parts and children) naming a moved texture get the new name. */
    private static void vanillaTextureRenames(JsonObject model, Ctx c) {
        for (Map.Entry<String, JsonElement> e : model.entrySet()) {
            JsonElement v = e.getValue();
            if (v.isJsonObject() && e.getKey().equals("textures")) {
                JsonObject textures = v.getAsJsonObject();
                for (String k : new ArrayList<>(textures.keySet())) {
                    JsonElement t = textures.get(k);
                    if (!t.isJsonPrimitive() || !t.getAsJsonPrimitive().isString()) continue;
                    String renamed = renamedTexture(t.getAsString());
                    if (renamed == null) continue;
                    textures.addProperty(k, renamed);
                    c.hit("vanilla_texture");
                }
            } else if (v.isJsonObject()) {
                vanillaTextureRenames(v.getAsJsonObject(), c);
            } else if (v.isJsonArray() && !e.getKey().equals("elements")) {
                for (JsonElement x : v.getAsJsonArray()) if (x.isJsonObject()) vanillaTextureRenames(x.getAsJsonObject(), c);
            }
        }
    }

    /**
     * Forge 1.20.1 read the children of an intersection (and the two sides of a difference) ingredient with the general ingredient reader, so a child could be
     * an array (a union of items and tags); NeoForge 1.21.1 reads them as single ingredients. The array becomes a {@code neoforge:compound}.
     */
    private static void wrapIngredientArrays(JsonObject o, Ctx c) {
        JsonElement type = o.get("type");
        if (type == null || !type.isJsonPrimitive()) return;
        String t = type.getAsString();
        if (t.equals("neoforge:intersection") && o.get("children") instanceof JsonArray kids) {
            for (int i = 0; i < kids.size(); i++) if (kids.get(i).isJsonArray()) { kids.set(i, compound(kids.get(i).getAsJsonArray())); c.hit("forge_ids"); }
        } else if (t.equals("neoforge:difference")) {
            for (String side : new String[] {"base", "subtracted"}) if (o.get(side) instanceof JsonArray a) { o.add(side, compound(a)); c.hit("forge_ids"); }
        }
    }

    private static JsonObject compound(JsonArray children) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "neoforge:compound");
        o.add("children", children);
        return o;
    }

    /**
     * Forge's {@code forge:multi-layer} model loader drew each of its {@code layers} (render layer name -> model) in that render layer; NeoForge 1.21.1
     * has no such loader. Since Forge 1.19 a model may name its own render type, so the same model is a {@code neoforge:composite} whose children are
     * the layers, each with {@code render_type} set to the layer's name. A layer that already names its own render type keeps it. Forge's loader
     * (1.16 to 1.18) read only the chunk layer names ({@code solid}, {@code cutout}, {@code cutout_mipped}, {@code translucent}, {@code tripwire})
     * and ignored any other key under {@code layers} (a mod's {@code base} or stray {@code textures}): those are left out, never drawn in a render
     * type that does not exist.
     */
    private static final java.util.Set<String> CHUNK_LAYERS = java.util.Set.of("solid", "cutout", "cutout_mipped", "translucent", "tripwire");

    static void multiLayerToComposite(JsonObject model, Ctx c) {
        if (!(model.get("loader") instanceof JsonPrimitive p) || !p.isString()) return;
        String loader = p.getAsString();
        if (!loader.equals("forge:multi-layer") && !loader.equals("neoforge:multi-layer")) return;
        if (!(model.get("layers") instanceof JsonObject layers)) return;
        JsonObject children = new JsonObject();
        for (Map.Entry<String, JsonElement> layer : layers.entrySet()) {
            JsonObject child;
            if (layer.getValue() instanceof JsonObject o) {
                child = o;
            } else if (layer.getValue() instanceof JsonPrimitive s && s.isString()) {
                child = new JsonObject();
                child.addProperty("parent", s.getAsString());
            } else {
                continue;
            }
            String name = layer.getKey().toLowerCase(java.util.Locale.ROOT);
            if (!CHUNK_LAYERS.contains(name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name)) {
                c.hit("multi_layer_unknown_layer");
                continue;
            }
            if (!child.has("render_type")) child.addProperty("render_type", name.contains(":") ? name : "minecraft:" + name);
            children.add(layer.getKey(), child);
        }
        model.remove("layers");
        model.addProperty("loader", "neoforge:composite");
        model.add("children", children);
        c.hit("model_loader");
    }

    /**
     * Forge 1.16 to 1.18's {@code forge:composite} model named its sub-models {@code parts}; Forge 1.19 and NeoForge call them {@code children} (the
     * loader id itself is renamed by the generic pass). A composite with parts and no children gets them as its children.
     */
    static void compositeParts(JsonObject model, Ctx c) {
        if (!(model.get("loader") instanceof JsonPrimitive p) || !p.isString()) return;
        String loader = p.getAsString();
        if (!loader.equals("forge:composite") && !loader.equals("neoforge:composite")) return;
        if (!(model.get("parts") instanceof JsonObject parts) || model.has("children")) return;
        model.remove("parts");
        model.add("children", parts);
        c.hit("model_loader");
    }

    /** Walks any JSON: {@code forge:} type/loader/condition ids, {@code forge:} tags, renamed ids, {@code forge_data}, model parents. */
    private static void generic(JsonElement e, Ctx c, boolean model) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            neoforgeConditions(o, c);
            // Forge was a mod of its own id, which its conditions could ask for
            if (!model && isString(o.get("type")) && isString(o.get("modid")) && o.get("modid").getAsString().equals("forge")
                    && o.get("type").getAsString().matches("(neo)?forge:mod_loaded")) o.addProperty("modid", "neoforge");
            if (!model) unknownVanillaBlockPredicate(o, c);
            for (String k : new ArrayList<>(o.keySet())) {
                JsonElement v = o.get(k);
                if (k.toLowerCase(java.util.Locale.ROOT).contains("command")) {
                    o.add(k, commandValues(v, c));
                    continue;
                }
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    String s = v.getAsString();
                    String r = s;
                    if (!model && k.equals("type") && s.startsWith("forge:") && OWN_FORGE_TAGS.get().contains(s.substring(6))) {
                        // a mod's own data keyed by item tags names one the jar ships ("type": "forge:raw_beef"): the tag in its converted name
                        r = mapTag(s);
                        c.hit("forge_tags");
                    } else if ((k.equals("type") || k.equals("loader") || k.equals("condition")) && s.startsWith("forge:")) {
                        r = mapForgeId(s);
                        c.hit(model && k.equals("loader") ? "model_loader" : "forge_ids");
                    } else if (k.equals("parent") && model && s.startsWith("forge:")) {
                        r = "neoforge:" + s.substring(6);
                        c.hit("model_loader");
                    } else if (k.equals("parent") && model && VANILLA_PARENTS.containsKey(s.startsWith("minecraft:") ? s.substring(10) : s)) {
                        r = "minecraft:" + VANILLA_PARENTS.get(s.startsWith("minecraft:") ? s.substring(10) : s);
                        c.hit("vanilla_parent");
                    } else if (k.equals("tag") && (s.startsWith("forge:") || s.startsWith("#forge:"))) {
                        r = mapTag(s);
                        c.hit("forge_tags");
                    } else if (k.equals("attribute") && !mapAttributeId(s).equals(s)) {
                        r = mapAttributeId(s);
                        c.hit("attribute_ids");
                    } else if (!model) {
                        r = mapValue(s, c);
                    }
                    if (!r.equals(s)) o.addProperty(k, r);
                } else {
                    generic(v, c, model);
                }
            }
            if (!model) {
                // maps keyed by a registry id (an id-to-modifier mapping): a key that is a renamed id is renamed too
                for (Map.Entry<String, String> rename : RENAMED_IDS.entrySet()) {
                    if (o.has(rename.getKey()) && !o.has(rename.getValue())) {
                        o.add(rename.getValue(), o.remove(rename.getKey()));
                        c.hit("renamed_ids");
                    }
                }
                // a map keyed by attribute id ({"forge:reach_distance": [modifiers]}): Forge's attribute ids are renamed (keys of other namespaces stay)
                for (String k : new ArrayList<>(o.keySet())) {
                    if (!k.startsWith("forge:")) continue;
                    String r = mapAttributeId(k);
                    if (!r.equals(k) && !o.has(r)) {
                        o.add(r, o.remove(k));
                        c.hit("attribute_ids");
                    }
                }
            }
            if (!model) conditionsInOrder(o, c);
            wrapIngredientArrays(o, c);
            if (o.has("forge_data")) {
                JsonElement v = o.remove("forge_data");
                o.add("neoforge_data", v);
                c.hit("model_loader");
            }
        } else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonElement v = a.get(i);
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    if (!model) {
                        String s = v.getAsString();
                        String r = mapValue(s, c);
                        if (!r.equals(s)) a.set(i, new JsonPrimitive(r));
                    }
                } else {
                    generic(v, c, model);
                }
            }
        }
    }

    /**
     * A single component inside an array is semantically identical to the
     * component object itself. Normalize this legacy form in Palladium's
     * name_change abilities so the 1.21.1 component codec receives the same
     * value without constructing an unnecessary array-backed sibling chain.
     */
    private static void palladiumPower(JsonObject power, Ctx c) {
        if (!power.has("abilities") || !power.get("abilities").isJsonObject()) return;
        JsonObject abilities = power.getAsJsonObject("abilities");
        for (Map.Entry<String, JsonElement> entry : new ArrayList<>(abilities.entrySet())) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject ability = entry.getValue().getAsJsonObject();
            if (!ability.has("type") || !ability.get("type").isJsonPrimitive()
                    || !ability.get("type").getAsString().equals("palladium:name_change")) continue;
            for (String property : List.of("name", "name_cached")) {
                JsonElement value = ability.get(property);
                if (value != null && value.isJsonArray() && value.getAsJsonArray().size() == 1) {
                    ability.add(property, value.getAsJsonArray().get(0));
                    c.hit("palladium_component_arrays");
                }
            }
        }
    }


    /**
     * Forge worldgen resources use a literal "forge:conditions" object key.
     * NeoForge reads the same condition list from "neoforge:conditions".
     * When both forms exist, retain every condition by appending the legacy
     * entries to the modern array; preserve malformed/conflicting shapes.
     */
    private static void neoforgeConditions(JsonObject o, Ctx c) {
        JsonElement legacy = o.remove("forge:conditions");
        if (legacy == null) return;

        JsonElement modern = o.get("neoforge:conditions");
        if (modern == null) {
            o.add("neoforge:conditions", legacy);
            c.hit("forge_conditions");
        } else if (legacy.isJsonArray() && modern.isJsonArray()) {
            JsonArray merged = new JsonArray();
            merged.addAll(modern.getAsJsonArray());
            merged.addAll(legacy.getAsJsonArray());
            o.add("neoforge:conditions", merged);
            c.hit("forge_conditions_merged");
        } else {
            // Do not discard either representation when their shapes conflict.
            o.add("forge:conditions", legacy);
            c.hit("forge_conditions_conflict");
        }
    }

    /**
     * A Lithostitched worldgen modifier's predicate as a NeoForge condition. Lithostitched 1.20.1 decoded the predicate first and skipped the modifier when
     * it was false, while 1.21.1 decodes the whole file (its processor list or feature references to an absent mod stay unbound and fail the registry
     * load). Every predicate kind of that version depends only on which mods are loaded ({@code mod_loaded}, {@code all_of}, {@code any_of}, {@code not},
     * {@code true}), so the same predicate as a NeoForge condition ({@code mod_loaded}, {@code and}, {@code or}, {@code not}, {@code true}) makes the loader
     * skip the file exactly when the modifier would have been skipped. A kind this does not know is left to the mod: inside {@code all_of} it is dropped
     * (the rest is still required), anywhere else no condition is derived from the branch that holds it.
     */
    private static void modLoadedPredicate(JsonObject o, Ctx c) {
        if (!o.has("predicate") || !o.get("predicate").isJsonObject()) return;
        JsonObject cond = predicateCondition(o.getAsJsonObject("predicate"), 0);
        if (cond == null || "neoforge:true".equals(cond.get("type").getAsString())) return;
        JsonArray conditions = o.has("neoforge:conditions") && o.get("neoforge:conditions").isJsonArray() ? o.getAsJsonArray("neoforge:conditions") : new JsonArray();
        if (cond.get("type").getAsString().equals("neoforge:and")) conditions.addAll(cond.getAsJsonArray("values"));
        else conditions.add(cond);
        o.add("neoforge:conditions", conditions);
        c.hit("forge_conditions");
    }

    /** The NeoForge condition of a Lithostitched modifier predicate, or null when it holds a kind with no static answer (see {@link #modLoadedPredicate}). */
    static JsonObject predicateCondition(JsonObject predicate, int depth) {
        if (depth > 16 || !predicate.has("type") || !predicate.get("type").isJsonPrimitive()) return null;
        String type = predicate.get("type").getAsString();
        if (!type.contains(":")) type = "lithostitched:" + type;
        JsonObject out = new JsonObject();
        switch (type) {
            case "lithostitched:mod_loaded" -> {
                if (!predicate.has("mod_id") || !predicate.get("mod_id").isJsonPrimitive()) return null;
                out.addProperty("type", "neoforge:mod_loaded");
                out.addProperty("modid", predicate.get("mod_id").getAsString());
            }
            case "lithostitched:true" -> out.addProperty("type", "neoforge:true");
            case "lithostitched:not" -> {
                if (!predicate.has("predicate") || !predicate.get("predicate").isJsonObject()) return null;
                JsonObject inner = predicateCondition(predicate.getAsJsonObject("predicate"), depth + 1);
                if (inner == null) return null;
                out.addProperty("type", "neoforge:not");
                out.add("value", inner);
            }
            case "lithostitched:all_of", "lithostitched:any_of" -> {
                boolean all = type.endsWith("all_of");
                if (!predicate.has("predicates") || !predicate.get("predicates").isJsonArray()) return null;
                JsonArray values = new JsonArray();
                for (JsonElement p : predicate.getAsJsonArray("predicates")) {
                    JsonObject inner = p.isJsonObject() ? predicateCondition(p.getAsJsonObject(), depth + 1) : null;
                    if (inner == null) {
                        if (all) continue;   // the others are still required
                        return null;         // an unknown alternative may be the true one
                    }
                    values.add(inner);
                }
                if (all && values.isEmpty()) {
                    out.addProperty("type", "neoforge:true");
                    return out;
                }
                out.addProperty("type", all ? "neoforge:and" : "neoforge:or");
                out.add("values", values);
            }
            default -> {
                return null;
            }
        }
        return out;
    }

    /** Converts legacy function identifiers and fields inside item-modifier JSON resources. */
    private static void itemModifier(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            splitSetNbt(e.getAsJsonArray(), c);
            for (JsonElement child : e.getAsJsonArray()) itemModifier(child, c);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        if (o.has("function") && o.get("function").isJsonPrimitive()) {
            String function = o.get("function").getAsString();
            renameEntityTarget(o, ENTITY_TARGET_FUNCTIONS.get(id(function)), c);
            if (function.equals("minecraft:set_nbt")) {
                o.addProperty("function", setNbt(o.get("tag"), null));
                c.hit("item_modifier");
            } else if (function.equals("minecraft:set_lore")) {
                JsonElement replace = o.remove("replace");
                if (!o.has("mode")) {
                    boolean replaceAll = replace != null && replace.isJsonPrimitive()
                            && replace.getAsJsonPrimitive().isBoolean() && replace.getAsBoolean();
                    o.addProperty("mode", replaceAll ? "replace_all" : "append");
                }
                c.hit("item_modifier");
            }
        }
        for (Map.Entry<String, JsonElement> child : new ArrayList<>(o.entrySet())) {
            itemModifier(child.getValue(), c);
        }
    }

    /** Converts command strings embedded in Palladium power JSON with the same dialect migration as .mcfunction files. */
    private static JsonElement commandValues(JsonElement value, Ctx c) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            String source = value.getAsString();
            String migrated = FunctionConverter1201.convertCommand(source);
            if (!migrated.equals(source)) c.hit("command_payloads");
            return new JsonPrimitive(migrated);
        }
        if (value.isJsonArray()) {
            JsonArray converted = new JsonArray();
            for (JsonElement child : value.getAsJsonArray()) converted.add(commandValues(child, c));
            return converted;
        }
        if (value.isJsonObject()) {
            JsonObject converted = new JsonObject();
            for (Map.Entry<String, JsonElement> child : value.getAsJsonObject().entrySet()) {
                converted.add(child.getKey(), commandValues(child.getValue(), c));
            }
            return converted;
        }
        return value;
    }

    private static String mapValue(String s, Ctx c) {
        if (s.startsWith("#forge:")) {
            c.hit("forge_tags");
            return mapTag(s);
        }
        String renamed = RENAMED_IDS.get(s);
        if (renamed == null) renamed = s.startsWith("#") ? RENAMED_TAGS.get(s) : RENAMED_TAGS.containsKey("#" + s) ? RENAMED_TAGS.get("#" + s).substring(1) : null;
        if (renamed != null) {
            c.hit("renamed_ids");
            return renamed;
        }
        return s;
    }

    // ---- conditions ---------------------------------------------------------------------------------------------------------------

    /** A top-level {@code conditions} (Forge's) is {@code neoforge:conditions} in NeoForge; the condition types are renamed by the generic pass. */
    private static void conditionsKey(JsonObject o, Ctx c) {
        if (o.has("conditions") && o.get("conditions").isJsonArray() && !o.has("neoforge:conditions")) {
            JsonElement v = o.remove("conditions");
            o.add("neoforge:conditions", v);
            c.hit("recipe_conditions");
        }
    }

    /**
     * A top-level {@code global_conditions} list: a library format that skipped any data JSON (loot tables, recipes...) whose Forge conditions fail. The
     * library applied it in a hook on {@code SimplePreparableReloadListener}, which 1.21.1 no longer uses for loot tables (they load as a registry), so a
     * loot table of an absent mod fails to decode instead of being skipped. NeoForge's {@code neoforge:conditions} does the same for every data file; the
     * entries join it (all must pass, as before). Only a list of condition objects (each with a {@code type}) counts.
     */
    static void globalConditions(JsonObject o, Ctx c) {
        conditionList(o, "global_conditions", c);
    }

    /**
     * Fabric API's resource conditions that have another id in 1.21.1: {@code any_mod_loaded} is {@code any_mods_loaded}, the tag checks per kind are one with the
     * registry named. An unknown id fails the whole file. The other ids and their fields stayed.
     */
    static void fabricConditions(JsonElement e, Ctx c) {
        if (e instanceof JsonArray list) for (JsonElement x : list) fabricConditions(x, c);
        if (!(e instanceof JsonObject o)) return;
        fabricConditions(o.get("value"), c);
        fabricConditions(o.get("values"), c);
        if (!(o.get("condition") instanceof JsonPrimitive id) || !id.isString()) return;
        switch (id.getAsString()) {
            case "fabric:any_mod_loaded" -> o.addProperty("condition", "fabric:any_mods_loaded");
            case "fabric:item_tags_populated", "fabric:block_tags_populated", "fabric:fluid_tags_populated" -> {
                String kind = id.getAsString().substring("fabric:".length());
                o.addProperty("condition", "fabric:tags_populated");
                o.addProperty("registry", "minecraft:" + kind.substring(0, kind.indexOf('_')));
            }
            default -> {
                return;
            }
        }
        c.hit("fabric_conditions");
    }

    /**
     * Fabric API too tested the conditions one after the other and looked a type up only when it was reached; 1.21.1's reads the list as a whole and loads the
     * file as if it had no conditions when a type is unknown. A list with a type that is not Fabric API's own becomes the layer's one condition (runtime:
     * {@code FabricConditions.registerInOrder}).
     */
    static void fabricConditionsInOrder(JsonObject o, Ctx c) {
        if (!(o.get("fabric:load_conditions") instanceof JsonArray list) || !foreignFabricCondition(list)) return;
        JsonObject inOrder = new JsonObject();
        inOrder.addProperty("condition", "legacyconnector:in_order");
        inOrder.add("conditions", list);
        JsonArray one = new JsonArray();
        one.add(inOrder);
        o.add("fabric:load_conditions", one);
        c.hit("fabric_conditions_in_order");
    }

    private static boolean foreignFabricCondition(JsonElement e) {
        if (e instanceof JsonArray list) {
            for (JsonElement x : list) if (foreignFabricCondition(x)) return true;
            return false;
        }
        if (!(e instanceof JsonObject o)) return false;
        if (o.get("condition") instanceof JsonPrimitive id && id.isString() && id.getAsString().indexOf(':') > 0 && !id.getAsString().startsWith("fabric:")) return true;
        return foreignFabricCondition(o.get("value")) || foreignFabricCondition(o.get("values"));
    }

    /**
     * Forge tested the conditions of a file one after the other and stopped at the first that did not hold, so a list may name, behind {@code mod_loaded},
     * a condition type of that other mod. NeoForge reads the whole list first and fails the file on a type nobody registered. Such a list (a type that is
     * neither Forge's nor the first) becomes the layer's one condition that reads them in order (runtime: {@code ConditionsInOrder1201}).
     */
    private static void conditionsInOrder(JsonObject o, Ctx c) {
        if (!(o.get("neoforge:conditions") instanceof JsonArray list) || list.size() < 2) return;
        boolean foreign = false;
        for (int i = 1; i < list.size() && !foreign; i++) foreign = foreignCondition(list.get(i));
        if (!foreign) return;
        JsonObject inOrder = new JsonObject();
        inOrder.addProperty("type", "legacyconnector:in_order");
        inOrder.add("conditions", list);
        JsonArray one = new JsonArray();
        one.add(inOrder);
        o.add("neoforge:conditions", one);
        c.hit("conditions_in_order");
    }

    /** Whether a condition, or one inside it, is of a mod's own type. */
    private static boolean foreignCondition(JsonElement e) {
        if (e instanceof JsonArray list) {
            for (JsonElement x : list) if (foreignCondition(x)) return true;
            return false;
        }
        if (!(e instanceof JsonObject o)) return false;
        if (isString(o.get("type"))) {
            String type = o.get("type").getAsString();
            if (type.indexOf(':') > 0 && !type.startsWith("neoforge:") && !type.startsWith("forge:")) return true;
        }
        return foreignCondition(o.get("value")) || foreignCondition(o.get("values"));
    }

    /** A top-level list of condition objects under {@code key} joins {@code neoforge:conditions} (all must pass). */
    private static void conditionList(JsonObject o, String key, Ctx c) {
        if (!(o.get(key) instanceof JsonArray list) || list.isEmpty()) return;
        for (JsonElement e : list) {
            if (!(e instanceof JsonObject cond) || !(cond.get("type") instanceof JsonPrimitive t) || !t.isString()) return;
        }
        o.remove(key);
        JsonArray conditions = o.get("neoforge:conditions") instanceof JsonArray existing ? existing : new JsonArray();
        conditions.addAll(list);
        o.add("neoforge:conditions", conditions);
        c.hit("forge_conditions");
    }

    /** On the first file of a conditional recipe or advancement: how many branches there are (runtime {@code ConditionalChoices1201}). */
    public static final String CHOICES_KEY = "legacyconnector:choices";
    /** On each further file: the path of the first, whose id it gets when it is the first branch whose conditions hold. */
    public static final String CHOICE_OF_KEY = "legacyconnector:choice_of";

    /**
     * Forge read a conditional file as its first branch whose conditions hold, under the file's own id. The branches become {@code name.json},
     * {@code name_alt1.json}, ..., marked as belonging together: conditions are known only while the data is loaded.
     */
    private static void choices(String path, List<JsonObject> choices, List<Out> outs) {
        String name = path.substring(0, path.length() - 5);
        for (int i = 0; i < choices.size(); i++) {
            JsonObject choice = choices.get(i);
            if (choices.size() > 1) {
                if (i == 0) choice.addProperty(CHOICES_KEY, choices.size());
                else choice.addProperty(CHOICE_OF_KEY, name.substring(name.lastIndexOf('/') + 1));
            }
            outs.add(new Out(i == 0 ? path : name + "_alt" + i + ".json", bytes(choice)));
        }
    }

    // ---- recipes ------------------------------------------------------------------------------------------------------------------

    private static List<Out> recipe(String path, JsonObject o, Ctx c) {
        List<Out> outs = new ArrayList<>();
        String type = o.has("type") && o.get("type").isJsonPrimitive() ? o.get("type").getAsString() : "";
        if ((type.equals("forge:conditional") || type.equals("neoforge:conditional")) && o.has("recipes") && o.get("recipes").isJsonArray()) {
            // 1.21 has no conditional recipe: every branch is a recipe of its own with the branch's conditions, and the runtime takes the first that holds
            c.hit("recipe_conditional");
            JsonArray branches = o.getAsJsonArray("recipes");
            List<JsonObject> choices = new ArrayList<>();
            for (JsonElement b : branches) {
                if (!b.isJsonObject() || !b.getAsJsonObject().has("recipe") || !b.getAsJsonObject().get("recipe").isJsonObject()) continue;
                JsonObject branch = b.getAsJsonObject();
                JsonObject r = branch.getAsJsonObject("recipe");
                if (branch.has("conditions")) {
                    r.remove("conditions");
                    r.add("conditions", branch.get("conditions"));
                }
                Ctx bc = new Ctx();
                JsonObject original = keepsOriginal(r) ? r.deepCopy() : null;
                recipeBody(r, bc);
                generic(r, bc, false);
                keepOriginal(r, original, bc);
                rawOreInputs(r, bc);
                c.categories.addAll(bc.categories);
                choices.add(r);
            }
            choices(path, choices, outs);
            // a conditional recipe without any usable branch is nothing at all (1.21.1 has no such serializer, so the file would fail to parse)
            return outs;
        }
        JsonObject original = keepsOriginal(o) ? o.deepCopy() : null;
        recipeBody(o, c);
        generic(o, c, false);
        keepOriginal(o, original, c);
        rawOreInputs(o, c);
        outs.add(new Out(path, bytes(o)));
        return outs;
    }

    /**
     * The key under which a reshaped recipe of a mod's type keeps its original form. Whether that type's serializer is a 1.21.1 one (a native build of the
     * mod: it reads the reshaped form and ignores this key) or the hosted legacy mod's own {@code fromJson} (it reads {@code "item"}, {@code processingTime},
     * a bare result name ...) is not known per jar: the hosted serializer is handed the original ({@code RecipeCompat.legacyView}), the native one the
     * reshaped recipe. Before, a hosted Create, Productive Bees ... could not read its own recipes (Missing item, expected to find a string).
     */
    public static final String ORIGINAL_KEY = "legacyconnector:original";

    /** A recipe of a mod's own type (vanilla's and NeoForge's serializers are always 1.21.1's). */
    private static boolean keepsOriginal(JsonObject o) {
        if (!(o.get("type") instanceof JsonPrimitive p) || !p.isString()) return false;
        String type = p.getAsString();
        int colon = type.indexOf(':');
        if (colon <= 0) return false;
        String ns = type.substring(0, colon);
        return !ns.equals("minecraft") && !ns.equals("forge") && !ns.equals("neoforge");
    }

    /** Adds {@code original} (the same value mappings applied, without its conditions, which the reshaped recipe carries) when the conversion reshaped it. */
    private static void keepOriginal(JsonObject converted, JsonObject original, Ctx c) {
        if (original == null) return;
        generic(original, new Ctx(), false);
        for (String k : new String[] {"conditions", "forge:conditions", "neoforge:conditions"}) original.remove(k);
        JsonObject compare = converted.deepCopy();
        compare.remove("neoforge:conditions");
        if (compare.equals(original)) return;
        converted.add(ORIGINAL_KEY, original);
        c.hit("recipe_original_kept");
    }

    /** The tags a pre-1.17 recipe's ore input is renamed to; the runtime fills them ({@code RawOreIngredients1165}). */
    private static final Map<String, String> OLD_ORE_TAGS = Map.of("c:ores/iron", "legacyconnector:old_ores/iron",
            "c:ores/gold", "legacyconnector:old_ores/gold", "c:ores/copper", "legacyconnector:old_ores/copper");
    /** Recipe keys that hold no input: what comes out, and the conditions. */
    private static final Set<String> NOT_INPUTS = Set.of("conditions", "neoforge:conditions", "forge:conditions", "result", "results", "output",
            "outputs", "secondary", "secondaries");

    /**
     * 1.17 made iron and gold ore drop raw metal. A mod from before has no recipe that takes it, so its crushers refused what mining now gives: where
     * such a recipe takes the ore, it takes the raw metal too. Only this mod's recipes; the ore tags themselves are not touched.
     */
    private static void rawOreInputs(JsonElement e, Ctx c) {
        if (!BEFORE_RAW_ORES.get()) return;
        if (e instanceof JsonArray a) {
            for (JsonElement inner : a) rawOreInputs(inner, c);
        } else if (e instanceof JsonObject o) {
            for (String k : new ArrayList<>(o.keySet())) {
                if (NOT_INPUTS.contains(k)) continue;
                if (k.equals("tag") && o.get(k) instanceof JsonPrimitive p && p.isString() && OLD_ORE_TAGS.containsKey(p.getAsString())) {
                    o.addProperty(k, OLD_ORE_TAGS.get(p.getAsString()));
                    c.hit("raw_ore_inputs");
                } else {
                    rawOreInputs(o.get(k), c);
                }
            }
        }
    }

    private static void recipeBody(JsonObject o, Ctx c) {
        conditionsKey(o, c);
        String type = o.has("type") && o.get("type").isJsonPrimitive() ? o.get("type").getAsString() : "";
        boolean vanilla = !type.contains(":") || type.startsWith("minecraft:");
        if (CreateRecipes1201.handles(type)) {
            CreateRecipes1201.convert(o, type, c);
            return;
        }
        if (org.kylebeep.legacyconnector.loader.resource.compat.LibraryRecipes1201.handles(type)) {
            org.kylebeep.legacyconnector.loader.resource.compat.LibraryRecipes1201.convert(o, type, c);
            return;
        }
        // a mod's wrapper of the shaped recipe (Mekanism's mek_data, Mystical Agriculture's own types) reads the vanilla shape: same conversion as vanilla's
        // (the same for a mod's wrapper of the shapeless recipe: ingredients and a result, which 1.21.1's inherited codec reads as {id,count,components})
        // a mod's single-item recipe ({ingredient, result: "name", count}: the vanilla SingleItemRecipe.Serializer a mod's woodcutter or sawmill extends)
        // is read by 1.21.1's inherited codec as {ingredient, result: {id, count}}, the stonecutting conversion
        boolean singleItem = !vanilla && o.has("ingredient") && o.get("result") instanceof JsonPrimitive r && r.isString();
        if (!vanilla && !singleItem && !(o.has("pattern") && o.has("key") && o.has("result")) && !(o.get("ingredients") instanceof JsonArray && o.get("result") instanceof JsonObject)) {
            // a recipe wrapping other recipes (Botania's gog_alternation {base, gog} and nbt_output_wrapper {recipe}) decodes each of them with the
            // 1.21.1 recipe codec: every nested object that is a recipe of its own (a type and a result) is converted like a top-level recipe
            for (String k : new ArrayList<>(o.keySet())) {
                if (o.get(k) instanceof JsonObject inner && inner.get("type") instanceof JsonPrimitive && inner.has("result")) {
                    recipeBody(inner, c);
                    c.hit("recipe_nested");
                }
            }
            // any other recipe type of a mod keeps its own shape, but the NBT ingredients inside it (forge:partial_nbt...) are read by the 1.21.1 ingredient codec
            nbtIngredientsDeep(o, c);
            if (nativeBuild.test(type.substring(0, Math.max(0, type.indexOf(':'))))) {
                ModData1201.recipe(type, o, c);
                ModData1201.recipeStacks(o, c);
            }
            return;
        }
        if (!vanilla) type = singleItem ? "minecraft:stonecutting" : "minecraft:crafting_shaped";
        String t = type.startsWith("minecraft:") ? type.substring(10) : type;
        boolean hasResult = o.has("result");
        if (hasResult) {
            JsonElement res = o.get("result");
            if (res.isJsonPrimitive() || (res.isJsonObject() && !res.getAsJsonObject().has("id"))) {
                JsonObject stack = stack(res, c, "recipe_result");
                if (t.equals("stonecutting") && o.has("count") && !stack.has("count")) stack.add("count", o.remove("count"));
                o.add("result", stack);
                if (PATCHOULI_GUIDE.equals(stack.get("id"))) requirePatchouli(o);
                if (vanilla && t.equals("campfire_cooking") && stack.get("id") instanceof JsonPrimitive id && id.getAsString().matches("(minecraft:)?air")) {
                    // a campfire that uses an item up: 1.21.1 reads no recipe without a result (the runtime's CampfireNothingRecipe)
                    o.addProperty("type", "legacyconnector:campfire_nothing");
                    o.remove("result");
                    c.hit("recipe_campfire_nothing");
                }
            }
        }
        for (String k : new String[] {"ingredient", "ingredients", "template", "base", "addition"}) {
            if (!o.has(k)) continue;
            JsonElement read = withoutVanillaType(ingredient(o.get(k), c), c);
            // "ingredients" is the list of a shapeless recipe: each of its elements is one ingredient
            if (k.equals("ingredients") && read.isJsonArray()) read.getAsJsonArray().asList().replaceAll(DataConverter1201::oneArray);
            else read = oneArray(read);
            o.add(k, read);
        }
        if (o.has("key") && o.get("key").isJsonObject()) {
            JsonObject key = o.getAsJsonObject("key");
            for (String k : new ArrayList<>(key.keySet())) key.add(k, oneArray(withoutVanillaType(ingredient(key.get(k), c), c)));
        }
    }

    /** Converts every Forge NBT ingredient object nested anywhere in a JSON tree (the rest of the tree is left as it is). */
    private static void nbtIngredientsDeep(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonElement x = a.get(i);
                if (isNbtIngredient(x)) a.set(i, ingredient(x, c));
                else nbtIngredientsDeep(x, c);
            }
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : new ArrayList<>(o.keySet())) {
                JsonElement x = o.get(k);
                if (isNbtIngredient(x)) o.add(k, ingredient(x, c));
                else nbtIngredientsDeep(x, c);
            }
        }
    }

    private static boolean isNbtIngredient(JsonElement e) {
        if (e instanceof JsonObject f && f.get("fabric:type") instanceof JsonPrimitive p && p.getAsString().equals("fabric:nbt")) return true;
        if (!e.isJsonObject() || !e.getAsJsonObject().has("type") || !e.getAsJsonObject().get("type").isJsonPrimitive()) return false;
        String t = e.getAsJsonObject().get("type").getAsString();
        return t.equals("forge:nbt") || t.equals("forge:partial_nbt") || t.equals("forge:strict_nbt");
    }

    /** {@code "minecraft:stone"} or {@code {item, count, nbt}} to {@code {id, count, components}}. */
    public static JsonObject stack(JsonElement e, Ctx c, String category) {
        JsonObject out = new JsonObject();
        if (e.isJsonPrimitive()) {
            out.addProperty("id", e.getAsString());
            c.hit(category);
            return out;
        }
        JsonObject o = e.getAsJsonObject();
        c.hit(category);
        for (var en : new ArrayList<>(o.entrySet())) {
            switch (en.getKey()) {
                case "item" -> out.add("id", en.getValue());
                case "nbt" -> {
                    // Patchouli's guide book names its book in a data component of its own on 1.21.1 (not custom data); a hosted legacy
                    // Patchouli has no such component and reads the book id from the stack's tag (custom data), as everything below
                    JsonObject comps = PATCHOULI_GUIDE.equals(o.get("item")) && nativeBuild.test("patchouli")
                            ? patchouliBookComponent(en.getValue()) : null;
                    if (comps == null) comps = components(en.getValue(), c, o.has("item") && o.get("item").isJsonPrimitive() ? o.get("item").getAsString() : null, true);
                    ItemComponents1201.mark(comps);
                    if (comps.size() > 0) out.add("components", comps);
                    c.hit("recipe_nbt");
                }
                default -> out.add(en.getKey(), en.getValue());
            }
        }
        return out;
    }

    /** A recipe that makes a Patchouli guide book only loads when Patchouli is installed (its result item would not resolve). */
    private static void requirePatchouli(JsonObject recipe) {
        JsonElement existing = recipe.get("neoforge:conditions");
        if (existing != null && !existing.isJsonArray()) return;
        JsonArray conditions = existing == null ? new JsonArray() : existing.getAsJsonArray();
        JsonObject patchouli = new JsonObject();
        patchouli.addProperty("type", "neoforge:mod_loaded");
        patchouli.addProperty("modid", "patchouli");
        if (!conditions.contains(patchouli)) conditions.add(patchouli);
        recipe.add("neoforge:conditions", conditions);
    }

    /** {@code {"patchouli:book": "<id>"}} of a guide book's legacy NBT as the 1.21.1 {@code patchouli:book} component, or null. */
    private static JsonObject patchouliBookComponent(JsonElement nbt) {
        JsonObject tag = legacyTagObject(nbt);
        if (tag == null) return null;
        JsonElement book = tag.get("patchouli:book");
        if (book == null || !book.isJsonPrimitive() || !book.getAsJsonPrimitive().isString()) return null;
        JsonObject components = new JsonObject();
        components.add("patchouli:book", book);
        return components;
    }

    private static JsonObject legacyTagObject(JsonElement tag) {
        if (tag.isJsonPrimitive() && tag.getAsJsonPrimitive().isString()) {
            try {
                // Patchouli's quoted namespaced keys and legacy potion compounds parse as lenient JSON.
                tag = JsonParser.parseString(tag.getAsString());
            } catch (com.google.gson.JsonParseException ignored) {
                return null;
            }
        }
        return tag.isJsonObject() ? tag.getAsJsonObject() : null;
    }

    /**
     * Fields of Patchouli's books, categories, entries, pages and template components that never hold an item stack. An entity keeps its {@code id{nbt}} form on
     * 1.21.1 ({@code EntityUtil}), a multiblock names block states; the rest are ids, flags, links, conditions and prose. One page that does not parse empties
     * the whole book, so nothing here may be taken for a stack. The other fields (a template's own variables among them) can be one.
     */
    private static final java.util.Set<String> PATCHOULI_NO_STACK = java.util.Set.of("entity", "multiblock", "multiblock_id", "mapping", "pattern",
            "recipe", "recipe2", "advancement", "trigger", "flag", "guard", "group", "anchor", "type", "class", "processor", "category", "parent", "link",
            "url", "link_text", "link_recipe", "image", "images", "text", "title", "name", "header", "description", "landing_text", "subtitle", "version",
            "macros", "color");

    /**
     * Item stack strings in Patchouli book contents: a legacy tag ({@code id#count{nbt}}) becomes components ({@code id[components]#count}), in the stack
     * fields and in the keys of {@code extra_recipe_mappings}.
     */
    private static JsonElement patchouliBookContents(JsonElement value, Ctx c) {
        if (value.isJsonObject()) {
            for (var entry : value.getAsJsonObject().entrySet()) {
                if (PATCHOULI_NO_STACK.contains(entry.getKey())) continue;
                if (entry.getKey().equals("extra_recipe_mappings") && entry.getValue().isJsonObject()) {
                    JsonObject mappings = new JsonObject();
                    for (var mapping : entry.getValue().getAsJsonObject().entrySet()) {
                        mappings.add(patchouliBookContents(new JsonPrimitive(mapping.getKey()), c).getAsString(), mapping.getValue());
                    }
                    entry.setValue(mappings);
                    continue;
                }
                JsonElement converted = patchouliBookContents(entry.getValue(), c);
                if (converted != entry.getValue()) entry.setValue(converted);
            }
        } else if (value.isJsonArray()) {
            JsonArray array = value.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                JsonElement original = array.get(i);
                JsonElement converted = patchouliBookContents(original, c);
                if (converted != original) array.set(i, converted);
            }
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            // one stack, or Patchouli's comma-separated list of stacks (a spotlight page cycling through several)
            String text = value.getAsString();
            List<String> stacks = topLevelCommaSplit(text);
            // a list only when every part is an item stack (prose with a comma stays as it is)
            if (stacks.size() > 1 && !stacks.stream().allMatch(s -> STACK_LIST_PART.matcher(s.trim()).matches())) return value;
            StringBuilder out = new StringBuilder();
            boolean changed = false;
            for (String stack : stacks) {
                String converted = patchouliPotionStack(stack.trim());
                changed |= converted != null;
                if (out.length() > 0) out.append(',');
                out.append(converted != null ? converted : stack);
            }
            if (!changed) return value;
            c.hit("patchouli_potion_stack");
            return new JsonPrimitive(out.toString());
        }
        return value;
    }

    /** A stack string with a legacy tag ({@code minecraft:potion{Potion:"id"}}, {@code mod:item#2{Key:1}}) in its 1.21.1 component form, or null when it is not one. */
    private static String patchouliPotionStack(String stack) {
        int tagStart = stack.indexOf('{');
        if (tagStart < 0 || !stack.endsWith("}")) return null;
        String item = stack.substring(0, tagStart), nbt = stack.substring(tagStart), count = "";
        int hash = item.indexOf('#');
        if (hash >= 0) {
            // the count stood before the tag, 1.21.1 reads it after the components
            count = item.substring(hash);
            item = item.substring(0, hash);
            if (!count.matches("#\\d+")) return null;
        }
        String converted = null;
        if (item.equals("minecraft:potion") || item.equals("minecraft:splash_potion") || item.equals("minecraft:lingering_potion") || item.equals("minecraft:tipped_arrow")) {
            JsonObject tag = legacyTagObject(new JsonPrimitive(nbt));
            JsonElement potion = tag == null || tag.size() != 1 ? null : tag.get("Potion");
            if (potion != null && potion.isJsonPrimitive() && potion.getAsJsonPrimitive().isString()) {
                converted = item + "[minecraft:potion_contents={potion:" + GSON.toJson(potion) + "}]";
            }
        }
        if (converted == null) converted = patchouliStack(item, nbt);
        return converted == null ? null : converted + count;
    }

    /** Any other stack string with a legacy tag, as {@code item[component=value,...]}; null when it is no item id with a tag that reads as one. */
    private static String patchouliStack(String item, String nbt) {
        Snbt1201.Compound tag = STACK_STRING.matcher(item).matches() ? Snbt1201.parseCompound(nbt) : null;
        if (tag == null) return null;
        JsonObject components = tag.entries().isEmpty() ? new JsonObject() : ItemComponents1201.toComponents(item, tag);
        if (components == null) return null;
        // nothing to carry over: the plain item, a tag left behind would not parse and would empty the book
        if (components.size() == 0) return item;
        StringBuilder out = new StringBuilder(item).append('[');
        for (var en : components.entrySet()) {
            if (out.charAt(out.length() - 1) != '[') out.append(',');
            // JSON is SNBT too, except that the custom data here is SNBT in a string already
            out.append(en.getKey()).append('=').append(en.getKey().equals("minecraft:custom_data") ? en.getValue().getAsString() : GSON.toJson(en.getValue()));
        }
        return out.append(']').toString();
    }

    private static final Pattern STACK_STRING = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+([{\\[].*)?", Pattern.DOTALL);
    /** One part of a comma-separated ingredient: a stack, with a count before (legacy) or after its data, or {@code tag:<id>}. */
    private static final Pattern STACK_LIST_PART = Pattern.compile("(tag:)?[a-z0-9_.-]+:[a-z0-9_./-]+(#\\d+)?([{\\[].*)?", Pattern.DOTALL);

    /** Splits at commas outside braces, brackets and quotes (the separators of a stack list, not those inside a stack's tag). */
    static List<String> topLevelCommaSplit(String text) {
        List<String> parts = new ArrayList<>();
        int depth = 0, start = 0;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quote != 0) {
                if (ch == '\\') i++;
                else if (ch == quote) quote = 0;
            } else if (ch == '"' || ch == '\'') {
                quote = ch;
            } else if (ch == '{' || ch == '[') {
                depth++;
            } else if (ch == '}' || ch == ']') {
                depth--;
            } else if (ch == ',' && depth == 0) {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(text.substring(start));
        return parts;
    }

    /** Forge read the elements of an ingredient array as ingredients again, arrays too; 1.21.1 takes objects only. All of them are alternatives: one array. */
    static JsonElement oneArray(JsonElement e) {
        if (!e.isJsonArray()) return e;
        boolean nested = false;
        for (JsonElement x : e.getAsJsonArray()) nested |= x.isJsonArray();
        if (!nested) return e;
        JsonArray out = new JsonArray();
        for (JsonElement x : e.getAsJsonArray()) {
            if (x.isJsonArray()) out.addAll(oneArray(x).getAsJsonArray());
            else out.add(x);
        }
        return out;
    }

    /**
     * Forge read an ingredient's {@code type} with {@code minecraft:item} as the default; NeoForge has no ingredient type of that name, so an ingredient
     * that writes it out loses it. Only for the recipes 1.21.1's own codecs read: another serializer's JSON may mean something else by the word.
     */
    private static JsonElement withoutVanillaType(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) withoutVanillaType(x, c);
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.get("type") instanceof JsonPrimitive type && (type.getAsString().equals("minecraft:item") || type.getAsString().equals("item"))) {
                o.remove("type");
                c.hit("recipe_ingredient_type");
            }
            for (String k : new String[] {"children", "base", "subtracted"}) if (o.has(k)) withoutVanillaType(o.get(k), c);
        }
        return e;
    }

    /** The Minecraft keys whose component holds that one number and nothing else, so an equal component is what a tag containing the key was. */
    private static final Set<String> ONE_NUMBER = Set.of("Damage", "RepairCost", "CustomModelData");

    /**
     * Whether Forge's own NBT ingredient has to stay: a data component ingredient has no place for a mod's own keys ({@code strict_nbt} compares them as a whole),
     * and one for a list or a composite component (enchantments, a potion with colour) would ask for the very same value where Forge asked for its part.
     * The layer registers Forge's ingredient types ({@code ForgeIds1201}), so the ingredient is read as it is.
     */
    private static boolean keepsNbt(String type, JsonObject o) {
        // Forge's strict ingredient compares the whole tag, and that there is none
        if (type.equals("forge:nbt")) return o.get("item") instanceof JsonPrimitive || o.has("items");
        if (!type.equals("forge:partial_nbt") || !o.has("nbt") || !(o.get("item") instanceof JsonPrimitive || o.has("items"))) return false;
        Snbt1201.Compound tag = Snbt1201.parseField(o.get("nbt"));
        if (tag == null || tag.entries().isEmpty()) return true;
        for (var e : tag.entries().entrySet()) {
            // a zero has no component: {Damage:0} asks for an undamaged tool, and would become any
            if (!ONE_NUMBER.contains(e.getKey()) || !(e.getValue() instanceof Snbt1201.Num n) || n.asLong() == null || n.asLong() <= 0) return true;
        }
        return false;
    }

    public static JsonElement ingredient(JsonElement e, Ctx c) {
        return ingredient(e, c, true);
    }

    /** {@code forgeTypes}: whether the reader of the result knows Forge's ingredient types. */
    private static JsonElement ingredient(JsonElement e, Ctx c, boolean forgeTypes) {
        if (e.isJsonArray()) {
            JsonArray a = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) a.add(ingredient(x, c));
            return a;
        }
        if (!e.isJsonObject()) return e;
        JsonObject o = e.getAsJsonObject();
        if (o.get("fabric:type") instanceof JsonPrimitive fabric) {
            if (fabric.getAsString().equals("fabric:nbt")) return fabricNbtIngredient(o, c);
            for (String k : new String[] {"base", "subtracted", "ingredients"}) if (o.has(k)) o.add(k, ingredient(o.get(k), c));
            return o;
        }
        String type = o.has("type") && o.get("type").isJsonPrimitive() ? o.get("type").getAsString() : "";
        // converted before, or by the mapping of Forge's ids: the same types under NeoForge's name
        if (type.equals("neoforge:nbt") || type.equals("neoforge:partial_nbt") || type.equals("neoforge:strict_nbt")) return o;
        if (forgeTypes && keepsNbt(type, o)) {
            c.hit("recipe_nbt");
            return o;
        }
        if (type.equals("forge:nbt") || type.equals("forge:partial_nbt") || type.equals("forge:strict_nbt")) {
            JsonObject comps = o.has("nbt") ? components(o.get("nbt"), c, o.has("item") && o.get("item").isJsonPrimitive() ? o.get("item").getAsString() : o.has("items") && o.get("items").isJsonPrimitive() ? o.get("items").getAsString() : null, type.equals("forge:strict_nbt")) : new JsonObject();
            c.hit("recipe_nbt");
            JsonElement item = o.has("item") ? o.get("item") : o.get("items");
            if (item == null) item = JsonNull();
            JsonObject r = new JsonObject();
            if (comps.size() > 0 && item.isJsonPrimitive()) {
                r.addProperty("type", "neoforge:components");
                r.add("items", item);
                r.add("components", comps);
                r.addProperty("strict", type.equals("forge:strict_nbt"));
            } else if (item.isJsonPrimitive()) {
                r.add("item", item);
            } else {
                r = o;
            }
            return r;
        }
        // an ingredient of a mod's own type (CraftingHelper.register, e.g. a fuzzy NBT match) is read by the mod's serializer, which needs its "nbt"
        boolean modType = type.indexOf(':') > 0 && !type.startsWith("minecraft:") && !type.startsWith("forge:") && !type.startsWith("neoforge:");
        if (!modType && o.has("nbt") && (o.has("item") || o.has("id"))) {
            o.remove("nbt");
            c.hit("recipe_nbt");
        }
        for (String k : new String[] {"base", "subtracted"}) if (o.has(k)) o.add(k, ingredient(o.get(k), c));
        if (o.has("children")) o.add("children", ingredient(o.get("children"), c));
        return o;
    }

    /**
     * Fabric API's {@code fabric:nbt} ({@code base}, {@code nbt}, {@code strict}, by default true), gone in 1.21.1: Forge's NBT ingredient of the same meaning. A
     * partial match on a mod's own keys only, which that one cannot say, is Fabric's {@code custom_data} ingredient.
     */
    private static JsonElement fabricNbtIngredient(JsonObject o, Ctx c) {
        JsonElement base = o.get("base");
        if (base instanceof JsonArray list) {
            JsonArray each = new JsonArray();
            for (JsonElement b : list) {
                JsonObject one = o.deepCopy();
                one.add("base", b);
                each.add(fabricNbtIngredient(one, c));
            }
            JsonObject any = new JsonObject();
            any.addProperty("fabric:type", "fabric:any");
            any.add("ingredients", each);
            return any;
        }
        if (!(base instanceof JsonObject b) || !(b.get("item") instanceof JsonPrimitive || b.get("tag") instanceof JsonPrimitive) || !o.has("nbt")) return o;
        boolean strict = !(o.get("strict") instanceof JsonPrimitive s) || s.getAsBoolean();
        JsonObject forge = new JsonObject();
        forge.addProperty("type", strict ? "forge:strict_nbt" : "forge:partial_nbt");
        if (b.has("item")) forge.add("item", b.get("item"));
        else forge.addProperty("items", "#" + b.get("tag").getAsString());
        forge.add("nbt", o.get("nbt"));
        JsonElement converted = ingredient(forge, c, false);
        if (converted instanceof JsonObject r && r.get("type") instanceof JsonPrimitive t && t.getAsString().equals("neoforge:components")) return r;
        Snbt1201.Compound tag = Snbt1201.parseField(o.get("nbt"));
        if (strict || tag == null || tag.entries().isEmpty()) return b;
        JsonObject custom = new JsonObject();
        custom.addProperty("fabric:type", "fabric:custom_data");
        custom.add("base", b);
        custom.add("nbt", o.get("nbt"));
        return custom;
    }

    private static JsonElement JsonNull() {
        return com.google.gson.JsonNull.INSTANCE;
    }

    /**
     * A legacy item NBT as the 1.21.1 data components of a stack of {@code itemId} (null when not known): the keys Minecraft owns become components
     * ({@link ItemComponents1201}), the mod's own keys and the Minecraft keys that cannot be carried over go to {@code minecraft:custom_data} when
     * {@code keepCustomData} (a partial NBT ingredient matches by the components it names, so the custom data of the NBT stays out of it).
     */
    private static JsonObject components(JsonElement nbt, Ctx c, String itemId, boolean keepCustomData) {
        Snbt1201.Compound tag = Snbt1201.parseField(nbt);
        ItemComponents1201.Split split = tag == null ? null : ItemComponents1201.split(itemId, tag);
        if (split == null) {
            // unparsable NBT, or a key that only some of Minecraft's items read on an item we cannot name: the NBT does not carry over
            c.hit("nbt_dropped");
            return new JsonObject();
        }
        JsonObject comps = split.components();
        if (comps.size() > 0) c.hit("nbt_components");
        if (keepCustomData && !split.customData().entries().isEmpty()) {
            comps.addProperty("minecraft:custom_data", Snbt1201.write(split.customData()));
            c.hit("nbt_custom_data");
        }
        if (comps.size() == 0) c.hit("nbt_dropped");
        return comps;
    }
    // ---- advancements --------------------------------------------------------------------------------------------------------------

    private static List<Out> advancement(String path, JsonObject o, Ctx c) {
        List<Out> outs = new ArrayList<>();
        if (!o.has("criteria") && o.has("advancements") && o.get("advancements").isJsonArray()) {
            // Forge's conditional advancement: the first branch whose conditions hold
            c.hit("recipe_conditional");
            List<JsonObject> choices = new ArrayList<>();
            for (JsonElement b : o.getAsJsonArray("advancements")) {
                if (!b.isJsonObject() || !b.getAsJsonObject().has("advancement") || !b.getAsJsonObject().get("advancement").isJsonObject()) continue;
                JsonObject branch = b.getAsJsonObject();
                JsonObject adv = branch.getAsJsonObject("advancement");
                if (branch.has("conditions")) adv.add("conditions", branch.get("conditions"));
                Ctx bc = new Ctx();
                advancementBody(adv, bc);
                generic(adv, bc, false);
                c.categories.addAll(bc.categories);
                choices.add(adv);
            }
            choices(path, choices, outs);
            if (!outs.isEmpty()) return outs;
            // no branch carries an advancement (Forge wrote the file as "no advancement when the conditions hold"): nothing for 1.21.1 to load
            c.hit("adv_conditional_empty");
            return outs;
        }
        advancementBody(o, c);
        generic(o, c, false);
        outs.add(new Out(path, bytes(o)));
        return outs;
    }

    private static final Set<String> TEXT_COLORS = Set.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white");
    private static final Pattern HEX_COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    /**
     * 1.20.1 read a text component's {@code "color": ""} (or any unknown name) as "no colour"; 1.21.1 rejects the whole component, and with it the
     * advancement (Ultris: 34 files). Removes such colours from the component tree; returns whether any was removed.
     */
    static boolean invalidTextColors(JsonElement e) {
        boolean changed = false;
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            JsonElement color = o.get("color");
            if (color != null && color.isJsonPrimitive() && color.getAsJsonPrimitive().isString()) {
                String v = color.getAsString();
                if (!TEXT_COLORS.contains(v) && !HEX_COLOR.matcher(v).matches()) {
                    o.remove("color");
                    changed = true;
                }
            }
            for (JsonElement child : new ArrayList<>(o.asMap().values())) changed |= invalidTextColors(child);
        } else if (e.isJsonArray()) {
            for (JsonElement child : e.getAsJsonArray()) changed |= invalidTextColors(child);
        }
        return changed;
    }

    /**
     * An advancement modifier group ({@code data/<ns>/modifiers/advancements/}, a library's own format that its native 1.21.1 build reads): a
     * {@code criteria} modifier must name {@code should_replace_requirements} in 1.21.1, which 1.20.1 read only next to {@code requirements} and
     * otherwise took as false; its criteria get the conversions of advancement criteria.
     */
    private static void advancementModifierGroup(JsonObject o, Ctx c) {
        if (!o.has("modifiers") || !o.get("modifiers").isJsonArray()) return;
        for (JsonElement e : o.getAsJsonArray("modifiers")) {
            if (!e.isJsonObject()) continue;
            JsonObject m = e.getAsJsonObject();
            String type = m.has("type") && m.get("type").isJsonPrimitive() ? m.get("type").getAsString() : "";
            if (!(type.equals("criteria") || type.endsWith(":criteria")) || !m.has("config") || !m.get("config").isJsonObject()) continue;
            JsonObject config = m.getAsJsonObject("config");
            if (!config.has("should_replace_requirements")) {
                config.addProperty("should_replace_requirements", false);
                c.hit("adv_modifier_replace_flag");
            }
            if (config.has("criteria")) {
                itemPredicates(config.get("criteria"), c);
                advancementLocationPredicates(config.get("criteria"), c);
                criterionPredicates(config.get("criteria"), c);
                criterionConditions(config.get("criteria"), c);
                statePredicateValues(config.get("criteria"), c);
            }
        }
    }

    private static void advancementBody(JsonObject o, Ctx c) {
        conditionsKey(o, c);
        // 1.20.1 read an empty "requirements" as "all criteria", as if it were absent; 1.21.1 rejects the advancement (Mana and Artifice writes them)
        if (o.has("requirements") && o.get("requirements").isJsonArray() && o.getAsJsonArray("requirements").isEmpty()) {
            o.remove("requirements");
            c.hit("adv_empty_requirements");
        }
        if (o.has("display") && o.get("display").isJsonObject()) {
            JsonObject d = o.getAsJsonObject("display");
            for (String k : new String[] {"title", "description"}) if (d.has(k) && invalidTextColors(d.get(k))) c.hit("text_color_invalid");
            if (d.has("icon") && d.get("icon").isJsonObject()) {
                JsonObject icon = d.getAsJsonObject("icon");
                // no picture (air, for a hidden advancement): 1.21.1 refuses it, and with it the advancement and all below it
                if (isString(icon.get("item")) && id(icon.get("item").getAsString()).equals("minecraft:air")) {
                    icon.addProperty("item", "minecraft:structure_void");
                    icon.remove("nbt");
                    c.hit("adv_icon");
                }
                if (icon.has("item") || icon.has("nbt")) {
                    d.add("icon", stack(icon, c, "adv_icon"));
                }
            }
        }
        itemPredicates(o, c);
        if (o.has("criteria")) {
            criterionChecks(o.get("criteria"), c);
        }
    }

    /** What the criteria of an advancement test, apart from the item predicates. */
    private static void criterionChecks(JsonElement criteria, Ctx c) {
        advancementLocationPredicates(criteria, c);
        criterionPredicates(criteria, c);
        criterionConditions(criteria, c);
        statePredicateValues(criteria, c);
    }

    /**
     * Block state predicates ({@code "state": {"lit": true, "age": 7}} of a block or fluid predicate, {@code "properties"} of
     * {@code block_state_property}): 1.20.1 took any primitive as the property's text, 1.21.1 wants a string.
     */
    private static void statePredicateValues(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) statePredicateValues(x, c);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        for (String key : new String[] {"state", "properties"}) {
            if (!o.has(key) || !o.get(key).isJsonObject()) continue;
            if (stateValues(o.getAsJsonObject(key))) c.hit("state_predicate_value");
        }
        for (JsonElement v : new ArrayList<>(o.asMap().values())) statePredicateValues(v, c);
    }

    /** The values of a state predicate as text, also the bounds of a range ({@code "age": {"min": 0, "max": 6}}). True when one was not. */
    private static boolean stateValues(JsonObject state) {
        boolean changed = false;
        for (String property : new ArrayList<>(state.keySet())) {
            JsonElement value = state.get(property);
            if (value.isJsonPrimitive() && !value.getAsJsonPrimitive().isString()) {
                state.addProperty(property, value.getAsString());
                changed = true;
            } else if (value.isJsonObject()) {
                JsonObject range = value.getAsJsonObject();
                for (String bound : new String[] {"min", "max"}) {
                    JsonElement b = range.get(bound);
                    if (b == null || isString(b)) continue;
                    if (b.isJsonPrimitive()) range.addProperty(bound, b.getAsString());
                    else if (b.isJsonNull()) range.remove(bound); // an open end
                    else continue;
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** Trigger conditions of an advancement are loot conditions ({@code match_tool}, {@code random_chance_with_looting}...): the same renames apply. */
    private static void criterionConditions(JsonElement e, Ctx c) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("condition") && o.get("condition").isJsonPrimitive() && o.get("condition").getAsJsonPrimitive().isString()) lootCondition(o, c);
            for (JsonElement v : new ArrayList<>(o.asMap().values())) criterionConditions(v, c);
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) criterionConditions(x, c);
        }
    }

    /**
     * Minecraft 1.21.1's LocationPredicate codec calls the structure holder set
     * "structures". Some legacy mod advancements use the singular "structure"
     * key; leaving that unknown key behind silently drops the location filter
     * and can award every structure-discovery advancement immediately.
     */
    private static void advancementLocationPredicates(JsonElement element, Ctx c) {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) advancementLocationPredicates(child, c);
            return;
        }
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : new ArrayList<>(object.entrySet())) {
            JsonElement value = entry.getValue();
            if ("location".equals(entry.getKey()) && value.isJsonObject()) {
                JsonObject location = value.getAsJsonObject();
                if (location.has("structure") && !location.has("structures")
                        && location.get("structure").isJsonPrimitive()
                        && location.get("structure").getAsJsonPrimitive().isString()) {
                    location.add("structures", location.remove("structure"));
                    c.hit("advancement_location_structures");
                }
                // the same for the biome: 1.20.1 wrote "biome": "mod:name", 1.21.1 reads "biomes" and ignores the old key, so the criterion matched everywhere
                // (Prehistoric Fauna's "Intrepid Interloper" was granted at world creation)
                if (location.has("biome") && !location.has("biomes")
                        && location.get("biome").isJsonPrimitive()
                        && location.get("biome").getAsJsonPrimitive().isString()) {
                    location.add("biomes", location.remove("biome"));
                    c.hit("advancement_location_biomes");
                }
                if (location.has("biomes")) vanillaBiomes(location, c);
            }
            advancementLocationPredicates(value, c);
        }
    }

    // ---- location, block, fluid, entity and damage source predicates (1.16 keys) -----------------------------------------------------
    //
    // 1.21.1 reads these predicates with codecs that ignore an unknown key, and a predicate field left out matches everything: a 1.16 key that was
    // renamed since ("biome", "feature", "block", "player", "is_projectile"...) made the predicate match where 1.16 tested something.

    /** The entity predicate keys of trigger conditions (1.16 and later). */
    private static final Set<String> CRITERION_ENTITY_KEYS = Set.of("player", "entity", "parent", "partner", "child", "victim", "source", "bystander",
            "zombie", "villager", "projectile", "shooter", "lightning", "killer", "killed", "target");

    /** The predicates of every trigger's conditions, by the keys they appear under. */
    private static void criterionPredicates(JsonElement criteria, Ctx c) {
        if (criteria == null || !criteria.isJsonObject()) return;
        for (JsonElement crit : criteria.getAsJsonObject().asMap().values()) {
            if (!crit.isJsonObject() || !crit.getAsJsonObject().has("conditions") || !crit.getAsJsonObject().get("conditions").isJsonObject()) continue;
            JsonObject cond = crit.getAsJsonObject().getAsJsonObject("conditions");
            for (Map.Entry<String, JsonElement> en : cond.entrySet()) {
                String k = en.getKey();
                JsonElement v = en.getValue();
                if (CRITERION_ENTITY_KEYS.contains(k)) entityPredicate(v, c);
                else if (k.equals("location") || k.equals("entered") || k.equals("exited")) locationPredicate(v, c);
                else if (k.equals("killing_blow")) damageSourcePredicate(v, c);
                else if (k.equals("damage") && v.isJsonObject()) {
                    damageSourcePredicate(v.getAsJsonObject().get("type"), c);
                    entityPredicate(v.getAsJsonObject().get("source_entity"), c);
                }
            }
        }
    }

    /**
     * A location predicate's vanilla biome ids that 1.21.1 does not have: a renamed one gets its new id, a removed one is left out. Up to 1.20.1 the
     * predicate held a biome key that was never looked up, so a removed biome simply never matched; 1.21.1 resolves the list and fails the whole file
     * (a fishing loot table naming {@code minecraft:deep_warm_ocean}). Left out of the list, it still never matches; an emptied list matches nothing.
     */
    static void vanillaBiomes(JsonObject o, Ctx c) {
        JsonElement b = o.get("biomes");
        if (isString(b)) {
            String id = id(b.getAsString());
            String now = VanillaBiomes.current(id);
            if (now == null) {
                o.add("biomes", new JsonArray());
                c.hit("removed_vanilla_biome");
            } else if (!now.equals(id)) {
                o.addProperty("biomes", now);
                c.hit("renamed_vanilla_biome");
            }
        } else if (b != null && b.isJsonArray()) {
            JsonArray out = new JsonArray();
            boolean changed = false;
            for (JsonElement x : b.getAsJsonArray()) {
                String id = isString(x) ? id(x.getAsString()) : null;
                String now = id == null ? null : VanillaBiomes.current(id);
                if (id != null && now == null) {
                    changed = true;
                    c.hit("removed_vanilla_biome");
                } else if (id != null && !now.equals(id)) {
                    out.add(now);
                    changed = true;
                    c.hit("renamed_vanilla_biome");
                } else {
                    out.add(x);
                }
            }
            if (changed) o.add("biomes", out);
        }
    }

    /** 1.16's {@code feature} names of structures, where 1.21.1 names a structure tag (several structures now) or another id. */
    private static final Map<String, String> FEATURE_STRUCTURES = Map.of(
            "minecraft:village", "#minecraft:village", "minecraft:mineshaft", "#minecraft:mineshaft", "minecraft:ocean_ruin", "#minecraft:ocean_ruin",
            "minecraft:ruined_portal", "#minecraft:ruined_portal", "minecraft:shipwreck", "#minecraft:shipwreck", "minecraft:endcity", "minecraft:end_city");

    /** A location predicate: 1.16's {@code biome} and {@code feature} are {@code biomes} and {@code structures}; its block and fluid predicates. */
    static void locationPredicate(JsonElement e, Ctx c) {
        if (e == null || !e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        if (o.has("biome") && !o.has("biomes") && isString(o.get("biome"))) {
            o.addProperty("biomes", id(o.remove("biome").getAsString()));
            c.hit("legacy_predicate_location");
        }
        if (o.has("biomes")) vanillaBiomes(o, c);
        for (String old : new String[] {"feature", "structure"}) {
            if (o.has(old) && !o.has("structures") && isString(o.get(old))) {
                String name = id(o.remove(old).getAsString().toLowerCase(java.util.Locale.ROOT));
                o.addProperty("structures", FEATURE_STRUCTURES.getOrDefault(name, name));
                c.hit("legacy_predicate_location");
            }
        }
        if (o.has("block") && o.get("block").isJsonObject()) {
            holderPredicate(o.getAsJsonObject("block"), "block", "blocks", c);
            if (gamesBlocks(o.getAsJsonObject("block").get("blocks"))) savedText(o.getAsJsonObject("block"), GAME_TEXT_KEYS, c);
        }
        if (o.has("fluid") && o.get("fluid").isJsonObject()) holderPredicate(o.getAsJsonObject("fluid"), "fluid", "fluids", c);
    }

    /** Whether the blocks named are the game's own, whose block entities the game saves. */
    private static boolean gamesBlocks(JsonElement blocks) {
        if (isString(blocks)) return !blocks.getAsString().contains(":") || blocks.getAsString().startsWith("minecraft:");
        if (!(blocks instanceof JsonArray list) || list.isEmpty()) return false;
        for (JsonElement b : list) if (!gamesBlocks(b)) return false;
        return true;
    }

    /** What the game saves as text JSON: a name, the lines of a sign's sides, a text display's text. */
    private static final Set<String> GAME_TEXT_KEYS = Set.of("CustomName", "messages", "filtered_messages", "text");
    /** The one of them every entity has, a mod's too; what else a mod's entity saves is in the form its mod writes. */
    private static final Set<String> NAME_KEYS = Set.of("CustomName");

    /**
     * The {@code nbt} of an entity or block predicate is compared with what the game saves, text as the very string. A plain text was saved as
     * {@code {"text":"Name"}} and is {@code "Name"} since 1.20.3, so a predicate on a name never matched.
     */
    private static void savedText(JsonObject predicate, Set<String> keys, Ctx c) {
        if (!isString(predicate.get("nbt"))) return;
        Snbt1201.Compound tag = Snbt1201.parseField(predicate.get("nbt"));
        if (tag == null || !savedText(tag, keys)) return;
        predicate.addProperty("nbt", Snbt1201.write(tag));
        c.hit("predicate_text");
    }

    private static boolean savedText(Snbt1201.Tag tag, Set<String> keys) {
        boolean changed = false;
        if (tag instanceof Snbt1201.Compound compound) {
            for (var e : compound.entries().entrySet()) {
                Snbt1201.Tag now = keys.contains(e.getKey()) ? plainText(e.getValue()) : null;
                if (now != null) e.setValue(now);
                changed |= now != null || savedText(e.getValue(), keys);
            }
        } else if (tag instanceof Snbt1201.ListTag list) {
            for (Snbt1201.Tag t : list.items()) changed |= savedText(t, keys);
        }
        return changed;
    }

    /** A text (or a list of them) in today's form when it is a plain one, else null: any other text is saved with the same keys as before. */
    private static Snbt1201.Tag plainText(Snbt1201.Tag value) {
        if (value instanceof Snbt1201.ListTag list) {
            List<Snbt1201.Tag> out = new ArrayList<>();
            boolean changed = false;
            for (Snbt1201.Tag t : list.items()) {
                Snbt1201.Tag now = t instanceof Snbt1201.Str ? plainText(t) : null;
                changed |= now != null;
                out.add(now != null ? now : t);
            }
            return changed ? new Snbt1201.ListTag(out) : null;
        }
        if (!(value instanceof Snbt1201.Str s) || !s.value().startsWith("{")) return null;
        try {
            return JsonParser.parseString(s.value()) instanceof JsonObject text && text.size() == 1 && isString(text.get("text"))
                    ? new Snbt1201.Str(GSON.toJson(text.get("text"))) : null;
        } catch (RuntimeException noJson) {
            return null;
        }
    }

    /** A block or fluid predicate: 1.16 named one {@code block}/{@code fluid} or a {@code tag}; 1.17+ reads the holder set {@code blocks}/{@code fluids}. */
    private static void holderPredicate(JsonObject o, String one, String set, Ctx c) {
        if (o.has(set)) return;
        if (isString(o.get(one))) {
            o.addProperty(set, id(o.remove(one).getAsString()));
            c.hit("legacy_predicate_" + one);
        } else if (isString(o.get("tag"))) {
            o.addProperty(set, "#" + id(o.remove("tag").getAsString()));
            c.hit("legacy_predicate_" + one);
        }
    }

    /**
     * An entity predicate: 1.16's {@code player}, {@code fishing_hook} and {@code catType} are 1.19's {@code type_specific} sub-predicates (a game mode
     * is a list of them now); the locations it holds, and the entities it names in turn. A list (1.20's loot conditions) is left to the loot walk.
     */
    static void entityPredicate(JsonElement e, Ctx c) {
        if (e == null || !e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        savedText(o, isString(o.get("type")) && id(o.get("type").getAsString()).equals("minecraft:text_display") ? GAME_TEXT_KEYS : NAME_KEYS, c);
        if (!o.has("type_specific")) {
            JsonObject specific = null;
            if (o.has("player") && o.get("player").isJsonObject()) {
                specific = o.remove("player").getAsJsonObject();
                specific.addProperty("type", "minecraft:player");
            } else if (o.has("fishing_hook") && o.get("fishing_hook").isJsonObject()) {
                specific = o.remove("fishing_hook").getAsJsonObject();
                specific.addProperty("type", "minecraft:fishing_hook");
            } else if (isString(o.get("catType"))) {
                String texture = o.remove("catType").getAsString();
                String variant = texture.substring(texture.lastIndexOf('/') + 1).replace(".png", "");
                specific = new JsonObject();
                specific.addProperty("type", "minecraft:cat");
                specific.addProperty("variant", "minecraft:" + variant);
            }
            if (specific != null) {
                o.add("type_specific", specific);
                c.hit("legacy_predicate_entity");
            }
        }
        if (o.get("type_specific") instanceof JsonObject specific && isString(specific.get("gamemode"))) { // one game mode up to 1.20.4, a list since
            JsonArray modes = new JsonArray();
            modes.add(specific.remove("gamemode"));
            specific.add("gamemode", modes);
            c.hit("legacy_predicate_entity");
        }
        // 1.20.1's EntitySubPredicate.fromJson answered ANY for a "type_specific" without "type"; 1.21.1's dispatch codec refuses the whole file
        if (o.get("type_specific") instanceof JsonObject bare && !bare.has("type")) {
            o.remove("type_specific");
            c.hit("legacy_predicate_entity");
        }
        for (String k : new String[] {"location", "stepping_on", "movement_affected_by"}) locationPredicate(o.get(k), c);
        for (String k : new String[] {"vehicle", "passenger", "targeted_entity"}) entityPredicate(o.get(k), c);
    }

    /** 1.16's damage source flags, by the damage type tag that took each over in 1.19.4. */
    private static final String[][] DAMAGE_FLAG_TAGS = {
            {"is_projectile", "minecraft:is_projectile"}, {"is_explosion", "minecraft:is_explosion"}, {"bypasses_armor", "minecraft:bypasses_armor"},
            {"bypasses_invulnerability", "minecraft:bypasses_invulnerability"}, {"bypasses_magic", "minecraft:bypasses_effects"},
            {"is_fire", "minecraft:is_fire"}, {"is_magic", "minecraft:witch_resistant_to"}, {"is_lightning", "minecraft:is_lightning"}};

    /** A damage source predicate: 1.16's flags are {@code tags} ({@code {id, expected}}); the entities it names. */
    static void damageSourcePredicate(JsonElement e, Ctx c) {
        if (e == null || !e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        JsonArray tags = o.has("tags") && o.get("tags").isJsonArray() ? o.getAsJsonArray("tags") : new JsonArray();
        boolean changed = false;
        for (String[] flag : DAMAGE_FLAG_TAGS) {
            JsonElement v = o.get(flag[0]);
            if (v == null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isBoolean()) continue;
            o.remove(flag[0]);
            JsonObject t = new JsonObject();
            t.addProperty("id", flag[1]);
            t.addProperty("expected", v.getAsBoolean());
            tags.add(t);
            changed = true;
        }
        if (changed) {
            o.add("tags", tags);
            c.hit("legacy_predicate_damage");
        }
        entityPredicate(o.get("source_entity"), c);
        entityPredicate(o.get("direct_entity"), c);
    }

    static boolean isString(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString();
    }

    // ---- item predicates -----------------------------------------------------------------------------------------------------------

    /** Finds item predicates by the keys they appear under (trigger conditions, entity equipment) and converts them. */
    private static void itemPredicates(JsonElement e, Ctx c) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : new ArrayList<>(o.keySet())) {
                JsonElement v = o.get(k);
                if (ITEM_PRED_HOLDERS.contains(k) && v.isJsonObject()) itemPredicate(v.getAsJsonObject(), c);
                else if (k.equals("items") && v.isJsonArray()) {
                    for (JsonElement x : v.getAsJsonArray()) if (x.isJsonObject()) itemPredicate(x.getAsJsonObject(), c);
                }
                itemPredicates(v, c);
            }
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) itemPredicates(x, c);
        }
    }

    /** 1.20.1 {@code {items, tag, nbt, enchantments, potion, durability}} to 1.21: {@code items} holder set and {@code predicates} (sub-predicates by component). */
    private static void itemPredicate(JsonObject o, Ctx c) {
        boolean changed = false;
        if (isString(o.get("type")) && !o.has("predicates")) {
            // a type a mod registered with Forge's ItemPredicate.register (1.16 to 1.20.1): its factory reads the whole JSON. 1.21.1 data cannot name it and
            // ignored the keys (the predicate matched any item), so the JSON is kept as the layer's sub-predicate, which asks the registered factory
            JsonObject original = o.deepCopy();
            for (String k : new ArrayList<>(o.keySet())) o.remove(k);
            JsonObject sub = new JsonObject();
            sub.add(LEGACY_ITEM_PREDICATE, original);
            o.add("predicates", sub);
            c.hit("legacy_item_predicate_type");
            return;
        }
        JsonObject preds = o.has("predicates") && o.get("predicates").isJsonObject() ? o.getAsJsonObject("predicates") : new JsonObject();
        // 1.16 named one item ("item"); 1.17 made it the list "items". 1.21.1 ignores the old key, and a predicate without items matches every stack
        if (o.has("item") && o.get("item").isJsonPrimitive() && o.get("item").getAsJsonPrimitive().isString()) {
            JsonElement item = o.remove("item");
            if (!o.has("items")) o.addProperty("items", id(item.getAsString()));
            changed = true;
        }
        if (o.has("tag") && o.get("tag").isJsonPrimitive()) {
            String tag = o.remove("tag").getAsString();
            if (tag.startsWith("forge:")) tag = mapTag(tag);
            if (!o.has("items")) o.addProperty("items", "#" + tag);
            changed = true;
        }
        if (o.has("nbt")) {
            JsonElement nbt = o.remove("nbt");
            String item = predicateItem(o);
            if (!nbtPredicate(nbt, item, preds)) {
                Snbt1201.Compound tag = Snbt1201.parseField(nbt);
                if (tag != null && holdsOldKey(item, tag)) preds.addProperty(OLD_TAG_PREDICATE, Snbt1201.write(tag));
                else preds.add("minecraft:custom_data", nbt);
            }
            changed = true;
        }
        if (o.has("enchantments") && o.get("enchantments").isJsonArray()) {
            preds.add("minecraft:enchantments", enchantList(o.remove("enchantments").getAsJsonArray()));
            changed = true;
        }
        if (o.has("stored_enchantments") && o.get("stored_enchantments").isJsonArray()) {
            preds.add("minecraft:stored_enchantments", enchantList(o.remove("stored_enchantments").getAsJsonArray()));
            changed = true;
        }
        if (o.has("potion")) {
            preds.add("minecraft:potion_contents", o.remove("potion"));
            changed = true;
        }
        if (o.has("durability")) {
            JsonObject dmg = new JsonObject();
            dmg.add("durability", o.remove("durability"));
            preds.add("minecraft:damage", dmg);
            changed = true;
        }
        if (changed) {
            if (preds.size() > 0) o.add("predicates", preds);
            c.hit("item_predicate");
        }
    }

    /**
     * One predicate of 1.20.1 and older that a mod's own code reads ({@code ItemPredicate.fromJson} and its siblings, in a trigger, loot condition or
     * recipe of its own), converted as the ones in data files are; one already in 1.21.1's shape comes back as it was. The runtime reaches this by name.
     *
     * @param kind item, entity, location, damage or block
     */
    public static String legacyPredicate(String kind, String json) {
        JsonElement e = com.google.gson.JsonParser.parseString(json);
        Ctx c = new Ctx();
        presentNames(e, c);
        if (e.isJsonArray()) { // an entity predicate as a list of loot conditions
            for (JsonElement x : e.getAsJsonArray()) if (x.isJsonObject() && isString(x.getAsJsonObject().get("condition"))) lootCondition(x.getAsJsonObject(), c);
            itemPredicates(e, c);
            return e.toString();
        }
        if (!e.isJsonObject()) return json;
        JsonObject o = e.getAsJsonObject();
        switch (kind) {
            case "item" -> itemPredicate(o, c);
            case "location" -> locationPredicate(o, c);
            case "block" -> holderPredicate(o, "block", "blocks", c);
            case "entity" -> {
                entityPredicate(o, c);
                itemPredicates(o, c);
            }
            case "damage" -> {
                damageSourcePredicate(o, c);
                itemPredicates(o, c);
            }
            case "conditions" -> { // of a trigger, as in an advancement file
                JsonObject criterion = new JsonObject(), criteria = new JsonObject();
                criterion.add("conditions", o);
                criteria.add("read", criterion);
                itemPredicates(criteria, c);
                criterionChecks(criteria, c);
            }
            default -> {
            }
        }
        return o.toString();
    }

    /** The {@code forge:} tags and renamed ids among the values, as {@link #generic} has them in a data file. */
    private static void presentNames(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            var list = e.getAsJsonArray();
            for (int i = 0; i < list.size(); i++) {
                if (isString(list.get(i))) list.set(i, new com.google.gson.JsonPrimitive(mapValue(list.get(i).getAsString(), c)));
                else presentNames(list.get(i), c);
            }
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : new ArrayList<>(o.keySet())) {
                JsonElement v = o.get(k);
                if (isString(v)) o.addProperty(k, k.equals("tag") && v.getAsString().startsWith("forge:") ? mapTag(v.getAsString()) : mapValue(v.getAsString(), c));
                else presentNames(v, c);
            }
        }
    }

    /** The one item a legacy item predicate names, or null (a tag, a list, none). */
    private static String predicateItem(JsonObject o) {
        JsonElement items = o.has("items") ? o.get("items") : o.get("item");
        if (items == null) return null;
        if (items.isJsonPrimitive() && !items.getAsString().startsWith("#")) return id(items.getAsString());
        if (items.isJsonArray() && items.getAsJsonArray().size() == 1 && items.getAsJsonArray().get(0).isJsonPrimitive()) return id(items.getAsJsonArray().get(0).getAsString());
        return null;
    }

    /**
     * A legacy predicate NBT whose Minecraft keys now are components, which {@code custom_data} never matches: the potion, the enchantments and the damage
     * have a sub-predicate that tests what the NBT test tested. Anything else of Minecraft's (a name, the data of a placed block) has none.
     * The mod's own keys stay a custom data test.
     *
     * @return false when nothing was converted (the caller compares the old tag, or the custom data when all keys are the mod's own)
     */
    private static boolean nbtPredicate(JsonElement nbt, String item, JsonObject preds) {
        Snbt1201.Compound tag = Snbt1201.parseField(nbt);
        if (tag == null) return false;
        ItemComponents1201.Split split = ItemComponents1201.split(item, tag);
        if (split == null || !split.unmapped().isEmpty() || split.components().size() == 0) return false;
        JsonObject staged = new JsonObject();
        for (var en : split.components().entrySet()) {
            JsonElement v = en.getValue();
            switch (en.getKey()) {
                case "minecraft:potion_contents" -> {
                    if (!v.isJsonObject() || v.getAsJsonObject().size() != 1 || !v.getAsJsonObject().has("potion")) return false;
                    staged.add(en.getKey(), v.getAsJsonObject().get("potion"));
                }
                case "minecraft:enchantments", "minecraft:stored_enchantments" -> {
                    JsonArray list = new JsonArray();
                    for (var lv : v.getAsJsonObject().getAsJsonObject("levels").entrySet()) {
                        JsonObject exact = new JsonObject();
                        exact.add("min", lv.getValue());
                        exact.add("max", lv.getValue());
                        JsonObject entry = new JsonObject();
                        entry.addProperty("enchantments", lv.getKey());
                        entry.add("levels", exact);
                        list.add(entry);
                    }
                    staged.add(en.getKey(), list);
                }
                case "minecraft:damage" -> {
                    JsonObject dmg = new JsonObject();
                    dmg.add("damage", v);
                    staged.add(en.getKey(), dmg);
                }
                default -> {
                    return false;
                }
            }
        }
        for (var en : staged.entrySet()) if (preds.has(en.getKey())) return false;
        staged.entrySet().forEach(en -> preds.add(en.getKey(), en.getValue()));
        if (!split.customData().entries().isEmpty()) preds.addProperty("minecraft:custom_data", Snbt1201.write(split.customData()));
        return true;
    }

    private static JsonArray enchantList(JsonArray old) {
        JsonArray out = new JsonArray();
        for (JsonElement x : old) {
            if (!x.isJsonObject()) continue;
            JsonObject e = x.getAsJsonObject();
            JsonObject n = new JsonObject();
            if (e.has("enchantment")) n.add("enchantments", e.get("enchantment"));
            if (e.has("levels")) n.add("levels", e.get("levels"));
            out.add(n);
        }
        return out;
    }

    // ---- loot tables and loot modifiers ------------------------------------------------------------------------------------------

    /** An enchantment id of legacy loot: namespace defaulted, renamed ids mapped; tags ({@code #...}) are left alone. */
    private static String enchantId(String s, Ctx c) {
        if (s.startsWith("#")) return s;
        String full = id(s);
        String renamed = RENAMED_IDS.get(full);
        if (renamed != null) full = renamed;
        if (!full.equals(s)) c.hit("renamed_ids");
        return full;
    }

    private static String id(String s) {
        return s.contains(":") ? s : "minecraft:" + s;
    }

    private static void loot(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            splitSetNbt(e.getAsJsonArray(), c);
            for (JsonElement x : e.getAsJsonArray()) loot(x, c);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        String enclosingItem = c.entryItem;
        c.entryItem = scopeItem(o, enclosingItem);
        try {
            lootObject(o, c);
        } finally {
            c.entryItem = enclosingItem;
        }
    }

    private static void lootObject(JsonObject o, Ctx c) {
        // block state predicates: 1.20.1 accepted a boolean or a number for a property value, 1.21 wants the string ("ropelogged": false)
        if (o.has("properties") && o.get("properties").isJsonObject() && o.has("block")) {
            if (stateValues(o.getAsJsonObject("properties"))) c.hit("loot_function");
        }
        // the same in a location's block or fluid ("block": {"state": {...}})
        if (o.has("state") && o.get("state").isJsonObject() && stateValues(o.getAsJsonObject("state"))) c.hit("loot_function");
        if (o.has("function") && o.get("function").isJsonPrimitive()) {
            renameEntityTarget(o, ENTITY_TARGET_FUNCTIONS.get(id(o.get("function").getAsString())), c);
            lootFunction(o, c);
        }
        if (o.has("condition") && o.get("condition").isJsonPrimitive()) {
            String condition = id(o.get("condition").getAsString());
            if (condition.equals("minecraft:entity_properties") || condition.equals("minecraft:entity_scores")) renameEntityTarget(o, "entity", c);
            lootCondition(o, c);
        }
        if (o.has("type") && o.get("type").isJsonPrimitive() && id(o.get("type").getAsString()).equals("minecraft:loot_table") && o.has("name")) {
            o.add("value", o.remove("name"));
            c.hit("loot_function");
        }
        for (var en : new ArrayList<>(o.entrySet())) loot(en.getValue(), c);
        itemPredicatesOfLoot(o, c);
        shearsAbility(o, c);
    }

    /**
     * A {@code match_tool} of loot that asks for the shears item and nothing else: NeoForge rewrote vanilla's such conditions (leaves, grass, cobwebs,
     * vines) to the {@code shears_dig} ability, so any shearing tool drops them; a hosted mod's own table gets the same, as
     * {@code any_of(match_tool, can_item_perform_ability shears_dig)}, the shears item still matching by itself. Run after the walk below the object, so
     * the new terms are not walked again; advancement criteria do not come here.
     */
    private static void shearsAbility(JsonObject o, Ctx c) {
        if (!o.has("condition") || !o.get("condition").isJsonPrimitive() || !id(o.get("condition").getAsString()).equals("minecraft:match_tool")) return;
        if (o.size() != 2 || !o.has("predicate") || !o.get("predicate").isJsonObject()) return;
        JsonObject p = o.getAsJsonObject("predicate");
        if (p.size() != 1) return;
        JsonElement items = p.has("items") ? p.get("items") : p.get("item");
        if (items != null && items.isJsonArray() && items.getAsJsonArray().size() == 1) items = items.getAsJsonArray().get(0);
        if (items == null || !items.isJsonPrimitive() || !items.getAsJsonPrimitive().isString() || !id(items.getAsString()).equals("minecraft:shears")) return;
        JsonObject tool = o.deepCopy();
        JsonObject ability = new JsonObject();
        ability.addProperty("condition", "neoforge:can_item_perform_ability");
        ability.addProperty("ability", "shears_dig");
        JsonArray terms = new JsonArray();
        terms.add(tool);
        terms.add(ability);
        o.remove("predicate");
        o.addProperty("condition", "minecraft:any_of");
        o.add("terms", terms);
        c.hit("shears_ability");
    }

    private static void itemPredicatesOfLoot(JsonObject o, Ctx c) {
        if (o.has("condition") && o.get("condition").isJsonPrimitive() && id(o.get("condition").getAsString()).equals("minecraft:entity_properties") && o.has("predicate")) {
            itemPredicates(o.get("predicate"), c);
        }
    }

    /** Loot functions that name an entity target, by the field that holds it. */
    private static final Map<String, String> ENTITY_TARGET_FUNCTIONS = Map.of(
            "minecraft:copy_name", "source", "minecraft:copy_nbt", "source", "minecraft:set_name", "entity",
            "minecraft:set_lore", "entity", "minecraft:fill_player_head", "entity");
    /** The loot context targets 1.21 renamed (read from LootContext$EntityTarget): the old names are rejected, not ignored. */
    private static final Map<String, String> RENAMED_ENTITY_TARGETS = Map.of(
            "killer", "attacker", "direct_killer", "direct_attacker", "killer_player", "attacking_player");

    private static void renameEntityTarget(JsonObject o, String field, Ctx c) {
        if (field == null || !o.has(field) || !o.get(field).isJsonPrimitive()) return;
        String renamed = RENAMED_ENTITY_TARGETS.get(o.get(field).getAsString());
        if (renamed == null) return;
        o.addProperty(field, renamed);
        c.hit("loot_entity_target");
    }

    /** The one item a loot entry, composite entry, pool or table can produce, or null (several items, a tag or another table). */
    private static String scopeItem(JsonObject o, String enclosing) {
        String type = o.has("type") && o.get("type").isJsonPrimitive() ? id(o.get("type").getAsString()) : null;
        if ("minecraft:item".equals(type) && o.has("name") && o.get("name").isJsonPrimitive()) return id(o.get("name").getAsString());
        if (o.has("entries")) return commonItem(o.get("entries"));
        if (o.has("children")) return commonItem(o.get("children"));
        if (o.has("pools") && o.get("pools").isJsonArray()) {
            String common = null;
            for (JsonElement pool : o.getAsJsonArray("pools")) {
                String item = pool.isJsonObject() ? commonItem(pool.getAsJsonObject().get("entries")) : null;
                if (item == null || common != null && !common.equals(item)) return null;
                common = item;
            }
            return common;
        }
        return enclosing;
    }

    private static String commonItem(JsonElement entries) {
        if (entries == null || !entries.isJsonArray()) return null;
        String common = null;
        for (JsonElement el : entries.getAsJsonArray()) {
            if (!el.isJsonObject()) return null;
            JsonObject entry = el.getAsJsonObject();
            String type = entry.has("type") && entry.get("type").isJsonPrimitive() ? id(entry.get("type").getAsString()) : null;
            if ("minecraft:empty".equals(type)) continue;
            String item = "minecraft:item".equals(type) && entry.has("name") && entry.get("name").isJsonPrimitive() ? id(entry.get("name").getAsString())
                    : type != null && Set.of("minecraft:alternatives", "minecraft:group", "minecraft:sequence").contains(type) ? commonItem(entry.get("children")) : null;
            if (item == null || common != null && !common.equals(item)) return null;
            common = item;
        }
        return common;
    }

    /**
     * Replaces each {@code set_nbt} of a function list by the functions that set what its NBT means in 1.21.1: {@code set_components} for the keys
     * Minecraft owns and {@code set_custom_data} (which merges, as {@code set_nbt} did) for the mod's own keys. A {@code set_nbt} that cannot be split
     * (a key only some items read, on an item we cannot name) or not carried over whole becomes the layer's own {@code set_nbt} ({@link #OLD_TAG_SET}).
     */
    private static void splitSetNbt(JsonArray functions, Ctx c) {
        for (int i = 0; i < functions.size(); i++) {
            JsonElement el = functions.get(i);
            if (!el.isJsonObject()) continue;
            JsonObject f = el.getAsJsonObject();
            if (f.has("type") || !f.has("function") || !f.get("function").isJsonPrimitive() || !id(f.get("function").getAsString()).equals("minecraft:set_nbt")) continue;
            Snbt1201.Compound tag = f.has("tag") ? Snbt1201.parseField(f.get("tag")) : null;
            if (tag == null) continue;
            // a pure potion keeps its short form (set_potion), as before
            if (tag.entries().size() == 1 && tag.string("Potion") != null) continue;
            ItemComponents1201.Split split = ItemComponents1201.split(c.entryItem, tag);
            if (split == null || !split.unmapped().isEmpty()) {
                // a key of Minecraft's that cannot be named here (the data of a placed block without its block entity type): written at run time as it was
                f.addProperty("function", OLD_TAG_SET);
                c.hit("loot_old_tag");
                continue;
            }
            if (split.components().size() == 0) continue; // nothing of Minecraft's: lootFunction turns it into set_custom_data
            JsonObject rest = f.deepCopy();
            rest.remove("function");
            rest.remove("tag");
            List<JsonObject> out = new ArrayList<>();
            JsonObject components = split.components();
            boolean custom = !split.customData().entries().isEmpty();
            if (custom && (rest.has("conditions") || rest.has("condition"))) {
                // two functions would each roll the conditions on their own: the custom data joins the components (set_nbt merged, this replaces)
                components.addProperty("minecraft:custom_data", Snbt1201.write(split.customData()));
                custom = false;
            }
            out.add(withFields("minecraft:set_components", "components", components, rest));
            if (custom) out.add(withFields("minecraft:set_custom_data", "tag", new JsonPrimitive(Snbt1201.write(split.customData())), rest));
            functions.remove(i);
            for (int k = 0; k < out.size(); k++) functions.asList().add(i + k, out.get(k));
            i += out.size() - 1;
            c.hit("loot_set_components");
        }
    }

    /** The layer's loot functions that write into the old item tag at run time (runtime {@code v1_20_1.migrate.OldTagLoot1201}). */
    static final String OLD_TAG_COPY = "legacyconnector:copy_nbt", OLD_TAG_SET = "legacyconnector:set_nbt";
    /** The layer's item sub-predicate that compares with the old item tag (runtime {@code v1_20_1.migrate.OldTagPredicate1201}). */
    static final String OLD_TAG_PREDICATE = "legacyconnector:old_tag";

    /** The function for a whole {@code set_nbt} that was not split: custom data when the mod's own keys are all there is. */
    private static String setNbt(JsonElement tag, String item) {
        Snbt1201.Compound parsed = tag == null ? null : Snbt1201.parseField(tag);
        return parsed != null && holdsOldKey(item, parsed) ? OLD_TAG_SET : "minecraft:set_custom_data";
    }

    /** Whether the NBT has a key Minecraft read on this item, or may have read when the item is not known (null). */
    private static boolean holdsOldKey(String item, Snbt1201.Compound tag) {
        return tag.entries().keySet().stream().anyMatch(key -> ItemComponents1201.readByMinecraft(item, key));
    }

    private static JsonObject withFields(String function, String key, JsonElement value, JsonObject rest) {
        JsonObject out = new JsonObject();
        out.addProperty("function", function);
        out.add(key, value);
        for (var en : rest.entrySet()) out.add(en.getKey(), en.getValue().deepCopy());
        return out;
    }

    private static void lootFunction(JsonObject o, Ctx c) {
        String f = id(o.get("function").getAsString());
        switch (f) {
            case "minecraft:set_nbt" -> {
                String tag = o.has("tag") && o.get("tag").isJsonPrimitive() ? o.get("tag").getAsString() : "";
                Matcher m = POTION.matcher(tag);
                if (m.find() && tag.replaceAll("\\s", "").matches("\\{Potion:[\"'][^\"']+[\"']\\}")) {
                    o.addProperty("function", "minecraft:set_potion");
                    o.remove("tag");
                    o.addProperty("id", ItemComponents1201.potionId(m.group(1)));
                } else {
                    o.addProperty("function", setNbt(o.get("tag"), c.entryItem));
                }
                c.hit("loot_function");
            }
            case "minecraft:set_lore" -> {
                // 1.21.1 requires "mode" (1.20.1: optional boolean "replace", default append)
                JsonElement replace = o.remove("replace");
                if (!o.has("mode")) {
                    boolean replaceAll = replace != null && replace.isJsonPrimitive() && replace.getAsJsonPrimitive().isBoolean() && replace.getAsBoolean();
                    o.addProperty("mode", replaceAll ? "replace_all" : "append");
                    c.hit("loot_function");
                }
            }
            case "minecraft:copy_nbt" -> {
                // what mods keep on an entity or block entity was saved as ForgeData up to 1.20.1, and is NeoForgeData now
                if (o.get("ops") instanceof JsonArray ops) {
                    for (JsonElement op : ops) {
                        if (!(op instanceof JsonObject copy) || !isString(copy.get("source"))) continue;
                        String from = copy.get("source").getAsString();
                        if (from.equals("ForgeData") || from.startsWith("ForgeData.") || from.startsWith("ForgeData{")) copy.addProperty("source", "Neo" + from);
                    }
                }
                // not copy_custom_data: a target may be any part of the old tag, and 1.21.1 reads the placed block's data, the name, ... elsewhere
                o.addProperty("function", OLD_TAG_COPY);
                c.hit("loot_function");
            }
            case "minecraft:looting_enchant" -> {
                o.addProperty("function", "minecraft:enchanted_count_increase");
                if (!o.has("enchantment")) o.addProperty("enchantment", "minecraft:looting");
                c.hit("loot_function");
            }
            case "minecraft:set_attributes" -> {
                // a modifier's UUID ("id") was optional, a new one for each item without it, and the function added to the modifiers an earlier one gave
                // the stack; 1.21.1 wants a fixed id and starts over: the layer's function does what the old one did (OldAttributesLoot1201)
                o.addProperty("function", "legacyconnector:old_attributes");
                c.hit("loot_function");
            }
            case "minecraft:enchant_with_levels" -> {
                // without treasure (the default) the roll was the enchanting table's: discoverable and no treasure; with it, every discoverable one
                // (1.20.1 EnchantmentHelper.getAvailableEnchantmentResults). 1.21.1 takes a set, and every enchantment there is without one
                boolean treasure = o.has("treasure") && o.remove("treasure").getAsBoolean();
                if (!o.has("options")) o.addProperty("options", treasure ? "#minecraft:on_random_loot" : "#minecraft:in_enchanting_table");
                c.hit("loot_function");
            }
            case "minecraft:enchant_randomly" -> {
                if (!o.has("options")) {
                    JsonElement listed = o.remove("enchantments");
                    if (listed == null || listed.isJsonArray() && listed.getAsJsonArray().isEmpty()) {
                        // up to 1.20.1 no list and an empty one meant every discoverable enchantment the item can carry; 1.21.1 takes nothing from an
                        // empty list and really every enchantment (Soul Speed, Swift Sneak) without one
                        o.addProperty("options", "#minecraft:on_random_loot");
                    } else {
                        // a listed enchantment was given to any item; 1.21.1 asks whether the item supports it unless told not to
                        o.add("options", listed);
                        o.addProperty("only_compatible", false);
                    }
                    c.hit("loot_function");
                }
                // no list, or an empty one: any discoverable enchantment (1.21.1: any there is, or none)
                if (!o.has("options") || o.get("options") instanceof JsonArray list && list.isEmpty()) {
                    o.addProperty("options", "#minecraft:on_random_loot");
                    c.hit("loot_function");
                }
                // 1.20.1 read bare enchantment ids ("sweeping") and the ids that were renamed since; the 1.21.1 holder set wants the registered ids
                if (o.has("options")) {
                    JsonElement options = o.get("options");
                    if (options.isJsonArray()) {
                        JsonArray fixed = new JsonArray();
                        for (JsonElement el : options.getAsJsonArray()) fixed.add(el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() ? new JsonPrimitive(enchantId(el.getAsString(), c)) : el);
                        o.add("options", fixed);
                    } else if (options.isJsonPrimitive() && options.getAsJsonPrimitive().isString()) {
                        o.addProperty("options", enchantId(options.getAsString(), c));
                    }
                }
            }
            case "minecraft:set_stew_effect" -> {
                // an effect listed twice: 1.20.1 kept the last duration, 1.21.1 refuses the loot table
                if (o.get("effects") instanceof JsonArray effects) {
                    java.util.LinkedHashMap<String, JsonElement> last = new java.util.LinkedHashMap<>();
                    int n = 0;
                    for (JsonElement el : effects) {
                        n++;
                        last.put(el.isJsonObject() && isString(el.getAsJsonObject().get("type")) ? id(el.getAsJsonObject().get("type").getAsString()) : "#" + n, el);
                    }
                    if (last.size() < n) {
                        JsonArray once = new JsonArray();
                        last.values().forEach(once::add);
                        o.add("effects", once);
                        c.hit("loot_function");
                    }
                }
            }
            case "minecraft:set_loot_table" -> {
                // 1.16 to 1.19 named only the table (and seed); 1.20 added the block entity type, which 1.20.5+ requires (it only validates: the
                // item gets the container_loot component either way). 1.16 wrote the table for any container block: the chest, the common case
                if (!o.has("type")) {
                    o.addProperty("type", "minecraft:chest");
                    c.hit("loot_function");
                }
            }
            case "minecraft:set_contents" -> {
                // 1.20.1 named the block entity type, 1.16 to 1.19 nothing: since 1.20.5 the contents go to a data component, the container one
                if (!o.has("component")) {
                    o.remove("type");
                    o.addProperty("component", "minecraft:container");
                    c.hit("loot_function");
                }
            }
            default -> ModData1201.lootFunction(f, o, c);
        }
    }

    private static void lootCondition(JsonObject o, Ctx c) {
        String cond = id(o.get("condition").getAsString());
        switch (cond) {
            case "minecraft:random_chance_with_looting" -> {
                double chance = o.has("chance") ? o.remove("chance").getAsDouble() : 0;
                double mult = o.has("looting_multiplier") ? o.remove("looting_multiplier").getAsDouble() : 0;
                o.addProperty("condition", "minecraft:random_chance_with_enchanted_bonus");
                o.addProperty("unenchanted_chance", chance);
                JsonObject linear = new JsonObject();
                linear.addProperty("type", "minecraft:linear");
                linear.addProperty("base", chance + mult);
                linear.addProperty("per_level_above_first", mult);
                o.add("enchanted_chance", linear);
                o.addProperty("enchantment", "minecraft:looting");
                c.hit("loot_condition");
            }
            case "forge:can_tool_perform_action" -> {
                o.addProperty("condition", "neoforge:can_item_perform_ability");
                if (o.has("action")) o.add("ability", o.remove("action"));
                c.hit("forge_ids");
            }
            case "minecraft:match_tool" -> {
                if (o.has("predicate") && o.get("predicate").isJsonObject()) itemPredicate(o.getAsJsonObject("predicate"), c);
            }
            case "minecraft:location_check" -> locationPredicate(o.get("predicate"), c);
            case "minecraft:entity_properties" -> entityPredicate(o.get("predicate"), c);
            case "minecraft:damage_source_properties" -> damageSourcePredicate(o.get("predicate"), c);
            default -> {
            }
        }
    }

    // ---- worldgen ------------------------------------------------------------------------------------------------------------------

    /**
     * 1.21 fails the whole world load when one worldgen element does not parse, where 1.20.1 only logged it: a structure set's exclusion zone
     * allows 1 to 16 chunks and some packs say more (Dungeons and Taverns says 17).
     */
    /** Data pack registry folders (1.21.1) in which a file holding only tag keys is never an element. */
    private static final Set<String> REGISTRY_FOLDERS = Set.of("damage_type", "dimension_type", "dimension", "chat_type", "trim_pattern", "trim_material",
            "painting_variant", "wolf_variant", "banner_pattern", "enchantment", "enchantment_provider", "jukebox_song", "worldgen");

    static boolean tagShapedRegistryFile(String mappedPath, JsonElement root) {
        if (!mappedPath.startsWith("data/") || !root.isJsonObject()) return false;
        String[] p = mappedPath.split("/", 4);
        if (p.length < 4 || !REGISTRY_FOLDERS.contains(p[2])) return false;
        JsonObject o = root.getAsJsonObject();
        if (!o.has("values") && !o.has("value")) return false;
        for (String k : o.keySet()) if (!k.equals("replace") && !k.equals("values") && !k.equals("value") && !k.equals("remove")) return false;
        return true;
    }

    /**
     * 1.21.1 limits a template pool element's weight to 1..150 (1.20.1 took any positive int; Dungeon Now Loading writes 300 for its empty element,
     * which fails the whole template pool registry and with it world creation). Over the limit: every weight of the pool is scaled so the largest
     * becomes 150, keeping the ratios (minimum 1).
     */
    private static void templatePool(JsonObject o, Ctx c) {
        if (!(o.get("elements") instanceof JsonArray elements)) return;
        int max = 0;
        for (JsonElement e : elements) if (e.isJsonObject() && e.getAsJsonObject().has("weight") && e.getAsJsonObject().get("weight").isJsonPrimitive()) {
            try { max = Math.max(max, e.getAsJsonObject().get("weight").getAsInt()); } catch (RuntimeException ignored) { }
        }
        if (max <= 150) return;
        for (JsonElement e : elements) if (e.isJsonObject() && e.getAsJsonObject().has("weight") && e.getAsJsonObject().get("weight").isJsonPrimitive()) {
            try {
                int w = e.getAsJsonObject().get("weight").getAsInt();
                e.getAsJsonObject().addProperty("weight", Math.max(1, (int) Math.round(w * 150.0 / max)));
            } catch (RuntimeException ignored) { }
        }
        c.hit("template_pool_weight");
    }

    private static void structureSet(JsonObject o, Ctx c) {
        if (!o.has("placement") || !o.get("placement").isJsonObject()) return;
        JsonObject placement = o.getAsJsonObject("placement");
        if (!placement.has("exclusion_zone") || !placement.get("exclusion_zone").isJsonObject()) return;
        JsonObject zone = placement.getAsJsonObject("exclusion_zone");
        // other_set is one structure set id: a list (which 1.20.1 skipped with a log line) is read as its first entry
        if (zone.has("other_set") && zone.get("other_set").isJsonArray()) {
            JsonArray sets = zone.getAsJsonArray("other_set");
            if (sets.size() > 0) zone.add("other_set", sets.get(0));
            else zone.remove("other_set");
            c.hit("worldgen_range");
        }
        // a tag where one structure set is expected (1.20.1 skipped the set with a log line): the exclusion zone cannot be expressed, so it goes
        if (zone.has("other_set") && zone.get("other_set").isJsonPrimitive() && zone.get("other_set").getAsString().startsWith("#")) {
            placement.remove("exclusion_zone");
            c.hit("worldgen_range");
            return;
        }
        // no structure set at all (a tag of structures under a key the game never had): 1.20.1's optional field took what it could not read as absent, so the
        // set was placed without a zone; 1.21.1 refuses the whole set
        if (!zone.has("other_set") || !zone.has("chunk_count")) {
            placement.remove("exclusion_zone");
            c.hit("worldgen_range");
            return;
        }
        if (zone.has("chunk_count") && zone.get("chunk_count").isJsonPrimitive() && zone.get("chunk_count").getAsInt() > 16) {
            zone.addProperty("chunk_count", 16);
            c.hit("worldgen_range");
        }
    }

    // ---- int providers and spawner categories ------------------------------------------------------------------------------------------

    /** Number provider types 1.20.1 wrote with their fields under {@code value} (int and float providers; the ids may come without the namespace). */
    private static final Set<String> NESTED_INT_PROVIDERS = Set.of("minecraft:uniform", "minecraft:biased_to_bottom", "minecraft:clamped", "minecraft:clamped_normal",
            "minecraft:trapezoid", "uniform", "biased_to_bottom", "clamped", "clamped_normal", "trapezoid");

    /**
     * 1.20.1 wrote an int provider other than a constant as {@code {"type": "minecraft:uniform", "value": {"min_inclusive": 1, "max_inclusive": 3}}} (the
     * dispatch codec nested the fields of a plain codec); 1.20.2 and later put the fields next to the type. Height providers were always flat and have no
     * {@code value} object, so a {@code uniform} object with one is an int provider. A biome's {@code spawners} of a mod's own mob category stay as they
     * are: the runtime reads them (v1_20_1.migrate.MobCategoryNames1201).
     */
    /**
     * A biome's {@code particle.options}: 1.20.5 gave the particle types typed fields instead of a {@code value} wrapper. Block particles
     * ({@code block, falling_dust, dust_pillar, block_marker}) keep their state under {@code block_state}, an item particle holds {@code item}
     * as a stack ({@code id}, {@code count}), the color transition's keys are snake_case.
     */
    private static void particleOptions(JsonObject particle, Ctx c) {
        if (!particle.has("options") || !particle.get("options").isJsonObject()) return;
        JsonObject opt = particle.getAsJsonObject("options");
        if (!opt.has("type") || !opt.get("type").isJsonPrimitive()) return;
        String type = opt.get("type").getAsString();
        if (type.startsWith("minecraft:")) type = type.substring(10);
        switch (type) {
            case "block", "falling_dust", "dust_pillar", "block_marker" -> {
                if (opt.has("value")) {
                    JsonElement v = opt.remove("value");
                    if (v.isJsonPrimitive()) {
                        JsonObject state = new JsonObject();
                        state.addProperty("Name", v.getAsString());
                        v = state;
                    }
                    opt.add("block_state", v);
                    c.hit("particle_options");
                }
            }
            case "item" -> {
                if (opt.has("value")) {
                    JsonElement v = opt.remove("value");
                    JsonObject stack = new JsonObject();
                    if (v.isJsonObject()) {
                        JsonObject old = v.getAsJsonObject();
                        JsonElement id = old.has("id") ? old.get("id") : old.get("item");
                        if (id != null) stack.add("id", id);
                        JsonElement count = old.has("Count") ? old.get("Count") : old.get("count");
                        stack.addProperty("count", count != null && count.isJsonPrimitive() ? count.getAsInt() : 1);
                    } else if (v.isJsonPrimitive()) {
                        stack.add("id", v);
                        stack.addProperty("count", 1);
                    }
                    opt.add("item", stack);
                    c.hit("particle_options");
                }
            }
            case "dust_color_transition" -> {
                if (opt.has("fromColor")) opt.add("from_color", opt.remove("fromColor"));
                if (opt.has("toColor")) opt.add("to_color", opt.remove("toColor"));
                c.hit("particle_options");
            }
            default -> { }
        }
    }

    /**
     * A spawn entry ({@code type}, {@code weight}, {@code minCount}, {@code maxCount}) of a biome's spawners or a structure's spawn override: 1.21.1
     * reads both counts as positive, 1.20.1 and older took 0. An entry that spawns no mob ({@code maxCount} below 1, a way to name a mob that must not
     * spawn there) is left out, which spawns the same nothing (an override with an empty list still replaces the biome's spawns); a {@code minCount}
     * below 1 is read as 1 and the weight scaled by {@code max / (max + 1)} (an approximation, see the inline note). Answers whether the entry is to be left out; one unparsable entry would drop the whole structure or biome.
     */
    private static boolean spawnEntryWithoutMobs(JsonElement e, Ctx c) {
        if (!(e instanceof JsonObject o) || !o.has("type") || !o.has("weight") || !(o.get("minCount") instanceof JsonPrimitive min)
                || !(o.get("maxCount") instanceof JsonPrimitive max) || !min.isNumber() || !max.isNumber()) return false;
        if (max.getAsInt() < 1) {
            c.hit("spawn_count");
            return true;
        }
        if (min.getAsInt() < 1) {
            // 1.20.1 drew min + nextInt(max - min + 1) mobs: with min 0 one draw in (max + 1) spawned nothing. With min 1 every draw spawns, so the
            // entry's weight shrinks by max / (max + 1) and the chance of a non-empty group from this entry stays (the empty draws go to other entries)
            int maxCount = max.getAsInt();
            if (o.get("weight") instanceof JsonPrimitive w && w.isNumber()) {
                o.addProperty("weight", Math.max(1, Math.round(w.getAsInt() * (float) maxCount / (maxCount + 1))));
            }
            o.addProperty("minCount", 1);
            c.hit("spawn_count");
        }
        return false;
    }

    /**
     * The {@code spawners} of a biome modifier, one entry or a list of them, by the same rule. A single entry that spawns no mob becomes an empty list,
     * a valid modifier that adds nothing (only in Forge's own type: another type's codec may not take a list).
     */
    private static void modifierSpawners(JsonObject modifier, Ctx c) {
        JsonElement spawners = modifier.get("spawners");
        if (spawners instanceof JsonArray list) {
            for (int i = list.size() - 1; i >= 0; i--) if (spawnEntryWithoutMobs(list.get(i), c)) list.remove(i);
        } else if (spawners instanceof JsonObject && spawnEntryWithoutMobs(spawners, c)
                && modifier.get("type") instanceof JsonPrimitive type && type.getAsString().matches("(neo)?forge:add_spawns")) {
            modifier.add("spawners", new JsonArray());
        }
    }

    private static void worldgenShapes(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            JsonArray array = e.getAsJsonArray();
            for (int i = array.size() - 1; i >= 0; i--) if (spawnEntryWithoutMobs(array.get(i), c)) array.remove(i);
            for (JsonElement x : array) worldgenShapes(x, c);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        unnestProvider(o, c);
        // a root placer (mangrove roots) without trunk_offset_y: 1.20.1 read it as optional, 1.21.1 requires it, and one unparsable feature fails the whole data load
        if (o.has("root_provider") && o.has("type") && !o.has("trunk_offset_y")) {
            o.addProperty("trunk_offset_y", 0);
            c.hit("root_placer_offset");
        }
        if (o.has("particle") && o.get("particle").isJsonObject()) particleOptions(o.getAsJsonObject("particle"), c);
        for (Map.Entry<String, JsonElement> en : new ArrayList<>(o.entrySet())) worldgenShapes(en.getValue(), c);
    }

    private static void unnestProvider(JsonObject o, Ctx c) {
        if (!(o.get("type") instanceof JsonPrimitive type) || !type.isString() || !NESTED_INT_PROVIDERS.contains(type.getAsString())
                || !(o.get("value") instanceof JsonObject inner)) return;
        o.remove("value");
        for (Map.Entry<String, JsonElement> en : inner.entrySet()) o.add(en.getKey(), en.getValue());
        c.hit("int_provider");
    }

    /** The fields of the number providers in {@link #NESTED_INT_PROVIDERS}: outside world generation a {@code value} without one of them is not theirs. */
    private static final Set<String> PROVIDER_FIELDS = Set.of("min_inclusive", "max_inclusive", "max_exclusive", "source", "mean", "plateau");

    /**
     * The nested providers in the rest of a mod's data: its own loot modifiers, loot functions and data registries read the game's int and float provider
     * codecs too (the "rolls" of a dungeon loot modifier), and one old shape left out the whole file.
     */
    private static void numberProviders(JsonElement e, Ctx c) {
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) numberProviders(x, c);
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.get("value") instanceof JsonObject inner && inner.keySet().stream().anyMatch(PROVIDER_FIELDS::contains)) unnestProvider(o, c);
            for (Map.Entry<String, JsonElement> en : new ArrayList<>(o.entrySet())) numberProviders(en.getValue(), c);
        }
    }

    // ---- armour trims --------------------------------------------------------------------------------------------------------------

    /** The armour materials 1.20.1 could name in a trim material (its {@code ArmorMaterials} enum). */
    private static final Set<String> TRIM_ARMOR = Set.of("leather", "chainmail", "iron", "gold", "diamond", "turtle", "netherite");

    /**
     * A trim material's {@code override_armor_materials}: 1.20.1 knew only the game's own armour there and read a map with any other name (a mod's own
     * material) as an empty one; 1.21.1 looks each name up as a registered armour material and leaves out the whole trim material. Emptied as 1.20.1 did.
     */
    private static void trimMaterial(JsonObject o, Ctx c) {
        if (!(o.get("override_armor_materials") instanceof JsonObject overrides)) return;
        for (String key : overrides.keySet()) {
            if (!TRIM_ARMOR.contains(key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key)) {
                o.remove("override_armor_materials");
                c.hit("trim_override_armor");
                return;
            }
        }
    }

    // ---- dimension types -----------------------------------------------------------------------------------------------------------

    /**
     * 1.21 requires the monster spawn light fields of a dimension type. A 1.16/1.17 dimension type has no height (the world was 256 blocks from y 0,
     * the default 1.18 kept for it) and names its infiniburn tag without the {@code #} 1.18 made mandatory.
     */
    private static void dimensionType(JsonObject o, Ctx c) {
        if (!o.has("height") && !o.has("min_y")) {
            o.addProperty("min_y", 0);
            o.addProperty("height", 256);
            if (!o.has("logical_height")) o.addProperty("logical_height", 256);
            c.hit("dimension_type");
        }
        if (o.get("infiniburn") instanceof JsonPrimitive p && p.isString() && !p.getAsString().startsWith("#")) {
            o.addProperty("infiniburn", "#" + p.getAsString());
            c.hit("dimension_type");
        }
        if (!o.has("monster_spawn_light_level")) {
            JsonObject light = new JsonObject();
            light.addProperty("type", "minecraft:uniform");
            light.addProperty("min_inclusive", 0);
            light.addProperty("max_inclusive", 7);
            o.add("monster_spawn_light_level", light);
            c.hit("dimension_type");
        }
        if (!o.has("monster_spawn_block_light_limit")) {
            o.addProperty("monster_spawn_block_light_limit", 0);
            c.hit("dimension_type");
        }
    }
}
