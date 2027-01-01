package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenLakes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** WorldGenLakes of 1.12.2: dirt that a lake lays open grows what the biome has on top, mycelium or grass. */
class MushroomLakes1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static long[] grown(IBlockState top) {
        var region = OldGenerators.region();
        World world = WorldBridge1122.wrap(region);
        Biome biome = world.getBiome(new BlockPos(8, 64, 8));
        IBlockState before = biome.topBlock;
        biome.topBlock = top;
        try {
            var lakes = new WorldGenLakes(Blocks.WATER);
            for (int seed = 0; seed < 200; seed++) lakes.generate(world, new Random(seed), new BlockPos(8, 70, 8));
        } finally {
            biome.topBlock = before;
        }
        var land = OldGenerators.land();
        var grown = new long[2];
        for (var e : region.blocks.entrySet()) {
            if (land.get(e.getKey()) == null || !land.get(e.getKey()).is(net.minecraft.world.level.block.Blocks.DIRT)) continue;
            if (e.getValue().is(net.minecraft.world.level.block.Blocks.MYCELIUM)) grown[0]++;
            if (e.getValue().is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) grown[1]++;
        }
        return grown;
    }

    @Test
    void openedDirtGrowsWhatTheBiomeHas() {
        long[] plain = grown(Blocks.GRASS.getDefaultState()), mushrooms = grown(Blocks.MYCELIUM.getDefaultState());
        assertTrue(plain[1] > 0, "a lake laid no dirt open");
        assertEquals(0, plain[0]);
        assertEquals(0, mushrooms[1]);
        assertEquals(plain[1], mushrooms[0]);
    }
}
