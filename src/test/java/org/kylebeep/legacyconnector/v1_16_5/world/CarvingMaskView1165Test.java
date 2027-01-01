package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.chunk.CarvingMask;
import org.junit.jupiter.api.Test;

/** 1.16.5's carving mask was a {@code BitSet} of its own; the view over 1.21.1's writes both ways. */
class CarvingMaskView1165Test {
    private static int index(int x, int y, int z) {
        return x | z << 4 | y << 8;
    }

    @Test
    void aClearedCellIsForgottenInTheChunksMask() {
        CarvingMask mask = new CarvingMask(384, -64);
        Chunks1165.MaskView view = new Chunks1165.MaskView(mask, -64, 320);
        view.set(index(3, 40, 7));
        view.set(index(15, 0, 15), true);
        view.set(index(4, 41, 8));
        assertTrue(mask.get(3, 40, 7) && mask.get(15, 0, 15));

        view.clear(index(3, 40, 7));
        view.set(index(15, 0, 15), false);
        assertFalse(mask.get(3, 40, 7), "clear(i)");
        assertFalse(mask.get(15, 0, 15), "set(i, false)");
        assertFalse(view.get(index(3, 40, 7)));
        assertTrue(mask.get(4, 41, 8), "its neighbour stays");
        CarvingMask only = new CarvingMask(384, -64);
        only.set(4, 41, 8);
        assertArrayEquals(only.toArray(), mask.toArray());
    }

    @Test
    void cellsOutsideTheChunkStayOut() {
        CarvingMask mask = new CarvingMask(256, 0);
        mask.set(0, 0, 0);
        Chunks1165.MaskView view = new Chunks1165.MaskView(mask, 0, 256);
        view.clear(index(0, 256, 0));
        view.set(index(0, 300, 0), false);
        assertTrue(mask.get(0, 0, 0));
    }
}
