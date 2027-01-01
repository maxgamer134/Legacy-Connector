package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A generator's own structure settings, as 1.16 mods gave each dimension's generator a copy at world load ({@code @Accessor @Mutable setSettings}):
 * the generator answers its own copy, other generators keep the shared one, and a 1.16/1.17 structure starts only where the generator's settings list it.
 */
class GeneratorSettings1171Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A generator object for its identity only (the settings are kept by generator). */
    private static ChunkGenerator generator() throws Exception {
        var unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (ChunkGenerator) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(FlatLevelSource.class);
    }

    @Test
    void aGeneratorKeepsTheSettingsAModGaveIt() throws Exception {
        ChunkGenerator nether = generator(), overworld = generator();
        StructureSettings1171 shared = Structures1171.settings(overworld);
        StructureSettings1171 own = new StructureSettings1171(Optional.empty(), new HashMap<>(shared.structureConfig()));
        Structures1171.setSettings(nether, own);
        assertSame(own, Structures1171.settings(nether));
        assertSame(shared, Structures1171.settings(overworld));
        assertNotSame(own, Structures1171.settings(overworld));
        assertSame(shared, Structures1171.settings((net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings) null), "a superflat preset's settings");
        Structures1171.setSettings(nether, null);
        assertSame(shared, Structures1171.settings(nether));
    }

    private static ChunkGenerator noise(net.minecraft.world.level.levelgen.NoiseGeneratorSettings settings) throws Exception {
        var generator = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class);
        org.kylebeep.legacyconnector.Allocated.set(generator, net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class, "settings", net.minecraft.core.Holder.direct(settings));
        return generator;
    }

    /** The world load handler of most 1.16.5 structure mods: {@code generator.getSettings().structureConfig = map without the structure}, in one dimension. */
    @Test
    void aMapWrittenIntoOneDimensionsSettingsIsNotEveryDimensions() throws Exception {
        var ground = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.dummy();
        var hell = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.dummy();
        ChunkGenerator overworld = noise(ground), sameNoise = noise(ground), nether = noise(hell);
        assertTrue(Structures1171.places(nether, StructureFeature1171.VILLAGE), "nobody asked for its settings");
        StructureSettings1171 settings = Structures1171.settings(nether);
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> without = new HashMap<>(settings.structureConfig());
        assertTrue(without.containsKey(StructureFeature1171.VILLAGE));
        without.remove(StructureFeature1171.VILLAGE);
        settings.structureConfig = without;
        assertFalse(Structures1171.places(nether, StructureFeature1171.VILLAGE));
        assertTrue(Structures1171.places(overworld, StructureFeature1171.VILLAGE));
        assertTrue(Structures1171.settings(overworld).structureConfig().containsKey(StructureFeature1171.VILLAGE));
        assertTrue(Structures1171.settings((ChunkGenerator) null).structureConfig().containsKey(StructureFeature1171.VILLAGE), "the shared settings");
        // 1.16.5's generators of one noise settings object had its one structure settings object
        assertSame(Structures1171.settings(overworld), Structures1171.settings(sameNoise));
        assertSame(settings, Structures1171.settings(nether));
    }

    /** Settings whose {@code getConfig} a mod's mixin answers, for one feature. */
    private static final class Answering extends StructureSettings1171 {
        private Answering() {
            super(true);
        }

        @Override
        public StructureFeatureConfiguration1171 getConfig(StructureFeature1171<?> feature) {
            return feature == StructureFeature1171.VILLAGE ? new StructureFeatureConfiguration1171(45, 20, 10387312) : super.getConfig(feature);
        }
    }

    @Test
    void theGridsModsCodeGaveVanillaFeaturesAreRead() throws Exception {
        var field = Structures1171.class.getDeclaredField("shared");
        field.setAccessible(true);
        Object before = field.get(null);
        try {
            StructureSettings1171 plain = new StructureSettings1171(true);
            field.set(null, plain);
            assertTrue(Structures1171.vanillaGrids().isEmpty(), "1.16's own numbers");
            // written at common setup: another map, its grid's numbers read through its methods (they ask a config)
            Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> map = new HashMap<>(plain.structureConfig());
            map.put(StructureFeature1171.VILLAGE, new StructureFeatureConfiguration1171(32, 8, 10387312) {
                @Override
                public int spacing() {
                    return 26;
                }
            });
            Structures1171.settings(Structures1171.bootstrapSettings()).structureConfig = map;
            var written = Structures1171.vanillaGrids();
            assertTrue(written.keySet().equals(java.util.Set.of("minecraft:village")), written.toString());
            assertTrue(written.get("minecraft:village").grid().spacing() == 26 && !written.get("minecraft:village").everywhere());
            field.set(null, new Answering());
            var answered = Structures1171.vanillaGrids().get("minecraft:village");
            assertTrue(answered.grid().separation() == 20 && answered.everywhere());
        } finally {
            field.set(null, before);
        }
        assertTrue(Structures1171.hostsStructureSettings("a=1.12.2,b=1.17.1"));
        assertFalse(Structures1171.hostsStructureSettings("a=1.20.1,b=1.15.2"));
    }

    @Test
    void aStructureStartsOnlyWhereTheGeneratorsOwnSettingsListIt() throws Exception {
        ChunkGenerator dimension = generator(), other = generator();
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> grids = new HashMap<>(StructureSettings1171.DEFAULTS);
        grids.remove(StructureFeature1171.MINESHAFT);
        Structures1171.setSettings(dimension, new StructureSettings1171(Optional.empty(), grids));
        assertFalse(Structures1171.places(dimension, StructureFeature1171.MINESHAFT), "taken out of this dimension");
        assertTrue(Structures1171.places(dimension, StructureFeature1171.VILLAGE));
        assertTrue(Structures1171.places(other, StructureFeature1171.MINESHAFT), "a generator without its own settings places every structure");
        assertTrue(Structures1171.places(null, StructureFeature1171.MINESHAFT));
        Structures1171.setSettings(dimension, null);
    }
}
