package org.kylebeep.legacyconnector.core.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Whether the steps from every earlier number to today's fit together. */
class SaveChainTest {
    private static SaveStep step(int from, int to, String id) {
        return new SaveStep(from, to, id, draft -> {});
    }

    /** The layer's own steps: a number that was raised without a step fails here. */
    @Test
    void theLayersOwnChainIsComplete() {
        SaveChain chain = new SaveChain(SaveVersion.CURRENT, SaveVersion.STEPS);
        assertEquals(List.of(), chain.problems());
        for (int from = 0; from <= SaveVersion.CURRENT; from++) {
            int at = from;
            for (SaveStep step : chain.path(from)) {
                assertEquals(at, step.from());
                at = step.to();
            }
            assertEquals(SaveVersion.CURRENT, at);
        }
    }

    @Test
    void theOrderOfRegistrationDoesNotMatter() {
        SaveChain chain = new SaveChain(4, List.of(step(3, 4, "d"), step(0, 1, "a"), step(2, 4, "c"), step(1, 2, "b")));
        assertEquals(List.of("a", "b", "c"), chain.path(0).stream().map(SaveStep::id).toList());
        assertEquals(List.of("d"), chain.path(3).stream().map(SaveStep::id).toList());
        assertEquals(List.of(), chain.path(4));
    }

    private static void broken(String expected, int target, SaveStep... steps) {
        SaveChain chain = new SaveChain(target, List.of(steps));
        assertTrue(chain.problems().stream().anyMatch(p -> p.contains(expected)), chain.problems().toString());
        assertThrows(IllegalStateException.class, () -> chain.path(0));
    }

    @Test
    void whatDoesNotFitIsFound() {
        broken("gap: no step starts at 1", 3, step(0, 1, "a"), step(2, 3, "c"));
        // nothing leads to 1 any more, but a world of that build is there all the same
        broken("gap: no step starts at 1", 3, step(0, 2, "a"), step(2, 3, "c"));
        broken("double: a and b both start at 0", 1, step(0, 1, "a"), step(0, 1, "b"));
        broken("conflict: a and b both start at 0", 2, step(0, 1, "a"), step(0, 2, "b"), step(1, 2, "c"));
        broken("two steps are called a", 2, step(0, 1, "a"), step(1, 2, "a"));
        broken("leads past 1", 1, step(0, 2, "a"));
        broken("does not lead forward", 2, step(0, 1, "a"), step(1, 1, "b"));
        broken("starts below 0", 1, step(-1, 1, "z"), step(0, 1, "a"));
        broken("has no proper name", 1, step(0, 1, "C:/x"));
        broken("does nothing", 1, new SaveStep(0, 1, "a", null));
    }

    @Test
    void thereIsNoWayBack() {
        SaveChain chain = new SaveChain(1, List.of(step(0, 1, "a")));
        assertThrows(IllegalArgumentException.class, () -> chain.path(2));
        assertThrows(IllegalArgumentException.class, () -> chain.path(-1));
    }
}
