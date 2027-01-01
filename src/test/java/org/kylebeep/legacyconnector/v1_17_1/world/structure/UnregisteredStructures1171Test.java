package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.ImmutableMap;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;

/** A configured structure that a mod made and only put into biomes, never into a registry: 1.16 and 1.17 generated it. */
class UnregisteredStructures1171Test {
    private static ImmutableMap<StructureFeature1171<?>, StructureFeatureConfiguration1171> before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.STRUCTURE_TYPE).unfreeze();
        before = StructureSettings1171.DEFAULTS;
    }

    @AfterAll
    static void restore() {
        StructureSettings1171.DEFAULTS = before;
    }

    @BeforeEach
    void open() {
        UnregisteredStructures1171.openForTest();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("unregistered", path);
    }

    private static StructureFeature1171<NoneFeatureConfiguration> feature(String name, boolean grid) {
        StructureFeature1171<NoneFeatureConfiguration> feature = new StructureFeature1171<>(NoneFeatureConfiguration.CODEC) {
            @Override
            public StructureStartFactory1171<NoneFeatureConfiguration> getStartFactory() {
                return null;
            }
        };
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id(name), feature);
        if (grid) {
            StructureSettings1171.DEFAULTS = ImmutableMap.<StructureFeature1171<?>, StructureFeatureConfiguration1171>builder().putAll(StructureSettings1171.DEFAULTS)
                    .put(feature, new StructureFeatureConfiguration1171(20, 11, 79234823)).build();
        }
        return feature;
    }

    private static Object named(String path) {
        return WorldgenData1192.recordedValue(Registries.STRUCTURE, id(path));
    }

    @Test
    void itGetsItsFeaturesName() {
        var configured = feature("dungeon", true).configured(NoneFeatureConfiguration.INSTANCE);
        UnregisteredStructures1171.name();
        assertSame(configured, named("dungeon"));
        UnregisteredStructures1171.name();
        assertNull(named("dungeon_2"), "the next world names nothing twice");
        Set<ResourceLocation> ofFeature = Set.of(id("plains"));
        assertSame(ofFeature, UnregisteredStructures1171.biomes(id("dungeon"), ofFeature));
    }

    @Test
    void oneThatIsRegisteredOrWasNeverPlacedIsLeftAlone() {
        var tower = feature("tower", true).configured(NoneFeatureConfiguration.INSTANCE);
        WorldgenData1192.other(Registries.STRUCTURE, id("my_tower"), tower);
        feature("no_grid", false).configured(NoneFeatureConfiguration.INSTANCE);
        UnregisteredStructures1171.name();
        assertNull(named("tower"));
        assertNull(named("no_grid"));
        assertSame(tower, named("my_tower"));
    }

    @Test
    void twoOfOneFeatureKeepTheirBiomesApart() {
        var feature = feature("ruin", true);
        var warm = feature.configured(NoneFeatureConfiguration.INSTANCE);
        var cold = feature.configured(NoneFeatureConfiguration.INSTANCE);
        UnregisteredStructures1171.name();
        assertSame(warm, named("ruin"));
        assertSame(cold, named("ruin_2"));
        Structures1171.loadsAgain(id("desert"));
        Structures1171.inLoadingBiome(id("desert"), warm, true);
        Structures1171.loadsAgain(id("taiga"));
        Structures1171.inLoadingBiome(id("taiga"), cold, true);
        assertEquals(Set.of(id("desert")), UnregisteredStructures1171.biomes(id("ruin"), Set.of()));
        assertEquals(Set.of(id("taiga")), UnregisteredStructures1171.biomes(id("ruin_2"), Set.of()));
        Structures1171.loadsAgain(id("desert"));
        assertEquals(Set.of(), UnregisteredStructures1171.biomes(id("ruin"), Set.of(id("desert"))));
    }

    @Test
    void oneMadeWhileBiomesLoadComesTooLate() {
        var feature = feature("late", true);
        Structures1171.loadsAgain(id("desert"));
        feature.configured(NoneFeatureConfiguration.INSTANCE);
        UnregisteredStructures1171.name();
        assertNull(named("late"));
    }
}
