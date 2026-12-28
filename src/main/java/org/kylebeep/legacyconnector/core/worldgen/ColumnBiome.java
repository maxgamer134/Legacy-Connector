package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.world.level.Level;

/**
 * Up to 1.12 a column of blocks had one biome, and mods asked for it at any height, most of them at y 0. The game has caves with a biome of their own now
 * (lush caves lie under most dark forests): asked at that height it named one of those, which the old game does not know, and the mod read "plains" in a forest.
 */
public final class ColumnBiome {
    private ColumnBiome() {}

    /**
     * The height at which a generator names the biome a column has at its surface: the top of the world, where no cave biome reaches; the climate that tells
     * the surface biomes apart is the same at every height. A dimension with a ceiling keeps the height asked for.
     */
    public static int height(Level level, int asked) {
        return level.dimensionType().hasCeiling() ? asked : (level.getMaxY() + 1) - 1;
    }
}
