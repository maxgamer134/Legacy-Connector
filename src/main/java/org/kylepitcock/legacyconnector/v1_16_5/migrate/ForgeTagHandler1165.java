package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylepitcock.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * Forge 36's {@code ForgeTagHandler} (removed in Forge 37 with the tag rewrite): a named tag of any registry, now a tag key of that registry
 * ({@link NamedTag1171}). The optional tag's default values (the {@code Set} of suppliers) are not added: the tag is whatever the data packs put in it.
 */
public final class ForgeTagHandler1165 {
    private ForgeTagHandler1165() {
    }

    public static <T> Tag1171.Named<T> createOptionalTag(IForgeRegistry<T> registry, ResourceLocation name) {
        return NamedTag1171.of(registry.getRegistryKey(), name);
    }

    public static <T> Tag1171.Named<T> createOptionalTag(IForgeRegistry<T> registry, ResourceLocation name, Set<?> defaults) {
        return createOptionalTag(registry, name);
    }

    public static <T> Tag1171.Named<T> createOptionalTag(ResourceLocation registryName, ResourceLocation name, Set<?> defaults) {
        return NamedTag1171.of(ResourceKey.<T>createRegistryKey(registryName), name);
    }

    public static <T> Tag1171.Named<T> makeWrapperTag(IForgeRegistry<T> registry, ResourceLocation name) {
        return createOptionalTag(registry, name);
    }

    public static <T> Tag1171.Named<T> makeWrapperTag(ResourceLocation registryName, ResourceLocation name) {
        return NamedTag1171.of(ResourceKey.<T>createRegistryKey(registryName), name);
    }

    @SuppressWarnings("unused")
    private static <T> ResourceKey<? extends Registry<T>> key(ResourceLocation name) {
        return ResourceKey.createRegistryKey(name);
    }
}
