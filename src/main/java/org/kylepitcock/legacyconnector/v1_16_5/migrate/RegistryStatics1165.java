package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * Static helpers of 1.16's {@code net.minecraft.core.Registry} that 1.21.1 dropped ({@code forward/1.16.5/mc-calls.tsv}). Mods reached the private
 * ones through access transformers (Psi's item registry key).
 * <ul>
 *   <li>{@code createRegistryKey(String)}: the key of a registry named {@code name} (no namespace: minecraft), as {@code ResourceKey.createRegistryKey}.</li>
 *   <li>{@code registerMapping(registry, id, name, value)}: registers under the name. The raw id is not taken: 1.21.1 hands ids out in order and
 *   syncs them by name, so a fixed id has no meaning left.</li>
 *   <li>{@code registerSimple}, {@code registerDefaulted}: a new registry of the key (Psi keeps its spell pieces in one and fills it at run time).
 *   1.16 also put it into the root registry and queued the supplier for vanilla's bootstrap, which had already run when a mod called these, so the
 *   supplier never ran for a mod; it does not here either. 1.21.1's root registry is frozen before mods run, so the registry is the mod's own (a mod
 *   registry that should sync goes through Forge's registry builder, which the layer hosts).</li>
 * </ul>
 * Not here: {@code internalRegister} (private, only called by the four above).
 */
public final class RegistryStatics1165 {
    private RegistryStatics1165() {}

    public static <T> ResourceKey<Registry<T>> createRegistryKey(String name) {
        return ResourceKey.createRegistryKey(ResourceLocation.parse(name));
    }

    public static <T> T registerMapping(Registry<? super T> registry, int id, String name, T value) {
        return Registry.register(registry, name, value);
    }

    public static <T> Registry<T> registerSimple(ResourceKey<? extends Registry<T>> key, java.util.function.Supplier<T> bootstrap) {
        return registerSimple(key, com.mojang.serialization.Lifecycle.experimental(), bootstrap);
    }

    public static <T> Registry<T> registerSimple(ResourceKey<? extends Registry<T>> key, com.mojang.serialization.Lifecycle lifecycle,
            java.util.function.Supplier<T> bootstrap) {
        return new net.minecraft.core.MappedRegistry<>(key, lifecycle);
    }

    public static <T> net.minecraft.core.DefaultedRegistry<T> registerDefaulted(ResourceKey<? extends Registry<T>> key, String defaultName,
            java.util.function.Supplier<T> bootstrap) {
        return registerDefaulted(key, defaultName, com.mojang.serialization.Lifecycle.experimental(), bootstrap);
    }

    public static <T> net.minecraft.core.DefaultedRegistry<T> registerDefaulted(ResourceKey<? extends Registry<T>> key, String defaultName,
            com.mojang.serialization.Lifecycle lifecycle, java.util.function.Supplier<T> bootstrap) {
        return new net.minecraft.core.DefaultedMappedRegistry<>(defaultName, key, lifecycle, false);
    }
}
