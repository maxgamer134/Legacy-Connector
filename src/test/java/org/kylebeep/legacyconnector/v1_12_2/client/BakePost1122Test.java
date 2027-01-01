package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;

class BakePost1122Test {
    private final List<String> seen = new ArrayList<>();
    private boolean there;
    /** The game's thread: what runs outside it is seen as such. */
    private final BiConsumer<String, Runnable> gameThread = (what, work) -> {
        seen.add("hop");
        there = true;
        work.run();
        there = false;
    };

    private void note(String what) {
        seen.add(what + (there ? "" : " on a worker"));
    }

    @Test
    void theCoremodsChangeRunsOnTheGamesThreadRightBeforeTheEvent() {
        BakePost1122.post(gameThread, () -> note("change"), () -> note("event"));
        assertEquals(List.of("hop", "change", "event"), seen);
    }

    @Test
    void theEventComesAfterAFailedChangeToo() {
        BakePost1122.post(gameThread, () -> {
            throw new IllegalStateException("test");
        }, () -> note("event"));
        assertEquals(List.of("hop", "event"), seen);
    }
}
