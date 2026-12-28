package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;

/** Which ground an old ore sits in, told by its names and harvest tool (1.12 had no such notion beyond them). */
public final class OreHost {
    private OreHost() {}

    /** The tags every subtype of a block has: what a tag of the whole block may claim. Empty for no subtypes. */
    static Set<String> common(List<Set<String>> subtypes) {
        if (subtypes.isEmpty()) return Set.of();
        Set<String> out = new LinkedHashSet<>(subtypes.get(0));
        for (Set<String> tags : subtypes) out.retainAll(tags);
        return out;
    }

    private static final Pattern GAME_TEXTURE = Pattern.compile("\"(?:minecraft:)?blocks?/([a-z0-9_]+)\"");
    private static final Pattern MODEL = Pattern.compile("\"(?:model|parent)\"\\s*:\\s*\"([^\"]+)\"");

    /**
     * The ground an ore's blockstate file and its models draw behind the ore when that is one of the game's own textures: {@code netherrack} or
     * {@code end_stone}. Null when they show stone, or say nothing (an ore with a picture of its own).
     *
     * @param files the text of an asset path, or null
     */
    public static String drawnOn(Identifier block, Function<String, String> files) {
        Set<String> seen = new LinkedHashSet<>();
        Deque<String> todo = new ArrayDeque<>(List.of("assets/" + block.getNamespace() + "/blockstates/" + block.getPath() + ".json"));
        String ground = null;
        while (!todo.isEmpty() && seen.size() < 16) {
            String path = todo.poll();
            if (!seen.add(path)) continue;
            String text = files.apply(path);
            if (text == null) continue;
            text = text.toLowerCase(Locale.ROOT);
            for (var m = GAME_TEXTURE.matcher(text); m.find(); ) {
                String texture = m.group(1);
                if (texture.equals("stone")) return null;
                if (texture.startsWith("netherrack")) ground = "netherrack";
                else if (texture.startsWith("end_stone")) ground = "end_stone";
            }
            for (var m = MODEL.matcher(text); m.find(); ) {
                Identifier model = Identifier.tryParse(m.group(1));
                if (model == null) continue;
                String name = model.getPath();
                // the game's own shapes name no ground; 1.12's blockstates leave the block/ folder out
                if (model.getNamespace().equals("minecraft")) continue;
                if (!name.startsWith("block/") && !name.startsWith("item/")) name = "block/" + name;
                todo.add("assets/" + model.getNamespace() + "/models/" + name + ".json");
            }
        }
        return ground;
    }

    /** Rocks of mods: an ore block with one subtype per rock names them so ({@code oreuranium.limestone.reddish}). */
    private static final Set<String> OTHER_ROCKS = Set.of("limestone", "marble", "basalt", "granite", "diorite", "andesite", "slate", "schist", "gneiss",
            "rhyolite", "gabbro", "dolomite", "komatiite", "migmatite", "eclogite", "soapstone", "blueschist", "greenschist", "greywacke", "chert",
            "siltstone", "quartzite", "dacite");

    /** Rocks that are mined themselves as well: {@code oreLignite} is a mineral in stone, {@code iron_ore_lignite} an iron ore in lignite. */
    private static final Set<String> MINED_ROCKS = Set.of("lignite", "shale", "chalk");

    /** Words of an ore's name that name no mineral. */
    private static final Set<String> NO_MINERAL = Set.of("ore", "ores", "oil", "block", "name", "small", "poor", "rich", "dense", "sample");

    /** Whether the names say the ore sits in a rock of its own that is neither stone nor deepslate: it has no form in either. */
    public static boolean inOtherRock(Collection<String> texts) {
        for (String text : texts) {
            for (String w : text.replaceAll("(?<=[a-z])(?=[A-Z])", " ").toLowerCase(Locale.ROOT).split("[^a-z]+")) if (OTHER_ROCKS.contains(w)) return true;
        }
        boolean host = false;
        for (String text : texts) {
            List<String> words = oreWords(text);
            if (words.stream().noneMatch(MINED_ROCKS::contains)) continue;
            if (words.stream().allMatch(w -> MINED_ROCKS.contains(w) || NO_MINERAL.contains(w))) return false; // the rock is what is mined
            host = true;
        }
        return host;
    }

    /**
     * Whether a value of a block state's property is the rock an ore sits in ({@code type=dacite}). A property is about rocks when one of its values is a rock
     * nobody mines for itself: lignite among limestone, chalk and shale is a rock, among copper and tin it is what is mined.
     *
     * @param value the name of the subtype's value
     * @param values the names of all values the property has
     */
    public static boolean isRockAmong(String value, Collection<String> values) {
        return hasWord(value, OTHER_ROCKS) || hasWord(value, MINED_ROCKS) && values.stream().anyMatch(v -> hasWord(v, OTHER_ROCKS));
    }

    private static boolean hasWord(String name, Set<String> words) {
        for (String w : name.toLowerCase(Locale.ROOT).split("[^a-z]+")) if (words.contains(w)) return true;
        return false;
    }

    /** The words of a name from its first part that says "ore" on: what stands before ({@code tile.}, a mod's id) says nothing. Empty when none says so. */
    private static List<String> oreWords(String text) {
        List<String> out = new java.util.ArrayList<>();
        for (String part : text.split("[.:]")) {
            List<String> words = new java.util.ArrayList<>(List.of(part.replaceAll("(?<=[a-z])(?=[A-Z])", " ").toLowerCase(Locale.ROOT).split("[^a-z]+")));
            words.remove("");
            if (!out.isEmpty() || words.stream().anyMatch(w -> w.startsWith("ore"))) out.addAll(words);
        }
        return out;
    }

    /**
     * @param texts ore dictionary names and display name
     * @param tool the harvest tool the block declares for this subtype, or null
     * @return null for a stone ore; else {@code netherrack}, {@code end_stone}, {@code obsidian}, {@code sandstone}, {@code dirt},
     *     {@code gravel}, {@code sand}, or {@code ""} for another soft ground. Words such as dense, poor or sample say nothing about the ground
     */
    public static String of(Collection<String> texts, String tool) {
        StringBuilder words = new StringBuilder(" ");
        for (String text : texts) {
            String spaced = text.replaceAll("(?<=[a-z])(?=[A-Z])", " ").toLowerCase(Locale.ROOT);
            for (String w : spaced.split("[^a-z]+")) if (!w.isEmpty()) words.append(w).append(' ');
            words.append("| ");
        }
        String s = words.toString();
        if (s.contains(" netherrack ") || s.contains(" nether ")) return "netherrack";
        if (s.contains(" end stone ") || s.contains(" endstone ") || s.contains(" end ")) return "end_stone";
        if (s.contains(" obsidian ")) return "obsidian";
        if (s.contains(" sandstone ")) return "sandstone";
        if (s.contains(" dirt ")) return "dirt";
        boolean shovel = "shovel".equals(tool);
        if (s.contains(" gravel ") || shovel && s.contains(" shale ")) return "gravel";
        // saltpeter (niter) is the mineral that forms in sand and desert ground, not in rock: a mod's saltpeter ore sits in sand
        if (s.contains(" sand ") || s.contains(" saltpeter ") || s.contains(" saltpetre ") || s.contains(" niter ") || s.contains(" nitre ")) return "sand";
        return shovel ? "" : null;
    }
}
