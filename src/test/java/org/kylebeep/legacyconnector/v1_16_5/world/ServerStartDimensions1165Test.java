package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensions;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.RegistryOps1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;

/** Dimensions registered at the head of 1.16.5's {@code MinecraftServer.loadLevel()}, through the calls a translated mod makes there (Structure Gel 1.7.8). */
class ServerStartDimensions1165Test {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("m", "bright");
    private static final ResourceKey<DimensionType> TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, ID);
    private static final ResourceKey<LevelStem> STEM = ResourceKey.create(Registries.LEVEL_STEM, ID);
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.worldgen.CodeDimensionCodecs.register();
        lookup = VanillaRegistries.createLookup();
    }

    private static ChunkGenerator generator() {
        return new NoiseBasedChunkGenerator(new FixedBiomeSource(lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)),
                lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
    }

    private static DimensionType type() {
        return DimensionTypes1165.create(OptionalLong.of(6000), true, false, false, true, 1.0, false, true, false, true, 256,
                ResourceLocation.withDefaultNamespace("infiniburn_overworld"), ID, 0.0F);
    }

    /** A mod's handler: the type into the built-in registries, the dimension into the world's settings. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Consumer<ServerStart1165> mod(DimensionType type, List<Long> seeds) {
        return start -> {
            WorldGenSettings settings = RegistryOps1192.worldGenSettings(start.getWorldData());
            seeds.add(settings.options().seed());
            MappedRegistry<LevelStem> dimensions = Generators1165.dimensions(settings);
            assertNotNull(start.registryAccess().registryOrThrow(Registries.BIOME));
            Registry types = Generators1165.builtin().registryOrThrow(Registries.DIMENSION_TYPE);
            Misc1165.registerValue((WritableRegistry) types, TYPE, type, Lifecycle.stable());
            Generators1165.register((MappedRegistry) dimensions, (ResourceKey) STEM, new LevelStem(Generators1165.dimensionType(() -> type), generator()),
                    Lifecycle.stable());
        };
    }

    private final MappedRegistry<DimensionType> types = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
    private final MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());

    @Test
    void theTypeAndTheDimensionAModAddsReachTheDataUnderItsName() {
        DimensionType type = type();
        List<Long> seeds = new ArrayList<>();
        ServerStartDimensions1165.run(types, stems, BuiltinRegistries1192.access(), 42L, mod(type, seeds));
        assertEquals(List.of(42L), seeds, "the world's seed");
        assertEquals(Set.of(TYPE), types.registryKeySet(), "the mod's type and none of the game's");
        assertSame(type, types.get(TYPE));
        assertEquals(Set.of(STEM), stems.registryKeySet(), "the mod's dimension and none of the game's");

        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        RegistryOps<com.google.gson.JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
        MappedRegistry<LevelStem> written = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        CodeDimensions.register(written, STEM, new LevelStem(stems.getOrThrow(STEM).type(),
                new CodeDimensionGenerator(ServerStartDimensions1165.LABEL, ID)));
        assertEquals(2, CodeDimensions.write(out, types, written, ops));
        JsonObject stem = JsonParser.parseString(new String(out.get("data/m/dimension/bright.json").get(), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("m:bright", stem.get("type").getAsString());
        assertEquals("server-start", stem.getAsJsonObject("generator").get("source").getAsString(), "saved worlds hold this name");
        assertNotNull(out.get("data/m/dimension_type/bright.json"));
    }

    @Test
    void anotherWorldAsksAgainWithItsOwnSeed() {
        List<Long> seeds = new ArrayList<>();
        ServerStartDimensions1165.run(types, stems, BuiltinRegistries1192.access(), 0L, mod(type(), seeds));
        MappedRegistry<LevelStem> again = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        ServerStartDimensions1165.run(new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable()), again, BuiltinRegistries1192.access(), 7L, mod(type(), seeds));
        assertEquals(List.of(0L, 7L), seeds);
        assertTrue(again.containsKey(STEM));
    }

    /** A world saved with the dimension: the file names source and dimension only, so it is the same whatever the mod answers, and a dimension the mod no longer makes stays. */
    @Test
    void aSavedWorldKeepsTheDimensionWhateverTheModAnswersLater() {
        DimensionType other = DimensionTypes1165.create(OptionalLong.of(18000), false, true, false, false, 8.0, false, false, false, false, 128,
                ResourceLocation.withDefaultNamespace("infiniburn_nether"), ID, 0.5F);
        List<String> written = new ArrayList<>();
        LevelStem saved = null;
        for (DimensionType answer : List.of(type(), other)) {
            MappedRegistry<DimensionType> answeredTypes = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
            MappedRegistry<LevelStem> answered = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
            ServerStartDimensions1165.run(answeredTypes, answered, BuiltinRegistries1192.access(), written.size(), mod(answer, new ArrayList<>()));
            saved = new LevelStem(answered.getOrThrow(STEM).type(), new CodeDimensionGenerator(ServerStartDimensions1165.LABEL, ID));
            MappedRegistry<LevelStem> stem = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
            CodeDimensions.register(stem, STEM, saved);
            Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
            CodeDimensions.write(out, answeredTypes, stem, lookup.createSerializationContext(JsonOps.INSTANCE));
            written.add(new String(out.get("data/m/dimension/bright.json").get(), StandardCharsets.UTF_8));
        }
        assertEquals(written.get(0), written.get(1));
        // no file any more (the mod failed, or its settings turned the dimension off): the one in level.dat
        Map<ResourceKey<LevelStem>, LevelStem> level = new LinkedHashMap<>(lookup.lookupOrThrow(Registries.WORLD_PRESET)
                .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).value().createWorldDimensions().dimensions());
        level.put(STEM, saved);
        var opened = new net.minecraft.world.level.levelgen.WorldDimensions(level).bake(new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable()).freeze());
        assertSame(saved, opened.dimensions().getOrThrow(STEM));
        assertNull(((CodeDimensionGenerator) saved.generator()).forSeed(3L), "nothing makes it here, and it says so without throwing (a server has the vanilla generator)");
    }

    @Test
    void theNoiseSettingsOfTheFirstTimeStayWhenAWorldAsksAgain() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "asked_twice");
        NoiseGeneratorSettings first = NoiseGeneratorSettings.dummy(), second = NoiseGeneratorSettings.dummy();
        for (NoiseGeneratorSettings made : List.of(first, second)) {
            ServerStartDimensions1165.run(types, stems, BuiltinRegistries1192.access(), 0L,
                    start -> Generators1165.builtinRegister(BuiltinRegistries1192.access().registryOrThrow(Registries.NOISE_SETTINGS), id, made));
        }
        assertSame(first, WorldgenData1192.recordedValue(Registries.NOISE_SETTINGS, id));
    }

    @Test
    void aModFindsTheGamesDimensionsAndTypesAndMayReplaceOne() {
        ServerStartDimensions1165.run(types, stems, BuiltinRegistries1192.access(), 0L, start -> {
            MappedRegistry<LevelStem> dimensions = Generators1165.dimensions(RegistryOps1192.worldGenSettings(start.getWorldData()));
            assertEquals(Set.of(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END), dimensions.registryKeySet());
            // with a type of the game's, given by value as 1.16 mods do
            DimensionType nether = start.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.NETHER);
            Misc1165.replacedStem(dimensions, LevelStem.NETHER,
                    new LevelStem(net.minecraft.core.Holder.direct(nether), generator()));
        });
        assertEquals(0, types.size());
        assertEquals(Set.of(LevelStem.NETHER), stems.registryKeySet());
        assertEquals(BuiltinDimensionTypes.NETHER, stems.getOrThrow(LevelStem.NETHER).type().unwrapKey().orElseThrow());
    }

    /** Another source's type and a dimension of the world under the mod's names: 1.16.5 put the mod's over them. */
    @Test
    void aTypeAndADimensionThatAreHeldAreReplaced() {
        DimensionType held = type(), mods = type();
        types.register(TYPE, held, net.minecraft.core.RegistrationInfo.BUILT_IN);
        ServerStartDimensions1165.run(types, stems, BuiltinRegistries1192.access(), 0L, start -> {
            assertSame(held, Generators1165.builtin().registryOrThrow(Registries.DIMENSION_TYPE).get(TYPE));
            mod(mods, new ArrayList<>()).accept(start);
            mod(mods, new ArrayList<>()).accept(start);   // the dimension is there now as well
        });
        assertSame(mods, types.get(TYPE));
        assertEquals(1, types.size());
        assertEquals(TYPE, stems.getOrThrow(STEM).type().unwrapKey().orElseThrow());
    }

    @Test
    void theRegistriesAreTheGamesAgainAfterwards() {
        RegistryAccess before = Generators1165.builtin();
        assertThrows(IllegalStateException.class, () -> ServerStartDimensions1165.run(types, stems, BuiltinRegistries1192.access(), 0L, start -> {
            assertSame(start.registryAccess(), Generators1165.builtin());
            start.getWorldData().getLevelName();   // no world yet: no made-up answer
        }));
        assertNull(ServerStartDimensions1165.collecting());
        assertSame(before, Generators1165.builtin());
        assertEquals(0, types.size() + stems.size());
    }

    @Test
    void withoutAModsMixinNothingIsAsked() {
        ServerStartDimensions1165.collect(types, stems, BuiltinRegistries1192.access(), 0L);
        assertEquals(0, types.size() + stems.size());
    }

    /** The shadows of a moved mixin: 1.16's and 1.17's return type and 1.18's. */
    @Test
    void theStandInAnswersBothShapesOfRegistryAccess() {
        assertEquals(Set.of(RegistryAccess.class, RegistryAccess.Frozen.class), new java.util.HashSet<>(Arrays.stream(ServerStart1165.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("registryAccess")).map(java.lang.reflect.Method::getReturnType).toList()));
    }
}
