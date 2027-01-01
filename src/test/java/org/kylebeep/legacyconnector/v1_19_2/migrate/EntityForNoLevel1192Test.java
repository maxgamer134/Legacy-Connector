package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Versions up to 1.19.2 made an entity from its type also when a mod gave no level. */
class EntityForNoLevel1192Test {
    @BeforeAll
    static void game() {
        GameForTests.entities();
    }

    @Test
    void aTypeMakesItsEntityForNoLevel() {
        var snowball = Entities1192.create(EntityType.SNOWBALL, null);
        assertNotNull(snowball);
        assertSame(EntityType.SNOWBALL, snowball.getType());
        assertNull(snowball.level());
    }

    @Test
    void aMobsGoalsMeasureNothingWithoutALevel() {
        assertSame(InactiveProfiler.INSTANCE, Entities1192.goalProfiler(null, () -> {
            throw new AssertionError("there is no level to ask");
        }).get());
    }
}
