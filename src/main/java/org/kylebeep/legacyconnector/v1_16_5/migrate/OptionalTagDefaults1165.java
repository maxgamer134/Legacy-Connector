package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;

/**
 * Forge 36's optional tags with defaults ({@code ForgeTagHandler.createOptionalTag(registry, name, defaults)}): when no data pack defines the tag, it
 * holds the default values; a tag a data pack defines (even empty) is the data's. NeoForge 21.1 has no optional tag defaults, so the defaults are
 * recorded here and the registry's tag loader adds them for a tag the data left out ({@code TagLoaderLegacyTags1165Mixin}), on every data load.
 */
public final class OptionalTagDefaults1165 {
    private OptionalTagDefaults1165() {}

    static final String SOURCE = "legacyconnector optional tag defaults";

    private record Defaults(ResourceKey<? extends Registry<?>> registry, Map<ResourceLocation, Set<?>> tags) {}

    /** NeoForge's tag directory of a registry -> its optional tags' defaults. */
    private static final Map<String, Defaults> BY_DIRECTORY = new ConcurrentHashMap<>();

    /** NeoForge's tag directory of a registry -> the optional tags the last load found no file of. */
    private static final Map<String, Set<ResourceLocation>> FILLED = new ConcurrentHashMap<>();

    /** Whether the tag holds its mod's defaults because no data pack defined it (Forge 36's {@code isDefaulted()}). */
    public static boolean filled(ResourceKey<? extends Registry<?>> registry, ResourceLocation tag) {
        return FILLED.getOrDefault(Registries.tagsDirPath(registry), Set.of()).contains(tag);
    }

    /** Records the defaults of an optional tag ({@code Set<Supplier<T>>}); an empty or absent set records nothing. */
    public static void add(ResourceKey<? extends Registry<?>> registry, ResourceLocation tag, Set<?> defaults) {
        if (defaults != null && !defaults.isEmpty()) addKnown(registry, tag, defaults);
    }

    /** Forge 1.18.2 to 1.20.1 ({@code ITagManager.addOptionalTagDefaults}): the same, and a tag without defaults is known to the registry, empty. */
    public static void addKnown(ResourceKey<? extends Registry<?>> registry, ResourceLocation tag, Set<?> defaults) {
        if (registry == null || tag == null) return;
        Defaults d = BY_DIRECTORY.computeIfAbsent(Registries.tagsDirPath(registry), k -> new Defaults(registry, new ConcurrentHashMap<>()));
        d.tags().merge(tag, Set.copyOf(defaults), (a, b) -> {
            java.util.LinkedHashSet<Object> union = new java.util.LinkedHashSet<>(a);
            union.addAll(b);
            return Set.copyOf(union);
        });
    }

    /** Adds the defaults of every optional tag of {@code directory}'s registry that {@code tags} (the loaded tag files) does not hold. */
    public static void addMissing(String directory, Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags,
            Supplier<List<TagLoader.EntryWithSource>> newList) {
        Defaults d = directory == null ? null : BY_DIRECTORY.get(directory);
        if (d == null) return;
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(d.registry().location());
        Set<ResourceLocation> filled = ConcurrentHashMap.newKeySet();
        for (Map.Entry<ResourceLocation, Set<?>> e : d.tags().entrySet()) {
            if (tags.containsKey(e.getKey())) continue;
            List<TagLoader.EntryWithSource> list = newList.get();
            for (Object o : e.getValue()) {
                ResourceLocation id = idOf(registry, o);
                if (id != null) list.add(new TagLoader.EntryWithSource(TagEntry.element(id), SOURCE));
            }
            tags.put(e.getKey(), list);
            filled.add(e.getKey());
        }
        FILLED.put(directory, filled);
    }

    /**
     * The id of a default: a supplier of a registry value (Forge 36's form), the value itself, or its id (a registry a legacy mod sees through
     * stand-ins names the value itself). A value that is not registered has none.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static ResourceLocation idOf(Registry registry, Object value) {
        try {
            Object v = value instanceof Supplier<?> s ? s.get() : value;
            if (v instanceof ResourceLocation id) return id;
            if (v == null || registry == null) return null;
            // getResourceKey, not getKey: a defaulted registry answers getKey of a stranger with its default id
            return (ResourceLocation) registry.getResourceKey(v).map(k -> ((ResourceKey<?>) k).location()).orElse(null);
        } catch (RuntimeException e) {
            return null; // a supplier that cannot answer: no entry, as an unresolved default added nothing
        }
    }

    /** For tests. */
    static void clear() {
        BY_DIRECTORY.clear();
        FILLED.clear();
    }
}
