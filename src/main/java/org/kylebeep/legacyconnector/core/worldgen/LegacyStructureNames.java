package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * The names of the structures of legacy mods, as a modern mod gives them: {@code <mod>:<building>}, the biomes it stands in as
 * {@code #<mod>:has_structure/<building>} ({@code /locate biome}) and a structure tag {@code #<mod>:<building>} ({@code /locate structure}). Numbered
 * kinds of one building ({@code a_house1}, {@code a_house2}) share both tags. Until 0.6.2 the ids were {@code <mod>:legacy/<name>}, which chunks
 * of older worlds hold: those stay aliases.
 */
public final class LegacyStructureNames {
    /** Id of an older build to the one it has now. */
    private static final Map<Identifier, Identifier> RENAMED = new ConcurrentHashMap<>();

    /** The ids with their mod's initials in front, and the name without them. */
    private static final Map<Identifier, String> PLAIN = new ConcurrentHashMap<>();

    private LegacyStructureNames() {}

    /** {@code AbyStronghold} -> {@code aby_stronghold}. */
    public static String snake(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                char prev = i > 0 ? name.charAt(i - 1) : '_';
                char next = i + 1 < name.length() ? name.charAt(i + 1) : '_';
                if (Character.isLowerCase(prev) || Character.isDigit(prev) || (Character.isUpperCase(prev) && Character.isLowerCase(next))) sb.append('_');
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(Character.isLetterOrDigit(c) ? c : '_');
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    /** The name a map structure gives itself, without the mod's own in front: {@code LOTR.DwarvenMine} -> {@code dwarven_mine}. */
    public static String own(String mod, String name) {
        String snake = snake(name);
        return snake.startsWith(mod + "_") ? snake.substring(mod.length() + 1) : snake;
    }

    /**
     * A free id {@code <namespace>:<name>}, or null when the name can be none; the one an older build gave ({@code legacy/<old>}) leads to it. A name
     * that is not only this mod's gets the mod's initials ({@code shadowworld:sw_tower}, {@link SharedNames}). Which names those are changes with the
     * installed mods, so the form that is not used leads to the one that is.
     */
    public static Identifier id(String namespace, String name, String old, Predicate<Identifier> taken) {
        return id(namespace, name, old, taken, SharedNames.shared(namespace, name.isEmpty() ? "unnamed" : name), SharedNames.initials(namespace) + "_");
    }

    static Identifier id(String namespace, String name, String old, Predicate<Identifier> taken, boolean shared, String initials) {
        if (name.isEmpty()) name = "unnamed";
        String plain = name;
        if (shared && !name.startsWith(initials)) name = initials + name;
        Identifier id = Identifier.tryBuild(namespace, name);
        if (id == null) return null;
        for (int n = 2; taken.test(id); n++) id = id.withPath(name + "_" + n);
        renamed(namespace, old, id);
        if (name.equals(plain)) {
            RENAMED.putIfAbsent(id.withPrefix(initials), id);
        } else {
            String without = id.getPath().substring(initials.length());
            PLAIN.put(id, without);
            RENAMED.putIfAbsent(id.withPath(without), id);
        }
        return id;
    }

    /** The name of a structure without the initials {@link #id} put in front. */
    static String plain(Identifier id) {
        return PLAIN.getOrDefault(id, id.getPath());
    }

    /** The older build's id for {@code old} (numbered as it numbered equal names) leads to {@code now}. */
    static void renamed(String namespace, String old, Identifier now) {
        Identifier before = Identifier.tryBuild(namespace, "legacy/" + old);
        if (before == null) return;
        for (int n = 2; RENAMED.putIfAbsent(before, now) != null; n++) before = before.withPath("legacy/" + old + "_" + n);
    }

    /** An id without {@code legacy/} that a build gave leads to {@code now}. */
    static void formerly(String namespace, String name, Identifier now) {
        Identifier before = Identifier.tryBuild(namespace, name);
        if (before != null && !before.equals(now)) RENAMED.putIfAbsent(before, now);
    }

    /** The ids a structure had. */
    static List<Identifier> former(Identifier id) {
        List<Identifier> out = new java.util.ArrayList<>();
        RENAMED.forEach((before, now) -> {
            if (now.equals(id)) out.add(before);
        });
        return out;
    }

    /** The id a structure has now. */
    public static Identifier current(Identifier id) {
        return RENAMED.getOrDefault(id, id);
    }

    /** Chunks and commands with an older build's ids find the structures (a world's registries were loaded). */
    public static void addAliases(RegistryAccess access) {
        var structures = access.registry(Registries.STRUCTURE).orElse(null);
        if (structures == null) return;
        RENAMED.forEach((old, now) -> {
            if (!structures.containsKey(now) || structures.containsKey(old)) return;
            try {
                structures.addAlias(old, now);
            } catch (RuntimeException e) {
                LoggerFactory.getLogger("LegacyConnector/Structures").warn("No alias {} for the structure {}: {}", old, now, e.toString());
            }
        });
    }

    /** The building each id belongs to: the name without its number when several kinds share it, else the name itself. */
    static Map<Identifier, Identifier> buildings(Collection<Identifier> ids, Predicate<Identifier> others) {
        Map<Identifier, Integer> kinds = new HashMap<>();
        for (Identifier id : ids) kinds.merge(withoutNumber(id), 1, Integer::sum);
        Map<Identifier, Identifier> out = new HashMap<>();
        for (Identifier id : ids) {
            Identifier building = withoutNumber(id);
            out.put(id, kinds.get(building) > 1 && !others.test(building) ? building : id);
        }
        return out;
    }

    private static Identifier withoutNumber(Identifier id) {
        String path = id.getPath().replaceFirst("_?\\d+$", "");
        return path.isEmpty() ? id : id.withPath(path);
    }

    /** The biome tag of a building, {@code <mod>:has_structure/<building>}. */
    static Identifier biomes(Identifier building) {
        return building.withPrefix("has_structure/");
    }

    /** Structures a shared word must have to be a group. */
    private static final int GROUP_MIN = 3;

    /**
     * The groups of a mod's structures, by the words their names begin or end with, as the game groups its villages: {@code angmar_tower},
     * {@code angmar_camp} and {@code angmar_shrine} are {@code #<mod>:angmar}, and {@code angmar_tower}, {@code mordor_tower} and
     * {@code gondor_tower} are {@code #<mod>:tower}. Of names that share more words ({@code blue_mountains_...}) the group has them all.
     */
    static Map<Identifier, java.util.TreeSet<Identifier>> groups(Collection<Identifier> ids) {
        Map<Identifier, java.util.TreeSet<Identifier>> out = new TreeMap<>();
        for (boolean front : new boolean[] {true, false}) {
            Map<Identifier, java.util.TreeSet<Identifier>> shared = new TreeMap<>();
            for (Identifier id : ids) {
                String[] words = plain(id).replaceFirst("_?\\d+$", "").split("_");
                for (int n = 1; n <= words.length; n++) {
                    String name = String.join("_", front ? java.util.Arrays.copyOfRange(words, 0, n) : java.util.Arrays.copyOfRange(words, words.length - n, words.length));
                    if (!name.isEmpty()) shared.computeIfAbsent(id.withPath(name), k -> new java.util.TreeSet<>()).add(id);
                }
            }
            shared.forEach((group, members) -> {
                if (members.size() < GROUP_MIN || JOINING.contains(group.getPath())) return;
                String word = group.getPath() + "_", end = "_" + group.getPath();
                // the same structures under a longer shared name: that one is the group
                for (var other : shared.entrySet()) {
                    String path = other.getKey().getPath();
                    if (other.getKey().getNamespace().equals(group.getNamespace()) && (front ? path.startsWith(word) : path.endsWith(end))
                            && other.getValue().equals(members)) return;
                }
                out.computeIfAbsent(group, k -> new java.util.TreeSet<>()).addAll(members);
            });
        }
        return out;
    }

    /** Words that name nothing by themselves. */
    private static final java.util.Set<String> JOINING = java.util.Set.of("the", "of", "a", "an", "and", "in", "on", "base", "part", "piece", "start", "main", "old", "new");

    /** Writes the structure tags: building to its kinds, and the groups ({@link #groups}) with their biomes; {@code others} are ids written elsewhere. */
    static void tags(Map<Identifier, Identifier> buildings, Predicate<Identifier> others, Map<String, Supplier<byte[]>> out) {
        Map<Identifier, java.util.TreeSet<Identifier>> tags = new TreeMap<>();
        buildings.forEach((id, building) -> tags.computeIfAbsent(building, b -> new java.util.TreeSet<>()).add(id));
        groups(buildings.keySet()).forEach((group, members) -> {
            if (others.test(group)) return; // another structure's own name, with a tag of its own
            tags.computeIfAbsent(group, b -> new java.util.TreeSet<>()).addAll(members);
            JsonArray biomes = new JsonArray();
            members.stream().map(m -> "#" + biomes(buildings.get(m))).distinct().filter(t -> !t.equals("#" + biomes(group))).forEach(biomes::add);
            String path = "data/" + group.getNamespace() + "/tags/worldgen/biome/" + biomes(group).getPath() + ".json";
            if (!buildings.containsValue(group)) out.putIfAbsent(path, tag(biomes));
        });
        tags.forEach((building, ids) -> {
            JsonArray values = new JsonArray();
            for (Identifier id : ids) values.add(id.toString());
            out.put("data/" + building.getNamespace() + "/tags/worldgen/structure/" + building.getPath() + ".json", tag(values));
        });
    }

    private static Supplier<byte[]> tag(JsonArray values) {
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
        return () -> bytes;
    }
}
