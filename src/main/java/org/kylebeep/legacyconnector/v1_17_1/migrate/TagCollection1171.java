package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * Minecraft 1.17's {@code TagCollection}: the tags of one registry by name. 1.18 dropped it (a registry holds its own tags); the stand-in answers from
 * the host registry ({@link #of(ResourceKey)}) or from a fixed map ({@link #of(Map)}, the 1.17 factory).
 */
public interface TagCollection1171<T> {
    Map<ResourceLocation, Tag1171<T>> getAllTags();

    /**
     * The tag of that name. A {@code forge:} name the collection does not hold is looked up under the {@code c:} name the loader moved that data to
     * ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201#map}): a mod's lookup by string meets the converted data packs.
     */
    default Tag1171<T> getTag(ResourceLocation name) {
        Map<ResourceLocation, Tag1171<T>> all = getAllTags();
        Tag1171<T> t = all.get(name);
        if (t == null && name != null && "forge".equals(name.getNamespace())) t = all.get(org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201.map(name));
        return t;
    }

    default Tag1171<T> getTagOrEmpty(ResourceLocation name) {
        Tag1171<T> t = getTag(name);
        return t != null ? t : Tag1171.fromSet(java.util.Set.of());
    }

    default boolean hasTag(ResourceLocation name) {
        return getTag(name) != null;
    }

    default ResourceLocation getId(Tag1171<T> tag) {
        if (tag instanceof Tag1171.Named<T> n) return n.getName();
        for (var e : getAllTags().entrySet()) if (e.getValue().equals(tag)) return e.getKey();
        return null;
    }

    default ResourceLocation getId(Tag1171.Named<T> tag) {
        return tag.getName();
    }

    /** 1.16-1.17's {@code getIdOrThrow(tag)}: the tag's name, or an {@code IllegalStateException} for a tag this collection does not hold. */
    default ResourceLocation getIdOrThrow(Tag1171<T> tag) {
        ResourceLocation id = getId(tag);
        if (id == null) throw new IllegalStateException("Unrecognized tag");
        return id;
    }

    default Collection<ResourceLocation> getAvailableTags() {
        return getAllTags().keySet();
    }

    default Collection<ResourceLocation> getMatchingTags(T value) {
        List<ResourceLocation> out = new java.util.ArrayList<>();
        for (var e : getAllTags().entrySet()) if (e.getValue().contains(value)) out.add(e.getKey());
        return out;
    }

    static <T> TagCollection1171<T> empty() {
        return of(Map.of());
    }

    static <T> TagCollection1171<T> of(Map<ResourceLocation, Tag1171<T>> tags) {
        Map<ResourceLocation, Tag1171<T>> copy = Map.copyOf(tags);
        return () -> copy;
    }

    /** The tags of a host registry (read each time: they reload with data packs). */
    static <T> TagCollection1171<T> of(ResourceKey<? extends Registry<T>> registry) {
        return () -> {
            Map<ResourceLocation, Tag1171<T>> out = new LinkedHashMap<>();
            @SuppressWarnings("unchecked")
            Registry<T> r = (Registry<T>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(registry.location());
            if (r != null) r.getTagNames().forEach(k -> out.put(k.location(), NamedTag1171.of(k)));
            // tags this reload loaded that the registry does not hold bound yet (a recipe serializer looking one up while recipes parse)
            for (ResourceLocation name : PendingTags1171.of(registry).keySet())
                out.computeIfAbsent(name, n -> NamedTag1171.of(net.minecraft.tags.TagKey.create(registry, n)));
            return out;
        };
    }
}
