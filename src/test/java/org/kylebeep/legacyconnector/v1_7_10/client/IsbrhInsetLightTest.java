package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** Which light a 1.7.10 block renderer set stays on its faces (the stone rim of ChromatiCraft's geode ores was black). */
class IsbrhInsetLightTest {
    private static final int DAY = 15 << 20;
    private static final int TORCH = 14 << 4 | 3 << 20;

    @Test
    void aFaceInsideTheBlockKeepsTheWorldLightItsRendererSet() {
        assertEquals(DAY, IsbrhQuads.cornerLight(DAY, true, true, true));
        assertEquals(TORCH, IsbrhQuads.cornerLight(TORCH, true, true, true));
        assertEquals(5 << 4 | DAY, IsbrhQuads.cornerLight(5 << 4 | DAY, false, true, true), "a light the renderer worked out itself");
    }

    @Test
    void aFaceOnTheSideIsLitByTheGame() {
        assertEquals(0, IsbrhQuads.cornerLight(DAY, true, false, true));
        assertEquals(0, IsbrhQuads.cornerLight(TORCH, true, false, true));
        assertEquals(0, IsbrhQuads.cornerLight(5 << 4 | DAY, false, false, true));
    }

    @Test
    void aGlowStaysAGlow() {
        for (boolean inside : new boolean[] {false, true}) {
            assertEquals(240, IsbrhQuads.cornerLight(240, false, inside, true));
            assertEquals(160, IsbrhQuads.cornerLight(160 | DAY, false, inside, true), "its block light only");
        }
    }

    /** An energy cell's core sets 165 when empty: it was as bright as day. */
    @Test
    void aDimLightOfTheRenderersOwnIsNotRaisedByTheWorlds() {
        for (boolean inside : new boolean[] {false, true}) {
            int own = IsbrhQuads.cornerLight(165, false, inside, true);
            assertTrue(OwnLight.is(own), "kept from the world's light");
            assertEquals(165, own & 0xFFFF);
        }
        assertTrue(OwnLight.is(IsbrhQuads.cornerLight(5 << 4, false, true, true)), "dimmer still, inside the block");
    }

    /** A lamp without power sets 0: it was as bright as day. */
    @Test
    void noLightAtAllIsTheRenderersOwnToo() {
        for (boolean inside : new boolean[] {false, true}) {
            int own = IsbrhQuads.cornerLight(0, false, inside, true);
            assertTrue(OwnLight.is(own), "kept from the world's light");
            assertEquals(0, own & 0xFFFF);
            assertFalse(OwnLight.is(IsbrhQuads.cornerLight(0, true, inside, true)), "a dark place's own light");
            assertFalse(OwnLight.is(IsbrhQuads.cornerLight(0, false, inside, false)), "smoothly lit by the game");
        }
    }

    @Test
    void otherLightsAreJoinedWithTheWorlds() {
        assertFalse(OwnLight.is(IsbrhQuads.cornerLight(TORCH, true, true, true)), "the world's own");
        assertFalse(OwnLight.is(IsbrhQuads.cornerLight(11 << 4, true, true, true)), "the world's own, underground");
        assertFalse(OwnLight.is(IsbrhQuads.cornerLight(165 | DAY, false, true, true)), "with the sky's part");
        assertFalse(OwnLight.is(IsbrhQuads.cornerLight(165, false, false, false)), "a smoothly lit corner is a mix of the places around it");
        assertFalse(OwnLight.is(IsbrhQuads.cornerLight(240, false, true, true)), "full");
        assertFalse(OwnLight.is(0));
        for (int sky = 0; sky < 16; sky++) assertFalse(OwnLight.is(sky << 20 | 15 << 4), "sky " + sky);
    }

    @Test
    void theSideOfTheBlock() {
        assertTrue(IsbrhQuads.onItsSide(new double[] {1, 1, 1, 1}, Direction.UP));
        assertTrue(IsbrhQuads.onItsSide(new double[] {0, 0, 0, 0}, Direction.WEST));
        assertTrue(IsbrhQuads.onItsSide(new double[] {1.002, 1.002, 1.002, 1.002}, Direction.SOUTH), "lifted over the side");
        assertFalse(IsbrhQuads.onItsSide(new double[] {1, 1, 0.8, 0.79}, Direction.UP), "a slope down from the edge");
        assertFalse(IsbrhQuads.onItsSide(new double[] {0.1, 0.1, 0.1, 0.1}, Direction.NORTH));
    }
}
