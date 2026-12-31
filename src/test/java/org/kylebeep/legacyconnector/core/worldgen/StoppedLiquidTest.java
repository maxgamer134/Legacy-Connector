package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** Generators set {@code scheduledUpdatesAreImmediate} while a liquid flows: left on by a stopped one, the ticks of the chunk's next generators were lost. */
class StoppedLiquidTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aStoppedRunTurnsImmediateUpdatesOffAgain() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty();
        var stop = new StoppedRun("the run");
        var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        assertThrows(StoppedRun.class, () -> old.mcc$building("a generator", () -> {
            old.scheduledUpdatesAreImmediate = true;
            throw stop;
        }));
        assertFalse(old.scheduledUpdatesAreImmediate);
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region);
        assertThrows(StoppedRun.class, () -> world.mcc$building("a generator", () -> {
            world.scheduledUpdatesAreImmediate = true;
            throw stop;
        }));
        assertFalse(world.scheduledUpdatesAreImmediate);
        world.mcc$building("a generator", () -> world.scheduledUpdatesAreImmediate = true);
        assertTrue(world.scheduledUpdatesAreImmediate, "a run that ends leaves it as the mod does");
    }
}
