package org.kylebeep.legacyconnector.core.drive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.drive.DriveEngine.Script;
import org.kylebeep.legacyconnector.core.drive.DriveEngine.Step;

class DriveEngineTest {
    private final List<String> done = new ArrayList<>();

    private Step step(String name, boolean player, boolean keep, int wait) {
        return new Step(name, player, keep, wait, x -> done.add(name));
    }

    private static Script script(String id) {
        return new Script(new DrivePlan.Subject("m", DrivePlan.Kind.BLOCK, id, id, 0));
    }

    private static int run(DriveEngine engine) {
        int ticks = 0;
        while (engine.tick()) ticks++;
        return ticks;
    }

    private DriveEngine engine(int places, int budget, List<Script> scripts, List<String> failed) {
        var it = scripts.iterator();
        return new DriveEngine(places, budget, i -> it.hasNext() ? it.next() : null, (s, step, t) -> failed.add(step));
    }

    @Test
    void thePlayerIsKeptByOneScriptUntilItLetsGo() {
        Script first = script("a").add(step("a-start", true, true, 3)).add(step("a-stop", true, false, 0));
        Script second = script("b").add(step("b-wait", false, false, 0)).add(step("b-use", true, false, 0));
        run(engine(2, 100, List.of(first, second), new ArrayList<>()));
        assertEquals(List.of("a-start", "b-wait", "a-stop", "b-use"), done);
    }

    @Test
    void aStepThatThrowsIsReportedAndTheRestStillRuns() {
        List<String> failed = new ArrayList<>();
        Script s = script("a").add(new Step("bad", true, true, 0, x -> {
            throw new IllegalStateException("no");
        })).add(step("next", false, false, 0));
        Script other = script("b").add(step("b-use", true, false, 0));
        run(engine(2, 100, List.of(s, other), failed));
        assertEquals(List.of("bad"), failed);
        assertTrue(done.containsAll(List.of("next", "b-use")));
    }

    @Test
    void stepsAddedComeFirstAndAStoppedScriptOnlyTidiesUp() {
        Script s = script("a").add(new Step("open", false, false, 0, x -> x.then(List.of(step("click", true, true, 0), step("close", true, false, 0)))))
                .add(new Step("give up", false, false, 0, Script::stop)).add(step("never", false, false, 0)).add(step("tidy", false, false, 0));
        run(engine(1, 100, List.of(s), new ArrayList<>()));
        assertEquals(List.of("click", "close", "tidy"), done);
    }

    @Test
    void noScriptStartsAfterTheBudget() {
        List<Script> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) many.add(script("s" + i).add(step("s" + i, false, false, 4)));
        DriveEngine engine = engine(1, 12, many, new ArrayList<>());
        run(engine);
        assertEquals(2, engine.started()); // each takes six ticks
        assertEquals(0, engine.abandoned());
    }

    @Test
    void aScriptThatNeverEndsIsCutOff() {
        Script endless = script("a");
        endless.add(new Step("again", false, false, 0, new DriveEngine.Action() {
            @Override
            public void run(Script x) {
                x.then(List.of(new Step("again", false, false, 0, this)));
            }
        }));
        DriveEngine engine = engine(1, 10, List.of(endless), new ArrayList<>());
        assertTrue(run(engine) < 2000);
        assertEquals(1, engine.abandoned());
    }
}
