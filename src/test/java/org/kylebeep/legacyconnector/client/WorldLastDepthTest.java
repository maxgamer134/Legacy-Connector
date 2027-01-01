package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Depth writes while the handlers of the world's last event draw: a shader pack leaves them off. */
class WorldLastDepthTest {
    private final List<String> log = new ArrayList<>();
    private boolean mask;

    private void draw(Runnable what) {
        WorldLastDepth.writing(() -> mask, on -> {
            mask = on;
            log.add("set " + on);
        }, what);
    }

    @Test
    void writesThatAPackLeftOffAreOnForTheHandlersAndOffAfter() {
        draw(() -> log.add("drawn, writes " + mask));
        assertEquals(List.of("set true", "drawn, writes true", "set false"), log);
    }

    @Test
    void withoutAPackNothingIsSet() {
        mask = true;
        draw(() -> log.add("drawn, writes " + mask));
        assertEquals(List.of("drawn, writes true"), log);
    }

    @Test
    void aHandlerThatThrowsLeavesThemAsTheyWere() {
        assertThrows(IllegalStateException.class, () -> draw(() -> {
            throw new IllegalStateException();
        }));
        assertEquals(List.of("set true", "set false"), log);
    }
}
