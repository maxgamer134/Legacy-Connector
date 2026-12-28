package org.kylebeep.legacyconnector.v1_15_2.world;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

/**
 * Forge 31's registries of dimension makers, which 1.16 made data: {@code ForgeRegistries.MOD_DIMENSIONS}, {@code CHUNK_GENERATOR_TYPES} and
 * {@code BIOME_PROVIDER_TYPES}. Registries of the layer (not synced), so a mod's register event and deferred register fill them like any other.
 */
public final class Registries1152 {
    private Registries1152() {}

    private static final Registry<Object> MOD_DIMENSIONS = create("mod_dimension_1152");
    private static final Registry<Object> GENERATOR_TYPES = create("chunk_generator_type_1152");
    private static final Registry<Object> SOURCE_TYPES = create("biome_source_type_1152");

    private static Registry<Object> create(String name) {
        ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("legacyconnector", name));
        return new RegistryBuilder<>(key).sync(false).create();
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((NewRegistryEvent e) -> {
            e.register(MOD_DIMENSIONS);
            e.register(GENERATOR_TYPES);
            e.register(SOURCE_TYPES);
        });
        ModDimensions1152.install();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static IForgeRegistry modDimensions() {
        return new ForgeRegistryWrapper(MOD_DIMENSIONS);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static IForgeRegistry generatorTypes() {
        return new ForgeRegistryWrapper(GENERATOR_TYPES);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static IForgeRegistry sourceTypes() {
        return new ForgeRegistryWrapper(SOURCE_TYPES);
    }

    /** 1.15's {@code Registry.CHUNK_GENERATOR_TYPE}. */
    public static Registry<Object> generatorTypeRegistry() {
        return GENERATOR_TYPES;
    }

    /** 1.15's {@code Registry.BIOME_SOURCE_TYPE}. */
    public static Registry<Object> sourceTypeRegistry() {
        return SOURCE_TYPES;
    }
}
