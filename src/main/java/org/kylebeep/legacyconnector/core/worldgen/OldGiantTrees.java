package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Random;

/**
 * The 2x2 pine or spruce, its podzol and the 2x2 jungle tree of 1.7.10 and 1.12.2, block for block and random number for random number. Read from the bytecode of
 * {@code WorldGenMegaPineTree} and {@code WorldGenMegaJungle}; the bodies are the same in both versions, what differs is asked of the {@link Site} or the
 * {@link Ground}. The height, the room and the soil are the business of each version's {@code WorldGenHugeTrees}.
 */
public final class OldGiantTrees {
    private OldGiantTrees() {}

    /** The world as the old generator saw it, through the generator's own methods. */
    public interface Site {
        /** The block's {@code isAir} or {@code isLeaves}. */
        boolean airOrLeaves(int x, int y, int z);

        /** The world's {@code isAirBlock}. */
        boolean isAir(int x, int y, int z);

        void log(int x, int y, int z);

        /** A vine by its metadata, which is the same in both versions. */
        void vine(int x, int y, int z, int meta);

        /** The generator's leaf layer around the 2x2 trunk. */
        void disc(int x, int y, int z, int width);

        /** The generator's leaf layer around one log. */
        void clump(int x, int y, int z, int width);

        /** The game's own table sine. */
        float sin(float angle);

        float cos(float angle);
    }

    /** The place of the giant tree 1.4.7 to 1.6.4 had. */
    public interface LeafySite extends Site {
        /** Puts a leaf here when the block lets leaves replace it. */
        void leaf(int x, int y, int z);
    }

    /** What the podzol asks. */
    public interface Ground {
        /** Puts podzol here when the block holds a sapling, and says so. */
        boolean podzol(int x, int y, int z);

        /** Whether this block ends the search below the sapling's height (1.7.10: air; 1.12.2: anything else). */
        boolean ends(int x, int y, int z);
    }

    /**
     * {@code WorldGenMegaPineTree}: a crown that widens downwards in steps, then the trunk.
     *
     * @param height the trunk's, already drawn; @param deep what the drawn depth of the crown is added to
     */
    public static boolean pine(Site site, Random random, int x, int y, int z, int height, int deep) {
        int crown = random.nextInt(5) + deep;
        int top = y + height, last = 0;
        for (int j = top - crown; j <= top; j++) {
            int below = top - j;
            int width = (int) ((float) below / crown * 3.5F);
            site.disc(x, j, z, width + (below > 0 && width == last && (j & 1) == 0 ? 1 : 0));
            last = width;
        }
        for (int i = 0; i < height; i++) {
            trunk(site, x, y + i, z);
            if (i >= height - 1) continue;
            trunk(site, x + 1, y + i, z);
            trunk(site, x + 1, y + i, z + 1);
            trunk(site, x, y + i, z + 1);
        }
        return true;
    }

    /** The podzol around a grown 2x2 pine: four patches at the corners and up to five more around them. */
    public static void podzol(Ground ground, Random random, int x, int y, int z) {
        patch(ground, x - 1, y, z - 1);
        patch(ground, x + 2, y, z - 1);
        patch(ground, x - 1, y, z + 2);
        patch(ground, x + 2, y, z + 2);
        for (int i = 0; i < 5; i++) {
            int at = random.nextInt(64), a = at % 8, b = at / 8;
            if (a == 0 || a == 7 || b == 0 || b == 7) patch(ground, x - 3 + a, y, z - 3 + b);
        }
    }

    private static void patch(Ground ground, int x, int y, int z) {
        for (int i = -2; i <= 2; i++) {
            for (int k = -2; k <= 2; k++) {
                if (Math.abs(i) == 2 && Math.abs(k) == 2) continue;
                for (int j = y + 2; j >= y - 3; j--) {
                    if (ground.podzol(x + i, j, z + k)) break;
                    if (ground.ends(x + i, j, z + k) && j < y) break;
                }
            }
        }
    }

    /** {@code WorldGenMegaJungle}: the crown, side branches each with a clump of leaves, then the trunk and its vines. */
    public static boolean jungle(Site site, Random random, int x, int y, int z, int height) {
        for (int j = y + height - 2; j <= y + height; j++) site.disc(x, j, z, 2 + 1 - (j - (y + height)));
        for (int by = y + height - 2 - random.nextInt(4); by > y + height / 2; by -= 2 + random.nextInt(4)) {
            float angle = random.nextFloat() * (float) Math.PI * 2.0F;
            int bx = x, bz = z;
            for (int i = 0; i < 5; i++) {
                bx = x + (int) (1.5F + site.cos(angle) * i);
                bz = z + (int) (1.5F + site.sin(angle) * i);
                site.log(bx, by - 3 + i / 2, bz);
            }
            int clump = 1 + random.nextInt(2);
            for (int j = by - clump; j <= by; j++) site.clump(bx, j, bz, 1 - (j - by));
        }
        return jungleTrunk(site, random, x, y, z, height);
    }

    /**
     * The giant jungle tree before 1.7: {@code WorldGenHugeTrees} of Forge 1.4.7, 1.5.2 and 1.6.4, whose bodies are the same. The crown and the ends of the
     * branches are the same leaf cone, whose edge loses a quarter of its leaves.
     */
    public static boolean jungle164(LeafySite site, Random random, int x, int y, int z, int height) {
        cone(site, random, x, y + height, z, 2);
        for (int by = y + height - 2 - random.nextInt(4); by > y + height / 2; by -= 2 + random.nextInt(4)) {
            float angle = random.nextFloat() * (float) Math.PI * 2.0F;
            cone(site, random, x + (int) (0.5F + site.cos(angle) * 4.0F), by, z + (int) (0.5F + site.sin(angle) * 4.0F), 0);
            for (int i = 0; i < 5; i++) site.log(x + (int) (1.5F + site.cos(angle) * i), by - 3 + i / 2, z + (int) (1.5F + site.sin(angle) * i));
        }
        return jungleTrunk(site, random, x, y, z, height);
    }

    /** Three layers of leaves around 2x2 columns, each one wider than the one above. */
    private static void cone(LeafySite site, Random random, int x, int top, int z, int width) {
        for (int j = top - 2; j <= top; j++) {
            int r = width + 1 - (j - top);
            for (int dx = -r; dx <= r + 1; dx++) {
                for (int dz = -r; dz <= r + 1; dz++) {
                    int d = dx * dx + dz * dz;
                    if (dx < 0 && dz < 0 && d > r * r || (dx > 0 || dz > 0) && d > (r + 1) * (r + 1)) continue;
                    if (random.nextInt(4) == 0 && d > (r - 1) * (r - 1)) continue;
                    site.leaf(x + dx, j, z + dz);
                }
            }
        }
    }

    private static boolean jungleTrunk(Site site, Random random, int x, int y, int z, int height) {
        for (int i = 0; i < height; i++) {
            int j = y + i;
            if (trunk(site, x, j, z) && i > 0) {
                vine(site, random, x - 1, j, z, 8);
                vine(site, random, x, j, z - 1, 1);
            }
            if (i >= height - 1) continue;
            if (trunk(site, x + 1, j, z) && i > 0) {
                vine(site, random, x + 2, j, z, 2);
                vine(site, random, x + 1, j, z - 1, 1);
            }
            if (trunk(site, x + 1, j, z + 1) && i > 0) {
                vine(site, random, x + 2, j, z + 1, 2);
                vine(site, random, x + 1, j, z + 2, 4);
            }
            if (trunk(site, x, j, z + 1) && i > 0) {
                vine(site, random, x - 1, j, z + 1, 8);
                vine(site, random, x, j, z + 2, 4);
            }
        }
        return true;
    }

    private static boolean trunk(Site site, int x, int y, int z) {
        if (!site.airOrLeaves(x, y, z)) return false;
        site.log(x, y, z);
        return true;
    }

    private static void vine(Site site, Random random, int x, int y, int z, int meta) {
        if (random.nextInt(3) > 0 && site.isAir(x, y, z)) site.vine(x, y, z, meta);
    }
}
