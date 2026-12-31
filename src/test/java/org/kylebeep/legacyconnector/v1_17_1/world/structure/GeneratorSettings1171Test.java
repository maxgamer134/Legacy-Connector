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
