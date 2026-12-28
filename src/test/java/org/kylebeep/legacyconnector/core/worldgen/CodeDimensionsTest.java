package org.kylebeep.legacyconnector.core.worldgen;

import org.kylebeep.legacyconnector.v1_16_5.world.DimensionTypes1165;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Loss row 67 (shared by every version's source): the dimension types and dimensions mods register while the layer asks them (1.16 AE2's spatial storage) are written as
 * {@code dimension_type} and {@code dimension} files, the generator through 1.21.1's generator codec (ids for the holders it names).
 */
class CodeDimensionsTest {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void recordedTypesAndStemsBecomeDataFiles() {
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        DimensionType spatial = DimensionTypes1165.create(OptionalLong.of(12000), false, false, false, false, 1.0, false, false, false, false, 256,
                Identifier.withDefaultNamespace("infiniburn_overworld"), Identifier.fromNamespaceAndPath("m", "sky"), 1.0F);
        MappedRegistry<DimensionType> types = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        types.register(ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.fromNamespaceAndPath("m", "spatial")), spatial, RegistrationInfo.BUILT_IN);
        MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        // holders as the registries the ops write against hand them out (a built lookup's own context; at run time the layer's registries)
        RegistryOps<com.google.gson.JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
        var plains = ops.getter(Registries.BIOME).orElseThrow().getOrThrow(Biomes.PLAINS);
        var settings = ops.getter(Registries.NOISE_SETTINGS).orElseThrow().getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        // a 1.16 handler gives the stem the type it registered, not a registered holder (Generators1165.dimensionType without a server)
        stems.register(ResourceKey.create(Registries.LEVEL_STEM, Identifier.fromNamespaceAndPath("m", "spatial")),
                new LevelStem(Holder.direct(spatial), new NoiseBasedChunkGenerator(new FixedBiomeSource(plains), settings)), RegistrationInfo.BUILT_IN);
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        assertEquals(2, CodeDimensions.write(out, types, stems, ops));
        JsonObject type = json(out, "data/m/dimension_type/spatial.json");
        assertEquals(12000, type.get("fixed_time").getAsInt());
        assertEquals("m:sky", type.get("effects").getAsString());
        JsonObject stem = json(out, "data/m/dimension/spatial.json");
        assertEquals("m:spatial", stem.get("type").getAsString());
        JsonObject generator = stem.getAsJsonObject("generator");
        assertEquals("minecraft:noise", generator.get("type").getAsString());
        assertEquals("minecraft:overworld", generator.get("settings").getAsString());
        assertEquals("minecraft:plains", generator.getAsJsonObject("biome_source").get("biome").getAsString());
        assertTrue(DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, type).result().isPresent(), "the type reads back");
    }

    @Test
    void nothingRecordedWritesNothing() {
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        assertEquals(0, CodeDimensions.write(out, new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable()), null,
                RegistryOps.create(JsonOps.INSTANCE, VanillaRegistries.createLookup())));
        assertTrue(out.isEmpty());
    }

    /** A dimension's generator is made again for each world seed by the source that made it, once per seed. */
    @Test
    void twoSeedsGiveTwoGenerators() {
        Identifier id = Identifier.fromNamespaceAndPath("m", "seeded");
        java.util.List<Long> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        var plains = lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var settings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        CodeDimensions.addSource("test-seeds", (types, stems, registries, seed) -> {
            asked.add(seed);
            DimensionType type = DimensionTypes1165.create(OptionalLong.empty(), true, false, false, true, 1.0, false, true, true, true, 256,
                    Identifier.withDefaultNamespace("infiniburn_overworld"), Identifier.withDefaultNamespace("overworld"), 0.0F);
            stems.register(ResourceKey.create(Registries.LEVEL_STEM, id),
                    new LevelStem(Holder.direct(type), new NoiseBasedChunkGenerator(new FixedBiomeSource(plains), settings)), RegistrationInfo.BUILT_IN);
        });
        CodeDimensionGenerator g = new CodeDimensionGenerator("test-seeds", id);
        var seven = g.forSeed(7L);
        var nine = g.forSeed(9L);
        assertTrue(seven instanceof NoiseBasedChunkGenerator && nine instanceof NoiseBasedChunkGenerator, "the source's generators");
        org.junit.jupiter.api.Assertions.assertNotSame(seven, nine);
        assertEquals(List.of(7L, 9L), asked);
        org.junit.jupiter.api.Assertions.assertSame(seven, g.forSeed(7L));   // kept, not made again
        assertEquals(List.of(7L, 9L), asked);
        org.junit.jupiter.api.Assertions.assertSame(seven.getBiomeSource(), g.getBiomeSource());   // forwarded to the last asked seed's
        // a source that is not loaded, or no longer makes the dimension: none (the generator then stands in vanilla's, with a server)
        org.junit.jupiter.api.Assertions.assertNull(CodeDimensions.generator("gone", id, 7L, null));
        org.junit.jupiter.api.Assertions.assertNull(CodeDimensions.generator("test-seeds", Identifier.fromNamespaceAndPath("m", "other"), 7L, null));
    }

    @Test
    void theWrittenGeneratorNamesTheSourceAndTheDimension() {
        CodeDimensionGenerator g = new CodeDimensionGenerator("1.16.5", Identifier.fromNamespaceAndPath("m", "spatial"));
        JsonObject json = CodeDimensionGenerator.CODEC.codec().encodeStart(JsonOps.INSTANCE, g).getOrThrow().getAsJsonObject();
        assertEquals("{\"source\":\"1.16.5\",\"dimension\":\"m:spatial\"}", json.toString());
        CodeDimensionGenerator back = CodeDimensionGenerator.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals("1.16.5", back.source());
        assertEquals(g.dimension(), back.dimension());
    }

    private static JsonObject json(Map<String, Supplier<byte[]>> out, String path) {
        return JsonParser.parseString(new String(out.get(path).get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
