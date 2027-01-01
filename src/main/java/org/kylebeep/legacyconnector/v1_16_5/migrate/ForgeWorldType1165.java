package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * Forge 36's {@code ForgeWorldType}: a world type for the create-world screen, made from a chunk generator factory and registered in Forge's world type
 * registry. NeoForge 1.21.1 has no such registry (world presets are data): each registered type is offered as a world preset
 * ({@code WorldTypePresets1165}) whose generator builds this type's generator with the world's seed ({@code WorldTypeGenerator1165}). The biomes its
 * biome source makes also join the default overworld through the legacy biome placement ({@code WorldTypeBiomes1165}).
 */
public class ForgeWorldType1165 {
    private final IBasicChunkGeneratorFactory factory;

    private static final java.util.List<ForgeWorldType1165> ALL = new java.util.concurrent.CopyOnWriteArrayList<>();

    public ForgeWorldType1165(IBasicChunkGeneratorFactory factory) {
        this.factory = factory;
        ALL.add(this);
        org.kylebeep.legacyconnector.v1_16_5.world.WorldTypeBiomes1165.install();
        org.kylebeep.legacyconnector.v1_16_5.world.WorldTypePresets1165.install();
    }

    /** Forge 36's constructor with the full factory (it also takes the generator settings string). */
    public ForgeWorldType1165(IChunkGeneratorFactory factory) {
        this((IBasicChunkGeneratorFactory) factory);
    }

    private static final java.util.Map<ForgeWorldType1165, Object> EDITORS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Forge 36's {@code ForgeWorldTypeScreens.registerFactory(type, editor)}: the "Customize" screen of a world type. The type is
     * offered as a world preset, whose editor it becomes ({@code WorldTypeEditors1165}).
     */
    public static void registerEditor(ForgeWorldType1165 type, org.kylebeep.legacyconnector.v1_16_5.client.PresetEditor1165 editor) {
        if (type == null || editor == null) return;
        if (EDITORS.isEmpty()) org.kylebeep.legacyconnector.v1_16_5.client.WorldTypeEditors1165.install();
        EDITORS.put(type, editor);
    }

    /** The editor a mod registered for the type ({@code PresetEditor1165}), or null. */
    public static Object editor(ForgeWorldType1165 type) {
        return type == null ? null : EDITORS.get(type);
    }

    /** Every world type mods made. */
    public static java.util.List<ForgeWorldType1165> all() {
        return ALL;
    }

    public IBasicChunkGeneratorFactory factory() {
        return factory;
    }

    /** Forge 36's {@code createChunkGenerator(biomes, settings, seed, generatorSettings)}: the factory's generator; a world type may override it. */
    public ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed, String generatorSettings) {
        if (factory instanceof IChunkGeneratorFactory full) return full.createChunkGenerator(biomes, settings, seed, generatorSettings);
        return factory == null ? null : factory.createChunkGenerator(biomes, settings, seed);
    }

    /**
     * Forge 36's {@code createSettings(registries, seed, generateStructures, generateLoot, generatorSettings)}: world settings with 1.16's default
     * nether and end and this type's generator as the overworld; a world type may override it.
     */
    public net.minecraft.world.level.levelgen.WorldGenSettings createSettings(net.minecraft.core.RegistryAccess registries, long seed, boolean generateStructures,
            boolean generateLoot, String generatorSettings) {
        Registry<net.minecraft.world.level.dimension.DimensionType> types = registries.registryOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE);
        Registry<Biome> biomes = registries.registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        Registry<NoiseGeneratorSettings> noise = registries.registryOrThrow(net.minecraft.core.registries.Registries.NOISE_SETTINGS);
        var dimensions = org.kylebeep.legacyconnector.v1_16_5.world.Generators1165.withOverworld(types,
                org.kylebeep.legacyconnector.v1_16_5.world.DimensionTypes1165.defaultDimensions(types, biomes, noise, seed),
                createChunkGenerator(biomes, noise, seed, generatorSettings));
        return org.kylebeep.legacyconnector.v1_16_5.world.Generators1165.worldGenSettings(seed, generateStructures, generateLoot, dimensions);
    }

    /**
     * Whether the mod's class makes the world settings itself ({@link #createSettings}): its dimensions may then differ from the game's nether and end.
     * A type that leaves the method alone gives the game's own.
     */
    public boolean ownSettings() {
        for (Class<?> c = getClass(); c != null && c != ForgeWorldType1165.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "createSettings", net.minecraft.core.RegistryAccess.class, long.class, boolean.class,
                    boolean.class, String.class)) return true;
        }
        return false;
    }

    public String getTranslationKey() {
        return "generator.legacyconnector.forge_world_type";
    }

    /** Forge 36's {@code getDisplayName()}: the translated {@link #getTranslationKey()}. */
    public net.minecraft.network.chat.Component getDisplayName() {
        return net.minecraft.network.chat.Component.translatable(getTranslationKey());
    }

    /** Forge 36's {@code ForgeWorldType.IBasicChunkGeneratorFactory}. */
    @FunctionalInterface
    public interface IBasicChunkGeneratorFactory {
        ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed);
    }

    /** Forge 36's {@code ForgeWorldType.IChunkGeneratorFactory}: the factory that also reads the generator settings string. */
    public interface IChunkGeneratorFactory extends IBasicChunkGeneratorFactory {
        ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed, String generatorSettings);

        @Override
        default ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed) {
            return createChunkGenerator(biomes, settings, seed, "");
        }
    }
}
