package org.kylebeep.legacyconnector.v1_16_5.world;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

/**
 * 1.16's world generation registries that 1.21.1 has no counterpart of: Forge's world types ({@code ForgeRegistries.WORLD_TYPES}; 1.21.1 world presets
 * are data), the surface builders ({@code ForgeRegistries.SURFACE_BUILDERS}, {@code Registry.SURFACE_BUILDER}: {@link SurfaceBuilders1165}'s registry,
 * whose builders the layer's surface rule runs) and the configured surface builders ({@code BuiltinRegistries.CONFIGURED_SURFACE_BUILDER}; 1.18 made
 * the surface a rule of the dimension). Mods register into them while they load and read their objects back; the world types and configured
 * builders are registries of the layer ({@code legacyconnector:world_type_1165}, not synced; {@code legacyconnector:configured_surface_builder_1165},
 * not in the registry of registries).
 */
public final class Registries1165 {
    private Registries1165() {}

    public static final ResourceKey<Registry<Object>> WORLD_TYPE_KEY =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("legacyconnector", "world_type_1165"));
    public static final ResourceKey<Registry<Object>> CONFIGURED_SURFACE_BUILDER_KEY =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("legacyconnector", "configured_surface_builder_1165"));
    private static final Registry<Object> WORLD_TYPES = new RegistryBuilder<>(WORLD_TYPE_KEY).sync(false).create();
    private static final MappedRegistry<Object> CONFIGURED_SURFACE_BUILDERS =
            new MappedRegistry<>(CONFIGURED_SURFACE_BUILDER_KEY, com.mojang.serialization.Lifecycle.stable());

    public static void register(IEventBus modBus) {
        modBus.addListener((NewRegistryEvent e) -> e.register(WORLD_TYPES));
        TreeGround1165.register(modBus);
        // dimension types and dimensions 1.16 mods add in code, written as data (a mod's mixins of the 1.16 methods run there)
        ModDimensions1165.install();
        ServerStartDimensions1165.install();
    }

    /** Forge 36's {@code ForgeRegistries.WORLD_TYPES}. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry worldTypes() {
        return new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper(WORLD_TYPES);
    }

    /** The world type a mod registered under {@code id}, or null. */
    public static Object worldType(ResourceLocation id) {
        return id == null ? null : WORLD_TYPES.get(id);
    }

    /** The registry name of a world type, or null when it was never registered. */
    public static ResourceLocation worldTypeId(Object type) {
        return type == null ? null : WORLD_TYPES.getKey(type);
    }

    /** Forge 36's {@code ForgeRegistries.SURFACE_BUILDERS}. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry surfaceBuilders() {
        return new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper(SurfaceBuilders1165.own());
    }

    /** 1.16's {@code Registry.SURFACE_BUILDER}. */
    public static Registry<Object> surfaceBuilderRegistry() {
        return SurfaceBuilders1165.own();
    }

    /** 1.16's {@code BuiltinRegistries.CONFIGURED_SURFACE_BUILDER} ({@code WorldGenRegistries}). */
    public static Registry<Object> configuredSurfaceBuilders() {
        return CONFIGURED_SURFACE_BUILDERS;
    }
}
