package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.LegacySearches.Action;

/** What the packets and clicks of one player may load together. */
class PlayerLoadsTest {
    private long now = 5_000;
    private final PlayerLoads player = new PlayerLoads("Tester", () -> now);

    private int greedy(Action kind) {
        return LegacySearches.<Integer>action(kind, player, PlayerLoadsTest::takeAll);
    }

    private static int takeAll() {
        int got = 0;
        while (got < 10_000 && LegacySearches.take()) got++;
        return got;
    }

    @Test
    void aWindowSlides() {
        var window = new PlayerLoads.Window(3, 100);
        assertTrue(window.take(0));
        assertTrue(window.take(40));
        assertTrue(window.take(80));
        assertFalse(window.take(99));
        assertTrue(window.take(100)); // the one at 0 is out
        assertFalse(window.take(139));
        assertTrue(window.take(140));
        assertTrue(window.take(1_000));
        assertTrue(window.take(1_000));
        assertTrue(window.take(1_000));
        assertFalse(window.take(1_000));
    }

    @Test
    void theFirstRequestAfterJoiningGetsAllOfIt() {
        assertEquals(Action.REQUEST.chunks, greedy(Action.REQUEST));
    }

    @Test
    void theSpawnPlaceOfAJoiningPlayerIsNotCounted() {
        LegacySearches.<Integer>action(Action.REQUEST, PlayerLoadsTest::takeAll);
        assertEquals(Action.REQUEST.chunks, greedy(Action.REQUEST));
    }

    @Test
    void packetsAndClicksInARowShareTheWindow() {
        int clicks = 0;
        for (int i = 0; i < 100; i++, now += 50) clicks += greedy(i % 2 == 0 ? Action.CLICK : Action.REQUEST);
        assertEquals(PlayerLoads.CHUNKS, clicks); // five seconds of a client that sends one every tick
        now += PlayerLoads.MILLIS;
        assertEquals(PlayerLoads.CHUNKS, greedy(Action.REQUEST));
    }

    @Test
    void anotherPlayerHasAnotherWindow() {
        greedy(Action.REQUEST);
        assertEquals(0, greedy(Action.REQUEST));
        var other = new PlayerLoads("Other", () -> now);
        assertEquals(Action.REQUEST.chunks, LegacySearches.<Integer>action(Action.REQUEST, other, PlayerLoadsTest::takeAll));
    }

    @Test
    void aTeleportStillWorksWhenThePacketsWindowIsUsedUpButNotWithoutEnd() {
        greedy(Action.REQUEST);
        int arrivals = 0;
        for (int i = 0; i < 10; i++) {
            arrivals += LegacySearches.<Integer>action(Action.REQUEST, player, () -> LegacySearches.<Integer>action(Action.ARRIVAL, PlayerLoadsTest::takeAll));
        }
        assertEquals(PlayerLoads.ARRIVAL_CHUNKS, arrivals);
        // a portal somebody walks into is nobody's request
        assertEquals(Action.ARRIVAL.chunks, LegacySearches.<Integer>action(Action.ARRIVAL, PlayerLoadsTest::takeAll));
    }

    private int search(Object generator, int x) {
        return LegacySearches.<Integer>action(Action.CLICK, player, () -> LegacySearches.<Integer>run(generator, "Stronghold", x, 0, true, PlayerLoadsTest::takeAll));
    }

    /** A client that throws eye after eye from new places: some whole searches, then none that loads until the minute is over; never one cut short by it. */
    @Test
    void searchesInARowHaveAWindowOfTheirOwn() {
        Object generator = new Object();
        greedy(Action.REQUEST);
        assertEquals(0, greedy(Action.CLICK), "the packets' window is used up");
        int all = 0;
        for (int i = 0; i < 20; i++, now += 500) {
            int got = search(generator, i * 10_000);
            assertTrue(got == LegacySearches.MAX_CHUNKS || got == 0, i + ": " + got);
            assertEquals(i < 4, got > 0, "search " + i);
            all += got;
        }
        assertEquals(PlayerLoads.SEARCH_CHUNKS, all);
        now += PlayerLoads.SEARCH_MILLIS;
        assertEquals(LegacySearches.MAX_CHUNKS, search(generator, 1_000_000));
    }

    @Test
    void aSearchThatHasBegunIsNotEndedByTheWindow() {
        player.searched(PlayerLoads.SEARCH_CHUNKS - 1);
        assertEquals(LegacySearches.MAX_CHUNKS, search(new Object(), 0));
        assertEquals(0, search(new Object(), 0));
    }

    @Test
    void aCommandAPacketRunsCountsAsThePlayers() {
        LegacySearches.<Integer>action(Action.REQUEST, player, () -> LegacySearches.<Integer>action(Action.REQUEST, PlayerLoadsTest::takeAll));
        assertEquals(0, greedy(Action.CLICK));
    }
}
