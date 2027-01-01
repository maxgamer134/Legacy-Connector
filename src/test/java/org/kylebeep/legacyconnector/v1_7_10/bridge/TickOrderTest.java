package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What the server sends in its n-th player tick after a client's message is handled after the client's own n-th tick, and nothing is lost or changes places. */
class TickOrderTest {
    private static final byte[] NOTHING = new byte[0];
    private final TickOrder.Server server = new TickOrder.Server();
    private final TickOrder.Client client = new TickOrder.Client();
    private final List<String> handled = new ArrayList<>();

    private void fromClient() {
        server.mark(client.mark());
    }

    private void clientTick() {
        client.playerTick();
        client.gameTick();
    }

    /** A message from inside the server's player tick. */
    private void fromTick(String name) {
        if (server.tell()) client.told(server.since(), server.ticks());
        outside(name);
    }

    private void outside(String name) {
        client.receive(NOTHING, () -> handled.add(name));
    }

    /** A mod counts to six on both sides from a key on, and the server then tells the client that it is over: any phase of the clocks, any frame time. */
    @Test
    void bothSidesCountTheClientIsFirst() {
        int early = 0;
        for (int frame : new int[] {7, 16, 33, 90, 130, 260}) {
            for (int phase = 0; phase < 50; phase++) {
                for (int key = 1; key < 50; key += 7) {
                    TickOrder.Server s = new TickOrder.Server();
                    TickOrder.Client c = new TickOrder.Client();
                    int[] ticks = {0, 0}, seen = {-1};
                    List<Runnable> toServer = new ArrayList<>(), toClient = new ArrayList<>();
                    boolean pressed = false;
                    int clientDue = 0;
                    for (int ms = 0; ms < 1500; ms++) {
                        if (ms % frame == 0) {
                            List<Runnable> now = new ArrayList<>(toClient);
                            toClient.clear();
                            now.forEach(Runnable::run);
                            for (; clientDue <= ms; clientDue += 50) {
                                if (pressed) ticks[0]++;
                                c.playerTick();
                                c.gameTick();
                            }
                            if (!pressed && ms >= 300 + key) {
                                pressed = true;
                                int mark = c.mark();
                                toServer.add(() -> {
                                    s.mark(mark);
                                    ticks[1] = 1;
                                });
                            }
                        }
                        if (ms % 50 == phase) {
                            List<Runnable> now = new ArrayList<>(toServer);
                            toServer.clear();
                            now.forEach(Runnable::run);
                            s.tick();
                            if (ticks[1] > 0 && ticks[1]++ == 6) {
                                boolean tell = s.tell();
                                int since = s.since(), n = s.ticks();
                                toClient.add(() -> {
                                    if (tell) c.told(since, n);
                                    c.receive(NOTHING, () -> seen[0] = ticks[0]);
                                });
                            }
                        }
                    }
                    assertTrue(seen[0] >= 0, "never handled");
                    if (seen[0] < 6) early++;
                }
            }
        }
        assertEquals(0, early, "the server's word came before the client's own sixth tick");
    }

    @Test
    void waitsForTheTickAndEverythingWaitsBehindIt() {
        fromClient();
        server.tick();
        fromTick("one");
        outside("two");
        assertEquals(List.of(), handled);
        clientTick();
        assertEquals(List.of("one", "two"), handled);
        outside("three");
        assertEquals(List.of("one", "two", "three"), handled);
    }

    @Test
    void aClientThatIsAheadWaitsForNothing() {
        fromClient();
        clientTick();
        server.tick();
        fromTick("one");
        assertEquals(List.of("one"), handled);
    }

    @Test
    void withoutAMessageOfTheClientNothingIsComparedAndOnceATickIsTold() {
        server.tick();
        assertFalse(server.tell());
        fromClient();
        assertFalse(server.tell(), "outside a tick");
        server.tick();
        assertTrue(server.tell());
        assertFalse(server.tell());
        server.tick();
        assertTrue(server.tell());
    }

    /** A game tick without a player tick: the game is paused. */
    @Test
    void theWaitEndsByTheLimitAndNothingPilesUp() {
        fromClient();
        for (int i = 0; i < 60; i++) server.tick();
        fromTick("one");
        for (int i = 1; i < TickOrder.MOST; i++) client.gameTick();
        assertEquals(List.of(), handled);
        outside("two");
        client.gameTick();
        assertEquals(List.of("one", "two"), handled);
        server.tick();
        fromTick("three");
        assertEquals(3, handled.size(), "no second wait for the same difference");
        fromClient();
        server.tick();
        fromTick("four");
        assertEquals(3, handled.size(), "compared again from the next message on");
        clientTick();
        assertEquals(List.of("one", "two", "three", "four"), handled);
    }

    @Test
    void releaseAndForgetLoseNothing() {
        fromClient();
        server.tick();
        fromTick("one");
        outside("two");
        client.release();
        assertEquals(List.of("one", "two"), handled);
        server.tick();
        fromTick("three");
        assertEquals(2, handled.size());
        client.forget();
        assertEquals(List.of("one", "two", "three"), handled);
    }

    /** Whatever becomes of a message, or of its mark, the next one is compared as if nothing had happened. */
    @Test
    void lostMessagesShiftNothing() {
        for (int lost = 0; lost < 300; lost++) {
            client.mark();
            if (lost % 7 == 0) clientTick();
        }
        fromClient();
        server.tick();
        fromTick("one");
        assertEquals(List.of(), handled, "waits for the next tick");
        clientTick();
        assertEquals(List.of("one"), handled, "and no longer");
    }

    @Test
    void aMarkFromBeforeLostTicksIsNoMeasure() {
        int old = client.mark();
        client.forget();
        server.mark(old);
        server.tick();
        fromTick("one");
        assertEquals(List.of("one"), handled);
    }

    @Test
    void theClockIsNotComparedForEver() {
        fromClient();
        for (int i = 0; i < TickOrder.LONGEST; i++) server.tick();
        assertTrue(server.tell());
        server.tick();
        assertFalse(server.tell());
        for (int i = 0; i < 10; i++) server.tick();
        assertFalse(server.tell());
    }

    @Test
    void wrongNumbersFromAServerDoNotWait() {
        fromClient();
        int[][] wrong = {{5, 1}, {-1, 1}, {Integer.MAX_VALUE, 1}, {0, 0}, {0, -3}, {0, Integer.MAX_VALUE}};
        for (int[] w : wrong) {
            client.told(w[0], w[1]);
            outside("x");
        }
        assertEquals(wrong.length, handled.size());
    }

    @Test
    void aMessageAboutAnEntityIsHandledBeforeItGoes() {
        UUID uuid = new UUID(0x1234567890abcdefL, 0x8877665544332211L);
        fromClient();
        server.tick();
        fromTick("first");
        client.receive(new byte[] {1, 0, 0, 7, 9, 2}, () -> handled.add("about 1801"));
        outside("last");
        client.entityGoes(0x12345, uuid);
        assertEquals(List.of(), handled);
        client.entityGoes(0x709, uuid);
        assertEquals(List.of("first", "about 1801"), handled);
        clientTick();
        assertEquals(List.of("first", "about 1801", "last"), handled);
        assertTrue(TickOrder.names(new byte[] {(byte) 0x89, 0x0e}, 0x709, uuid));
        assertTrue(TickOrder.names(("a" + uuid).getBytes(java.nio.charset.StandardCharsets.UTF_8), 1, uuid));
        assertTrue(TickOrder.names(new byte[] {0x12, 0x34, 0x56, 0x78, (byte) 0x90, (byte) 0xab, (byte) 0xcd, (byte) 0xef}, 70000, uuid));
        assertFalse(TickOrder.names(new byte[] {1, 2, 3, 4, 5, 6, 7, 8}, 70000, uuid));
    }
}
