package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The blockstate and model files of a 1.18.2/1.19.2 pack class that answers by id but lists no client assets (a library's runtime-generated pack), put
 * into the listings 1.21.1 builds its blockstate and model maps from ({@code FileToIdConverter} of {@code blockstates} and {@code models}, through
 * {@code FileToIdConverterUnlistedMixin}). Up to 1.19.2 the client loaded each blockstate and model by id; 1.21.1 lists the folders. A view over the
 * listed maps that loads by id ({@code UnlistedAssets1192}, on {@code ModelManager}) is not enough where another mod builds the maps itself from the
 * listing (ModernFix's dynamic resources: a lazy map whose keys are the listed files, so an unlisted file was no key and every generated hanging sign
 * rendered as the missing model). The files are found as 1.19.2's loading reached them: the blockstate of every block and the item model of every item
 * in those packs' namespaces, then the models those name, their parents, overrides and parts; a file is added when one of those packs serves it, as
 * the top pack's file by id (so a generated file wins over a jar's template, as it did by id).
 */
public final class UnlistedListing1192 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models");
    private static final Map<ResourceManager, Files> CACHE = Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The blockstate and model files (full paths, {@code ns:blockstates/x.json}) the legacy packs of a resource manager serve. */
    record Files(Set<Identifier> blockStates, Set<Identifier> models) {
        static final Files NONE = new Files(Set.of(), Set.of());
    }

    private UnlistedListing1192() {
    }

    /** {@code FileToIdConverter.listMatchingResources}: the listed files, with the legacy packs' blockstates or models added (prefix {@code blockstates}/{@code models}). */
    public static Map<Identifier, Resource> resources(String prefix, String extension, Map<Identifier, Resource> listed, ResourceManager manager) {
        return withFiles(listed, filesFor(prefix, extension, manager), file -> manager.getResource(file).orElse(null));
    }

    /** {@code FileToIdConverter.listMatchingResourceStacks}: as {@link #resources}, each file with its whole stack. */
    public static Map<Identifier, List<Resource>> resourceStacks(String prefix, String extension, Map<Identifier, List<Resource>> listed,
            ResourceManager manager) {
        return withFiles(listed, filesFor(prefix, extension, manager), file -> {
            List<Resource> stack = manager.getResourceStack(file);
            return stack.isEmpty() ? null : stack;
        });
    }

    /** A copy of the listed map with each added file's value read by id (the top pack's), a listed entry included; a file read as null is left as it was. */
    static <V> Map<Identifier, V> withFiles(Map<Identifier, V> listed, Set<Identifier> add, java.util.function.Function<Identifier, V> byId) {
        if (add.isEmpty()) return listed;
        Map<Identifier, V> out = new TreeMap<>(listed);
        for (Identifier file : add) {
            V value = byId.apply(file);
            if (value != null) out.put(file, value);
        }
        return out;
    }

    private static Set<Identifier> filesFor(String prefix, String extension, ResourceManager manager) {
        if (!".json".equals(extension) || manager == null) return Set.of();
        boolean states = "blockstates".equals(prefix);
        if (!states && !"models".equals(prefix)) return Set.of();
        Files files = CACHE.computeIfAbsent(manager, UnlistedListing1192::find);
        return states ? files.blockStates() : files.models();
    }

    static Files find(ResourceManager manager) {
        List<PackResources> packs = new java.util.ArrayList<>();
        Set<String> namespaces = new HashSet<>();
        manager.listPacks().forEach(pack -> {
            if (pack instanceof PackResources1192.Listing || pack instanceof PackResources1192.Listing1182) {
                packs.add(pack);
                try {
                    namespaces.addAll(pack.getNamespaces(PackType.CLIENT_RESOURCES));
                } catch (RuntimeException e) {
                    // a pack that cannot answer has nothing here
                }
            }
        });
        if (packs.isEmpty() || namespaces.isEmpty()) return Files.NONE;
        Set<Identifier> states = new HashSet<>();
        Set<Identifier> models = new HashSet<>();
        Deque<Identifier> todo = new ArrayDeque<>();
        for (Identifier block : BuiltInRegistries.BLOCK.keySet()) {
            if (!namespaces.contains(block.getNamespace())) continue;
            Identifier file = block.withPath(p -> "blockstates/" + p + ".json");
            Optional<Resource> r = manager.getResource(file);
            if (r.isEmpty()) continue;
            if (serves(packs, file)) states.add(file);
            collect(read(r.get()), "model", todo);
        }
        for (Identifier item : BuiltInRegistries.ITEM.keySet()) {
            if (namespaces.contains(item.getNamespace())) todo.add(item.withPrefix("item/"));
        }
        Set<Identifier> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            Identifier model = todo.poll();
            if (!seen.add(model) || seen.size() > 200_000) continue;
            Identifier file = model.withPath(p -> "models/" + p + ".json");
            Optional<Resource> r = manager.getResource(file);
            if (r.isEmpty()) continue;
            if (serves(packs, file)) models.add(file);
            JsonElement json = read(r.get());
            collect(json, "parent", todo);
            // item overrides and loader parts name further models
            collect(json, "model", todo);
        }
        if (!states.isEmpty() || !models.isEmpty()) {
            LOG.info("{} blockstate and {} model file(s) of unlisted 1.18.2/1.19.2 packs listed ({} models read)", states.size(), models.size(), seen.size());
        }
        return new Files(Set.copyOf(states), Set.copyOf(models));
    }

    public static boolean serves(List<PackResources> packs, Identifier file) {
        for (PackResources pack : packs) {
            try {
                if (pack.getNamespaces(PackType.CLIENT_RESOURCES).contains(file.getNamespace()) && pack.getResource(PackType.CLIENT_RESOURCES, file) != null) {
                    return true;
                }
            } catch (RuntimeException e) {
                // a pack that cannot answer has nothing here
            }
        }
        return false;
    }

    private static JsonElement read(Resource r) {
        try (Reader reader = r.openAsReader()) {
            return JsonParser.parseReader(reader);
        } catch (Exception e) {
            return null;
        }
    }

    /** Every lower-case string under {@code key} (at any depth) as a model id. */
    public static void collect(JsonElement json, String key, Deque<Identifier> out) {
        if (json == null) return;
        if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) collect(e, key, out);
        } else if (json instanceof JsonObject o) {
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                if (e.getKey().equals(key) && e.getValue().isJsonPrimitive()) {
                    String v = e.getValue().getAsString();
                    Identifier id = v.equals(v.toLowerCase(java.util.Locale.ROOT)) ? Identifier.tryParse(v) : null;
                    if (id != null) out.add(id);
                } else {
                    collect(e.getValue(), key, out);
                }
            }
        }
    }
}
