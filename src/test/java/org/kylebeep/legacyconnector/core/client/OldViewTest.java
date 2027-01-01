package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The tilt of 1.7.10's {@code setupViewBobbing}: {@code cameraPitch += (atan(-motionY * 0.2F) * 15 - cameraPitch) * 0.8F} a tick, drawn between two ticks. */
class OldViewTest {
    @BeforeEach
    void level() {
        for (int i = 0; i < 20; i++) OldView.step(false, true, 0.0D);
        assertEquals(0.0F, OldView.tilt(1.0F));
    }

    @Test
    void aDiveOfOldCodeTiltsTheViewDown() {
        double target = Math.atan(2.0D * 0.2F) * 15.0D;
        OldView.step(true, false, -2.0D);
        assertEquals(0.0D, OldView.tilt(0.0F), 1e-5);
        assertEquals(target * 0.4D, OldView.tilt(0.5F), 1e-5);
        assertEquals(target * 0.8D, OldView.tilt(1.0F), 1e-5);
        OldView.step(true, false, -2.0D);
        assertEquals(target * 0.8D, OldView.tilt(0.0F), 1e-5);
        assertEquals(target * 0.96D, OldView.tilt(1.0F), 1e-5);
    }

    @Test
    void aClimbTiltsItUp() {
        OldView.step(true, false, 2.0D);
        assertEquals(-Math.atan(2.0D * 0.2F) * 12.0D, OldView.tilt(1.0F), 1e-5);
    }

    @Test
    void theGamesOwnFallAndTheGroundStayLevel() {
        OldView.step(false, false, -2.0D);
        assertEquals(0.0F, OldView.tilt(1.0F));
        OldView.step(true, true, -2.0D);
        assertEquals(0.0F, OldView.tilt(1.0F));
    }

    @Test
    void whenTheGameTakesOverItGoesBackSoftly() {
        OldView.step(true, false, -2.0D);
        float held = OldView.tilt(1.0F);
        OldView.step(false, false, -2.0D);
        assertEquals(held, OldView.tilt(0.0F), 1e-6);
        assertEquals(held * 0.2F, OldView.tilt(1.0F), 1e-5);
    }
}
