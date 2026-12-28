package org.kylebeep.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.18.2's {@code SurfaceSystem.getOrCreateNoise}/{@code getOrCreateRandomFactory} give what the world's {@code RandomState} gives since 1.19. */
class SurfaceNoise1182Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void surfaceNoiseIsTheRandomStatesNoise() {
        RandomState state = RandomState.create(VanillaRegistries.createLookup().asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, 20241022L);
        NormalNoise bridged = NoiseChunks1182.getOrCreateNoise(state.surfaceSystem(), Noises.SURFACE);
        NormalNoise own = state.getOrCreateNoise(Noises.SURFACE);
        for (int i = 0; i < 16; i++) {
            double x = i * 37.5, z = i * -11.25;
            assertEquals(own.getValue(x, 0, z), bridged.getValue(x, 0, z), 0.0, "surface noise at " + x + "," + z);
        }
        assertSame(bridged, NoiseChunks1182.getOrCreateNoise(state.surfaceSystem(), Noises.SURFACE), "cached per surface system");
    }

    @Test
    void randomFactorIsTheRandomStatesFactory() {
        RandomState state = RandomState.create(VanillaRegistries.createLookup().asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, 7L);
        Identifier id = Identifier.fromNamespaceAndPath("blue_skies", "test");
        PositionalRandomFactory bridged = NoiseChunks1182.getOrCreateRandomFactory(state.surfaceSystem(), id);
        PositionalRandomFactory own = state.getOrCreateRandomFactory(id);
        assertEquals(own.at(3, 64, -9).nextLong(), bridged.at(3, 64, -9).nextLong());
    }
}
