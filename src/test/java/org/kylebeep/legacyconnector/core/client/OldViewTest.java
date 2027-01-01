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
    void aWrittenTiltIsTheViewsUntilItIsWrittenBack() {
        var written = new OldView.Written();
        assertEquals(0.0F, written.write(0.0F, 4.5F, 4.5F), "nothing changed");
        assertEquals(20.0F, written.write(0.0F, 4.5F, 20.0F));
        assertEquals(0.0F, written.write(20.0F, 20.0F, 4.5F), "a fall's tilt written back is not the view's");
        assertEquals(0.0F, written.write(3.0F, 3.0F, 0.0F), "a flight that keeps the view level");
        written.nextTick();
        assertEquals(3.0F, written.write(0.0F, 0.0F, 3.0F), "a new tick begins anew");
    }

    @Test
    void aRidersViewTurnsWithThePlayerOnAnOldVehicle() {
        assertEquals(0.0F, OldView.riderYaw(true, 350.0F, 370.0F, 42.0F, 0.5F) % 360.0F, 1e-4);
        assertEquals(42.0F, OldView.riderYaw(false, 350.0F, 370.0F, 42.0F, 0.5F));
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
