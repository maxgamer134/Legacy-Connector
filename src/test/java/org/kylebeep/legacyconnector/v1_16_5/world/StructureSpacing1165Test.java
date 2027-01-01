package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeatureConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;

/** A 1.16 dimension's own grids for vanilla structures replace the grid of its copy of each set, the rest of the placement kept. */
class StructureSpacing1165Test {
    @BeforeAll
    static void boot() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final StructureSpacing1165.Parts MINESHAFT_PARTS = new StructureSpacing1165.Parts(Vec3i.ZERO,
            StructurePlacement.FrequencyReductionMethod.LEGACY_TYPE_3, 0.004F, 0, Optional.empty());

    private static RandomSpreadStructurePlacement spread(StructureSpacing1165.Parts p, int spacing, int separation) {
        return new RandomSpreadStructurePlacement(p.locateOffset(), p.reduction(), p.frequency(), p.salt(), p.exclusionZone(), spacing, separation,
                RandomSpreadType.LINEAR);
    }

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static JsonObject encoded(StructurePlacement p) {
        return StructurePlacement.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow().getAsJsonObject();
    }

    @Test
    void theGridReplacesSpacingAndKeepsTheRest() {
        StructurePlacement p = StructureSpacing1165.placement(spread(MINESHAFT_PARTS, 1, 0), MINESHAFT_PARTS,
                json("{\"spacing\":2,\"separation\":1,\"salt\":0}"));
        JsonObject e = encoded(p);
        assertEquals(2, e.get("spacing").getAsInt());
        assertEquals(1, e.get("separation").getAsInt());
        assertEquals(0.004F, e.get("frequency").getAsFloat(), 1e-6);
        assertEquals("legacy_type_3", e.get("frequency_reduction_method").getAsString());
        // the same grid: 1.21's placement stays
        assertNull(StructureSpacing1165.placement(spread(MINESHAFT_PARTS, 1, 0), MINESHAFT_PARTS, json("{\"spacing\":1,\"separation\":0}")));
        // a separation as large as the spacing is cut below it, as 1.21's placement requires
        assertEquals(4, encoded(StructureSpacing1165.placement(spread(MINESHAFT_PARTS, 1, 0), MINESHAFT_PARTS,
                json("{\"spacing\":5,\"separation\":9}"))).get("separation").getAsInt());
    }

    @Test
    void strongholdRingsTakeTheDimensionsCount() {
        StructureSpacing1165.Parts parts = new StructureSpacing1165.Parts(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1F, 0,
                Optional.empty());
        ConcentricRingsStructurePlacement rings = new ConcentricRingsStructurePlacement(32, 3, 128, HolderSet.direct());
        StructurePlacement p = StructureSpacing1165.placement(rings, parts, json("{\"distance\":0,\"spread\":0,\"count\":0}"));
        assertEquals(0, ((ConcentricRingsStructurePlacement) p).count());
        assertNull(StructureSpacing1165.placement(rings, parts, json("{\"distance\":32,\"spread\":3,\"count\":128}")));
        // a ring grid for a spread placement does not fit: kept
        assertNull(StructureSpacing1165.placement(spread(parts, 32, 5), parts, json("{\"distance\":0,\"spread\":0,\"count\":0}")));
    }

    @Test
    void featuresMapToTheirSetsAndOnlyThoseSetsChange() {
        Map<String, JsonObject> bySet = StructureSpacing1165.bySet(json("{\"minecraft:monument\":{\"spacing\":10,\"separation\":5},"
                + "\"minecraft:fortress\":{\"spacing\":20,\"separation\":4},\"m:tower\":{\"spacing\":3,\"separation\":1}}"));
        assertEquals(10, bySet.get("minecraft:ocean_monuments").get("spacing").getAsInt());
        assertEquals(20, bySet.get("minecraft:nether_complexes").get("spacing").getAsInt());
        assertEquals(3, bySet.get("m:tower").get("spacing").getAsInt(), "a mod structure's set has its id");
        assertEquals(3, bySet.size());

        MappedRegistry<StructureSet> registry = new MappedRegistry<>(Registries.STRUCTURE_SET, Lifecycle.stable());
        StructureSpacing1165.Parts parts = new StructureSpacing1165.Parts(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1F,
                10387313, Optional.empty());
        Holder<StructureSet> monuments = registry.register(key("ocean_monuments"), new StructureSet(List.of(), spread(parts, 32, 5)),
                RegistrationInfo.BUILT_IN);
        Holder<StructureSet> villages = registry.register(key("villages"), new StructureSet(List.of(), spread(parts, 34, 8)),
                RegistrationInfo.BUILT_IN);
        List<Holder<StructureSet>> out = StructureSpacing1165.apply(List.of(monuments, villages), bySet, p -> parts);
        assertEquals(10, ((RandomSpreadStructurePlacement) out.get(0).value().placement()).spacing());
        assertEquals(key("ocean_monuments"), out.get(0).unwrapKey().orElseThrow(), "a mod that lists the dimension's sets asks for the name");
        assertTrue(out.get(0) != monuments && out.get(0).is(key("ocean_monuments")) && out.get(0).isBound(), "the dimension's own copy");
        assertEquals(0, out.get(0).tags().count());
        assertTrue(out.get(0).canSerializeIn(registry.holderOwner()));
        assertSame(villages, out.get(1));
        assertEquals(32, ((RandomSpreadStructurePlacement) monuments.value().placement()).spacing(), "the registry's set is untouched");
        assertNull(StructureSpacing1165.apply(List.of(villages), bySet, p -> parts), "nothing changes: the state keeps its list");
    }

    private static ResourceKey<StructureSet> key(String path) {
        return ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.withDefaultNamespace(path));
    }

    @Test
    void aLegacyModsVillageDistanceIsTheOverworldsSpacing() {
        var closer = org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid.of(18, 6);
        assertEquals(json("{\"spacing\":18,\"separation\":6}"), StructureSpacing1165.withLegacyVillages(Map.of(), closer).get("minecraft:villages"));
        assertTrue(StructureSpacing1165.withLegacyVillages(Map.of(), null).isEmpty());
        assertNull(org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid.of(32, 8), "the old game's own numbers change nothing");
        assertEquals(3, org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid.of(4, 9).separation());
        var file = Map.of("minecraft:villages", json("{\"spacing\":10,\"separation\":5}"));
        assertSame(file, StructureSpacing1165.withLegacyVillages(file, closer));
    }

    private static Structures1171.CodeGrid code(int spacing, int separation, boolean everywhere) {
        return new Structures1171.CodeGrid(new StructureFeatureConfiguration1171(spacing, separation, 10387312), everywhere);
    }

    @Test
    void aGridAModsCodeGaveAVanillaFeatureIsTheSetsGrid() {
        var written = Map.of("minecraft:village", code(26, 6, false));
        assertEquals(json("{\"spacing\":26,\"separation\":6,\"salt\":10387312}"),
                StructureSpacing1165.withCodeGrids(Map.of(), written, true).get("minecraft:villages"));
        assertTrue(StructureSpacing1165.withCodeGrids(Map.of(), written, false).isEmpty(), "written into the game's own noise settings, not this dimension's");
        var file = Map.of("minecraft:villages", json("{\"spacing\":10,\"separation\":5}"));
        assertEquals(10, StructureSpacing1165.withCodeGrids(file, written, true).get("minecraft:villages").get("spacing").getAsInt());
        // getConfig answered it: every dimension asked getConfig
        var answered = Map.of("minecraft:village", code(45, 20, true));
        assertEquals(45, StructureSpacing1165.withCodeGrids(file, answered, false).get("minecraft:villages").get("spacing").getAsInt());
        assertSame(file, StructureSpacing1165.withCodeGrids(file, Map.of(), true));
    }

    private static net.minecraft.world.level.chunk.ChunkGenerator noise(ResourceKey<NoiseGeneratorSettings> key) throws Exception {
        MappedRegistry<NoiseGeneratorSettings> registry = new MappedRegistry<>(Registries.NOISE_SETTINGS, Lifecycle.stable());
        var generator = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class);
        org.kylebeep.legacyconnector.Allocated.set(generator, net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class, "settings",
                registry.register(key, NoiseGeneratorSettings.dummy(), RegistrationInfo.BUILT_IN));
        return generator;
    }

    @Test
    void theBuiltInOverworldSettingsAreNotTheAmplifiedOnes() throws Exception {
        assertTrue(StructureSpacing1165.gamesNoise(noise(NoiseGeneratorSettings.OVERWORLD)));
        assertTrue(StructureSpacing1165.gamesNoise(noise(NoiseGeneratorSettings.LARGE_BIOMES)));
        assertFalse(StructureSpacing1165.gamesNoise(noise(NoiseGeneratorSettings.AMPLIFIED)));
        assertFalse(StructureSpacing1165.gamesNoise(noise(ResourceKey.create(Registries.NOISE_SETTINGS, ResourceLocation.parse("m:land")))));
        assertFalse(StructureSpacing1165.gamesNoise(null));
    }

    @Test
    void outpostsKeepAwayFromTheVillagesOfThisDimensionsGrid() {
        MappedRegistry<StructureSet> registry = new MappedRegistry<>(Registries.STRUCTURE_SET, Lifecycle.stable());
        StructureSpacing1165.Parts plain = new StructureSpacing1165.Parts(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1F, 10387312, Optional.empty());
        Holder<StructureSet> villages = registry.register(key("villages"), new StructureSet(List.of(), spread(plain, 34, 8)), RegistrationInfo.BUILT_IN);
        StructureSpacing1165.Parts zoned = new StructureSpacing1165.Parts(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.LEGACY_TYPE_1, 0.2F, 165745296,
                Optional.of(new StructurePlacement.ExclusionZone(villages, 10)));
        StructurePlacement outpostPlacement = spread(zoned, 32, 8);
        Holder<StructureSet> outposts = registry.register(key("pillager_outposts"), new StructureSet(List.of(), outpostPlacement), RegistrationInfo.BUILT_IN);
        java.util.function.Function<StructurePlacement, StructureSpacing1165.Parts> parts = p -> p == outpostPlacement ? zoned : plain;
        var grids = Map.of("minecraft:villages", json("{\"spacing\":26,\"separation\":6}"));
        for (List<Holder<StructureSet>> sets : List.of(List.of(villages, outposts), List.of(outposts, villages))) {
            List<Holder<StructureSet>> out = StructureSpacing1165.apply(sets, grids, parts);
            RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) out.get(sets.indexOf(outposts)).value().placement();
            assertEquals(32, p.spacing());
            Holder<StructureSet> avoided = zone(p).otherSet();
            assertSame(out.get(sets.indexOf(villages)), avoided);
            assertEquals(26, ((RandomSpreadStructurePlacement) avoided.value().placement()).spacing());
            assertEquals(10, zone(p).chunkCount());
        }
        // both on another grid
        List<Holder<StructureSet>> both = StructureSpacing1165.apply(List.of(outposts, villages), Map.of("minecraft:villages", json("{\"spacing\":26,\"separation\":6}"),
                "minecraft:pillager_outposts", json("{\"spacing\":12,\"separation\":3}")), parts);
        RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) both.get(0).value().placement();
        assertEquals(12, p.spacing());
        assertSame(both.get(1), zone(p).otherSet());
        // only the outposts': the registry's villages stay the ones to keep away from
        List<Holder<StructureSet>> one = StructureSpacing1165.apply(List.of(outposts, villages), Map.of("minecraft:pillager_outposts", json("{\"spacing\":12,\"separation\":3}")), parts);
        assertSame(villages, zone(one.get(0).value().placement()).otherSet());
    }

    private static StructurePlacement.ExclusionZone zone(StructurePlacement p) {
        try {
            var f = StructurePlacement.class.getDeclaredField("exclusionZone");
            f.setAccessible(true);
            return (StructurePlacement.ExclusionZone) ((Optional<?>) f.get(p)).orElseThrow();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** A dimension whose settings lead to a class the dedicated server refuses. */
    private static final class RefusingLevel extends net.minecraft.server.level.ServerLevel {
        private boolean asked;

        private RefusingLevel() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public net.minecraft.server.MinecraftServer getServer() {
            asked = true;
            throw new NoClassDefFoundError("testmod/Screen");
        }

        @Override
        public ResourceKey<net.minecraft.world.level.Level> dimension() {
            return net.minecraft.world.level.Level.NETHER;
        }
    }

    @Test
    void aRefusedClientClassLeavesTheGridsOut() throws Exception {
        var level = org.kylebeep.legacyconnector.Allocated.of(RefusingLevel.class);
        StructureSpacing1165.apply(level, null, null); // the dimension is made with 1.21's own grids
        assertTrue(level.asked);
    }
}
