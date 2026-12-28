package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PresetFlatWorldScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/**
 * Forward stage A1, client: 1.16's world creation calls. 1.16 read a flat world's preset string with the biome registry alone (1.19: also the block,
 * structure set and placed feature lookups) and created a world from finished world settings (1.19: options plus the dimensions, made against the
 * new world's registries).
 */
public final class WorldCreation1165 {
    private WorldCreation1165() {
    }

    private static HolderLookup.Provider registries() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) return mc.level.registryAccess();
        if (mc.getSingleplayerServer() != null) return mc.getSingleplayerServer().registryAccess();
        return net.minecraft.data.registries.VanillaRegistries.createLookup();
    }

    /** 1.16's {@code PresetFlatWorldScreen.fromString(biomes, preset, fallback)}. */
    public static FlatLevelGeneratorSettings fromString(Registry<Biome> biomes, String preset, FlatLevelGeneratorSettings fallback) {
        HolderLookup.Provider registries = registries();
        return PresetFlatWorldScreen.fromString(BuiltInRegistries.BLOCK, biomes, registries.lookupOrThrow(Registries.STRUCTURE_SET),
                registries.lookupOrThrow(Registries.PLACED_FEATURE), preset, fallback);
    }

    /** 1.16's {@code minecraft.createLevel(name, levelSettings, registries, worldSettings)}: a new world with those options and dimensions, opened. */
    public static void createLevel(Minecraft minecraft, String name, LevelSettings settings, RegistryAccess registries, WorldGenSettings worldSettings) {
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, worldSettings.options(), r -> worldSettings.dimensions(), minecraft.screen);
    }
}
