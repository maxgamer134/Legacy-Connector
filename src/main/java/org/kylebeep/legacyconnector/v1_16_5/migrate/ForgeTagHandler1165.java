package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;

/**
 * Forge 36's {@code ForgeTagHandler} (removed in Forge 37 with the tag rewrite): a named tag of any registry, now a tag key of that registry
 * ({@link NamedTag1171}). An optional tag's default values (the {@code Set} of suppliers) are what the tag holds when no data pack defines it
 * ({@link OptionalTagDefaults1165}).
 */
public final class ForgeTagHandler1165 {
    private ForgeTagHandler1165() {
    }

    public static <T> Tag1171.Named<T> createOptionalTag(IForgeRegistry<T> registry, ResourceLocation name) {
        return NamedTag1171.of(registry.getRegistryKey(), name);
    }

    public static <T> Tag1171.Named<T> createOptionalTag(IForgeRegistry<T> registry, ResourceLocation name, Set<?> defaults) {
        return withDefaults(NamedTag1171.of(registry.getRegistryKey(), name), defaults);
    }

    public static <T> Tag1171.Named<T> createOptionalTag(ResourceLocation registryName, ResourceLocation name, Set<?> defaults) {
        return withDefaults(NamedTag1171.of(ResourceKey.<T>createRegistryKey(registryName), name), defaults);
    }

    private static <T> NamedTag1171<T> withDefaults(NamedTag1171<T> tag, Set<?> defaults) {
        OptionalTagDefaults1165.add(tag.key().registry(), tag.key().location(), defaults);
        return tag;
    }

    public static <T> Tag1171.Named<T> makeWrapperTag(IForgeRegistry<T> registry, ResourceLocation name) {
        return createOptionalTag(registry, name);
    }

    public static <T> Tag1171.Named<T> makeWrapperTag(ResourceLocation registryName, ResourceLocation name) {
        return NamedTag1171.of(ResourceKey.<T>createRegistryKey(registryName), name);
    }

    /**
     * Forge 36's {@code getCustomTagTypeNames()}: the registries besides blocks, items, fluids and entity types whose tags are loaded (1.16 Forge
     * opted registries in; every host registry has tags now, so these are the registries that hold at least one tag).
     */
    public static Set<ResourceLocation> getCustomTagTypeNames() {
        Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
        net.minecraft.core.registries.BuiltInRegistries.REGISTRY.forEach(r -> {
            ResourceLocation id = r.key().location();
            if (!VANILLA_TAG_TYPES.contains(id) && r.getTagNames().findAny().isPresent()) out.add(id);
        });
        return out;
    }

    /** Forge 36's {@code getCustomTagTypes()}: each of those registries' tag collections. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.Map<ResourceLocation, org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<?>> getCustomTagTypes() {
        java.util.Map<ResourceLocation, org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<?>> out = new java.util.LinkedHashMap<>();
        for (ResourceLocation id : getCustomTagTypeNames()) {
            out.put(id, org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171.host().getOrEmpty((ResourceKey) ResourceKey.createRegistryKey(id)));
        }
        return out;
    }

    private static final Set<ResourceLocation> VANILLA_TAG_TYPES = Set.of(ResourceLocation.withDefaultNamespace("block"),
            ResourceLocation.withDefaultNamespace("item"), ResourceLocation.withDefaultNamespace("fluid"), ResourceLocation.withDefaultNamespace("entity_type"));
}
