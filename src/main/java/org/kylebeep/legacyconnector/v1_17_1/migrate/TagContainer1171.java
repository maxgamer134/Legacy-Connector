package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * Minecraft 1.17's {@code TagContainer} ({@code level.getTagManager()}, {@code SerializationTags.getInstance()}): the tag collections of every registry.
 * The stand-in reads the host registries.
 */
public class TagContainer1171 {
    static final TagContainer1171 HOST = new TagContainer1171();

    /** The container over the host registries. */
    public static TagContainer1171 host() {
        return HOST;
    }

    /** 1.16.5's {@code TagContainer.EMPTY} ({@code ITagCollectionSupplier.TAG_COLLECTION_SUPPLIER}): no tags in any registry. */
    public static final TagContainer1171 EMPTY = new TagContainer1171() {
        @Override
        public <T> TagCollection1171<T> getOrEmpty(ResourceKey<? extends Registry<T>> registry) {
            return TagCollection1171.empty();
        }

        @Override
        public java.util.Map<ResourceLocation, TagCollection1171<?>> getCustomTagTypes() {
            return java.util.Map.of();
        }
    };

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> TagCollection1171<T> getOrEmpty(ResourceKey<? extends Registry<T>> registry) {
        return TagCollection1171.of((ResourceKey) registry);
    }

    public <T> TagCollection1171<T> get(ResourceKey<? extends Registry<T>> registry) {
        return getOrEmpty(registry);
    }

    public <T, E extends Exception> Tag1171<T> getTagOrThrow(ResourceKey<? extends Registry<T>> registry, ResourceLocation name,
            Function<ResourceLocation, E> error) throws E {
        Tag1171<T> t = getOrEmpty(registry).getTag(name);
        if (t == null) throw error.apply(name);
        return t;
    }

    public <T, E extends Exception> ResourceLocation getIdOrThrow(ResourceKey<? extends Registry<T>> registry, Tag1171<T> tag,
            java.util.function.Supplier<E> error) throws E {
        ResourceLocation id = getOrEmpty(registry).getId(tag);
        if (id == null) throw error.get();
        return id;
    }

    /** 1.16.5's {@code ITagCollectionSupplier.of(blocks, items, fluids, entities)}: these four collections, and the registries' own for the rest. */
    public static TagContainer1171 of(TagCollection1171<net.minecraft.world.level.block.Block> blocks, TagCollection1171<net.minecraft.world.item.Item> items,
            TagCollection1171<net.minecraft.world.level.material.Fluid> fluids, TagCollection1171<net.minecraft.world.entity.EntityType<?>> entities) {
        return with(HOST, java.util.Map.of(net.minecraft.core.registries.Registries.BLOCK, blocks, net.minecraft.core.registries.Registries.ITEM, items,
                net.minecraft.core.registries.Registries.FLUID, fluids, net.minecraft.core.registries.Registries.ENTITY_TYPE, entities), null);
    }

    /** That container with some collections in place of its own; {@code custom}: what it answers for the other registries (null: its own). */
    public static TagContainer1171 with(TagContainer1171 of, java.util.Map<? extends ResourceKey<?>, TagCollection1171<?>> some, java.util.Map<ResourceLocation, TagCollection1171<?>> custom) {
        return new TagContainer1171() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> TagCollection1171<T> getOrEmpty(ResourceKey<? extends Registry<T>> registry) {
                TagCollection1171<?> own = some.get(registry);
                if (own == null && custom != null && !FOUR.contains(registry)) own = custom.getOrDefault(registry.location(), TagCollection1171.empty());
                return own != null ? (TagCollection1171<T>) own : of.getOrEmpty(registry);
            }

            @Override
            public java.util.Map<ResourceLocation, TagCollection1171<?>> getCustomTagTypes() {
                return custom != null ? custom : of.getCustomTagTypes();
            }
        };
    }

    private static final java.util.Set<ResourceKey<?>> FOUR = java.util.Set.of(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.core.registries.Registries.FLUID, net.minecraft.core.registries.Registries.ENTITY_TYPE);

    /** Forge 36's {@code reinjectOptionalTags(container)}: an optional tag answers its defaults itself ({@code OptionalTagDefaults1165}). */
    public static TagContainer1171 reinjectOptionalTags(TagContainer1171 container) {
        return container;
    }

    /** 1.16.5's {@code ITagCollectionSupplier} getters (the 1.16 shape of this container). */
    public TagCollection1171<net.minecraft.world.level.block.Block> getBlocks() {
        return getOrEmpty(net.minecraft.core.registries.Registries.BLOCK);
    }

    public TagCollection1171<net.minecraft.world.item.Item> getItems() {
        return getOrEmpty(net.minecraft.core.registries.Registries.ITEM);
    }

    public TagCollection1171<net.minecraft.world.level.material.Fluid> getFluids() {
        return getOrEmpty(net.minecraft.core.registries.Registries.FLUID);
    }

    public TagCollection1171<net.minecraft.world.entity.EntityType<?>> getEntityTypes() {
        return getOrEmpty(net.minecraft.core.registries.Registries.ENTITY_TYPE);
    }

    /** Forge 36's {@code ITagCollectionSupplier.getCustomTypeCollection(registry)}: the tags of a Forge registry (a mod's own one too). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> TagCollection1171<T> getCustomTypeCollection(legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<T> registry) {
        return getOrEmpty((ResourceKey) registry.getRegistryKey());
    }

    /** Forge 36's {@code ITagCollectionSupplier.getCustomTypeCollection(registryName)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> TagCollection1171<T> getCustomTypeCollection(ResourceLocation registryName) {
        return getOrEmpty((ResourceKey) ResourceKey.createRegistryKey(registryName));
    }

    /** Forge 36's {@code ITagCollectionSupplier.getCustomTagTypes()}: the tag collections of the registries besides the game's four, by registry name. */
    public java.util.Map<ResourceLocation, TagCollection1171<?>> getCustomTagTypes() {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeTagHandler1165.getCustomTagTypes();
    }

    /** 1.17 bound the client's received tags globally; the host binds its own. */
    public void bindToGlobal() {
    }
}
