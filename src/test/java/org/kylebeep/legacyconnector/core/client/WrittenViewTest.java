package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.*;

import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import org.junit.jupiter.api.Test;

/** What 1.7.10 to 1.18.2 did with {@code mouseSensitivity} and {@code fovSetting}: f = s * 0.6 + 0.2, f * f * f * 8 per count; the angle times the setting. */
class WrittenViewTest {
    private static double perCount(double option) {
        var event = new CalculatePlayerTurnEvent(option, false);
        WrittenView.onTurn(event);
        double f = event.getMouseSensitivity() * 0.6D + 0.2D;
        return f * f * f * 8.0D;
    }

    @Test
    void aMouseHeldStillByTheSensitivityStaysStill() {
        assertEquals(1.0D, perCount(0.5D), 1.0E-9D);
        assertFalse(WrittenView.sensitivity(-1.0F / 3.0F, 0.5D), "the player's own setting is not touched");
        assertEquals(0.0D, perCount(0.5D), 1.0E-15D);
        assertEquals(-1.0F / 3.0F, (float) WrittenView.sensitivity(0.5D), "read back as written");
        assertTrue(WrittenView.sensitivity(0.5D, 0.5D), "put back");
        assertEquals(1.0D, perCount(0.5D), 1.0E-9D);
    }

    @Test
    void aScopeWrittenIntoTheFieldOfView() {
        assertEquals(70.0D, WrittenView.angle(70.0D, 70));
        assertFalse(WrittenView.fov(17.5D, 70));
        assertEquals(17.5D, WrittenView.angle(70.0D, 70));
        assertEquals(17.5D * 1.15D, WrittenView.angle(70.0D * 1.15D, 70), 1.0E-9D, "sprinting");
        assertEquals(80.0D, WrittenView.angle(80.0D, 80), "the player moved the slider");
        assertFalse(WrittenView.fov(69.5D, 70), "today's option is whole degrees only");
        assertEquals(69.5D, WrittenView.fov(70));
        assertTrue(WrittenView.fov(70.0D, 70));
        assertEquals(70.0D, WrittenView.fov(70));
        assertFalse(WrittenView.fov(Double.NaN, 70));
        assertEquals(70.0D, WrittenView.fov(70));
    }
}
