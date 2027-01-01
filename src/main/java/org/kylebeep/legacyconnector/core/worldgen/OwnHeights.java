package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Arrays;

/**
 * The height fields of a 1.7.10 or 1.12.2 chunk that a mod built from its own blocks: {@code heightMap}, {@code precipitationHeightMap} and
 * {@code heightMapMinimum}. They are plain fields as in the originals, so what a mod writes stays and the same array comes back. A new chunk has
 * heights 0, no known rain height ({@link #UNKNOWN}) and the minimum 0; {@code generateHeightMap} and {@code generateSkylightMap} fill them, and a
 * block that is set changes its column.
 */
public final class OwnHeights {
    /** A rain height nobody asked for yet. */
    public static final int UNKNOWN = -999;

    /** The blocks of the chunk, by local coordinates. */
    public interface Blocks {
        int height();

        boolean isAir(int x, int y, int z);

        boolean dimsLight(int x, int y, int z);

        /** Blocks movement or is a liquid. */
        boolean stopsRain(int x, int y, int z);

        /** Before the blocks are gone through. */
        default void collect() {
        }
    }

    /** What {@link #placing} found. */
    public enum Change { NONE, COLUMN, ALL }

    private final Blocks blocks;
    private final int skippedOnTop;
    private int[] heights = new int[256];
    private int[] rain = new int[256];
    private int lowest;
    private boolean due;
    /** The sections looked at, and those that hold or held a block (the originals' {@code storageArrays} that are there). */
    private long seen, there;

    /** @param skippedOnTop layers at the top of the highest section that the height map leaves out: 1 in 1.7.10, 0 in 1.12.2 */
    public OwnHeights(Blocks blocks, int skippedOnTop) {
        this.blocks = blocks;
        this.skippedOnTop = skippedOnTop;
        Arrays.fill(rain, UNKNOWN);
    }

    public int[] heights() {
        settle();
        return heights;
    }

    public void heights(int[] own) {
        settle();
        heights = own;
    }

    public int[] rain() {
        settle();
        return rain;
    }

    public void rain(int[] own) {
        settle();
        rain = own;
    }

    public int lowest() {
        settle();
        return lowest;
    }

    public void lowest(int own) {
        settle();
        lowest = own;
    }

    /** 1.12.2's {@code setHeightMap}: copied in, with its lowest value. */
    public void copy(int[] from) {
        settle();
        if (from.length != heights.length) return;
        System.arraycopy(from, 0, heights, 0, heights.length);
        lowest = Integer.MAX_VALUE;
        for (int height : heights) lowest = Math.min(lowest, height);
    }

    public int height(int x, int z) {
        settle();
        return heights[z << 4 | x];
    }

    /** The height rain falls to, found at the first question and kept. */
    public int rain(int x, int z) {
        settle();
        int column = z << 4 | x;
        if (rain[column] != UNKNOWN) return rain[column];
        int found = WorldFloor.NO_BLOCK;
        for (int y = Math.min(topSection() + 15, blocks.height() - 1); y > 0 && found == WorldFloor.NO_BLOCK; y--) if (blocks.stopsRain(x, y, z)) found = y + 1;
        return rain[column] = found;
    }

    /** All columns anew. Most chunks are generated and never asked for a height, so the work waits for the first question or change. */
    public void generate() {
        settle();
        due = true;
    }

    private void settle() {
        if (!due) return;
        due = false;
        blocks.collect();
        seen = there = 0;
        lowest = Integer.MAX_VALUE;
        Arrays.fill(rain, UNKNOWN);
        int from = Math.min(topSection() + 15 - skippedOnTop, blocks.height() - 1);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = from; y >= 0; y--) {
                    if (!blocks.dimsLight(x, y, z)) continue;
                    heights[z << 4 | x] = y + 1;
                    lowest = Math.min(lowest, y + 1);
                    break;
                }
            }
        }
    }

    /** The y of the bottom of the highest section with blocks, 0 without one. */
    public int topSection() {
        for (int section = (blocks.height() - 1) >> 4; section > 0; section--) if (hasSection(section)) return section << 4;
        return 0;
    }

    /** Whether the section holds, or held, a block. */
    public boolean hasBlocks(int section) {
        settle();
        return hasSection(section);
    }

    private boolean hasSection(int section) {
        long bit = 1L << section;
        if ((there & bit) != 0) return true;
        if ((seen & bit) != 0) return false;
        seen |= bit;
        int end = Math.min((section << 4) + 16, blocks.height());
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                for (int y = section << 4; y < end; y++)
                    if (!blocks.isAir(x, y, z)) {
                        there |= bit;
                        return true;
                    }
        return false;
    }

    /** A write straight into a section: the heights stay as they are. */
    public void raw(int y) {
        settle();
        there |= 1L << (y >> 4);
    }

    /** Before a block is set; hand the answer to {@link #placed} afterwards. */
    public Change placing(int x, int y, int z, boolean air, boolean same) {
        settle();
        int column = z << 4 | x;
        if (y >= rain[column] - 1) rain[column] = UNKNOWN;
        if (same) return Change.NONE;
        if (hasSection(y >> 4)) return Change.COLUMN;
        if (air) return Change.NONE;
        there |= 1L << (y >> 4);
        return y >= heights[column] ? Change.ALL : Change.COLUMN;
    }

    public void placed(int x, int y, int z, Change change) {
        if (change == Change.ALL) generate();
        if (change != Change.COLUMN) return;
        int height = heights[z << 4 | x];
        if (blocks.dimsLight(x, y, z)) {
            if (y >= height) relight(x, y + 1, z);
        } else if (y == height - 1) {
            relight(x, y, z);
        }
    }

    private void relight(int x, int y, int z) {
        int column = z << 4 | x, before = heights[column] & 255, now = Math.max(y, before);
        while (now > 0 && !blocks.dimsLight(x, now - 1, z)) now--;
        if (now == before) return;
        heights[column] = now;
        lowest = Math.min(lowest, now);
    }
}
