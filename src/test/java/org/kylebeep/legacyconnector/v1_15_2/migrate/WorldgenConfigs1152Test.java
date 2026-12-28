package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ReplaceBlockConfiguration;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftStructure;
import net.minecraft.world.level.levelgen.structure.structures.OceanRuinStructure;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.world.FeatureConfigs1165;
import org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165;
import org.kylebeep.legacyconnector.v1_17_1.world.Features1171;
import org.kylebeep.legacyconnector.v1_17_1.world.IcePatchFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.MineshaftConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.OceanRuinConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.ShipwreckConfiguration1182;

/** The configurations later versions dropped: a vanilla structure or feature configured with one is today's structure or feature. */
class WorldgenConfigs1152Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String structure(StructureFeature1171 feature, FeatureConfiguration config) {
        Identifier id = StructureFeatures1165.structureOf(feature.configured(config));
        return id == null ? null : id.getPath();
    }

    @Test
    void aVanillaStructureConfiguredByAModIsTheVanillaStructureOfThatKind() {
        assertEquals("mineshaft", structure(StructureFeature1171.MINESHAFT, new MineshaftConfiguration1182(0.004D, MineshaftStructure.Type.NORMAL)));
        assertEquals("mineshaft_mesa", structure(StructureFeature1171.MINESHAFT, new MineshaftConfiguration1182(0.004F, MineshaftStructure.Type.MESA)));
        assertEquals("shipwreck", structure(StructureFeature1171.SHIPWRECK, new ShipwreckConfiguration1182(false)));
        assertEquals("shipwreck_beached", structure(StructureFeature1171.SHIPWRECK, new ShipwreckConfiguration1182(true)));
        assertEquals("ocean_ruin_warm", structure(StructureFeature1171.OCEAN_RUIN, new OceanRuinConfiguration1182(OceanRuinStructure.Type.WARM, 0.3F, 0.9F)));
        assertEquals("village_taiga", structure(StructureFeature1171.VILLAGE, new VillageConfiguration1152("village/taiga/town_centers", 6)));
        assertEquals("buried_treasure", structure(StructureFeature1171.BURIED_TREASURE, new BuriedTreasureConfiguration1152(0.01F)));
        assertEquals("swamp_hut", structure(Worldgen1152.swampHut(), NoneFeatureConfiguration.INSTANCE));
        assertNull(structure(StructureFeature1171.VILLAGE, new VillageConfiguration1152("mod:village/town_centers", 6)), "a pool of the mod's own");
        assertNull(structure(StructureFeature1171.VILLAGE, NoneFeatureConfiguration.INSTANCE), "which of the five is unknown");
    }

    @Test
    void aSeagrassTryPlacesItsCountOfPlants() {
        ConfiguredFeature<?, ?> f = Features1171.configured(Feature.SEAGRASS, new SeagrassConfiguration1152(48, 0.4D));
        assertSame(Feature.RANDOM_PATCH, f.feature());
        RandomPatchConfiguration patch = assertInstanceOf(RandomPatchConfiguration.class, f.config());
        assertEquals(48, patch.tries());
        ConfiguredFeature<?, ?> one = patch.feature().value().feature().value();
        assertSame(Feature.SEAGRASS, one.feature());
        assertEquals(0.4F, ((ProbabilityFeatureConfiguration) one.config()).probability);
        assertSame(Feature.NO_OP, Features1171.configured(Feature.SEAGRASS, new SeagrassConfiguration1152(0, 0.4D)).feature());
    }

    @Test
    void aForestRockIsItsBlock() {
        ConfiguredFeature<?, ?> f = Features1171.configured(Feature.FOREST_ROCK, new BlockBlobConfiguration1152(Blocks.COBBLESTONE.defaultBlockState(), 0));
        assertSame(Feature.FOREST_ROCK, f.feature());
        assertSame(Blocks.COBBLESTONE.defaultBlockState(), ((BlockStateConfiguration) f.config()).state);
    }

    @Test
    void anIcePatchIsADiskUnderASnowBlock() {
        ConfiguredFeature<?, ?> f = Features1171.configured(IcePatchFeature1171.field("ICE_PATCH"), new FeatureRadiusConfiguration1152(2));
        var disk = assertInstanceOf(net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration.class, f.config());
        assertSame(IcePatchFeature1171.INSTANCE, f.feature());
        assertEquals(List.of(2, 3, 1), List.of(disk.radius().minInclusive(), disk.radius().maxInclusive(), disk.halfHeight()));
        assertSame(Blocks.PACKED_ICE.defaultBlockState(), FeatureConfigs1165.diskState(disk));
        // the disk can be written into a data pack
        ConfiguredFeature.DIRECT_CODEC.encodeStart(net.minecraft.data.registries.VanillaRegistries.createLookup().createSerializationContext(JsonOps.INSTANCE),
                new ConfiguredFeature<>(Feature.DISK, disk)).getOrThrow();
    }

    @Test
    void aReplacedBlockAnswersItsTarget() {
        assertSame(Blocks.STONE.defaultBlockState(), FeatureConfigs1165.replaceTarget(
                new ReplaceBlockConfiguration(Blocks.STONE.defaultBlockState(), Blocks.EMERALD_ORE.defaultBlockState())));
    }

    @Test
    void configurationsReadWhat115Wrote() {
        var json = com.google.gson.JsonParser.parseString("{\"start_pool\":\"mod:start\",\"size\":3}");
        VillageConfiguration1152 village = VillageConfiguration1152.deserialize(new Dynamic<>(JsonOps.INSTANCE, json));
        assertEquals("mod:start 3", village.startPool + " " + village.size);
        assertEquals(json, VillageConfiguration1152.CODEC.encodeStart(JsonOps.INSTANCE, village).getOrThrow());
    }
}
