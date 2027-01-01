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
import net.minecraft.resources.ResourceLocation;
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
        CodeDimensionCodecs.register();
        // the game asks the loaded mods for their data packs when it puts a world's packs in order
        if (net.neoforged.fml.ModList.get() == null) net.neoforged.fml.ModList.of(List.of(), List.of());
    }

    @Test
    void recordedTypesAndStemsBecomeDataFiles() {
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        DimensionType spatial = DimensionTypes1165.create(OptionalLong.of(12000), false, false, false, false, 1.0, false, false, false, false, 256,
                ResourceLocation.withDefaultNamespace("infiniburn_overworld"), ResourceLocation.fromNamespaceAndPath("m", "sky"), 1.0F);
        MappedRegistry<DimensionType> types = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        types.register(ResourceKey.create(Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath("m", "spatial")), spatial, RegistrationInfo.BUILT_IN);
        MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        // holders as the registries the ops write against hand them out (a built lookup's own context; at run time the layer's registries)
        RegistryOps<com.google.gson.JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
        var plains = ops.getter(Registries.BIOME).orElseThrow().getOrThrow(Biomes.PLAINS);
        var settings = ops.getter(Registries.NOISE_SETTINGS).orElseThrow().getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        // a 1.16 handler gives the stem the type it registered, not a registered holder (Generators1165.dimensionType without a server)
        stems.register(ResourceKey.create(Registries.LEVEL_STEM, ResourceLocation.fromNamespaceAndPath("m", "spatial")),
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
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "seeded");
        java.util.List<Long> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        var plains = lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var settings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        CodeDimensions.addSource("test-seeds", (types, stems, registries, seed) -> {
            asked.add(seed);
            DimensionType type = DimensionTypes1165.create(OptionalLong.empty(), true, false, false, true, 1.0, false, true, true, true, 256,
                    ResourceLocation.withDefaultNamespace("infiniburn_overworld"), ResourceLocation.withDefaultNamespace("overworld"), 0.0F);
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
        org.junit.jupiter.api.Assertions.assertNull(CodeDimensions.generator("test-seeds", ResourceLocation.fromNamespaceAndPath("m", "other"), 7L, null));
    }

    /** The packs as the game stacks them: a mod's file of a dimension is used instead of the one made from code, one of the game's dimensions is replaced. */
    @Test
    void aFileOfTheSameDimensionInAModOrDataPackWins(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        DimensionType type = DimensionTypes1165.create(OptionalLong.empty(), true, false, false, true, 1.0, false, true, true, true, 256,
                ResourceLocation.withDefaultNamespace("infiniburn_overworld"), ResourceLocation.withDefaultNamespace("overworld"), 0.0F);
        ResourceLocation filed = ResourceLocation.fromNamespaceAndPath("packs", "filed"), coded = ResourceLocation.fromNamespaceAndPath("packs", "coded");
        CodeDimensions.addSource("test-packs", (types, stems, registries, seed) -> {
            types.register(ResourceKey.create(Registries.DIMENSION_TYPE, filed), type, RegistrationInfo.BUILT_IN);
            var generator = new NoiseBasedChunkGenerator(new FixedBiomeSource(lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)),
                    lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
            for (ResourceKey<LevelStem> key : List.of(ResourceKey.create(Registries.LEVEL_STEM, filed), ResourceKey.create(Registries.LEVEL_STEM, coded), LevelStem.END)) {
                CodeDimensions.register(stems, key, new LevelStem(types.getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, filed)), generator));
            }
        });
        try (var files = packsOver(dir, List.of("data/packs/dimension/filed.json", "data/packs/dimension_type/filed.json", "data/minecraft/dimension/the_end.json"))) {
            assertEquals("mod_data", from(files, filed.withPath("dimension/filed.json")));
            assertEquals("mod_data", from(files, filed.withPath("dimension_type/filed.json")));
            assertEquals("legacyconnector_legacy_dimensions", from(files, coded.withPath("dimension/coded.json")), "no other file: the one made from code");
            assertEquals("legacyconnector_legacy_data", from(files, ResourceLocation.withDefaultNamespace("dimension/the_end.json")), "a mod's own end stays above");
        }
    }

    /**
     * 1.16.5 had read every pack's dimension files when the server began to load its levels, and a registration there put its entry over the one that held the
     * name: a late source's dimension and type are used instead of a file's, and instead of those an earlier source made.
     */
    @Test
    void whatAModRegistersAfterTheFilesWereReadWins(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        ResourceLocation filed = ResourceLocation.fromNamespaceAndPath("late", "filed"), early = ResourceLocation.fromNamespaceAndPath("late", "early"),
                both = ResourceLocation.fromNamespaceAndPath("late", "both");
        var generator = new NoiseBasedChunkGenerator(new FixedBiomeSource(lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)),
                lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        java.util.function.LongFunction<DimensionType> type = time -> DimensionTypes1165.create(OptionalLong.of(time), true, false, false, true, 1.0, false, true, true, true,
                256, ResourceLocation.withDefaultNamespace("infiniburn_overworld"), ResourceLocation.withDefaultNamespace("overworld"), 0.0F);
        List<Boolean> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        // added first, and still the one that counts
        CodeDimensions.addLateSource("test-late", (types, stems, registries, seed) -> {
            seen.add(types.containsKey(both));
            for (ResourceLocation id : List.of(filed, both)) {
                CodeDimensions.put(types, ResourceKey.create(Registries.DIMENSION_TYPE, id), type.apply(2000));
                stems.register(ResourceKey.create(Registries.LEVEL_STEM, id),
                        new LevelStem(types.getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, id)), generator), RegistrationInfo.BUILT_IN);
            }
        });
        CodeDimensions.addSource("test-early", (types, stems, registries, seed) -> {
            for (ResourceLocation id : List.of(early, both)) {
                CodeDimensions.register(types, ResourceKey.create(Registries.DIMENSION_TYPE, id), type.apply(1000));
                CodeDimensions.register(stems, ResourceKey.create(Registries.LEVEL_STEM, id),
                        new LevelStem(types.getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, id)), generator));
            }
        });
        try (var files = packsOver(dir, List.of("data/late/dimension/filed.json", "data/late/dimension_type/filed.json", "data/late/dimension/early.json",
                "data/late/dimension_type/early.json"))) {
            assertTrue(!seen.isEmpty() && !seen.contains(false), "asked after the sources that come before the files, and sees their types");
            for (String kind : List.of("dimension", "dimension_type")) {
                assertEquals("legacyconnector_late_dimensions", from(files, filed.withPath(kind + "/filed.json")), "the mod's " + kind + " over the file's");
                assertEquals("legacyconnector_late_dimensions", from(files, both.withPath(kind + "/both.json")), "the later " + kind + " over the earlier");
                assertEquals("mod_data", from(files, early.withPath(kind + "/early.json")), "a " + kind + " made before the files were read is under them");
            }
            assertEquals("test-late", read(files, both.withPath("dimension/both.json")).getAsJsonObject("generator").get("source").getAsString());
            assertEquals("late:both", read(files, both.withPath("dimension/both.json")).get("type").getAsString());
            assertEquals(2000, read(files, both.withPath("dimension_type/both.json")).get("fixed_time").getAsInt());
        }
    }

    /** A world's list of packs as the game reads and writes it: a data pack a player adds, now or later, goes on top of it, and not over this pack. */
    @Test
    void aDataPackAddedLaterLiesUnderWhatAModRegistered(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        CodeDimensions.addLateSource("test-none", (types, stems, registries, seed) -> {});
        var repository = repository(dir, List.of());
        for (boolean added : new boolean[] {false, true}) {
            List<String> saved = added ? List.of("vanilla", "legacyconnector_legacy_data") : List.of("vanilla", "legacyconnector_legacy_data", "mod_data");
            var opened = net.minecraft.server.MinecraftServer.configurePackRepository(repository, new net.minecraft.world.level.WorldDataConfiguration(
                    new net.minecraft.world.level.DataPackConfig(saved, List.of()), net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS), false, false);
            List<String> order = repository.getSelectedPacks().stream().map(net.minecraft.server.packs.repository.Pack::getId).toList();
            assertEquals("legacyconnector_late_dimensions", order.getLast(), order.toString());
            assertTrue(order.indexOf("mod_data") > order.indexOf("legacyconnector_legacy_data"), order.toString());
            org.junit.jupiter.api.Assertions.assertFalse(opened.dataPacks().getEnabled().contains("legacyconnector_late_dimensions"), "not in the world's list");
        }
        org.junit.jupiter.api.Assertions.assertFalse(repository.getAvailableIds().contains("legacyconnector_late_dimensions"), "nor in a player's");
    }

    private static JsonObject read(net.minecraft.server.packs.resources.ResourceManager files, ResourceLocation file) throws java.io.IOException {
        try (var in = files.openAsReader(file)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    /** The pack the game takes {@code file} from. */
    private static String from(net.minecraft.server.packs.resources.ResourceManager files, ResourceLocation file) {
        return files.getResource(file).map(net.minecraft.server.packs.resources.Resource::sourcePackId).orElse("none");
    }

    /** The server's packs as the game stacks them, with a mod's pack {@code mod_data} that holds {@code paths}. */
    private static net.minecraft.server.packs.resources.MultiPackResourceManager packsOver(java.nio.file.Path dir, List<String> paths) throws java.io.IOException {
        var repository = repository(dir, paths);
        repository.reload();
        repository.setSelected(List.of("mod_data"));
        return new net.minecraft.server.packs.resources.MultiPackResourceManager(net.minecraft.server.packs.PackType.SERVER_DATA, repository.openAllSelected());
    }

    private static net.minecraft.server.packs.repository.PackRepository repository(java.nio.file.Path dir, List<String> paths) throws java.io.IOException {
        for (String file : paths) {
            java.nio.file.Files.createDirectories(dir.resolve(file).getParent());
            java.nio.file.Files.writeString(dir.resolve(file), "{\"a\":\"file\"}");
        }
        java.nio.file.Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"\",\"pack_format\":48}}");
        var info = new net.minecraft.server.packs.PackLocationInfo("mod_data", net.minecraft.network.chat.Component.literal("a mod"),
                net.minecraft.server.packs.repository.PackSource.BUILT_IN, java.util.Optional.empty());
        List<net.minecraft.server.packs.repository.RepositorySource> sources = new java.util.ArrayList<>();
        sources.add(packs -> packs.accept(net.minecraft.server.packs.repository.Pack.readMetaAndCreate(info,
                new net.minecraft.server.packs.PathPackResources.PathResourcesSupplier(dir), net.minecraft.server.packs.PackType.SERVER_DATA,
                new net.minecraft.server.packs.PackSelectionConfig(true, net.minecraft.server.packs.repository.Pack.Position.TOP, false))));
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.onAddPackFinders(
                new net.neoforged.neoforge.event.AddPackFindersEvent(net.minecraft.server.packs.PackType.SERVER_DATA, sources::add, false));
        return new net.minecraft.server.packs.repository.PackRepository(sources.toArray(net.minecraft.server.packs.repository.RepositorySource[]::new));
    }

    @Test
    void theWrittenGeneratorNamesTheSourceAndTheDimension() {
        CodeDimensionGenerator g = new CodeDimensionGenerator("1.16.5", ResourceLocation.fromNamespaceAndPath("m", "spatial"));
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
