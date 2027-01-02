package org.kylebeep.legacyconnector.core.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModCursorTest {
    private static final class Fake implements ModCursor.Game {
        boolean screen, grabbed;
        final List<String> calls = new ArrayList<>();

        @Override
        public boolean screenOpen() {
            return screen;
        }

        @Override
        public boolean grabbed() {
            return grabbed;
        }

        @Override
        public void grab() {
            grabbed = true;
            calls.add("grab");
        }

        @Override
        public void release() {
            grabbed = false;
            calls.add("release");
        }

        @Override
        public void hidePointer(boolean hidden) {
            calls.add(hidden ? "hide" : "show");
        }
    }

    private final ModCursor cursor = new ModCursor();
    private final Fake game = new Fake();

    @Test
    void overTheWorldTheModFreesAndTakesThePointer() {
        game.grabbed = true;
        cursor.set(false, game);
        assertTrue(cursor.freed());
        assertFalse(game.grabbed);
        cursor.set(false, game);
        assertTrue(cursor.freed(), "said again each tick");
        cursor.set(true, game);
        assertFalse(cursor.freed());
        assertEquals(List.of("release", "grab"), game.calls);
    }

    @Test
    void aPointerThatWasNotGrabbedIsNotHeldFree() {
        cursor.set(false, game);
        assertFalse(cursor.freed());
        assertTrue(game.calls.isEmpty());
    }

    @Test
    void overAScreenOnlyThePointerIsHiddenAndTheNextScreenShowsIt() {
        game.screen = true;
        cursor.set(true, game);
        cursor.set(true, game);
        assertTrue(cursor.hidden());
        cursor.screenChanges(game);
        assertFalse(cursor.hidden());
        cursor.set(false, game);
        assertEquals(List.of("hide", "show"), game.calls);
    }

    @Test
    void aScreenEndsAFreedPointer() {
        game.grabbed = true;
        cursor.set(false, game);
        cursor.screenChanges(game);
        assertFalse(cursor.freed());
    }
}
