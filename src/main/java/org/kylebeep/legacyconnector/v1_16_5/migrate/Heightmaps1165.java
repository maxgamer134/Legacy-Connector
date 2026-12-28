package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.levelgen.Heightmap;

/**
 * {@code Heightmap.getFirstAvailable(x, z)} in a 1.16 mod. 1.16's worlds started at y 0, and a column with nothing in it (a heightmap not computed
 * there yet, or an empty column) read 0; mods test for 0 to mean "not computed" (Pixelmon 9's spawning heightmap caches one per chunk and computes a
 * column when it reads 0). 1.17 stores heights above the minimum height, so such a column reads the minimum (-64 in the overworld) and those mods
 * never computed one. A column at the minimum height reads 0 again; every other height is as 1.21.1 answers it (below 0 where the world goes deeper).
 */
public final class Heightmaps1165 {
    private Heightmaps1165() {
    }

    public static int getFirstAvailable(Heightmap heightmap, int x, int z) {
        int y = heightmap.getFirstAvailable(x, z);
        var chunk = ((org.kylebeep.legacyconnector.mixin.HeightmapChunkAccess) heightmap).legacyconnector$chunk();
        return legacyHeight(y, chunk == null ? 0 : chunk.getMinY());
    }

    /** A height as 1.16 read it: the floor of the world (an empty column) is 0. */
    static int legacyHeight(int y, int minY) {
        return y == minY ? 0 : y;
    }
}
