package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Stage 4 world generation helpers of the 1.19.2 forward stage, against the real 1.21.1 classes. */
class Worldgen1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static JsonObject file(Map<String, Supplier<byte[]>> out, String path) {
        assertTrue(out.containsKey(path), path + " in " + out.keySet());
        return JsonParser.parseString(new String(out.get(path).get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** BYG 1.3.5 (1.16.5) writes its biome config from {@code BIOME.getKey(BIOME.getOrThrow(Biomes.BEACH))} at common setup, before a world exists. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aVanillaBiomeReadByKeyBeforeAWorldIsTheGamesOwnAndNamesItsId() {
        net.minecraft.core.Registry biomes = BuiltinRegistries1192.registry("BIOME");
        Object beach = biomes.getValueOrThrow(net.minecraft.world.level.biome.Biomes.BEACH);
        assertTrue(beach instanceof Biome);
        assertEquals(net.minecraft.resources.Identifier.withDefaultNamespace("beach"), biomes.getKey(beach));
        assertEquals(java.util.Optional.of(net.minecraft.world.level.biome.Biomes.BEACH), biomes.getResourceKey(beach));
        assertSame(beach, biomes.getValue(net.minecraft.world.level.biome.Biomes.BEACH), "the same object each time");
        assertEquals(null, biomes.getValue(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("w1192test", "absent"))), "a mod's key is not the game's");
    }

    @Test
    void featuresRegisteredInCodeBecomeDataPackFilesUnderTheirIds() {
        Holder<ConfiguredFeature<?, ?>> ore = Worldgen1192.registerConfigured("w1192test:tin_ore", Feature.ORE,
                new OreConfiguration(Worldgen1192.stoneOreReplaceables(), Blocks.IRON_ORE.defaultBlockState(), 9));
        assertTrue(ore.isBound());
        Holder<PlacedFeature> placed = Worldgen1192.registerPlaced("w1192test:tin_ore_placed", ore,
                new PlacementModifier[] {CountPlacement.of(12), InSquarePlacement.spread()});
        assertSame(ore, placed.value().feature());
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        WorldgenData1192.files(out);
        JsonObject configured = file(out, "data/w1192test/worldgen/configured_feature/tin_ore.json");
        assertEquals("minecraft:ore", configured.get("type").getAsString());
        assertEquals(9, configured.getAsJsonObject("config").get("size").getAsInt());
        JsonObject target = configured.getAsJsonObject("config").getAsJsonArray("targets").get(0).getAsJsonObject();
        assertEquals("minecraft:iron_ore", target.getAsJsonObject("state").get("Name").getAsString());
        assertEquals("minecraft:stone_ore_replaceables", target.getAsJsonObject("target").get("tag").getAsString());
        JsonObject p = file(out, "data/w1192test/worldgen/placed_feature/tin_ore_placed.json");
        assertEquals("w1192test:tin_ore", p.get("feature").getAsString(), "the placed feature names the generated configured feature by id");
        assertEquals("minecraft:count", p.getAsJsonArray("placement").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(12, p.getAsJsonArray("placement").get(0).getAsJsonObject().get("count").getAsInt());
    }

    @Test
    void aPlacedFeatureOfAnUnregisteredConfiguredFeatureIsWrittenInline() {
        Holder<ConfiguredFeature<?, ?>> direct = Holder.direct(new ConfiguredFeature<>(Feature.ORE,
                new OreConfiguration(Worldgen1192.netherOreReplaceables(), Blocks.GOLD_BLOCK.defaultBlockState(), 4)));
        Worldgen1192.registerPlaced("w1192test:inline", direct, List.of(InSquarePlacement.spread()));
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        WorldgenData1192.files(out);
        JsonObject p = file(out, "data/w1192test/worldgen/placed_feature/inline.json");
        assertEquals("minecraft:ore", p.getAsJsonObject("feature").get("type").getAsString());
    }

    /**
     * A biome from 1.19.2's vanilla builders registered before a world exists (the mod's own biome built on {@code OverworldBiomes.jungle()}): its
     * features are references into the built-in registries, which the biome's data names by id, as 1.19.2's data did.
     */
    @Test
    void aVanillaBuilderBiomeRegisteredBeforeAWorldIsWrittenWithItsFeaturesById() {
        Biome jungle = Biomes1192.overworldJungle();
        @SuppressWarnings("unchecked")
        net.minecraft.core.Registry<Biome> biomes = (net.minecraft.core.Registry<Biome>) BuiltinRegistries1192.registry("BIOME");
        BuiltinRegistries1192.register(biomes, "w1192test:jungle_copy", jungle);
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        WorldgenData1192.files(out);
        JsonObject biome = file(out, "data/w1192test/worldgen/biome/jungle_copy.json");
        var steps = biome.getAsJsonArray("features");
        assertFalse(steps.isEmpty());
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (var step : steps) for (var f : step.getAsJsonArray()) ids.add(f.getAsString());
        assertTrue(ids.contains("minecraft:trees_jungle"), ids.toString());
        assertTrue(biome.get("carvers").toString().contains("minecraft:cave"), biome.get("carvers").toString());
    }

    /**
     * A carver a mod registered under its own id and also added to a biome as the object (1.16 BOP's origin cave carver in its origin valley): the
     * biome names it by that id. Before, it got a second, generated id; the registry refused the duplicate value, the holder came from a registry of
     * its own, and the whole biome was left out ("not valid in current registry set"), which failed BOP's world generation.
     */
    @Test
    void aRegisteredCarverAddedAsTheObjectIsNamedByItsId() {
        var carverConfig = new net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration(0.2F,
                net.minecraft.world.level.levelgen.heightproviders.UniformHeight.of(net.minecraft.world.level.levelgen.VerticalAnchor.absolute(0),
                        net.minecraft.world.level.levelgen.VerticalAnchor.absolute(120)),
                net.minecraft.util.valueproviders.ConstantFloat.of(1.0F), net.minecraft.world.level.levelgen.VerticalAnchor.absolute(10),
                net.minecraft.world.level.levelgen.carver.CarverDebugSettings.DEFAULT,
                BuiltinRegistries1192.tag(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.tags.BlockTags.OVERWORLD_CARVER_REPLACEABLES),
                net.minecraft.util.valueproviders.ConstantFloat.of(1.0F), net.minecraft.util.valueproviders.ConstantFloat.of(1.0F),
                net.minecraft.util.valueproviders.ConstantFloat.of(-0.7F));
        var carver = new net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver<>(net.minecraft.world.level.levelgen.carver.WorldCarver.CAVE,
                carverConfig);
        @SuppressWarnings("unchecked")
        var carvers = (net.minecraft.core.Registry<net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver<?>>) BuiltinRegistries1192.registry("CONFIGURED_CARVER");
        BuiltinRegistries1192.register(carvers, "w1192test:origin_cave", carver);
        BiomeGenerationSettings.PlainBuilder generation = new BiomeGenerationSettings.PlainBuilder();
        generation.addCarver(GenerationStep.Carving.AIR, Holder.direct(carver));
        Biome biome = new Biome.BiomeBuilder().hasPrecipitation(true).temperature(0.5F).downfall(0.5F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(2).waterFogColor(3).skyColor(4).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(DirectHolders1192.named(generation.build())).build();
        @SuppressWarnings("unchecked")
        net.minecraft.core.Registry<Biome> biomes = (net.minecraft.core.Registry<Biome>) BuiltinRegistries1192.registry("BIOME");
        BuiltinRegistries1192.register(biomes, "w1192test:origin_valley", biome);
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        WorldgenData1192.files(out);
        JsonObject written = file(out, "data/w1192test/worldgen/biome/origin_valley.json");
        assertEquals("w1192test:origin_cave", written.getAsJsonObject("carvers").get("air").getAsString(), written.get("carvers").toString());
        assertTrue(out.containsKey("data/w1192test/worldgen/configured_carver/origin_cave.json"));
        // the biome object the mod keeps (its biome source hands it back) is found by the id it was registered under: the world's biome is the
        // registry's copy read from this data, another object
        assertEquals("w1192test:origin_valley", BuiltinRegistries1192.registeredHolder(net.minecraft.core.registries.Registries.BIOME, biome)
                .flatMap(net.minecraft.core.Holder::unwrapKey).map(k -> k.identifier().toString()).orElseGet(() ->
                        String.valueOf(WorldgenData1192.idOf(net.minecraft.core.registries.Registries.BIOME, biome))));
    }

    /**
     * A feature added to a biome as an object before its feature type is registered (BOP's biomes are built before its features' registry event)
     * keeps its place: only "Unregistered holder" reasons defer the decision to the data pack writer, anything else still drops it at once.
     */
    @Test
    void onlyUnregisteredHoldersDeferTheDecision() {
        assertTrue(DirectHolders1192.onlyUnregistered("Unregistered holder in ResourceKey[minecraft:root / minecraft:worldgen/feature]: Direct{x}; "
                + "Unregistered holder in ResourceKey[minecraft:root / minecraft:worldgen/placement_modifier_type]: Direct{y}"));
        assertTrue(DirectHolders1192.onlyUnregistered("Unregistered holder in ResourceKey[minecraft:root / minecraft:worldgen/feature]: Direct{x} | "
                + "Can't access registry ResourceKey[minecraft:root / minecraft:block]"));
        assertFalse(DirectHolders1192.onlyUnregistered("Not a JSON object: 3"));
        assertFalse(DirectHolders1192.onlyUnregistered("Unregistered holder in ResourceKey[minecraft:root / minecraft:worldgen/feature]: Direct{x} | No key type"));
        assertFalse(DirectHolders1192.onlyUnregistered(""));
    }

    /** What a biome names but the writer could not write is left out of the biome's data (an id without a file stops the registries loading). */
    @Test
    void aBiomeLeavesOutWhatWasNotWritten() {
        JsonObject biome = JsonParser.parseString("{\"features\":[[\"a:kept\",\"a:gone\"],[],[\"a:gone\",\"minecraft:trees\"]],"
                + "\"carvers\":{\"air\":[\"a:cave\",\"a:gone_carver\"],\"liquid\":\"a:gone_carver\"},\"temperature\":0.5}").getAsJsonObject();
        WorldgenData1192.withoutUnwritten(net.minecraft.resources.Identifier.parse("a:valley"), biome, java.util.Set.of("a:gone", "a:gone_carver"));
        assertEquals("[[\"a:kept\"],[],[\"minecraft:trees\"]]", biome.get("features").toString());
        assertEquals("{\"air\":[\"a:cave\"]}", biome.get("carvers").toString());
        assertEquals(0.5, biome.get("temperature").getAsDouble());
    }

    /**
     * Placed features written the same are kept apart by a pass-through step naming their id (vanilla's step list finds them by identity: index -1
     * otherwise; one shared id instead is an order cycle across biomes listing them differently).
     */
    @Test
    void featuresWrittenTheSameAreKeptApart() {
        java.util.Set<String> written = new java.util.HashSet<>();
        JsonElement first = JsonParser.parseString("{\"feature\":\"a:f\",\"placement\":[]}");
        assertSame(first, WorldgenData1192.distinct(net.minecraft.resources.Identifier.parse("a:one"), first, written));
        JsonElement second = WorldgenData1192.distinct(net.minecraft.resources.Identifier.parse("a:two"),
                JsonParser.parseString("{\"feature\":\"a:f\",\"placement\":[]}"), written);
        assertEquals("{\"feature\":\"a:f\",\"placement\":[{\"type\":\"legacyconnector:distinct\",\"of\":\"a:two\"}]}", second.toString());
        assertEquals(new org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement("a:two"),
                org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE,
                        second.getAsJsonObject().getAsJsonArray("placement").get(0)).getOrThrow());
        assertNotEquals(new org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement("a:two"),
                new org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement("a:three"));
    }

    @Test
    void precipitationMapsToHasPrecipitation() {
        Biome.BiomeBuilder b = new Biome.BiomeBuilder();
        assertSame(b, Worldgen1192.precipitation(b, Biome.Precipitation.NONE));
        Biome dry = Worldgen1192.precipitation(new Biome.BiomeBuilder(), Biome.Precipitation.NONE).temperature(2.0F).downfall(0.0F)
                .specialEffects(effects()).mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
        Biome snowy = Worldgen1192.precipitation(new Biome.BiomeBuilder(), Biome.Precipitation.SNOW).temperature(-0.5F).downfall(0.4F)
                .specialEffects(effects()).mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
        Biome rainy = Worldgen1192.precipitation(new Biome.BiomeBuilder(), Biome.Precipitation.RAIN).temperature(0.8F).downfall(0.4F)
                .specialEffects(effects()).mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
        assertFalse(dry.hasPrecipitation());
        assertEquals(Biome.Precipitation.NONE, Worldgen1192.getPrecipitation(dry));
        assertEquals(Biome.Precipitation.SNOW, Worldgen1192.getPrecipitation(snowy));
        assertEquals(Biome.Precipitation.RAIN, Worldgen1192.getPrecipitation(rainy));
        assertEquals(0.4F, Worldgen1192.getDownfall(rainy));
    }

    private static BiomeSpecialEffects effects() {
        return new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build();
    }

    @Test
    void generationBuilderAndTheForwardingBuilderAddToTheBiome() {
        Holder<PlacedFeature> f = Holder.direct(new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.ORE,
                new OreConfiguration(Worldgen1192.naturalStone(), Blocks.STONE.defaultBlockState(), 2))), List.of()));
        BiomeGenerationSettings.Builder b = Worldgen1192.newGenerationBuilder();
        assertSame(b, Worldgen1192.addFeature(b, GenerationStep.Decoration.UNDERGROUND_ORES, f));
        BiomeGenerationSettings built = Worldgen1192.build(b);
        assertEquals(1, built.features().get(GenerationStep.Decoration.UNDERGROUND_ORES.ordinal()).size());
        // a modifier's plain builder (NeoForge's BiomeGenerationSettingsBuilder): chained additions still land in it
        BiomeGenerationSettings.PlainBuilder plain = new BiomeGenerationSettings.PlainBuilder();
        BiomeGenerationSettings.Builder chained = Worldgen1192.addFeature(plain, GenerationStep.Decoration.UNDERGROUND_ORES, f);
        Worldgen1192.addFeature(chained, GenerationStep.Decoration.VEGETAL_DECORATION, f);
        BiomeGenerationSettings fromPlain = plain.build();
        assertEquals(1, fromPlain.features().get(GenerationStep.Decoration.UNDERGROUND_ORES.ordinal()).size());
        assertEquals(1, fromPlain.features().get(GenerationStep.Decoration.VEGETAL_DECORATION.ordinal()).size());
    }
    /** A loss is counted on the mod whose code registered the id, not on a borrowed namespace such as minecraft. */
    @org.junit.jupiter.api.Test
    void lossesGoToTheRegisteringMod() {
        var borrowed = net.minecraft.resources.Identifier.parse("minecraft:lc_test_borrowed_tree");
        org.junit.jupiter.api.Assertions.assertEquals("minecraft", WorldgenData1192.lossOwner(borrowed));
        WorldgenData1192.registeredByForTest(borrowed, "sometreemod");
        org.junit.jupiter.api.Assertions.assertEquals("sometreemod", WorldgenData1192.lossOwner(borrowed));
        org.junit.jupiter.api.Assertions.assertEquals("minecraft:no_op", WorldgenData1192.noOp().get("type").getAsString());
    }
    /** The registry named by an "Unregistered holder in" failure is described; any other message adds nothing. */
    @org.junit.jupiter.api.Test
    void anUnregisteredHolderFailureDescribesItsRegistry() {
        org.junit.jupiter.api.Assertions.assertEquals("", WorldgenData1192.registryState("something else"));
        String state = WorldgenData1192.registryState("Unregistered holder in ResourceKey[minecraft:root / lctest:nothing]: Direct{x}");
        org.junit.jupiter.api.Assertions.assertTrue(state.contains("lctest:nothing: not in the game"), state);
    }

    /** ATM7 run 88: Croptopia's salt disk, built with the 1.18.2 constructor. */
    @Test
    void anOldDiskConfigurationPlacesItsStateOnItsTargets() {
        var disk = Worldgen1192.diskConfiguration(Blocks.SAND.defaultBlockState(), net.minecraft.util.valueproviders.UniformInt.of(2, 3), 1,
                java.util.List.of(Blocks.DIRT.defaultBlockState(), Blocks.CLAY.defaultBlockState(), Blocks.DIRT.defaultBlockState()));
        org.junit.jupiter.api.Assertions.assertEquals(1, disk.halfHeight());
        org.junit.jupiter.api.Assertions.assertEquals(2, disk.radius().minInclusive());
        org.junit.jupiter.api.Assertions.assertSame(Blocks.SAND.defaultBlockState(),
                disk.stateProvider().getState(null, net.minecraft.util.RandomSource.create(1), net.minecraft.core.BlockPos.ZERO));
    }
}
