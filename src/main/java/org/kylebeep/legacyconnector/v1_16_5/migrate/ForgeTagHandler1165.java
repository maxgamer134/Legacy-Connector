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
     * Forge 36's {@code getCustomTagTypeNames()}: the registries besides blocks, items, fluids and entity types that have tags. Of the game's own Forge
     * opted three in ({@code GameData}: potions, enchantments and block entity types), listed whether a data pack has a tag for them or not. A mod's
     * registry named a tag folder when it was made; every registry has tags now, so a mod's is listed when it holds at least one.
     */
    public static Set<ResourceLocation> getCustomTagTypeNames() {
        Set<ResourceLocation> out = new java.util.LinkedHashSet<>(FORGE_TAG_TYPES);
        net.minecraft.core.registries.BuiltInRegistries.REGISTRY.forEach(r -> {
            ResourceLocation id = r.key().location();
            if (!id.getNamespace().equals("minecraft") && !id.getNamespace().equals("neoforge") && r.getTagNames().findAny().isPresent()) out.add(id);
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

    /** Forge 36's {@code withNoCustom(container)}: its four collections, and an empty one for each other registry with tags. */
    public static org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171 withNoCustom(org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171 container) {
        java.util.Map<ResourceLocation, org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<?>> none = new java.util.LinkedHashMap<>();
        for (ResourceLocation id : getCustomTagTypeNames()) none.put(id, org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171.empty());
        return withSpecificCustom(container, none);
    }

    /** Forge 36's {@code withSpecificCustom(container, collections)}. */
    public static org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171 withSpecificCustom(org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171 container,
            java.util.Map<ResourceLocation, org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<?>> custom) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171.with(container, java.util.Map.of(), custom);
    }

    /** Forge 36's {@code populateTagCollectionManager}: the container of those four. */
    public static org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171 populateTagCollectionManager(org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<net.minecraft.world.level.block.Block> blocks,
            org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<net.minecraft.world.item.Item> items, org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<net.minecraft.world.level.material.Fluid> fluids,
            org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171<net.minecraft.world.entity.EntityType<?>> entities) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171.of(blocks, items, fluids, entities);
    }

    /** Forge 36's {@code resetCachedTagCollections(makeEmpty, withOptional)}: nothing is cached here, the registries are asked each time. */
    public static void resetCachedTagCollections(boolean makeEmpty, boolean withOptional) {
    }

    private static final java.util.List<ResourceLocation> FORGE_TAG_TYPES = java.util.List.of(ResourceLocation.withDefaultNamespace("potion"),
            ResourceLocation.withDefaultNamespace("enchantment"), ResourceLocation.withDefaultNamespace("block_entity_type"));
}
