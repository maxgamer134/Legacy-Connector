package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LegacyGlCoordinatesTest {
    @AfterEach
    void noSources() {
        LegacyGlCoordinates.source(true, null);
        LegacyGlCoordinates.source(false, null);
    }

    @Test
    void eachKindOfProgramHasItsOwnSource() {
        LegacyGlCoordinates.source(true, () -> new LegacyGlCoordinates.Current(0.25f, 0.5f, 16, 32));
        assertEquals(new LegacyGlCoordinates.Current(0.25f, 0.5f, 16, 32), LegacyGlCoordinates.of(true));
        assertEquals(new LegacyGlCoordinates.Current(0, 0, 0, 0), LegacyGlCoordinates.of(false), "GL starts at 0");
    }

    @Test
    void lightEndsAtTheLightmapsEdge() {
        LegacyGlCoordinates.Current c = new LegacyGlCoordinates.Current(3, -1, 61680, -5);
        assertEquals(240f, c.block());
        assertEquals(0f, c.sky());
        assertEquals(3f, c.u());
        assertEquals(-1f, c.v());
    }
}
