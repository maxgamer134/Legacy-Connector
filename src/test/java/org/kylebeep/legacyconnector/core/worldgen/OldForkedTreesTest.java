package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** The two trees in a world that goes below 0, which the original's did not. */
class OldForkedTreesTest {
    private static TreeSet<String> grown(boolean acacia, boolean modern, long seed, int y) {
        var blocks = new TreeSet<String>();
        var site = new OldForkedTrees.Site() {
            @Override public boolean room(int x, int at, int z) { return true; }
            @Override public boolean soil(int x, int at, int z) { return true; }
            @Override public void grew(int x, int at, int z, int trunkX, int trunkZ) { }
            @Override public boolean air(int x, int at, int z) { return true; }
            @Override public boolean airOrLeaves(int x, int at, int z) { return true; }
            @Override public void log(int x, int at, int z) { blocks.add("log " + x + " " + (at - y) + " " + z); }
            @Override public void leaves(int x, int at, int z) { blocks.add("leaves " + x + " " + (at - y) + " " + z); }
        };
        var random = new Random(seed);
        assertTrue(acacia ? OldForkedTrees.acacia(site, random, 0, y, 0, modern, -64, 320, 320) : OldForkedTrees.darkOak(site, random, 0, y, 0, modern, -64, 320, 320));
        blocks.add("next " + random.nextLong());
        return blocks;
    }

    @Test
    void theSameTreeAtEveryHeight() {
        for (boolean acacia : new boolean[] {true, false}) {
            for (boolean modern : new boolean[] {true, false}) {
                for (long seed = 0; seed < 200; seed++) {
                    var above = grown(acacia, modern, seed, 64);
                    for (int y : new int[] {-40, -8, -3}) assertEquals(above, grown(acacia, modern, seed, y), (acacia ? "acacia " : "dark oak ") + modern + " " + seed + " at " + y);
                }
            }
        }
    }
}
