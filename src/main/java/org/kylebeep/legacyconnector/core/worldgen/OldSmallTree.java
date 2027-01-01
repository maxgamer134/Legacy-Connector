package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Random;

/**
 * The small oak (jungle tree with its vines and cocoa) and the birch of 1.7.10 and 1.12.2, block for block and random number for random number, for a mod that
 * calls the game's old generator itself. Read from the bytecode of {@code WorldGenTrees}, {@code WorldGenForest} and {@code WorldGenBirchTree}: the bodies are the
 * same in both versions; what differs is asked of the {@link Site}. The modern tree is another tree: other random numbers, and less room around its crown.
 */
public final class OldSmallTree {
    private OldSmallTree() {}

    /** The world as the old generator saw it; every question and every block goes through the generator's own methods, which mods override. */
    public interface Site {
        /** {@code isReplaceable}. */
        boolean room(int x, int y, int z);

        /** Whether the block holds a tree ({@code canSustainPlant}). */
        boolean soil(int x, int y, int z);

        /** {@code onPlantGrow} of the block under the tree. */
        void grew(int x, int y, int z);

        boolean takesLeaves(int x, int y, int z);

        boolean takesWood(int x, int y, int z);

        void leaves(int x, int y, int z);

        void wood(int x, int y, int z);
    }

    /** What only the jungle tree asks. Vines and cocoa are given by their metadata, which is the same in both versions. */
    public interface Vines {
        boolean isAir(int x, int y, int z);

        boolean isLeaves(int x, int y, int z);

        void vine(int x, int y, int z, int meta);

        void cocoa(int x, int y, int z, int meta);

        /** The order in which the four sides get cocoa, each as its metadata (0 south, 1 west, 2 north, 3 east). */
        int[] cocoaSides();
    }

    /** To the west, east, north and south of a trunk, and the vine's metadata there. */
    private static final int[] DX = {-1, 1, 0, 0}, DZ = {0, 0, -1, 1}, VINE = {8, 2, 1, 4};

    /** @param height the trunk's, already drawn; @param top the height of the world; @param vines null for a tree without */
    public static boolean generate(Site site, Vines vines, Random random, int x, int y, int z, int height, int top) {
        if (y < 1 || y + height + 1 > top) return false;
        for (int j = y; j <= y + 1 + height; j++) {
            int r = j == y ? 0 : 1;
            if (j >= y + 1 + height - 2) r = 2;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (j >= top || !site.room(i, j, k)) return false;
                }
            }
        }
        if (!site.soil(x, y - 1, z) || y >= top - height - 1) return false;
        site.grew(x, y - 1, z);
        for (int j = y - 3 + height; j <= y + height; j++) {
            int up = j - (y + height), r = 1 - up / 2;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (Math.abs(i - x) == r && Math.abs(k - z) == r && (random.nextInt(2) == 0 || up == 0)) continue;
                    if (site.takesLeaves(i, j, k)) site.leaves(i, j, k);
                }
            }
        }
        for (int j = 0; j < height; j++) {
            if (!site.takesWood(x, y + j, z)) continue;
            site.wood(x, y + j, z);
            if (vines == null || j == 0) continue;
            for (int s = 0; s < 4; s++) {
                if (random.nextInt(3) > 0 && vines.isAir(x + DX[s], y + j, z + DZ[s])) vines.vine(x + DX[s], y + j, z + DZ[s], VINE[s]);
            }
        }
        if (vines != null) {
            hang(vines, random, x, y, z, height);
            cocoa(vines, random, x, y, z, height);
        }
        return true;
    }

    /** Vines from the leaves of the crown, up to five blocks long. */
    static void hang(Vines vines, Random random, int x, int y, int z, int height) {
        for (int j = y - 3 + height; j <= y + height; j++) {
            int r = 2 - (j - (y + height)) / 2;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (!vines.isLeaves(i, j, k)) continue;
                    for (int s = 0; s < 4; s++) {
                        int vx = i + DX[s], vz = k + DZ[s];
                        if (random.nextInt(4) != 0 || !vines.isAir(vx, j, vz)) continue;
                        vines.vine(vx, j, vz, VINE[s]);
                        for (int down = 1; down <= 4 && vines.isAir(vx, j - down, vz); down++) vines.vine(vx, j - down, vz, VINE[s]);
                    }
                }
            }
        }
    }

    private static void cocoa(Vines vines, Random random, int x, int y, int z, int height) {
        if (random.nextInt(5) != 0 || height <= 5) return;
        for (int j = 0; j < 2; j++) {
            for (int side : vines.cocoaSides()) {
                if (random.nextInt(4 - j) != 0) continue;
                int age = random.nextInt(3);
                // the pod hangs on the side of the trunk opposite to the way it faces
                int cx = side == 1 ? 1 : side == 3 ? -1 : 0, cz = side == 0 ? -1 : side == 2 ? 1 : 0;
                vines.cocoa(x + cx, y + height - 5 + j, z + cz, age << 2 | side);
            }
        }
    }
}
