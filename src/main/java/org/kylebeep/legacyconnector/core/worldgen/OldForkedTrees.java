package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Random;

/**
 * The acacia and the dark oak of 1.7.10 and 1.12.2, block for block and random number for random number, for a mod that calls the game's old generator itself.
 * Read from the bytecode of {@code WorldGenSavannaTree} and {@code WorldGenCanopyTree}; where the two versions differ, the caller says which one it is.
 */
public final class OldForkedTrees {
    private OldForkedTrees() {}

    /** The world as the old generator saw it; every question and every block goes through the generator's own methods, which mods override. */
    public interface Site {
        /** {@code isReplaceable}. */
        boolean room(int x, int y, int z);

        /** Whether the block holds a tree ({@code canSustainPlant}). */
        boolean soil(int x, int y, int z);

        /** {@code onPlantGrow} of a block under the tree; its source is the block one up, at the trunk's x and z. */
        void grew(int x, int y, int z, int trunkX, int trunkZ);

        /** The block's own {@code isAir}. */
        boolean air(int x, int y, int z);

        /** The block's {@code isAir} or {@code isLeaves}. */
        boolean airOrLeaves(int x, int y, int z);

        void log(int x, int y, int z);

        void leaves(int x, int y, int z);
    }

    /** The four directions as {x, z}, in the order each version draws one of them: 1.7.10's {@code Direction}, 1.12.2's horizontal {@code EnumFacing}s. */
    private static final int[][] SIDES_1710 = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}}, SIDES_1122 = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /**
     * {@code WorldGenSavannaTree}: a trunk that bends away, with a second branch.
     *
     * @param modern 1.12.2 (its directions, and each crown's wide layer before the small one)
     * @param bottom and @param top the heights of the world the room has to be within (0 and 256 in the old worlds)
     * @param limit the height the soil test compares with: the top in 1.7.10, {@code world.getHeight()} in 1.12.2
     */
    public static boolean acacia(Site site, Random random, int x, int y, int z, boolean modern, int bottom, int top, int limit) {
        int height = random.nextInt(3) + random.nextInt(3) + 5;
        if (y < bottom + 1 || y + height + 1 > top || !room(site, x, y, z, height, bottom, top)) return false;
        if (!site.soil(x, y - 1, z) || y >= limit - height - 1) return false;
        site.grew(x, y - 1, z, x, z);
        int[][] sides = modern ? SIDES_1122 : SIDES_1710;
        int lean = random.nextInt(4);
        int bend = height - random.nextInt(4) - 1, steps = 3 - random.nextInt(3);
        int bx = x, bz = z, end = 0;
        for (int i = 0; i < height; i++) {
            if (i >= bend && steps > 0) {
                bx += sides[lean][0];
                bz += sides[lean][1];
                steps--;
            }
            if (site.airOrLeaves(bx, y + i, bz)) {
                site.log(bx, y + i, bz);
                end = y + i;
            }
        }
        if (modern) round(site, bx, end, bz, 3);
        star(site, bx, end + 1, bz);
        if (!modern) round(site, bx, end, bz, 3);
        int other = random.nextInt(4);
        if (other == lean) return true;
        int from = bend - random.nextInt(2) - 1, length = 1 + random.nextInt(3);
        bx = x;
        bz = z;
        boolean grown = false; // the original asks for a height above 0, and a world goes below that now
        for (int i = from; i < height && length > 0; i++, length--) {
            if (i < 1) continue;
            bx += sides[other][0];
            bz += sides[other][1];
            if (site.airOrLeaves(bx, y + i, bz)) {
                site.log(bx, y + i, bz);
                end = y + i;
                grown = true;
            }
        }
        if (!grown) return true;
        if (modern) round(site, bx, end, bz, 2);
        square(site, bx, end + 1, bz);
        if (!modern) round(site, bx, end, bz, 2);
        return true;
    }

    /**
     * {@code WorldGenCanopyTree}: a leaning trunk two by two, a broad crown and short branches hanging under it.
     *
     * @param modern 1.12.2 (it also asks the soil before the room, stops one block lower and tells the four soil blocks in another order)
     */
    public static boolean darkOak(Site site, Random random, int x, int y, int z, boolean modern, int bottom, int top, int limit) {
        int height = random.nextInt(3) + random.nextInt(2) + 6;
        if (y < bottom + 1 || y + height + 1 > (modern ? top - 1 : top)) return false;
        if (!modern && !room(site, x, y, z, height, bottom, top)) return false;
        if (!site.soil(x, y - 1, z) || y >= limit - height - 1) return false;
        if (modern && !room(site, x, y, z, height, bottom, top)) return false;
        int[][] soil = modern ? new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}} : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int[] at : soil) site.grew(x + at[0], y - 1, z + at[1], x, z);
        int[] side = (modern ? SIDES_1122 : SIDES_1710)[random.nextInt(4)];
        int bend = height - random.nextInt(4), steps = 2 - random.nextInt(3);
        int bx = x, bz = z;
        // 1.7.10 puts the crown on the highest piece of trunk it could place, 1.12.2 where the trunk should end
        int end = modern ? y + height - 1 : 0;
        for (int i = 0; i < height; i++) {
            if (i >= bend && steps > 0) {
                bx += side[0];
                bz += side[1];
                steps--;
            }
            if (!site.airOrLeaves(bx, y + i, bz)) continue;
            site.log(bx, y + i, bz);
            site.log(bx + 1, y + i, bz);
            site.log(bx, y + i, bz + 1);
            site.log(bx + 1, y + i, bz + 1);
            if (!modern) end = y + i;
        }
        for (int i = -2; i <= 0; i++) {
            for (int k = -2; k <= 0; k++) {
                mirrored(site, bx, end - 1, bz, i, k);
                if ((i > -2 || k > -1) && (i != -1 || k != -2)) mirrored(site, bx, end + 1, bz, i, k);
            }
        }
        if (random.nextBoolean()) {
            leaf(site, bx, end + 2, bz);
            leaf(site, bx + 1, end + 2, bz);
            leaf(site, bx + 1, end + 2, bz + 1);
            leaf(site, bx, end + 2, bz + 1);
        }
        for (int i = -3; i <= 4; i++) {
            for (int k = -3; k <= 4; k++) {
                if ((i == -3 || i == 4) && (k == -3 || k == 4)) continue;
                if (Math.abs(i) < 3 || Math.abs(k) < 3) leaf(site, bx + i, end, bz + k);
            }
        }
        for (int i = -1; i <= 2; i++) {
            for (int k = -1; k <= 2; k++) {
                if (i >= 0 && i <= 1 && k >= 0 && k <= 1 || random.nextInt(3) > 0) continue;
                int length = random.nextInt(3) + 2;
                // the hanging logs stand beside the foot of the trunk, not under the end of a bent one
                for (int down = 0; down < length; down++) site.log(x + i, end - down - 1, z + k);
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) leaf(site, bx + i + a, end, bz + k + b);
                }
                for (int a = -2; a <= 2; a++) {
                    for (int b = -2; b <= 2; b++) {
                        if (Math.abs(a) != 2 || Math.abs(b) != 2) leaf(site, bx + i + a, end - 1, bz + k + b);
                    }
                }
            }
        }
        return true;
    }

    /** Free around the trunk: one block at the foot's level alone, one around it above, two around the top. */
    private static boolean room(Site site, int x, int y, int z, int height, int bottom, int top) {
        for (int j = y; j <= y + 1 + height; j++) {
            int r = j == y ? 0 : j >= y + height - 1 ? 2 : 1;
            for (int i = x - r; i <= x + r; i++) {
                for (int k = z - r; k <= z + r; k++) {
                    if (j < bottom || j >= top || !site.room(i, j, k)) return false;
                }
            }
        }
        return true;
    }

    /** An acacia's flat layer without its corners. */
    private static void round(Site site, int x, int y, int z, int r) {
        for (int i = -r; i <= r; i++) {
            for (int k = -r; k <= r; k++) {
                if (Math.abs(i) != r || Math.abs(k) != r) foliage(site, x + i, y, z + k);
            }
        }
    }

    private static void square(Site site, int x, int y, int z) {
        for (int i = -1; i <= 1; i++) {
            for (int k = -1; k <= 1; k++) foliage(site, x + i, y, z + k);
        }
    }

    /** The small layer on the main trunk, with one block more to each side. */
    private static void star(Site site, int x, int y, int z) {
        square(site, x, y, z);
        foliage(site, x + 2, y, z);
        foliage(site, x - 2, y, z);
        foliage(site, x, y, z + 2);
        foliage(site, x, y, z - 2);
    }

    /** An acacia's leaves also go where leaves are. */
    private static void foliage(Site site, int x, int y, int z) {
        if (site.airOrLeaves(x, y, z)) site.leaves(x, y, z);
    }

    /** A dark oak's leaves go into air alone. */
    private static void leaf(Site site, int x, int y, int z) {
        if (site.air(x, y, z)) site.leaves(x, y, z);
    }

    /** The same leaf in all four quarters of the two by two trunk. */
    private static void mirrored(Site site, int x, int y, int z, int i, int k) {
        leaf(site, x + i, y, z + k);
        leaf(site, x + 1 - i, y, z + k);
        leaf(site, x + i, y, z + 1 - k);
        leaf(site, x + 1 - i, y, z + 1 - k);
    }
}
