package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.List;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/**
 * A 1.17 named tag over the host's {@link TagKey}: membership and values come from the registry's tag of that name on every call. Tags reload with
 * data packs, and 1.17 swapped a tag's contents in place, so a tag a mod keeps in a static field followed reloads too. Before tags are bound, or for a
 * registry that is not a built-in one, the tag is empty, as an unbound 1.17 tag was. While a reload's tags are loaded but not bound yet (recipes parse
 * then), the loaded tag answers ({@link PendingTags1171}).
 */
public final class NamedTag1171<T> implements Tag1171.Named<T> {
    private final TagKey<T> key;

    /** One wrapper per key: 1.17 kept one object per named tag and mods compare tags with {@code ==}. */
    private static final java.util.Map<TagKey<?>, NamedTag1171<?>> WRAPPERS = new java.util.concurrent.ConcurrentHashMap<>();

    private NamedTag1171(TagKey<T> key) {
        this.key = Objects.requireNonNull(key);
    }

    @SuppressWarnings("unchecked")
    public static <T> NamedTag1171<T> of(TagKey<T> key) {
        return (NamedTag1171<T>) WRAPPERS.computeIfAbsent(key, k -> new NamedTag1171<>(k));
    }

    /**
     * The tag a mod binds by name ({@code ItemTags.bind}, {@code createOptional}, {@code ForgeTagHandler}). A {@code forge:} name is the {@code c:} tag
     * the loader moved that data to ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201#map}, the table the data packs went
     * through), so a tag bound from a string in code or a mod's own config finds the same values the data put there.
     */
    public static <T> NamedTag1171<T> of(ResourceKey<? extends Registry<T>> registry, ResourceLocation name) {
        return of(TagKey.create(registry, org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201.map(name)));
    }

    public TagKey<T> key() {
        return key;
    }

    @Override
    public ResourceLocation getName() {
        return key.location();
    }

    Registry<T> registry() {
        return registry(key.registry());
    }

    /** The built-in registry of the name, else the current world's (enchantments come from data packs since 1.21); null when there is neither. */
    @SuppressWarnings("unchecked")
    static <T> Registry<T> registry(ResourceKey<? extends Registry<T>> name) {
        Registry<T> builtIn = (Registry<T>) BuiltInRegistries.REGISTRY.get(name.location());
        return builtIn != null ? builtIn : (Registry<T>) org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries().registry(name).orElse(null);
    }

    @Override
    public boolean contains(T value) {
        Registry<T> r = registry();
        if (r == null || value == null) return false;
        // not bound yet (recipes parse before 1.21.1 binds the reload's tags): the tag this reload loaded
        if (r.getTag(key).isEmpty()) {
            Boolean pending = PendingTags1171.contains(key.registry(), key.location(), value);
            if (pending != null) return pending;
        }
        try {
            return r.wrapAsHolder(value).is(key);
        } catch (RuntimeException e) {
            return false; // a value the registry does not hold
        }
    }

    @Override
    public List<T> getValues() {
        Registry<T> r = registry();
        if (r == null) return List.of();
        var bound = r.getTag(key);
        if (bound.isPresent()) return bound.get().stream().map(Holder::value).toList();
        var pending = PendingTags1171.of(key.registry()).get(key.location());
        return pending == null ? List.of() : pending.stream().filter(Holder::isBound).map(Holder::value).toList();
    }

    /** No data pack defined the tag: it holds its mod's defaults, or the registry has no bound tag of that name. */
    @Override
    public boolean isDefaulted() {
        if (org.kylebeep.legacyconnector.v1_16_5.migrate.OptionalTagDefaults1165.filled(key.registry(), key.location())) return true;
        Registry<T> r = registry();
        return r == null || r.getTag(key).isEmpty() && !PendingTags1171.of(key.registry()).containsKey(key.location());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof NamedTag1171<?> t && t.key.equals(key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return "NamedTag[" + key.registry().location() + " / " + key.location() + "]";
    }
}
