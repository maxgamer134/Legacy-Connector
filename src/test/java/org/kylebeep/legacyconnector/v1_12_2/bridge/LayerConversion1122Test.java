package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_12_2.net.minecraft.world.gen.layer.IntCache;
import org.junit.jupiter.api.Test;

/** What a mod's layer over the biome layers makes of one biome: a colder world turns plains (1) into ice plains (12). */
class LayerConversion1122Test {
    /** Wraps the parent and changes one number, as a colder world does. */
    private static final class Colder extends GenLayer {
        Colder(GenLayer parent) {
            super(5L);
            this.parent = parent;
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            int[] in = parent.getInts(x, z, w, h);
            int[] out = IntCache.getIntCache(w * h);
            for (int i = 0; i < w * h; i++) out[i] = in[i] == 1 ? 12 : in[i];
            return out;
        }
    }

    /** A map of its own, for a world type of its own. */
    private static final class Own extends GenLayer {
        Own() {
            super(5L);
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            return IntCache.getIntCache(w * h);
        }
    }

    @Test
    void aLayerOverTheMapConvertsTheBiomeAsked() {
        var layer = LayerConversion1122.open(1L, original -> new GenLayer[] {new Colder(original[0]), original[1]});
        assertEquals(12, layer.convert(1, 40, -7));
        assertEquals(4, layer.convert(4, 40, -7));
    }

    @Test
    void aMapOfItsOwnChangesNothingAndNoHandlerCostsNothing() {
        assertEquals(1, LayerConversion1122.open(1L, original -> new GenLayer[] {new Own(), new Own()}).convert(1, 0, 0));
        assertNull(LayerConversion1122.open(1L, original -> original));
    }
}
