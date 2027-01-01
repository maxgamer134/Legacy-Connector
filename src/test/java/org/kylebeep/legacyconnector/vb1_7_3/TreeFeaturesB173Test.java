package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import legacyconnector.vb1_7_3.net.minecraft.world.gen.feature.*;
import org.junit.jupiter.api.*;

/**
 * Beta's birch, spruce and large oak: 400 seeds each in open land, in clutter, near the build limit and with two trees after each other. The
 * numbers are a digest of every block placed, the answer and the next random number, taken from the original classes in the same small world.
 */
class TreeFeaturesB173Test {
    private static final class Land extends World {
        final Map<String, Integer> placed = new TreeMap<>();
        @Override public int getBlockId(int x, int y, int z) {
            Integer set = placed.get(x + "," + y + "," + z);
            return set != null ? set & 255 : y < 59 ? 1 : y == 59 ? 2 : 0;
        }
        @Override public boolean setBlockWithoutNotifyingNeighbors(int x, int y, int z, int id) {
            placed.put(x + "," + y + "," + z, id);
            return true;
        }
        @Override public boolean setBlockWithoutNotifyingNeighbors(int x, int y, int z, int id, int meta) {
            placed.put(x + "," + y + "," + z, id | meta << 8);
            return true;
        }
    }

    private static boolean[] opaque;

    @BeforeAll static void boot() throws Exception {
        InteractionManagerB173Test.bootstrap();
        opaque = Block.BLOCKS_OPAQUE.clone();
        java.util.Arrays.fill(Block.BLOCKS_OPAQUE, false);
        for (int id : new int[] {1, 2, 3, 17}) Block.BLOCKS_OPAQUE[id] = true;
    }
    @AfterAll static void restore() { System.arraycopy(opaque, 0, Block.BLOCKS_OPAQUE, 0, opaque.length); }

    private static void digest(Supplier<Feature> tree, int mode, int grown, int expected) {
        int digest = 0, count = 0;
        for (int seed = 0; seed < 400; seed++) {
            var land = new Land();
            var random = new Random(seed);
            if (mode == 1 || mode == 4) for (int i = 0; i < 12; i++)
                land.placed.put((random.nextInt(9) - 4) + "," + (60 + random.nextInt(16)) + "," + (random.nextInt(9) - 4), new int[] {1, mode == 4 ? 18 | 2 << 8 : 18, 17, 20}[random.nextInt(4)]);
            int y = mode == 2 ? 112 + random.nextInt(14) : 60;
            if (mode == 2) land.placed.put("0," + (y - 1) + ",0", 3);
            var feature = tree.get();
            if (mode == 3) feature.prepare(1, 1, 1);
            boolean ok = feature.generate(land, random, 0, y, 0);
            if (mode == 3) ok &= feature.generate(land, random, 20, 60, 3);
            if (ok) count++;
            digest = digest * 31 + land.placed.hashCode() + (ok ? 1 : 0) + random.nextInt(1000);
        }
        assertEquals(grown, count, "trees grown in mode " + mode);
        assertEquals(expected, digest, "blocks and random numbers in mode " + mode);
    }

    /** The last one with a birch's leaves in the way: they stay. */
    @Test void smallOak() {
        digest(OakTreeFeature::new, 0, 400, 2138753306);
        digest(OakTreeFeature::new, 1, 179, -1125122272);
        digest(OakTreeFeature::new, 2, 287, 1146050044);
        digest(OakTreeFeature::new, 3, 400, -606216054);
        digest(OakTreeFeature::new, 4, 179, -7904480);
    }
    @Test void birch() {
        digest(BirchTreeFeature::new, 0, 400, 1908597183);
        digest(BirchTreeFeature::new, 1, 176, 1492827008);
        digest(BirchTreeFeature::new, 2, 256, 1399666462);
        digest(BirchTreeFeature::new, 3, 400, 554446973);
    }
    @Test void spruce() {
        digest(SpruceTreeFeature::new, 0, 400, -927657056);
        digest(SpruceTreeFeature::new, 1, 65, -967413038);
        digest(SpruceTreeFeature::new, 2, 213, 960353145);
        digest(SpruceTreeFeature::new, 3, 400, -126901633);
    }
    @Test void largeOak() {
        digest(LargeOakTreeFeature::new, 0, 400, -806447996);
        digest(LargeOakTreeFeature::new, 1, 380, -452019243);
        digest(LargeOakTreeFeature::new, 2, 400, -1796033628);
        digest(LargeOakTreeFeature::new, 3, 400, -152322721);
    }
}
