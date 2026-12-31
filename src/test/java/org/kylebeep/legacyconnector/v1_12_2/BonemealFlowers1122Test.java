package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's {@code BlockGrass.grow} plants the flowers of the biome. */
class BonemealFlowers1122Test {
    static final class Meadow extends Biome {
        Meadow() {
            super(new BiomeProperties("meadow"));
        }

        @Override
        public void addDefaultFlowers() {
            addFlower(Blocks.WOOL.getDefaultState(), 1);
        }
    }

    static final class InMeadow extends World {
        final Biome biome = new Meadow();

        InMeadow(net.minecraft.server.level.ServerLevel level) {
            super(level);
        }

        @Override
        public Biome getBiome(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return biome;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void grassGrowsTheFlowersOfTheBiome() throws Exception {
        var level = BlocksLevel.of(Map.of()).writable().withServer();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) level.put(new BlockPos(x, 63, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        var world = new InMeadow(level);
        Blocks.GRASS.grow(world, new Random(4), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 63, 8), Blocks.GRASS.getDefaultState());
        int wool = 0, flowers = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                var state = level.getBlockState(new BlockPos(x, 64, z));
                if (state.is(net.minecraft.world.level.block.Blocks.WHITE_WOOL)) wool++;
                if (state.is(net.minecraft.world.level.block.Blocks.DANDELION) || state.is(net.minecraft.world.level.block.Blocks.POPPY)) flowers++;
            }
        }
        assertTrue(wool > 0, "the biome's own flower");
        assertTrue(flowers == 0, "none the biome does not have");
    }
}
