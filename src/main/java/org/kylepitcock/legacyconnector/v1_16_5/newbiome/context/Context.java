package org.kylepitcock.legacyconnector.v1_16_5.newbiome.context;

import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

/** 1.16's {@code Context} (MCP {@code INoiseRandom}): the random source of a layer pixel. */
public interface Context {
    int nextRandom(int bound);

    ImprovedNoise getBiomeNoise();
}
