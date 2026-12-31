package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Ledger;
import org.kylebeep.legacyconnector.core.problems.UnfinishedApiUser;

/** The stage the game is in, and the calls of unfinished API counted in each. */
class LedgerStageTest {
    private static final String KEY = "net.minecraft.Foo.bar()V";

    @BeforeEach
    @AfterEach
    void clear() {
        Degraded.reset();
        Degraded.setQuiet(true);
        for (Ledger l : Ledger.values()) LedgerSwitches.override(l, true);
    }

    private static void is(LedgerStage expected) {
        assertEquals(expected, LedgerStage.current());
    }

    // ------------------------------------------------------------------ the changes, by the game's own events

    @Test
    void aClientPlaysFromJoiningToLeavingAndAgainInTheNextWorld() {
        IEventBus game = BusBuilder.builder().build();
        LedgerStage.register(BusBuilder.builder().build(), game, Dist.CLIENT);
        is(LedgerStage.LOADING);
        LedgerStage.loadComplete();
        is(LedgerStage.OPENING);
        assertFalse(LedgerStage.played());
        for (int world = 0; world < 2; world++) {
            game.post(new ServerAboutToStartEvent(null));
            game.post(new ServerStartedEvent(null));
            is(LedgerStage.OPENING); // the integrated server is ready, its player is not in yet
            game.post(new ClientPlayerNetworkEvent.LoggingIn(null, null, null));
            is(LedgerStage.PLAYING);
            assertTrue(LedgerStage.played());
            game.post(new ClientPlayerNetworkEvent.LoggingOut(null, null, null));
            is(LedgerStage.OPENING);
            game.post(new ServerStoppingEvent(null));
            game.post(new ServerStoppedEvent(null));
            is(LedgerStage.OPENING);
        }
        // a server elsewhere: no server events here
        game.post(new ClientPlayerNetworkEvent.LoggingIn(null, null, null));
        is(LedgerStage.PLAYING);
        game.post(new ClientPlayerNetworkEvent.LoggingOut(null, null, null));
        is(LedgerStage.OPENING);
    }

    @Test
    void aDedicatedServerPlaysFromStartedToItsStop() {
        IEventBus game = BusBuilder.builder().build();
        LedgerStage.register(BusBuilder.builder().build(), game, Dist.DEDICATED_SERVER);
        LedgerStage.loadComplete();
        game.post(new ServerAboutToStartEvent(null));
        is(LedgerStage.OPENING);
        game.post(new ServerStartedEvent(null));
        is(LedgerStage.PLAYING);
        game.post(new ServerStoppingEvent(null));
        is(LedgerStage.OPENING);
    }

    @Test
    void aCrashedServerOnlyPostsStopped() {
        IEventBus game = BusBuilder.builder().build();
        LedgerStage.register(BusBuilder.builder().build(), game, Dist.DEDICATED_SERVER);
        game.post(new ServerAboutToStartEvent(null));
        game.post(new ServerStartedEvent(null));
        game.post(new ServerStoppedEvent(null));
        is(LedgerStage.OPENING);
    }

    @Test
    void theLateStopOfAnOlderServerDoesNotEndTheNewWorld() {
        Object first = new Object(), second = new Object();
        LedgerStage.loadComplete();
        LedgerStage.serverStarting(first);
        LedgerStage.clientJoined();
        LedgerStage.clientLeft();
        LedgerStage.serverStarting(second);
        LedgerStage.clientJoined();
        LedgerStage.serverStopped(first);
        is(LedgerStage.PLAYING);
        LedgerStage.serverStopped(second);
        is(LedgerStage.OPENING);
    }

    /** A pause posts nothing, so only a join or a stop may move the stage: loading that completes late does not end a world. */
    @Test
    void loadCompleteOnlyEndsLoading() {
        LedgerStage.clientJoined();
        LedgerStage.loadComplete();
        is(LedgerStage.PLAYING);
    }

    // ------------------------------------------------------------------ the counters

    private static Degraded.Entry entry(Category c, String key) {
        return Degraded.entry(c, Degraded.OTHER, key);
    }

    private static void counts(Degraded.Entry e, long loading, long opening, long playing) {
        assertEquals(java.util.List.of(loading, opening, playing),
                java.util.List.of(e.count(LedgerStage.LOADING), e.count(LedgerStage.OPENING), e.count(LedgerStage.PLAYING)));
        assertEquals(loading + opening + playing, e.count());
    }

    @Test
    void everyStageHasItsOwnExactCount() {
        for (int i = 0; i < 1000; i++) Ledgers.stub(KEY);
        LedgerStage.loadComplete();
        for (int i = 0; i < 77; i++) Ledgers.stub(KEY);
        LedgerStage.clientJoined();
        for (int i = 0; i < 13; i++) Ledgers.stub(KEY);
        LedgerStage.clientLeft();
        Ledgers.stub(KEY);
        LedgerStage.clientJoined(); // a second world goes on with the same count
        for (int i = 0; i < 7; i++) Ledgers.stub(KEY);
        Ledgers.flush();
        counts(entry(Category.STUB_HIT, KEY), 1000, 78, 20);
        assertArrayEquals(new long[] {1, 1098}, Degraded.totals(Category.STUB_HIT, null));
        Ledgers.flush();
        assertEquals(1098, entry(Category.STUB_HIT, KEY).count(), "a second flush adds nothing");
    }

    private static void whileLoading() {
        UnfinishedApiUser.whileLoading(KEY);
    }

    private static void whilePlaying() {
        UnfinishedApiUser.whilePlaying(KEY);
    }

    /** 1000 calls while loading: without a counter of its own, the next look at the stack would be at call 1024. */
    @Test
    void theFirstCallWhilePlayingKeepsItsOwnStack() {
        for (int i = 0; i < 1000; i++) whileLoading();
        LedgerStage.clientJoined();
        int before = Ledgers.walks;
        whilePlaying();
        assertEquals(1, Ledgers.walks - before);
        Degraded.Entry e = entry(Category.STUB_HIT, KEY);
        assertTrue(e.detail().contains("whileLoading") && !e.detail().contains("whilePlaying"), e.detail());
        assertTrue(e.playingDetail().contains("whilePlaying"), e.playingDetail());
        whileLoading();
        assertTrue(e.playingDetail().contains("whilePlaying"), "the first one stays");
    }

    /** The stack of the thread that writes the file must not pass for a caller's. */
    @Test
    void theFlushLeavesNoStack() {
        LedgerStage.clientJoined();
        Degraded.add(Category.STUB_HIT, Degraded.OTHER, KEY, 3, () -> "", LedgerStage.PLAYING.ordinal(), false);
        assertEquals("", entry(Category.STUB_HIT, KEY).playingDetail());
        whilePlaying();
        assertTrue(entry(Category.STUB_HIT, KEY).playingDetail().contains("whilePlaying"));
    }

    @Test
    void theDirectNotesOfMissingMembersCountPerStageToo() {
        UnfinishedApiUser.missingMember(KEY);
        LedgerStage.clientJoined();
        for (int i = 0; i < 3; i++) UnfinishedApiUser.missingMember(KEY);
        counts(entry(Category.SOFT_LINK, KEY), 1, 0, 3);
        assertTrue(entry(Category.SOFT_LINK, KEY).playingDetail().contains("missingMember"));
    }

    /** The names looked up and not found stay as they were: one sampler for the whole session. */
    @Test
    void otherCategoriesHaveNoStages() {
        for (int i = 0; i < 1000; i++) Ledgers.missName("ore", "x");
        LedgerStage.clientJoined();
        int before = Ledgers.walks;
        for (int i = 0; i < 5; i++) Ledgers.missName("ore", "x");
        assertEquals(0, Ledgers.walks - before);
        Ledgers.flush();
        assertEquals(1005, Degraded.count(Category.MISS_NAME, Degraded.OTHER, "ore x"));
    }

    @Test
    void keysOfTheLoadingGameDoNotCrowdOutThoseOfPlaying(@TempDir Path dir) throws Exception {
        for (int i = 0; i < Degraded.MAX_KEYS_PER_OWNER + 50; i++) Ledgers.stub("a.B.load" + i);
        LedgerStage.clientJoined();
        for (int i = 0; i < 5; i++) Ledgers.stub("a.B.play");
        for (int i = 0; i < 3; i++) Ledgers.stub("a.B.load249"); // was past the limit while loading
        Path f = dir.resolve("d.txt");
        Degraded.setFileForTests(f);
        Degraded.writeFile("test");
        String text = Files.readString(f);
        assertTrue(text.contains("      a.B.play x5: [playing 5, other calls not kept]"), text);
        assertTrue(text.contains("      a.B.load249 x3: [playing 3, other calls not kept]"), text);
        assertTrue(text.contains("      a.B.load0 x1: [playing 0, opening a world 0, loading 1]"), text);
        // the old numbers: 200 kept, one for the rest, every call once
        assertArrayEquals(new long[] {Degraded.MAX_KEYS_PER_OWNER + 1, Degraded.MAX_KEYS_PER_OWNER + 58}, Degraded.totals(Category.STUB_HIT, null));
    }

    @Test
    void theKeysOfPlayingAreBoundedToo() {
        for (int i = 0; i < Degraded.MAX_KEYS_PER_OWNER; i++) Ledgers.stub("a.B.load" + i);
        LedgerStage.clientJoined();
        for (int i = 0; i < Ledgers.MAX_SAMPLED_KEYS + 500; i++) Ledgers.stub("a.B.play" + i);
        Ledgers.flush();
        assertEquals(Degraded.MAX_KEYS_PER_OWNER, Degraded.distinct(Category.STUB_HIT, Degraded.OTHER));
        assertEquals(Degraded.MAX_KEYS_PER_OWNER + Ledgers.MAX_SAMPLED_KEYS + 500, Degraded.totals(Category.STUB_HIT, null)[1], "every call counts");
    }

    @Test
    void threadsLoseNoCallAcrossAChangeOfStage() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        for (int t = 0; t < 8; t++) {
            pool.submit(() -> {
                for (int i = 0; i < 20_000; i++) {
                    Ledgers.stub(KEY);
                    if (i % 5000 == 0) Ledgers.flush();
                }
            });
        }
        LedgerStage.loadComplete();
        LedgerStage.clientJoined();
        LedgerStage.clientLeft();
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        Ledgers.flush();
        assertEquals(160_000, Degraded.totals(Category.STUB_HIT, null)[1]);
    }

    @Test
    void theFileSaysHowOftenInEachStageAndShowsBothStacks(@TempDir Path dir) throws Exception {
        whileLoading();
        LedgerStage.clientJoined();
        whilePlaying();
        whilePlaying();
        Path f = dir.resolve("d.txt");
        Degraded.setFileForTests(f);
        Degraded.writeFile("test");
        String text = Files.readString(f);
        assertTrue(text.contains("      " + KEY + " x3: [playing 2, opening a world 0, loading 1]"), text);
        int label = text.indexOf("          first call while playing:");
        assertTrue(label > text.indexOf("whileLoading") && text.indexOf("whilePlaying") > label, text);
    }
}
