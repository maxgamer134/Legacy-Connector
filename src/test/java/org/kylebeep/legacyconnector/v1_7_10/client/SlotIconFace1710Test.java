package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import org.junit.jupiter.api.Test;

/** The icon of an item that a mod draws itself in the hand but not in a slot: one face in the slot, the thick item elsewhere, its front in the same place. */
class SlotIconFace1710Test {
    private static float[] drawn(boolean flat) {
        var t = new Tessellator.mcc$Recorder();
        LegacyItemRenderer.drawIcon(t, 0.25F, 0.5F, 0.3125F, 0.5625F, 16, 16, flat);
        return t.quads();
    }

    @Test
    void aSlotDrawsOneFace() {
        assertEquals(4, drawn(true).length / 8, "corners");
    }

    @Test
    void elsewhereTheItemKeepsItsThickness() {
        assertEquals((2 + 4 * 16) * 4, drawn(false).length / 8, "corners");
    }

    @Test
    void theFaceIsTheFrontOfTheThickItem() {
        assertArrayEquals(Arrays.copyOf(drawn(false), 32), Arrays.copyOf(drawn(true), 32));
    }
}
