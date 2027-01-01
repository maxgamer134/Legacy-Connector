package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/** Fisk's Superheroes: EntityIronMan.getBoundingBox() of an open suit is a plate at its feet, a fifth narrower on each side. */
class SolidBoxesTest {
    private static final AABB PLATE = new AABB(0.12, 64, 0.12, 0.48, 64, 0.48);

    @Test
    void thePilotWalksIntoTheOpenSuit() {
        AABB walking = new AABB(-0.7, 64, 0, 0.2, 65.8, 0.6);
        assertNull(SolidBoxes.shape(PLATE, walking));
    }

    @Test
    void aPlateStillStopsAFall() {
        AABB falling = new AABB(0, 63.5, 0, 0.6, 66, 0.6);
        var shape = SolidBoxes.shape(PLATE, falling);
        assertNotNull(shape);
        assertEquals(64.0, shape.max(Direction.Axis.Y), 1.0E-9);
        assertEquals(-0.5, shape.collide(Direction.Axis.Y, new AABB(0, 64.5, 0, 0.6, 66.3, 0.6), -1.0), 1.0E-6);
    }

    @Test
    void aFullBoxStaysAsItIs() {
        AABB box = new AABB(0, 64, 0, 1, 65, 1);
        assertEquals(box, SolidBoxes.shape(box, box).bounds());
    }
}
