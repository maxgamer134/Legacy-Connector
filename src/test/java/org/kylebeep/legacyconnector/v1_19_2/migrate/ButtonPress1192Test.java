package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** How long a button stays pressed: its own answer at the time of the press, else the game's number. */
class ButtonPress1192Test {
    static class Aging {
        int age;

        public int getPressDuration() {
            return 20 + 10 * age;
        }
    }

    static class Older extends Aging {}

    @Test
    void theButtonsOwnAnswer() {
        Aging button = new Older();
        assertEquals(20, ButtonPress1192.ticks(button, null, 30));
        button.age = 2;
        assertEquals(40, ButtonPress1192.ticks(button, null, 30));
        assertEquals(30, ButtonPress1192.ticks(new Object(), null, 30));
    }
}
