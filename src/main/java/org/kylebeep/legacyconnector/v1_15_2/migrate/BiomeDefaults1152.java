package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.data.worldgen.BiomeDefaultFeatures;
import net.minecraft.data.worldgen.placement.AquaticPlacements;
import net.minecraft.data.worldgen.placement.VegetationPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeMembers1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;

/**
 * 1.14/1.15's {@code BiomeDefaultFeatures.addXxx(biome)} (a generation builder since 1.16): 1.21.1's features of that name, or what the 1.16.5 stage
 * answers for one 1.18 dropped, added to the biome when it loads ({@link Biomes1152#defaults}).
 */
public final class BiomeDefaults1152 {
    private BiomeDefaults1152() {}

    private static void vegetation(BiomeGenerationSettings.Builder builder, ResourceKey<PlacedFeature> feature) {
        builder.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, feature);
    }

    public static void addDefaultCarvers(Biome biome) {
        Biomes1152.defaults(biome, b -> Biomes1165.addDefaultCarvers(b));
    }

    public static void addOceanCarvers(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeMembers1165.addOceanCarvers(b));
    }

    /** The step that built the pieces of started structures: 1.21.1 does that itself. */
    public static void addStructureFeaturePlacement(Biome biome) {}

    public static void addDefaultLakes(Biome biome) {
        Biomes1152.defaults(biome, b -> Biomes1165.addDefaultLakes(b));
    }

    public static void addDesertLakes(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeMembers1165.addDesertLakes(b));
    }

    public static void addDefaultMonsterRoom(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultMonsterRoom(b));
    }

    public static void addDefaultUndergroundVariety(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultUndergroundVariety(b));
    }

    public static void addDefaultOres(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultOres(b));
    }

    public static void addExtraGold(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addExtraGold(b));
    }

    public static void addExtraEmeralds(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addExtraEmeralds(b));
    }

    public static void addInfestedStone(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addInfestedStone(b));
    }

    public static void addDefaultSoftDisks(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultSoftDisks(b));
    }

    public static void addSwampClayDisk(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSwampClayDisk(b));
    }

    public static void addMossyStoneBlock(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addMossyStoneBlock(b));
    }

    public static void addFerns(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addFerns(b));
    }

    public static void addBerryBushes(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addCommonBerryBushes(b));
    }

    public static void addSparseBerryBushes(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addRareBerryBushes(b));
    }

    public static void addLightBambooVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addLightBambooVegetation(b));
    }

    public static void addBambooVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addBambooVegetation(b));
    }

    public static void addTaigaTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addTaigaTrees(b));
    }

    public static void addWaterTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addWaterTrees(b));
    }

    public static void addBirchTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addBirchTrees(b));
    }

    public static void addOtherBirchTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addOtherBirchTrees(b));
    }

    public static void addTallBirchTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addTallBirchTrees(b));
    }

    public static void addSavannaTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSavannaTrees(b));
    }

    public static void addShatteredSavannaTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addShatteredSavannaTrees(b));
    }

    public static void addMountainTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addMountainTrees(b));
    }

    public static void addMountainEdgeTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeMembers1165.addMountainEdgeTrees(b));
    }

    public static void addJungleTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addJungleTrees(b));
    }

    public static void addJungleEdgeTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeMembers1165.addJungleEdgeTrees(b));
    }

    public static void addBadlandsTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addBadlandsTrees(b));
    }

    public static void addSnowyTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSnowyTrees(b));
    }

    public static void addGiantSpruceTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> vegetation(b, VegetationPlacements.TREES_OLD_GROWTH_SPRUCE_TAIGA));
    }

    public static void addGiantTrees(Biome biome) {
        Biomes1152.defaults(biome, b -> vegetation(b, VegetationPlacements.TREES_OLD_GROWTH_PINE_TAIGA));
    }

    public static void addJungleGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addJungleGrass(b));
    }

    public static void addSavannaGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSavannaGrass(b));
    }

    public static void addShatteredSavannaGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addShatteredSavannaGrass(b));
    }

    public static void addSavannaExtraGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSavannaExtraGrass(b));
    }

    public static void addBadlandGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addBadlandGrass(b));
    }

    public static void addForestFlowers(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addForestFlowers(b));
    }

    public static void addForestGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addForestGrass(b));
    }

    public static void addSwampVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSwampVegetation(b));
    }

    public static void addMushroomFieldVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addMushroomFieldVegetation(b));
    }

    public static void addPlainVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addPlainVegetation(b));
    }

    public static void addDesertVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDesertVegetation(b));
    }

    public static void addGiantTaigaVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addGiantTaigaVegetation(b));
    }

    public static void addDefaultFlowers(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultFlowers(b));
    }

    public static void addWarmFlowers(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addWarmFlowers(b));
    }

    public static void addDefaultGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultGrass(b));
    }

    public static void addTaigaGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addTaigaGrass(b));
    }

    public static void addPlainGrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addPlainGrass(b));
    }

    public static void addDefaultMushrooms(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultMushrooms(b));
    }

    public static void addDefaultExtraVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addNearWaterVegetation(b));
    }

    public static void addBadlandExtraVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addBadlandExtraVegetation(b));
    }

    public static void addJungleExtraVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeMembers1165.addJungleExtraVegetation(b));
    }

    public static void addDesertExtraVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDesertExtraVegetation(b));
    }

    public static void addSwampExtraVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSwampExtraVegetation(b));
    }

    public static void addDesertExtraDecoration(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDesertExtraDecoration(b));
    }

    public static void addSwampExtraDecoration(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addFossilDecoration(b));
    }

    public static void addColdOceanExtraVegetation(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addColdOceanExtraVegetation(b));
    }

    public static void addDefaultSeagrass(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultSeagrass(b));
    }

    public static void addWarmSeagrass(Biome biome) {
        Biomes1152.defaults(biome, b -> vegetation(b, AquaticPlacements.SEAGRASS_WARM));
    }

    public static void addDeepWarmSeagrass(Biome biome) {
        Biomes1152.defaults(biome, b -> vegetation(b, AquaticPlacements.SEAGRASS_DEEP_WARM));
    }

    public static void addLukeWarmKelp(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addLukeWarmKelp(b));
    }

    public static void addDefaultSprings(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addDefaultSprings(b));
    }

    public static void addIcebergs(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addIcebergs(b));
    }

    public static void addBlueIce(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addBlueIce(b));
    }

    public static void addSurfaceFreezing(Biome biome) {
        Biomes1152.defaults(biome, b -> BiomeDefaultFeatures.addSurfaceFreezing(b));
    }

    /** The step that built the pieces of started structures: 1.21.1 does that itself. */
    public static void addEndCity(Biome biome) {}
}
