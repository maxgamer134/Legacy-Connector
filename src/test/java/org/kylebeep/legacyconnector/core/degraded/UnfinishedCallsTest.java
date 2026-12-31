package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Ledger;

/** What the report says about unfinished API that was called while playing. */
class UnfinishedCallsTest {
    @BeforeEach
    @AfterEach
    void clear() {
        Degraded.reset();
        Degraded.setQuiet(true);
        for (Ledger l : Ledger.values()) LedgerSwitches.override(l, true);
    }

    private static void calls(String owner, String key, int n) {
        for (int i = 0; i < n; i++) Degraded.note(Category.STUB_HIT, owner, key, "");
    }

    /** Without the callers: here they are JUnit's, as the frames of this package are left out of every stack. */
    private static List<String> lines(int mods, int members) {
        return UnfinishedCalls.lines(mods, members, UnfinishedMarks.NONE).stream().map(l -> l.replaceFirst("; first from .*$", "")).toList();
    }

    private static String text(int mods, int members) {
        return String.join("\n", lines(mods, members));
    }

    @Test
    void theMostCalledComeFirstAndCallsWhileLoadingAloneAreLeftOut() {
        calls("alpha", "net.minecraft.world.World.onlyLoading()V", 500);
        calls("alpha", "net.minecraft.world.World.getFoo(Lnet/minecraft/block/Block;[[IZ)V", 4);
        LedgerStage.clientJoined();
        calls("alpha", "net.minecraft.world.World.getFoo(Lnet/minecraft/block/Block;[[IZ)V", 2);
        calls("alpha", "net.minecraft.item.Item$Inner.often()V", 3);
        calls("beta", "a.B.c()V", 9);
        calls("beta", "a.B.once()V", 1);
        List<String> l = lines(20, 10);
        assertTrue(l.get(0).startsWith(UnfinishedCalls.SECTION + " (written "), l.get(0));
        String all = String.join("\n", l);
        assertTrue(all.contains("A call does not prove a visible fault"), all);
        assertFalse(all.contains("onlyLoading"), all);
        int beta = l.indexOf("  beta: 10 calls, 2 different"), alpha = l.indexOf("  alpha: 5 calls, 2 different");
        assertTrue(beta > 0 && alpha > beta, all);
        assertEquals(List.of("    9 x B.c()", "    1 x B.once()"), l.subList(beta + 1, alpha));
        assertEquals(List.of("    3 x Item.Inner.often()", "    2 x World.getFoo(Block, int[][], boolean), and 4 x at other times"), l.subList(alpha + 1, alpha + 3));
    }

    @Test
    void whatTheLimitsLeaveOutIsCounted() {
        LedgerStage.clientJoined();
        for (int m = 0; m < 5; m++) for (int k = 0; k < 4; k++) calls("mod" + m, "a.B.k" + k + "()V", 1);
        String all = text(3, 2);
        assertTrue(all.contains("  mod2: 4 calls, 4 different\n    1 x B.k0()\n    1 x B.k1()\n    and 2 more\n  and 2 more mods\n"), all);
        assertFalse(all.contains("mod3"), all);
    }

    @Test
    void callsWhoseNamesWereNotKeptAreCountedToo() {
        LedgerStage.clientJoined();
        for (int i = 0; i < 2 * Degraded.MAX_KEYS_PER_OWNER + 7; i++) calls("big", "a.B.k" + i + "()V", 1);
        String all = text(20, 1);
        assertTrue(all.contains("  big: 407 calls, 400 or more different\n    1 x B.k0()\n    and 399 more\n    and 7 calls of others past the limit, whose names were not kept\n"), all);
    }

    @Test
    void itSaysWhyItIsEmpty() {
        assertTrue(text(9, 9).contains("No world was played yet"), text(9, 9));
        calls("alpha", "a.B.c()V", 1);
        LedgerStage.clientJoined();
        assertTrue(text(9, 9).contains("No such call was seen."), text(9, 9));
        assertFalse(text(9, 9).contains("diag.census"), text(9, 9));
        LedgerSwitches.override(Ledger.CENSUS, false);
        assertTrue(text(9, 9).contains("diag.census is switched off"), text(9, 9));
    }

    @Test
    void itNamesTheFirstClassOfTheStackThatIsNotTheGames() {
        assertEquals("some.mod.Tile.update(Tile.java:12)", UnfinishedCalls.caller("  at org.kylebeep.legacyconnector.core.synth.Synth.stub(Synth.java:32)\n"
                + "  at legacyconnector_synth.v1_7_10.net.minecraft.world.World.getFoo(Unknown Source)\n  at some.mod.Tile.update(Tile.java:12)\n  at some.mod.Other.x(Other.java:1)"));
        assertNull(UnfinishedCalls.caller(""));
        LedgerStage.clientJoined();
        calls("alpha", "a.B.c()V", 1);
        String first = UnfinishedCalls.lines(9, 9, UnfinishedMarks.NONE).stream().filter(l -> l.startsWith("    1 x B.c()")).findFirst().orElseThrow();
        assertTrue(first.startsWith("    1 x B.c(); first from "), first);
        assertNull(UnfinishedCalls.caller("  at net.minecraft.world.level.Level.tick(Level.java:1)"));
    }

    @Test
    void aKeyThatIsNoMemberStaysAsItIs() {
        for (String k : List.of("ListenerList.register", "a.B.c(Lbroken", "a.B.c(Q)V", "(I)V", "a.B.c(I")) assertEquals(k, UnfinishedCalls.readable(k));
        assertEquals("B.c()", UnfinishedCalls.readable("a.B.c()V"));
    }

    /** Only the heading is in the first column, and nothing in it looks like a jar or another section to the tools that read the report. */
    @Test
    void theToolsThatReadTheReportAreNotMisled() {
        LedgerStage.clientJoined();
        calls("x.jar  [1.7.10]", "a.B.c()V", 1);
        calls("(other)", "a.B.c()V", 1);
        List<String> l = UnfinishedCalls.reportLines();
        for (String line : l.subList(1, l.size())) assertTrue(line.startsWith("  "), line);
        String all = String.join("\n", l);
        assertFalse(all.contains("Runtime problems") || all.contains("Runtime diagnostics ledgers") || l.get(0).contains(".jar"), all);
        assertTrue(all.contains("  (mod not known): 1 call, 1 different"), all);
        assertTrue(UnfinishedCalls.summaryLines().size() <= l.size());
    }
}
