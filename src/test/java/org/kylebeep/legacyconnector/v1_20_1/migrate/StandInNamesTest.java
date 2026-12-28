package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Plants1144;
import org.kylebeep.legacyconnector.v1_15_2.migrate.TreeParts1152;
import org.kylebeep.legacyconnector.v1_16_5.world.Features1165;
import org.kylebeep.legacyconnector.v1_16_5.world.ForestFlowerProvider1165;
import org.kylebeep.legacyconnector.v1_16_5.world.PlainFlowers1165;
import org.kylebeep.legacyconnector.v1_17_1.world.AbstractFlowerFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.DecoratedFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182;

/** A mod asks the name of an old constant that is an object of the layer, before anything is registered: the name of the old registry (read from each version's class). */
class StandInNamesTest {
    @BeforeAll
    static void bootstrap() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void named(String name, Registry registry, Object value) {
        assertEquals("minecraft:" + name, String.valueOf(EffectParticles1201.registryKey(registry, value)));
        assertEquals("minecraft:" + name, EffectParticles1201.registryResourceKey(registry, value).map(k -> ((net.minecraft.resources.ResourceKey<?>) k).identifier().toString()).orElse(null));
    }

    @Test
    void features() {
        named("grass", BuiltInRegistries.FEATURE, Plants1144.feature("GRASS"));
        named("general_forest_flower", BuiltInRegistries.FEATURE, Plants1144.flower("GENERAL_FOREST_FLOWER"));
        named("mega_spruce_tree", BuiltInRegistries.FEATURE, TreeParts1152.feature("MEGA_SPRUCE_TREE"));
        named("no_surface_ore", BuiltInRegistries.FEATURE, Features1165.NO_SURFACE_ORE);
        named("decorated", BuiltInRegistries.FEATURE, DecoratedFeature1171.decoratedFeature());
        named("decorated_flower", BuiltInRegistries.FEATURE, DecoratedFeature1171.decoratedFlower());
        named("flower", BuiltInRegistries.FEATURE, AbstractFlowerFeature1171.flower());
        named("no_bonemeal_flower", BuiltInRegistries.FEATURE, AbstractFlowerFeature1171.noBonemealFlower());
        assertEquals("minecraft:decorated", ForgeRegistries.FEATURES.getKey(DecoratedFeature1171.INSTANCE).toString());
        assertEquals("minecraft:decorated", ForgeRegistries.FEATURES.getResourceKey(DecoratedFeature1171.INSTANCE).orElseThrow().identifier().toString());
    }

    @Test
    void structureFeaturesAndStateProviders() {
        named("village", BuiltInRegistries.STRUCTURE_TYPE, StructureFeature1182.VILLAGE);
        named("pillager_outpost", BuiltInRegistries.STRUCTURE_TYPE, StructureFeature1182.PILLAGER_OUTPOST);
        named("bastion_remnant", BuiltInRegistries.STRUCTURE_TYPE, StructureFeature1182.BASTION_REMNANT);
        named("monument", BuiltInRegistries.STRUCTURE_TYPE, StructureFeature1171.OCEAN_MONUMENT);
        named("village", BuiltInRegistries.STRUCTURE_TYPE, StructureFeature1171.VILLAGE);
        named("forest_flower_provider", BuiltInRegistries.BLOCKSTATE_PROVIDER_TYPE, ForestFlowerProvider1165.TYPE);
        named("plain_flower_provider", BuiltInRegistries.BLOCKSTATE_PROVIDER_TYPE, PlainFlowers1165.TYPE);
    }

    /** The game's own values and a value nobody registered answer as ever. */
    @Test
    void everythingElseStays() {
        named("tree", BuiltInRegistries.FEATURE, Feature.TREE);
        assertNull(StandInNames.of(BuiltInRegistries.FEATURE, Feature.TREE));
        assertNull(StandInNames.of(BuiltInRegistries.FEATURE, new net.minecraft.world.level.levelgen.feature.OreFeature(net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration.CODEC)));
        assertNull(StandInNames.of(BuiltInRegistries.BLOCK, DecoratedFeature1171.INSTANCE));
    }
}
