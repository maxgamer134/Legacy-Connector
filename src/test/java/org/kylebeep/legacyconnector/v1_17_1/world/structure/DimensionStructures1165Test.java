package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code generator.getSettings()} of a dimension with a 1.16 noise settings file: the structures the file lists, with its grids, and no others. */
class DimensionStructures1165Test {
    private static StructureFeature1171<?> tower, other;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.STRUCTURE_TYPE).unfreeze();
        tower = Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ResourceLocation.parse("dimensionlist:tower"), new Plain());
        other = Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ResourceLocation.parse("dimensionlist:other"), new Plain());
    }

    private static class Plain extends StructureFeature1171<NoneFeatureConfiguration> {
        private Plain() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public StructureStartFactory1171<NoneFeatureConfiguration> getStartFactory() {
            return null;
        }
    }

    /** A 1.14/1.15 structure: it draws its own chunks and has no grid in any settings. */
    private static final class EveryChunk extends Plain {
        @Override
        public boolean isFeatureChunk(ChunkGenerator generator, java.util.Random random, int chunkX, int chunkZ) {
            return true;
        }
    }

    private static final String FILE = "{\"stronghold\": {\"distance\": 10, \"spread\": 2, \"count\": 7}, \"structures\": {"
            + "\"dimensionlist:tower\": {\"spacing\": 4, \"separation\": 2, \"salt\": 20011},"
            + "\"minecraft:village\": {\"spacing\": 32, \"separation\": 8, \"salt\": 10387312},"
            + "\"dimensionlist:unknown\": {\"spacing\": 4, \"separation\": 2, \"salt\": 1}}}";

    private static NoiseBasedChunkGenerator generator(NoiseGeneratorSettings noise) throws Exception {
        var generator = Allocated.of(NoiseBasedChunkGenerator.class);
        Allocated.set(generator, NoiseBasedChunkGenerator.class, "settings", Holder.direct(noise));
        return generator;
    }

    /** A dimension {@code dimensionlist:deep/land} with these settings, and the file the loader wrote beside it (null: none). */
    private static NoiseBasedChunkGenerator dimension(String file) throws Exception {
        var noise = NoiseGeneratorSettings.dummy();
        var generator = generator(noise);
        var key = ResourceKey.create(Registries.LEVEL_STEM, ResourceLocation.parse("dimensionlist:deep/land"));
        var elsewhere = ResourceKey.create(Registries.LEVEL_STEM, ResourceLocation.parse("dimensionlist:elsewhere"));
        ResourceProvider files = id -> file != null && id.toString().equals("dimensionlist:legacyconnector/structure_settings_1165/deep/land.json")
                ? Optional.of(new Resource(null, () -> new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)))) : Optional.empty();
        DimensionStructures1165.of(noise, List.of(Map.entry(elsewhere, new LevelStem(null, generator(NoiseGeneratorSettings.dummy()))),
                Map.entry(key, new LevelStem(null, generator))), files);
        return generator;
    }

    @Test
    void theFilesListIsTheGeneratorsSettings() throws Exception {
        var generator = dimension(FILE);
        StructureSettings1171 settings = Structures1171.settings(generator);
        assertEquals(java.util.Set.of(tower, StructureFeature1171.VILLAGE), settings.structureConfig().keySet(), "a structure nobody registered is left out");
        var grid = settings.getConfig(tower);
        assertEquals("4 2 20011", grid.spacing() + " " + grid.separation() + " " + grid.salt());
        assertNull(settings.getConfig(StructureFeature1171.SWAMP_HUT), "not in the file");
        assertEquals(7, settings.stronghold().count());
        assertSame(settings, Structures1171.settings(generator), "one object, which mods write to");
    }

    @Test
    void aStructureStartsOnceAModPutsItIntoTheList() throws Exception {
        var generator = dimension(FILE);
        assertTrue(Structures1171.places(generator, tower), "nobody has asked for the settings yet");
        assertFalse(Structures1171.places(generator, other));
        StructureSettings1171 settings = Structures1171.settings(generator);
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> more = new HashMap<>(settings.structureConfig());
        more.put(other, new StructureFeatureConfiguration1171(9, 3, 5));
        settings.structureConfig = more;
        assertTrue(Structures1171.places(generator, other));
    }

    /** 1.16.5 asked {@code getConfig}, which a mod's mixin may answer for a structure no list names. */
    @Test
    void aModsAnswerToGetConfigPlacesAStructure() throws Exception {
        var generator = dimension(FILE);
        var grid = new StructureFeatureConfiguration1171(9, 3, 5);
        Structures1171.setSettings(generator, new StructureSettings1171(Optional.empty(), Structures1171.settings(generator).structureConfig()) {
            @Override
            public StructureFeatureConfiguration1171 getConfig(StructureFeature1171<?> feature) {
                return feature == other ? grid : feature == tower ? null : super.getConfig(feature);
            }
        });
        assertTrue(Structures1171.places(generator, other), "answered, though the list does not name it");
        assertFalse(Structures1171.places(generator, tower), "listed, but the mod answers no grid");
        assertTrue(Structures1171.places(generator, StructureFeature1171.VILLAGE));
    }

    /** Kept out by every list a mod had asked for before, too: no list ever names it. */
    @Test
    void aStructureThatAsksEveryChunkNeedsNoGrid() throws Exception {
        assertTrue(Structures1171.places(dimension(FILE), new EveryChunk()));
        var plain = dimension(null);
        Structures1171.settings(plain);
        assertTrue(Structures1171.places(plain, new EveryChunk()));
    }

    @Test
    void aDimensionWithoutAFileKeepsTheSharedList() throws Exception {
        var generator = dimension(null);
        assertTrue(Structures1171.places(generator, other));
        assertNotNull(Structures1171.settings(generator).getConfig(StructureFeature1171.SWAMP_HUT));
        assertNull(DimensionStructures1165.settings(new com.google.gson.JsonObject()).stronghold());
    }
}
