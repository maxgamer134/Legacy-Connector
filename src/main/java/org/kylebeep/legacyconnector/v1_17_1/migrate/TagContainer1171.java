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
