package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Ledger;

/** The members a jar refers to, joined with the calls that were counted. */
class UnfinishedMarksTest {
    private static final String AUDIT = "\"audit\":{\"classes\":3,\"kinds\":{\"call-to-stub\":[{\"member\":\"a.B.c()V\",\"sites\":1,\"examples\":[\"x\"]}]}}";
    private static final String OLD = "[{\"jar\":\"one.jar\",\"mc\":\"1.7.10\",\"mods\":[{\"id\":\"one\",\"name\":\"One\",\"version\":\"1\"}]," + AUDIT + "}]";
    private static final String NEW = "[{\"jar\":\"one.jar\",\"mc\":\"1.7.10\",\"mods\":[{\"id\":\"one\",\"name\":\"One\",\"version\":null}]," + AUDIT
            + ",\"unfinished\":{\"counted\":[\"net.minecraft.A.played(Lnet/minecraft/C;)V\",\"net.minecraft.A.loaded()V\",\"net.minecraft.A.never()V\",\"net.minecraft.A.foreign()V\"],"
            + "\"notCounted\":[\"net.minecraft.A.field:I\"]}},"
            + "{\"jar\":\"new.jar\",\"mc\":\"1.20.1\",\"mods\":[{\"id\":\"new\"}]," + AUDIT + ",\"unfinished\":{\"counted\":[\"net.minecraft.S.gone()V\"],\"notCounted\":[]}}]";
    private static final String REPORT = """
            Legacy Connector legacy mod report

            one.jar  [1.7.10, mcmod.info]
              mod one -> one  (One 1)
              0 unresolved link(s) - every legacy API reference links
              Synthesized legacy APIs (link, but have no behaviour yet) [5]
                - legacyconnector.v1_7_10.net.minecraft.A.foreign()V   <- m.X
                - legacyconnector_synth.v1_7_10.net.minecraft.A.field:I   <- m.X
                - legacyconnector_synth.v1_7_10.net.minecraft.A.loaded()V   <- m.X (+2 more)
                - legacyconnector_synth.v1_7_10.net.minecraft.A.never()V   <- m.X
                - legacyconnector_synth.v1_7_10.net.minecraft.A.played(Lnet.minecraft.C;)V   <- m.X
              Adapted to the shim's signature (real behaviour) [1]
                - legacyconnector.v1_7_10.net.minecraft.A.never()V   <- m.X

            two.jar  [1.7.10, mcmod.info]
              Synthesized legacy APIs (link, but have no behaviour yet) [1]
                - legacyconnector_synth.v1_7_10.net.minecraft.A.never()V   <- m.X
            """;

    @TempDir
    Path dir;

    @BeforeEach
    @AfterEach
    void clear() {
        Degraded.reset();
        Degraded.setQuiet(true);
        for (Ledger l : Ledger.values()) LedgerSwitches.override(l, true);
    }

    private UnfinishedMarks marks(String json) throws Exception {
        Path f = dir.resolve("audit.json");
        Files.writeString(f, json);
        return UnfinishedMarks.read(f);
    }

    private static void call(String owner, String key) {
        Degraded.note(Category.STUB_HIT, owner, key, "");
    }

    private static void play() {
        call("one", "net.minecraft.A.loaded()V");
        call("one", "net.minecraft.A.played(Lnet/minecraft/C;)V");
        LedgerStage.clientJoined();
        call("one", "net.minecraft.A.played(Lnet/minecraft/C;)V");
        call("two", "net.minecraft.A.foreign()V");
    }

    private static String behind(String report, String member) {
        String line = report.lines().filter(l -> l.contains(member)).findFirst().orElseThrow();
        int at = line.indexOf("   [");
        return at < 0 ? "" : line.substring(at + 3);
    }

    @Test
    void everyMemberOfTheListSaysWhenItWasCalled() throws Exception {
        play();
        String out = marks(NEW).mark(REPORT);
        assertEquals("[called while playing]", behind(out, "A.played("));
        assertEquals("[called, not while playing]", behind(out, "A.loaded("));
        assertEquals("[no call seen]", behind(out, "A.never("));
        assertEquals("[called while playing, by another mod]", behind(out, "A.foreign("));
        assertEquals("", behind(out, "A.field:"), "nobody counts a field");
        assertTrue(out.contains("loaded()V   <- m.X (+2 more)   [called"), out);
        // nothing else changes: not the other lists, not the jar without a list, not the line ends
        assertEquals(REPORT, out.replaceAll("   \\[(called|no call)[^\\]]*\\]", ""));
        assertEquals(4, out.split("\\[(called|no call)", -1).length - 1, out);
    }

    @Test
    void aSecondWritingReplacesTheMarks() throws Exception {
        UnfinishedMarks marks = marks(NEW);
        String first = marks.mark(REPORT);
        assertEquals("[no call seen]", behind(first, "A.played("));
        play();
        assertEquals(marks.mark(REPORT), marks.mark(first));
    }

    @Test
    void theFileOfAnOlderBuildGivesNoMarks() throws Exception {
        play();
        for (String json : List.of(OLD, "", "[]", "{}", "[{\"jar\":1")) {
            assertEquals(REPORT, marks(json).mark(REPORT), json);
            assertNull(marks(json).summary("one"), json);
        }
        assertSame(UnfinishedMarks.NONE, UnfinishedMarks.read(dir.resolve("none.json")));
    }

    @Test
    void theSectionSumsUpTheJar() throws Exception {
        play();
        assertEquals("of the 4 unfinished members its jar refers to: 2 called while playing, 1 only at other times, 1 with no call seen; 1 more (fields, constructors) are not counted",
                marks(NEW).summary("one"));
        String all = String.join("\n", UnfinishedCalls.reportLines(marks(NEW)));
        assertTrue(all.contains("  one: 1 call, 1 different\n    1 x A.played(C), and 1 x at other times"), all);
        assertTrue(all.contains("\n    of the 4 unfinished members"), all);
    }

    @Test
    void aSoftLinkOf1201CountsWithoutTheCensus() throws Exception {
        LedgerSwitches.override(Ledger.CENSUS, false);
        LedgerStage.clientJoined();
        Degraded.note(Category.SOFT_LINK, "new", "net.minecraft.S.gone()V", "m");
        assertEquals("of the 1 unfinished members its jar refers to: 1 called while playing, 0 only at other times, 0 with no call seen", marks(NEW).summary("new"));
        // without the census nobody knows about the others
        assertEquals(REPORT, marks(NEW).mark(REPORT));
        assertNull(marks(NEW).summary("one"));
    }

    @Test
    void aFullListDoesNotSayNever() throws Exception {
        for (int i = 0; i <= Degraded.MAX_KEYS_PER_OWNER; i++) call("one", "a.B.k" + i + "()V");
        assertEquals("[no call seen, but not every call was kept]", behind(marks(NEW).mark(REPORT), "A.never("));
    }

    @Test
    void aSuperCallIsTheMethodItself() throws Exception {
        assertEquals("net.minecraft.A.never()V", UnfinishedMarks.withoutReceiver("net.minecraft.A.never(Llegacyconnector/v1_7_10/net/minecraft/A;)V"));
        assertNull(UnfinishedMarks.withoutReceiver("net.minecraft.A.never(Lnet/minecraft/B;)V"));
        assertNull(UnfinishedMarks.withoutReceiver("net.minecraft.A.never()V"));
        assertNull(UnfinishedMarks.withoutReceiver("ListenerList.register"));
        LedgerStage.clientJoined();
        call("one", "net.minecraft.A.never(Llegacyconnector/v1_7_10/net/minecraft/A;)V");
        assertEquals("[called while playing]", behind(marks(NEW).mark(REPORT), "A.never("));
    }
}
