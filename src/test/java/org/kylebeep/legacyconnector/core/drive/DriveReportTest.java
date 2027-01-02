package org.kylebeep.legacyconnector.core.drive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.degraded.Gaps;

class DriveReportTest {
    private static Throwable thrown(String... classes) {
        RuntimeException e = new RuntimeException("boom");
        StackTraceElement[] stack = new StackTraceElement[classes.length];
        for (int i = 0; i < classes.length; i++) stack[i] = new StackTraceElement(classes[i], "m", "F.java", 7);
        e.setStackTrace(stack);
        return e;
    }

    @Test
    void theSameFailureIsListedOnceWithACount() {
        DriveReport report = new DriveReport();
        String[] stack = {"net.minecraft.Thing", "com.example.Mod", "org.kylebeep.legacyconnector.core.Bridge"};
        String line = report.failed("ex", "ex:a", "place", thrown(stack));
        assertNotNull(line);
        assertTrue(line.startsWith("DRIVE FAILED ex ex:a place: java.lang.RuntimeException (boom), at net.minecraft.Thing.m:7"), line);
        assertTrue(line.contains("mod com.example.Mod.m:7") && line.contains("layer org.kylebeep.legacyconnector.core.Bridge.m:7"), line);
        assertNull(report.failed("ex", "ex:b", "use", thrown(stack)));
        assertEquals(1, report.failureCount());
        assertTrue(report.failureLines().get(0).endsWith("(x2)"));
    }

    @Test
    void theDriverIsNotOurFrameAndTheGameNotTheMods() {
        assertTrue(!DriveReport.ofOurs("org.kylebeep.legacyconnector.core.drive.DriveStage"));
        assertTrue(DriveReport.ofOurs("legacyconnector.v1_20_1.Thing"));
        assertTrue(!DriveReport.ofMod("net.neoforged.Bus") && !DriveReport.ofMod("java.util.List") && DriveReport.ofMod("shadow.mod.Block"));
    }

    @Test
    void triedSharesPerModAndTheNamesLeft() {
        Gaps.Hook use = new Gaps.Hook("a/B", "use", "()V", "override", "x", "ex");
        Gaps.Hook tick = new Gaps.Hook("a/B", "tick", "()V", "override", "x", "ex");
        Gaps.Hook listener = new Gaps.Hook("a/C", "on", "(La/E;)V", "listener", "net/neoforged/SomeEvent", "ex");
        Gaps.Result before = new Gaps.Result(List.of(), List.of(use, tick, listener), 4, 1);
        Gaps.Result after = new Gaps.Result(List.of(), List.of(tick, listener), 4, 2);
        List<String> out = DriveReport.tried(Map.of("ex", 4), before, after);
        assertEquals("marked methods that ran: 1 before, 2 after, of 4", out.get(0));
        assertEquals("  ex: 2 of 4 tried (50%), 1 before the drive", out.get(1));
        assertEquals("most frequent not tried: listener SomeEvent 1, tick 1", out.get(2));
    }

    @Test
    void whatSaysItIsMeantAndABareStacksOwnFaultAreSetAside() {
        DriveReport report = new DriveReport();
        assertEquals(null, report.failed("m", "m:x", "tick", new RuntimeException("Forcefully crashed the server.")));
        assertEquals(null, report.failed("m", "m:x", "use", new NullPointerException(
                "Cannot invoke \"NBT.get(String)\" because the return value of \"ItemStack.getTagCompound()\" is null")));
        assertEquals(2, report.setAside());
        assertEquals(0, report.failureCount());
        assertTrue(report.failed("m", "m:x", "use", new NullPointerException("because \"this.board\" is null")) != null);
    }

    @Test
    void commandsThatEndOrStallAServerAreLeftOut() {
        for (String word : new String[] {"crash", "kill", "killall", "kill_items", "stop", "restart", "hang", "lag", "profiler", "pregen"}) {
            assertTrue(DriveReport.harmfulWord(word), word);
        }
        for (String word : new String[] {"flag", "change", "skill", "list", "village"}) {
            assertTrue(!DriveReport.harmfulWord(word), word);
        }
    }

    @Test
    void aKindThatFlagsMostSaysNothingAboutItsSubjects() {
        DriveReport report = new DriveReport();
        report.observed("spawn egg", "a", "a:egg", "no entity appeared");
        for (int i = 0; i < 3; i++) report.observed("spawn egg", "a", "a:egg" + i, null);
        for (int i = 0; i < 4; i++) report.observed("tool", "a", "a:pick" + i, "slow");
        assertEquals(List.of("DRIVE CHECK spawn_egg: 1 of 4 flagged", "DRIVE NOEFFECT a a:egg spawn_egg: no entity appeared",
                "DRIVE CHECK tool: 4 of 4 flagged, left out: most are, so the check is wrong and not the mods"), report.noEffectLines());
        assertEquals(0, report.failureCount());
    }

    @Test
    void anAnimalTakenForAPlayerIsTheModsOwn() {
        DriveReport report = new DriveReport();
        assertNull(report.failed("ex", "ex:a", "effect on a pig", new ClassCastException("class net.minecraft.world.entity.animal.Pig cannot be cast to "
                + "class net.minecraft.world.entity.player.Player (net.minecraft)")));
        assertEquals(1, report.setAside());
    }

    @Test
    void aTickThatWritesToAGoneBlockIsSetAsideWithItsText() {
        DriveReport report = new DriveReport();
        Throwable gone = new IllegalArgumentException("Cannot set property BooleanProperty{name=powered} as it does not exist in Block{minecraft:air}");
        gone.setStackTrace(thrown("net.minecraft.Holder", "com.example.Scheduler").getStackTrace());
        String line = report.ticked("-", "level", "tick event", gone);
        assertTrue(line.startsWith("DRIVE set aside - level tick event: java.lang.IllegalArgumentException (Cannot set property"), line);
        assertTrue(line.endsWith(", mod com.example.Scheduler.m:7"), line);
        assertNull(report.ticked("-", "level", "tick event", gone));
        assertEquals(List.of(line), report.setAsideLines());
        assertEquals(0, report.failureCount());
        assertNotNull(report.ticked("-", "level", "tick event", new IllegalStateException("other")));
        assertEquals(1, report.failureCount());
    }
}
