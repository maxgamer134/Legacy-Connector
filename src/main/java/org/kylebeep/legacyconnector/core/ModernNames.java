package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.api.LegacyVersion;
import org.kylebeep.legacyconnector.api.internal.Convert;
import org.kylebeep.legacyconnector.api.internal.VersionLookup;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ids a mod's modern version uses, for the legacy version the pack runs, so modern add-ons and data that name the modern ids
 * (a Twilight Forest add-on's {@code twilightforest:steeleaf_ingot}) reach the legacy items. Only ids nothing registered are added, as
 * registry aliases of the legacy item (and of its block, for a block item); the legacy ids stay as they are.
 *
 * <ul>
 * <li>Every shim-hosted legacy item gets an alias from its English name in its own namespace ({@code Raw Meef} -> {@code <ns>:raw_meef}),
 *     the way modern mods name their content; two items of one mod with the same name get none.</li>
 * <li>A table ({@code legacyconnector/modern-names/<modern namespace>.tsv}, listed in {@code index.txt}) names the modern version's mod
 *     id, the legacy mods that serve it ({@code from}: their namespaces, which may differ), the modern ids whose name is not the legacy
 *     English name ({@code item}) and the modern version's item tags add-ons use ({@code tag}). A served mod id then counts as loaded for
 *     {@code neoforge:mod_loaded} data conditions ({@link #serves}): its add-ons' integration data names ids this class provides.</li>
 * </ul>
 */
public final class ModernNames {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ModernNames");
    private static final String DIR = "/legacyconnector/modern-names/";

    private record Table(String modern, List<String> from, Map<String, List<String>> items, Map<String, List<String>> tags, Map<String, String> ids) {}

    /**
     * The modern id an old registry id of a served legacy namespace stands for: the table's {@code id} rows (old path -> modern path, for
     * names the modern version changed: 1.12.2 Twilight Forest {@code force_field} is {@code violet_force_field}), else the same path in the
     * modern namespace. Null when no table serves the namespace. Used where legacy code names a native mod's content (API libraries' object
     * holders, v1_12_2/bridge/ApiLibraryHolders1122).
     */
    public static Identifier modernIdOf(String namespace, String path) {
        if (namespace == null || path == null) return null;
        String ns = namespace.toLowerCase(Locale.ROOT);
        for (Table t : cachedTables()) {
            if (!t.from().contains(ns) && !t.modern().equals(ns)) continue;
            String p = t.ids().getOrDefault(path.toLowerCase(Locale.ROOT), path.toLowerCase(Locale.ROOT));
            return Identifier.tryBuild(t.modern(), p);
        }
        return null;
    }

    private static volatile List<Table> cached;

    private static List<Table> cachedTables() {
        List<Table> t = cached;
        if (t == null) cached = t = tables();
        return t;
    }

    /** A legacy item and its English name (lower case). */
    private record Named(Identifier id, String english) {}

    /** Modern mod ids a table serves in this game. */
    private static final Set<String> SERVED = ConcurrentHashMap.newKeySet();
    /** Every alias added: modern id -> the legacy id it resolves to. */
    private static final Map<Identifier, Identifier> ALIASES = new ConcurrentHashMap<>();
    /** Item tags of served mods: tag id -> legacy item ids. */
    private static final Map<Identifier, List<Identifier>> TAGS = new ConcurrentHashMap<>();
    private static boolean contributing;

    private ModernNames() {}

    /** True when a table serves this modern mod id with a legacy mod of the pack. */
    public static boolean serves(String modId) {
        return modId != null && SERVED.contains(modId.toLowerCase(Locale.ROOT));
    }

    /** Adds the aliases; once every legacy mod registered its content (the registries are still open). */
    public static synchronized void apply() {
        long start = System.currentTimeMillis();
        Map<String, List<Named>> byNamespace = new HashMap<>();
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            Identifier id = entry.getKey().identifier();
            if (!LegacyMods.shimHostedId(id.getNamespace())) continue;
            String english = english(entry.getValue(), id.getNamespace());
            if (english != null) byNamespace.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(new Named(id, english));
        }
        int added = 0;
        // tables first: their names win over the English-name rule
        for (Table t : tables()) {
            List<Named> pool = new ArrayList<>();
            for (String ns : t.from()) pool.addAll(byNamespace.getOrDefault(ns, List.of()));
            if (pool.isEmpty()) continue;
            SERVED.add(t.modern());
            Map<String, Identifier> byEnglish = new HashMap<>();
            for (Named n : pool) byEnglish.putIfAbsent(n.english(), n.id());
            for (var row : t.items().entrySet()) {
                for (String name : row.getValue()) {
                    Identifier target = byEnglish.get(name.toLowerCase(Locale.ROOT));
                    if (target != null) {
                        if (alias(Identifier.fromNamespaceAndPath(t.modern(), row.getKey()), target)) added++;
                        break;
                    }
                }
            }
            // legacy mods under another namespace: their English names in the modern one too
            for (String ns : t.from()) {
                if (!ns.equals(t.modern())) added += byEnglishName(t.modern(), byNamespace.getOrDefault(ns, List.of()));
            }
            for (var tag : t.tags().entrySet()) {
                List<Identifier> values = new ArrayList<>();
                for (String path : tag.getValue()) {
                    Identifier wanted = Identifier.fromNamespaceAndPath(t.modern(), path);
                    Identifier real = ALIASES.getOrDefault(wanted, BuiltInRegistries.ITEM.containsKey(wanted) ? wanted : null);
                    if (real != null && !values.contains(real)) values.add(real);
                }
                if (!values.isEmpty()) TAGS.put(Identifier.fromNamespaceAndPath(t.modern(), tag.getKey()), values);
            }
        }
        for (var e : byNamespace.entrySet()) added += byEnglishName(e.getKey(), e.getValue());
        if (!TAGS.isEmpty() && !contributing) {
            contributing = true;
            GeneratedPack.addRecipeContributor(ModernNames::contributeTags);
        }
        LOG.info("Modern names: {} alias(es) for {} legacy mod namespace(s), serving {} in {} ms", added, byNamespace.size(), SERVED,
                System.currentTimeMillis() - start);
    }

    /** {@code <namespace>:<English name>} for each item whose English name no other item of the list shares. */
    private static int byEnglishName(String namespace, List<Named> items) {
        Map<String, Identifier> unique = new LinkedHashMap<>();
        for (Named n : items) {
            String path = NameMappings.ownPath(n.english());
            if (path == null) continue;
            if (!unique.containsKey(path)) unique.put(path, n.id());
            else if (!n.id().equals(unique.get(path))) unique.put(path, null); // two items, one name: neither gets it
        }
        int added = 0;
        for (var e : unique.entrySet()) {
            if (e.getValue() != null && alias(Identifier.fromNamespaceAndPath(namespace, e.getKey()), e.getValue())) added++;
        }
        return added;
    }

    private static boolean alias(Identifier from, Identifier to) {
        if (from.equals(to) || ALIASES.containsKey(from) || BuiltInRegistries.ITEM.containsKey(from)) return false;
        if (!addAlias(BuiltInRegistries.ITEM, from, to)) return false;
        ALIASES.put(from, to);
        if (BuiltInRegistries.BLOCK.containsKey(to) && !BuiltInRegistries.BLOCK.containsKey(from)) addAlias(BuiltInRegistries.BLOCK, from, to);
        return true;
    }

    private static boolean addAlias(Registry<?> registry, Identifier from, Identifier to) {
        try {
            registry.addAlias(from, to);
            return true;
        } catch (RuntimeException e) {
            LOG.debug("Could not alias {} to {}: {}", from, to, e.toString());
            return false;
        }
    }

    /** The legacy item's English name (lower case) from its mod's own translations, or null. */
    static String english(Item item, String namespace) {
        try {
            LegacyVersion version = VersionLookup.ofNamespace(namespace).orElse(null);
            if (version == null || version == LegacyVersion.V1_20_1) return null;
            Object legacy = Convert.itemToLegacy(new ItemStack(item), version);
            if (legacy == null) return null;
            Object key = org.kylebeep.legacyconnector.api.LegacyAccess.invoke(legacy, "getUnlocalizedName");
            if (!(key instanceof String k) || k.isEmpty()) return null;
            String name = GeneratedTranslations.get("en_US", k + ".name");
            if (name == null) name = GeneratedTranslations.get("en_US", k);
            return name == null || name.isBlank() ? null : name.strip().toLowerCase(Locale.ROOT);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static void contributeTags(PackType type, Map<String, java.util.function.Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        for (var e : TAGS.entrySet()) {
            StringBuilder json = new StringBuilder("{\"replace\":false,\"values\":[");
            for (int i = 0; i < e.getValue().size(); i++) {
                if (i > 0) json.append(',');
                json.append("{\"id\":\"").append(e.getValue().get(i)).append("\",\"required\":false}");
            }
            byte[] bytes = json.append("]}").toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + e.getKey().getNamespace() + "/tags/item/" + e.getKey().getPath() + ".json", () -> bytes);
        }
    }

    private static List<Table> tables() {
        List<Table> out = new ArrayList<>();
        String index = text(DIR + "index.txt");
        if (index == null) return out;
        for (String file : index.split("\\R")) {
            file = file.strip();
            if (file.isEmpty() || file.startsWith("#")) continue;
            String body = text(DIR + file);
            if (body == null) continue;
            String modern = file.replaceFirst("\\.tsv$", "").toLowerCase(Locale.ROOT);
            List<String> from = new ArrayList<>();
            Map<String, List<String>> items = new LinkedHashMap<>();
            Map<String, List<String>> tags = new LinkedHashMap<>();
            Map<String, String> ids = new HashMap<>();
            for (String line : body.split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] c = line.split("\t");
                switch (c[0].strip()) {
                    case "from" -> {
                        for (int i = 1; i < c.length; i++) from.add(c[i].strip().toLowerCase(Locale.ROOT));
                    }
                    case "item" -> {
                        if (c.length >= 3) items.put(c[1].strip(), List.of(c[2].strip().split("\\s*\\|\\s*")));
                    }
                    case "tag" -> {
                        if (c.length >= 3) tags.put(c[1].strip(), List.of(c[2].strip().split("\\s*\\|\\s*")));
                    }
                    case "id" -> {
                        if (c.length >= 3) for (String old : c[2].strip().split("\\s*\\|\\s*")) ids.put(old.toLowerCase(Locale.ROOT), c[1].strip());
                    }
                    default -> LOG.debug("{}: unknown line {}", file, line);
                }
            }
            if (from.isEmpty()) from.add(modern);
            out.add(new Table(modern, from, items, tags, ids));
        }
        return out;
    }

    private static String text(String path) {
        try (InputStream in = ModernNames.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
