package org.kylebeep.legacyconnector.core.drive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.drive.DrivePlan.Kind;
import org.kylebeep.legacyconnector.core.drive.DrivePlan.Subject;

class DrivePlanTest {
    private static Subject block(String mod, String name, String cls, int untried) {
        return new Subject(mod, Kind.BLOCK, mod + ":" + name, cls, untried);
    }

    private static List<String> drain(DrivePlan plan) {
        List<String> out = new ArrayList<>();
        for (Subject s = plan.next(); s != null; s = plan.next()) out.add(s.id());
        return out;
    }

    @Test
    void oneOfEveryClassComesBeforeASecondOfAny() {
        DrivePlan plan = new DrivePlan(List.of(block("a", "x1", "X", 5), block("a", "x2", "X", 5), block("a", "y", "Y", 1), block("a", "z", "Z", 3)));
        assertEquals(List.of("a:x1", "a:z", "a:y", "a:x2"), drain(plan));
    }

    @Test
    void modsTakeTurnsByWhatTheyHaveHad() {
        DrivePlan plan = new DrivePlan(List.of(new Subject("big", Kind.ENTITY, "big:e", "E", 9), block("big", "b", "B", 1),
                block("small", "c1", "C", 1), block("small", "c2", "D", 1)));
        // an entity costs more than a block: the other mod gets two turns
        assertEquals(List.of("big:e", "small:c1", "small:c2", "big:b"), drain(plan));
        assertNull(plan.next());
    }

    @Test
    void theKindsOfAModShareItsTurns() {
        DrivePlan plan = new DrivePlan(List.of(block("m", "b1", "B1", 0), block("m", "b2", "B2", 0), block("m", "b3", "B3", 0),
                new Subject("m", Kind.ITEM, "m:i1", "I1", 0), new Subject("m", Kind.ITEM, "m:i2", "I2", 0),
                new Subject("m", Kind.ITEM, "m:i3", "I3", 0)));
        // two items cost what a block does
        assertEquals(List.of("m:b1", "m:i1", "m:i2", "m:b2", "m:i3", "m:b3"), drain(plan));
    }

    @Test
    void theOrderDoesNotDependOnTheOrderGiven() {
        List<Subject> a = List.of(block("m", "1", "P", 2), block("m", "2", "Q", 2), block("n", "3", "R", 0));
        List<Subject> b = new ArrayList<>(a);
        java.util.Collections.reverse(b);
        assertEquals(drain(new DrivePlan(a)), drain(new DrivePlan(b)));
    }

    @Test
    void whatWasNotReachedIsNamed() {
        DrivePlan plan = new DrivePlan(List.of(block("m", "1", "P", 2), block("m", "2", "Q", 1)));
        plan.next();
        assertEquals(1, plan.left());
        assertEquals(List.of("m: 1 of 2 not reached {BLOCK=1}"), plan.notReached());
    }
}
