package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Lifecycle;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldPresetPack;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;

/** The preset file of a registered world type with a nether of its own holds that nether as a whole dimension. */
class WorldTypePresetStems1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ChunkGenerator flat(Registry<Biome> biomes) {
        return new FlatLevelSource(new FlatLevelGeneratorSettings(Optional.empty(), biomes.getHolderOrThrow(Biomes.PLAINS), List.of()));
    }

    /** As {@code WorldTypeDimensions1165Test}'s type with its own nether. */
    private static final class OwnNether extends ForgeWorldType1165 {
        OwnNether() {
            super((IBasicChunkGeneratorFactory) null);
        }

        @Override
        public ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed, String options) {
            return flat(biomes);
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public WorldGenSettings createSettings(RegistryAccess registries, long seed, boolean structures, boolean loot, String options) {
            var types = registries.registryOrThrow(Registries.DIMENSION_TYPE);
            var biomes = registries.registryOrThrow(Registries.BIOME);
            var noise = registries.registryOrThrow(Registries.NOISE_SETTINGS);
            MappedRegistry dimensions = DimensionTypes1165.defaultDimensions(types, biomes, noise, seed);
            Generators1165.register(dimensions, (net.minecraft.resources.ResourceKey) LevelStem.NETHER,
                    new LevelStem(types.getHolderOrThrow(BuiltinDimensionTypes.NETHER), flat(biomes)), Lifecycle.stable());
            return Generators1165.worldGenSettings(seed, structures, loot,
                    Generators1165.withOverworld(types, dimensions, createChunkGenerator(biomes, noise, seed, null)));
        }
    }

    /**
     * A hidden type: its settings say they are a debug world, here because their overworld is one. (A mod's own settings class may answer that itself;
     * such a class cannot be made here, the class it extends is final outside the running game.)
     */
    private static final class Hidden extends ForgeWorldType1165 {
        Hidden() {
            super((IBasicChunkGeneratorFactory) null);
        }

        @Override
        public ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed, String options) {
            return flat(biomes);
        }

        @Override
        public WorldGenSettings createSettings(RegistryAccess registries, long seed, boolean structures, boolean loot, String options) {
            var types = registries.registryOrThrow(Registries.DIMENSION_TYPE);
            var biomes = registries.registryOrThrow(Registries.BIOME);
            var dimensions = DimensionTypes1165.defaultDimensions(types, biomes, registries.registryOrThrow(Registries.NOISE_SETTINGS), seed);
            return Generators1165.worldGenSettings(seed, structures, loot, Generators1165.withOverworld(types, dimensions,
                    new net.minecraft.world.level.levelgen.DebugLevelSource(biomes.getHolderOrThrow(Biomes.PLAINS))));
        }
    }

    private static List<String> tag(Map<String, Supplier<byte[]>> out, String name) {
        var file = out.get("data/minecraft/tags/worldgen/world_preset/" + name + ".json");
        if (file == null) return List.of();
        var ids = new java.util.ArrayList<String>();
        JsonParser.parseString(new String(file.get(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("values")
                .forEach(e -> ids.add(e.getAsJsonObject().get("id").getAsString()));
        return ids;
    }

    /** 1.16's screen passed a type by whose settings call themselves a debug world, unless Shift was held. */
    @Test
    @SuppressWarnings("unchecked")
    void aTypeWithDebugSettingsIsInTheListForAltOnly() throws Exception {
        var field = Registries1165.class.getDeclaredField("WORLD_TYPES");
        field.setAccessible(true);
        Registry.register((Registry<Object>) field.get(null), ResourceLocation.fromNamespaceAndPath("stemtest", "hidden"), new Hidden());
        Registry.register((Registry<Object>) field.get(null), ResourceLocation.fromNamespaceAndPath("stemtest", "shown"), new OwnNether());
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        LegacyWorldPresetPack.contribute(out, WorldTypePresets1165.presets());
        assertEquals(List.of(false, true), List.of(tag(out, "normal").contains("stemtest:hidden"), tag(out, "normal").contains("stemtest:shown")));
        assertEquals(List.of(true, false), List.of(tag(out, "extended").contains("stemtest:hidden"), tag(out, "extended").contains("stemtest:shown")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theTypesNetherIsWrittenIntoItsPresetFile() throws Exception {
        var field = Registries1165.class.getDeclaredField("WORLD_TYPES");
        field.setAccessible(true);
        Registry.register((Registry<Object>) field.get(null), ResourceLocation.fromNamespaceAndPath("stemtest", "own_nether"), new OwnNether());

        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        LegacyWorldPresetPack.contribute(out, WorldTypePresets1165.presets());

        JsonObject preset = JsonParser.parseString(new String(out.get("data/stemtest/worldgen/world_preset/own_nether.json").get(),
                StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject nether = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:the_nether");
        assertEquals("minecraft:the_nether", nether.get("type").getAsString());
        assertEquals("{\"type\":\"legacyconnector:forge_world_type_1165\",\"world_type\":\"stemtest:own_nether\",\"dimension\":\"minecraft:the_nether\"}",
                nether.get("generator").toString());
    }
}
