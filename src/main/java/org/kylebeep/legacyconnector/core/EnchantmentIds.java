package org.kylebeep.legacyconnector.core;

import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.NameMappings.Kind;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;
import org.kylebeep.legacyconnector.core.worldgen.LegacyStructureNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ids of old mods' enchantments (docs/wiki/Name-Mappings.md, "Enchantments"). An old enchantment has a translation key and no id
 * ({@code enchantment.molecule.asparticAcid.coated}), so its id is made of its English name in the mod's own jar, else of the words of the key. The ids
 * depend on the enchantments of the mod and its jar alone: not on the language, on the order they are made or asked in, or on names a mod adds while it
 * runs (some only do on a client). The id earlier builds gave leads to the one now ({@link #addAliases}).
 */
public final class EnchantmentIds {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Names");

    /**
     * An enchantment that needs an id.
     *
     * @param former the id earlier builds gave it; no two enchantments have the same
     * @param modId the legacy mod's own id, or null
     * @param key its translation key, or null when its former id is a name the mod chose as an id and stays
     * @param type the simple name of its class, for one without a key
     * @param english the mod's English texts
     */
    public record Unnamed(ResourceLocation former, String modId, String key, String type, Map<String, String> english) {}

    /** The ids of one family of versions: {@code now} by former id, and every other id that leads to one of them. */
    public record Ids(Map<ResourceLocation, ResourceLocation> now, Map<ResourceLocation, ResourceLocation> aliases) {
        public static final Ids NONE = new Ids(Map.of(), Map.of());

        /** The id an enchantment has now, asked with that one or another it had; {@code id} itself when it is none of these. */
        public ResourceLocation current(ResourceLocation id) {
            return aliases.getOrDefault(id, id);
        }
    }

    private EnchantmentIds() {}

    /** Gives every enchantment its id. The same enchantments get the same ids in any order. */
    public static Ids assign(Collection<Unnamed> all) {
        Set<ResourceLocation> formers = new HashSet<>();
        for (Unnamed e : all) formers.add(e.former);
        List<Unnamed> list = List.copyOf(all);
        List<List<ResourceLocation>> names = new ArrayList<>();
        for (Unnamed e : list) {
            Set<ResourceLocation> own = new LinkedHashSet<>();
            for (String path : paths(e)) {
                ResourceLocation id = path == null ? null : ResourceLocation.tryBuild(e.former.getNamespace(), path);
                // never what another enchantment was called: a stack saved with that id would turn into this one
                if (id != null && (id.equals(e.former) || !formers.contains(id))) own.add(id);
            }
            own.add(e.former);
            names.add(List.copyOf(own));
        }
        boolean on = NameMappings.ownNamesOn(Kind.ENCHANTMENT);
        int[] at = new int[list.size()];
        if (!on) for (int i = 0; i < at.length; i++) at[i] = names.get(i).indexOf(list.get(i).former);
        // several with one name: none of them gets it, each goes on to its next one; the last, its former id, is its own
        for (boolean again = true; again;) {
            again = false;
            Map<ResourceLocation, List<Integer>> wanted = new HashMap<>();
            for (int i = 0; i < at.length; i++) wanted.computeIfAbsent(names.get(i).get(at[i]), k -> new ArrayList<>()).add(i);
            for (List<Integer> same : wanted.values()) {
                if (same.size() < 2) continue;
                for (int i : same) {
                    if (at[i] >= names.get(i).size() - 1) continue;
                    at[i]++;
                    again = true;
                }
            }
        }
        Map<ResourceLocation, ResourceLocation> now = new LinkedHashMap<>();
        for (int i = 0; i < at.length; i++) now.put(list.get(i).former, names.get(i).get(at[i]));
        // the names it could have had lead to it as well, unless they are more than one's: the switch, a name in the config or another version of the mod
        // changes which of them is the id
        Set<ResourceLocation> taken = new HashSet<>(now.values());
        Map<ResourceLocation, ResourceLocation> aliases = new HashMap<>();
        Set<ResourceLocation> ambiguous = new HashSet<>();
        for (int i = 0; i < at.length; i++) {
            ResourceLocation id = now.get(list.get(i).former);
            for (ResourceLocation other : names.get(i)) {
                if (taken.contains(other) || ambiguous.contains(other)) continue;
                if (aliases.putIfAbsent(other, id) != null) {
                    aliases.remove(other);
                    ambiguous.add(other);
                }
            }
            String mod = id.getNamespace(), was = list.get(i).former.getPath();
            NameMappings.record(Kind.ENCHANTMENT, mod, was, id, NameMappings.name(Kind.ENCHANTMENT, list.get(i).modId, mod, was) != null
                    ? NameMappings.source(Kind.ENCHANTMENT, list.get(i).modId, mod, was) : id.getPath().equals(was) ? "derived" : "name");
        }
        return new Ids(Map.copyOf(now), Map.copyOf(aliases));
    }

    /**
     * The ids with those an enchantment could have had as another mod's ({@code elsewhere}, by its former id): they lead to it too, unless they are
     * another enchantment's or more than one could have had them.
     */
    public static Ids withFormerOwners(Ids ids, Map<ResourceLocation, List<Unnamed>> elsewhere) {
        if (elsewhere.isEmpty()) return ids;
        Map<ResourceLocation, Set<ResourceLocation>> more = new HashMap<>();
        elsewhere.forEach((former, others) -> {
            ResourceLocation now = ids.now.get(former);
            if (now == null) return;
            for (Unnamed e : others) {
                more.computeIfAbsent(e.former, k -> new HashSet<>()).add(now);
                for (String path : paths(e)) {
                    ResourceLocation id = path == null ? null : ResourceLocation.tryBuild(e.former.getNamespace(), path);
                    if (id != null) more.computeIfAbsent(id, k -> new HashSet<>()).add(now);
                }
            }
        });
        Set<ResourceLocation> taken = new HashSet<>(ids.now.values());
        Map<ResourceLocation, ResourceLocation> aliases = new HashMap<>(ids.aliases);
        more.forEach((id, all) -> {
            if (all.size() == 1 && !taken.contains(id)) aliases.putIfAbsent(id, all.iterator().next());
        });
        return new Ids(ids.now, Map.copyOf(aliases));
    }

    /** The paths an enchantment could have, the best first; null for one it has not. */
    private static List<String> paths(Unnamed e) {
        String namespace = e.former.getNamespace();
        List<String> out = new ArrayList<>();
        out.add(NameMappings.name(Kind.ENCHANTMENT, e.modId, namespace, e.former.getPath()));
        if (e.key == null) return out;
        String key = e.key.replaceAll("(?i)\u00a7[0-9a-fk-or]", "").strip();
        String[] parts = parts(key);
        if (parts.length > 0 && !parts[parts.length - 1].equals("null")) {
            out.addAll(translated(key, e.english));
            out.add(usable(words(withoutQualifiers(parts, e.modId, namespace)), e.modId, namespace));
        }
        String type = e.type == null ? "" : e.type.replaceFirst("^(Enchantment|Enchant)(?=[A-Z])", "").replaceFirst("(?<=[a-z0-9])(Enchantment|Enchant)$", "");
        if (type.length() > 2 && !type.equals("Enchantment")) out.add(usable(LegacyStructureNames.snake(type), e.modId, namespace));
        return out;
    }

    /**
     * What the mod's language file makes of the key: its English name, then the last word of the key that has it. A key without an entry of its own may
     * begin with one that has ({@code molecule.asparticAcid} of {@code molecule.asparticAcid.coated}); what follows is added to it.
     */
    private static List<String> translated(String key, Map<String, String> english) {
        String bare = key.replaceFirst("^enchantment\\.", "");
        for (String k : List.of(key, bare)) {
            String entry = entry(k, english);
            if (entry != null) return translated(entry, k, "", english);
        }
        String[] all = parts(bare);
        for (int cut = lastSeparator(bare), n = 1; cut > 0; cut = lastSeparator(bare.substring(0, cut)), n++) {
            String start = bare.substring(0, cut);
            if (lastSeparator(start) < 0) break; // a category ("molecule"), not a thing with a name
            for (String k : List.of("enchantment." + start, start)) {
                String entry = entry(k, english);
                if (entry != null && n < all.length) return translated(entry, k, "_" + words(List.of(all).subList(all.length - n, all.length)), english);
            }
        }
        return List.of();
    }

    private static List<String> translated(String entry, String key, String rest, Map<String, String> english) {
        String name = shared(entry, key, english) ? null
                : NameMappings.ownPath(Normalizer.normalize(english.get(entry), Normalizer.Form.NFD).replaceAll("\\p{M}+", ""));
        String last = words(List.of(key.substring(lastSeparator(key) + 1)));
        List<String> out = new ArrayList<>();
        out.add(name == null ? null : name + rest);
        out.add(last.isEmpty() || NameMappings.numbered(last) ? null : last + rest);
        return out;
    }

    /** The language key with the English text of {@code key}, or null when it has none that can be a name. */
    private static String entry(String key, Map<String, String> english) {
        for (String k : List.of(key, key + ".name")) {
            String text = english.get(k);
            if (text != null && !text.isBlank() && !text.contains("%") && !text.equals(k)) return k;
        }
        return null;
    }

    /** Whether the mod gives another thing of the same category the same English name ("Imbuement" of a sword and of a bow). */
    private static boolean shared(String entry, String key, Map<String, String> english) {
        String category = key.substring(0, lastSeparator(key) + 1), ending = entry.substring(key.length()), text = english.get(entry).strip();
        for (var e : english.entrySet()) {
            String k = e.getKey();
            if (k.equals(entry) || k.length() <= category.length() + ending.length() || !k.startsWith(category) || !k.endsWith(ending)) continue;
            if (lastSeparator(k.substring(category.length(), k.length() - ending.length())) < 0 && text.equalsIgnoreCase(e.getValue().strip())) return true;
        }
        return false;
    }

    private static final Pattern SEPARATORS = Pattern.compile("[.:/]+");

    private static String[] parts(String key) {
        List<String> out = new ArrayList<>();
        for (String part : SEPARATORS.split(key)) if (!part.isBlank()) out.add(part);
        return out.toArray(String[]::new);
    }

    private static int lastSeparator(String s) {
        return Math.max(s.lastIndexOf('.'), Math.max(s.lastIndexOf(':'), s.lastIndexOf('/')));
    }

    private static final Set<String> QUALIFIERS = Set.of("enchantment", "enchantments", "enchant", "ench");

    /** The parts of a key after "enchantment" and the mod's name, or the beginning of it ({@code cofh} of CoFHCore). */
    private static List<String> withoutQualifiers(String[] parts, String... mods) {
        int from = 0, to = parts.length;
        if (to > 1 && parts[to - 1].equals("name")) to--;
        next:
        for (; from < to - 1; from++) {
            String part = parts[from].toLowerCase(java.util.Locale.ROOT);
            if (QUALIFIERS.contains(part)) continue;
            for (String mod : mods) {
                if (mod == null) continue;
                String m = mod.toLowerCase(java.util.Locale.ROOT);
                if (part.equals(m) || part.length() > 3 && m.startsWith(part)) continue next;
            }
            break;
        }
        return List.of(parts).subList(from, to);
    }

    private static String words(List<String> parts) {
        List<String> out = new ArrayList<>();
        for (String part : parts) {
            String words = LegacyStructureNames.snake(part);
            if (!words.isEmpty()) out.add(words);
        }
        return String.join("_", out);
    }

    private static String usable(String path, String... mods) {
        return path.isEmpty() || NameMappings.numbered(path, mods) ? null : path;
    }

    /** The English texts in the mod's jar; none when it cannot be read. */
    public static Map<String, String> english(LegacyModRecord mod) {
        try {
            Path jar = mod == null || mod.container == null && mod.metadata == null ? null : mod.originalFile();
            return jar == null ? Map.of() : GeneratedTranslations.english(jar);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No English texts of {}: {}", mod, e.toString());
            return Map.of();
        }
    }

    /** Stacks, tags and commands with a former id find the enchantment (a world's registries were loaded, or came from the server). */
    public static void addAliases(RegistryAccess access) {
        var enchantments = access.registry(Registries.ENCHANTMENT).orElse(null);
        if (enchantments == null) return;
        try {
            if (LegacyMods.hasFamily("1.7.10")) addAliases(enchantments, org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710.ids());
            if (LegacyMods.hasFamily("1.12.2")) addAliases(enchantments, org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.ids());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The former ids of old mods' enchantments are not known in this world", e);
        }
    }

    public static void addAliases(Registry<?> enchantments, Ids ids) {
        ids.aliases.forEach((other, now) -> {
            if (!enchantments.containsKey(now) || enchantments.containsKey(other)) return;
            try {
                enchantments.addAlias(other, now);
            } catch (RuntimeException e) {
                LOG.warn("No alias {} for the enchantment {}: {}", other, now, e.toString());
            }
        });
    }
}
