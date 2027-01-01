package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider;
import legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The biomes of a 1.12.2 provider whose layer goes on drawing from one random do not depend on what was asked before. */
class BiomeOrder1122Test {
    private static final class DrawingLayer extends GenLayer {
        private final Random random = new Random(5L);

        DrawingLayer() {
            super(5L);
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) out[i] = Biome.getIdForBiome(random.nextInt(9) == 0 ? Biomes.DESERT : Biomes.PLAINS);
            return out;
        }
    }

    private static final class Provider extends BiomeProvider {
        private final GenLayer layer = new DrawingLayer();

        @Override
        public Biome[] getBiomes(Biome[] list, int x, int z, int w, int h, boolean cache) {
            int[] ids = layer.getInts(x, z, w, h);
            if (list == null) list = new Biome[w * h];
            for (int i = 0; i < ids.length; i++) list[i] = Biome.getBiomeForId(ids[i]);
            return list;
        }
    }

    private static List<Biome> biomes(boolean backwards) {
        var provider = new Provider();
        Biome[] out = new Biome[400];
        for (int k = 0; k < out.length; k++) {
            int i = backwards ? out.length - 1 - k : k;
            out[i] = provider.getBiome(new BlockPos(i * 7, 0, i * -11));
        }
        return new ArrayList<>(java.util.Arrays.asList(out));
    }

    @Test
    void theOrderOfTheQuestionsDoesNotMatter() throws Exception {
        GameForTests.boot();
        assertEquals(biomes(false), biomes(true));
    }
}
