package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class PacedTicksTest {
    private static PacedTicks heard() {
        PacedTicks t = new PacedTicks();
        t.clientTick();
        assertEquals(1, t.serverTick());
        return t;
    }

    @Test
    void aClientThatNeverToldOfATickIsNotWaitedFor() {
        PacedTicks t = new PacedTicks();
        for (int i = 0; i < 100; i++) assertEquals(1, t.serverTick());
        assertEquals(0, t.beforeMessage());
    }

    @Test
    void oneForOne() {
        PacedTicks t = heard();
        for (int i = 0; i < 1200; i++) {
            t.clientTick();
            assertEquals(1, t.serverTick());
        }
        assertEquals(0, t.due());
    }

    @Test
    void severalPacketsInOneServerTickAreSeveralTicksAndNoneIsNone() {
        PacedTicks t = heard();
        assertEquals(0, t.serverTick());
        assertEquals(0, t.serverTick());
        for (int i = 0; i < 3; i++) t.clientTick();
        assertEquals(3, t.serverTick());
        assertEquals(0, t.due());
    }

    /** The Sentry suit: the client counts on after its message, and the server must not count further than the client has. */
    @Test
    void afterAMessageTheServerIsNeverAheadOfTheClient() {
        for (long seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            PacedTicks t = heard();
            int client = 0;
            int server = 0;
            int total = 0;
            int serverTicks = 0;
            int silentFor = 0;
            for (int step = 0; step < 4000; step++) {
                int what = random.nextInt(20);
                if (what < 9) {
                    t.clientTick();
                    client++;
                    silentFor = 0;
                } else if (what < 18) {
                    int now = t.serverTick();
                    serverTicks++;
                    total += now;
                    silentFor++;
                    server += now;
                    // a client silent for more than ten ticks is the one exception
                    if (now > 0 && server > client) {
                        assertTrue(silentFor > PacedTicks.MOST, "seed " + seed + " step " + step);
                        client = server;
                    }
                } else {
                    total += t.beforeMessage();
                    client = 0;
                    server = 0;
                }
                assertTrue(total <= serverTicks + 1, "more ticks than the server made");
            }
        }
    }

    /** A held key that sends a message in every tick, with the server's tick always between the message and the client's next tick. */
    @Test
    void messagesInEveryTickStarveNobody() {
        PacedTicks t = heard();
        int ticks = 0;
        for (int i = 0; i < 1200; i++) {
            t.clientTick();
            ticks += t.beforeMessage();
            ticks += t.serverTick();
        }
        assertTrue(Math.abs(ticks - 1200) <= 1, "ticks " + ticks);
    }

    @Test
    void theTicksBeforeAMessageComeBeforeIt() {
        PacedTicks t = heard();
        t.clientTick();
        assertEquals(1, t.beforeMessage());
        assertEquals(-1, t.due());
        assertEquals(0, t.serverTick()); // it had this one
        t.clientTick();
        assertEquals(1, t.serverTick());
    }

    @Test
    void overAMinuteTheNumberIsTheServersWithAnUnsteadyClient() {
        for (long seed = 0; seed < 100; seed++) {
            Random random = new Random(seed);
            PacedTicks t = heard();
            int ticks = 0;
            int waiting = 0;
            for (int i = 0; i < 1200; i++) {
                waiting++;
                if (random.nextInt(3) > 0) {
                    while (waiting > 0) {
                        t.clientTick();
                        waiting--;
                    }
                }
                ticks += t.serverTick();
                if (random.nextInt(50) == 0) ticks += t.beforeMessage();
            }
            assertTrue(Math.abs(ticks - 1200) <= PacedTicks.MOST, "seed " + seed + ": " + ticks);
            assertEquals(1200, ticks + t.due(), "seed " + seed);
        }
    }

    @Test
    void aClientThatHangsGetsTheServersTicks() {
        PacedTicks t = heard();
        int ticks = 0;
        for (int i = 0; i < 60; i++) ticks += t.serverTick();
        assertEquals(60, ticks);
        for (int i = 0; i < 10; i++) t.clientTick(); // it catches up: these were had
        assertEquals(1, t.serverTick());
        for (int i = 0; i < 100; i++) {
            t.clientTick();
            assertEquals(1, t.serverTick());
        }
    }

    @Test
    void tooManyPacketsHurryNothing() {
        PacedTicks t = heard();
        int ticks = 0;
        for (int i = 0; i < 1200; i++) {
            for (int j = 0; j < 50; j++) t.clientTick();
            ticks += t.beforeMessage();
            for (int j = 0; j < 50; j++) t.clientTick();
            ticks += t.serverTick();
        }
        assertTrue(ticks <= 1201, "ticks " + ticks);
    }

    @Test
    void holdingPacketsBackGivesNoMoreThanTheServerMade() {
        PacedTicks t = heard();
        int ticks = 0;
        for (int i = 0; i < 1200; i++) {
            if (i % 9 == 8) for (int j = 0; j < 40; j++) t.clientTick();
            ticks += t.serverTick();
        }
        assertTrue(ticks <= 1200 && ticks >= 1190, "ticks " + ticks);
    }
}
