package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.data.worldgen.BiomeDefaultFeatures;
import net.minecraft.world.level.biome.MobSpawnSettings;

/** Members of 1.16's {@code VanillaBiomes} (MCP {@code BiomeMaker}) that 1.18's {@code OverworldBiomes} dropped; mods called them for their own biomes. */
public final class VanillaBiomes1165 {
    private VanillaBiomes1165() {}

    /** 1.16 {@code VanillaBiomes.defaultSpawns()}: farm animals and the common monsters, as 1.16 built it. */
    public static MobSpawnSettings.Builder defaultSpawns() {
        MobSpawnSettings.Builder builder = new MobSpawnSettings.Builder();
        BiomeDefaultFeatures.farmAnimals(builder);
        BiomeDefaultFeatures.commonSpawns(builder);
        return builder;
    }
}
