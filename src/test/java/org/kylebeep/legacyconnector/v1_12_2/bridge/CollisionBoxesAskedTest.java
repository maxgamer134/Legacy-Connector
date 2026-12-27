package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A movement that never gathers the shapes for the handlers is done again the game's way. */
class CollisionBoxesAskedTest {
    @Test
    void aWayAroundTheHandlersIsReplaced() {
        assertEquals("the game's", CollisionBoxes1122.withHandlers(() -> "a mod's", () -> "the game's"));
    }

    @Test
    void aWayThatAskedThemStays() {
        assertEquals("a mod's", CollisionBoxes1122.withHandlers(() -> {
            CollisionBoxes1122.gathered();
            return "a mod's";
        }, () -> "the game's"));
    }
}
