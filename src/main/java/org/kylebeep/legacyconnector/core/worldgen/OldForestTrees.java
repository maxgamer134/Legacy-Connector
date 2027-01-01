package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Random;

/**
 * The pine, the spruce and the swamp oak of 1.7.10 and 1.12.2, block for block and random number for random number, for a mod that calls the game's old generator
 * itself. Read from the bytecode of {@code WorldGenTaiga1}, {@code WorldGenTaiga2} and {@code WorldGenSwamp}: the bodies are the same in both versions.
 * What these trees grow through as well as where their trunk goes is air and leaves ({@link OldSmallTree.Site#takesWood}); only the pine asks {@code isReplaceable}.
 */
public final class OldForestTrees {
    private OldForestTrees() {}

    /** Water, as the swamp oak asks for it. */
    public interface Water {
        /** Of the material water: the tree sinks through it to the bed. */
        boolean deep(int x, int y, int z);

        /** The game's own water, still or flowing: the crown has no room in it, the foot of the trunk has. */
        boolean water(int x, int y, int z);
    }

    /** {@code WorldGenTaiga1}: a long bare trunk with a small crown. */
    public static boolean pine(OldSmallTree.Site site, Random random, int x, int y, int z) {
        int height = random.nextInt(5) + 7;
        int bare = height - random.nextInt(2) - 3;
        int widest = 1 + random.nextInt(height - bare + 1);
        if (y < 1 || y + height + 1 > 256) return false;
        for (int j = y; j <= y + 1 + height; j++) {
            int r = j - y < bare ? 0 : widest;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (j >= 256 || !site.room(i, j, k)) return false;
                }
            }
        }
        if (!site.soil(x, y - 1, z) || y >= 256 - height - 1) return false;
        site.grew(x, y - 1, z);
        int r = 0;
        for (int j = y + height; j >= y + bare; j--) {
            layer(site, x, j, z, r);
            if (r >= 1 && j == y + bare + 1) r--;
            else if (r < widest) r++;
        }
        trunk(site, x, y, z, height - 1);
        return true;
    }

    /** {@code WorldGenTaiga2}: cones of leaves almost down to the ground. @param top the height of the world */
    public static boolean spruce(OldSmallTree.Site site, Random random, int x, int y, int z, int top) {
        int height = random.nextInt(4) + 6;
        int bare = 1 + random.nextInt(2);
        int widest = 2 + random.nextInt(2);
        if (y < 1 || y + height + 1 > top) return false;
        for (int j = y; j <= y + 1 + height; j++) {
            int r = j - y < bare ? 0 : widest;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (j >= top || !site.takesWood(i, j, k)) return false;
                }
            }
        }
        if (!site.soil(x, y - 1, z) || y >= top - height - 1) return false;
        site.grew(x, y - 1, z);
        int r = random.nextInt(2), limit = 1, next = 0;
        for (int j = y + height; j >= y + bare; j--) {
            layer(site, x, j, z, r);
            if (r < limit) {
                r++;
                continue;
            }
            r = next;
            next = 1;
            limit = Math.min(limit + 1, widest);
        }
        trunk(site, x, y, z, height - random.nextInt(3));
        return true;
    }

    /** {@code WorldGenSwamp}: an oak with a wide crown hung with vines, which may stand in water one block deep. @param top the height of the world */
    public static boolean swampOak(OldSmallTree.Site site, OldSmallTree.Vines vines, Water water, Random random, int x, int y, int z, int top) {
        int height = random.nextInt(4) + 5;
        while (y > 1 && water.deep(x, y - 1, z)) y--;
        if (y < 1 || y + height + 1 > 256) return false;
        for (int j = y; j <= y + 1 + height; j++) {
            int r = j == y ? 0 : 1;
            if (j >= y + 1 + height - 2) r = 3;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (j >= 256 || !site.takesWood(i, j, k) && !(j == y && water.water(i, j, k))) return false;
                }
            }
        }
        if (!site.soil(x, y - 1, z) || y >= top - height - 1) return false;
        site.grew(x, y - 1, z);
        for (int j = y - 3 + height; j <= y + height; j++) {
            int up = j - (y + height), r = 2 - up / 2;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (Math.abs(i - x) == r && Math.abs(k - z) == r && (random.nextInt(2) == 0 || up == 0)) continue;
                    if (site.takesLeaves(i, j, k)) site.leaves(i, j, k);
                }
            }
        }
        for (int j = 0; j < height; j++) {
            if (site.takesWood(x, y + j, z) || water.water(x, y + j, z)) site.wood(x, y + j, z);
        }
        OldSmallTree.hang(vines, random, x, y, z, height);
        return true;
    }

    /** A round of leaves without its corners. */
    private static void layer(OldSmallTree.Site site, int x, int y, int z, int r) {
        for (int i = x - r; i <= x + r; i++) {
            for (int k = z - r; k <= z + r; k++) {
                if (r > 0 && Math.abs(i - x) == r && Math.abs(k - z) == r) continue;
                if (site.takesLeaves(i, y, k)) site.leaves(i, y, k);
            }
        }
    }

    private static void trunk(OldSmallTree.Site site, int x, int y, int z, int height) {
        for (int j = 0; j < height; j++) if (site.takesWood(x, y + j, z)) site.wood(x, y + j, z);
    }
}
