package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReplacedScreensTest {
    private final ReplacedScreens<String> screens = new ReplacedScreens<>();

    @Test
    void aFailedReplacementGivesWayToTheScreenItReplacedOnce() {
        var opening = screens.begin(() -> "mod list");
        screens.replaces("better mod list", screens.announced());
        screens.end(opening);
        assertNull(screens.announced());
        assertEquals("mod list", screens.failed("better mod list"));
        assertNull(screens.failed("better mod list"));
    }

    @Test
    void aScreenNoModPutInAnothersPlaceHasNothingToGoBackTo() {
        screens.replaces("manual", screens.announced());
        assertNull(screens.failed("manual"));
    }

    @Test
    void theReplacedScreenComesBackWithoutAskingTheMods() {
        StringBuilder opened = new StringBuilder();
        screens.restore("mod list", s -> {
            assertTrue(screens.restoring(s));
            opened.append(s);
        });
        assertEquals("mod list", opened.toString());
        assertFalse(screens.restoring("mod list"));
    }

    @Test
    void aRefusalBelongsToTheAnnouncementItWasMadeIn() {
        var outer = screens.begin(() -> "a");
        var inner = screens.begin(() -> "b");
        screens.refuse();
        screens.end(inner);
        assertTrue(inner.refused());
        assertFalse(outer.refused());
        assertEquals("a", screens.announced().get());
        screens.end(outer);
    }
}
