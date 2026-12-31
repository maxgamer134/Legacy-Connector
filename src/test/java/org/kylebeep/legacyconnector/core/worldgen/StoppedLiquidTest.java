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
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(old, true);
            throw stop;
        }));
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$scheduledUpdatesAreImmediate(old));
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region);
        assertThrows(StoppedRun.class, () -> world.mcc$building("a generator", () -> {
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            throw stop;
        }));
        assertFalse(legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$scheduledUpdatesAreImmediate(world));
        world.mcc$building("a generator", () -> legacyconnector.v1_12_2.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(world, true));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$scheduledUpdatesAreImmediate(world), "a run that ends leaves it as the mod does");
    }

    /** A generator that fails is logged and the next one runs in the same world. */
    @Test
    void aFailedRunToo() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty();
        var failed = new IllegalStateException("the mod's own");
        var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        assertThrows(IllegalStateException.class, () -> old.mcc$building("a generator", () -> {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(old, true);
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$set$restoringBlockSnapshots(old, true);
            throw failed;
        }));
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$scheduledUpdatesAreImmediate(old));
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$restoringBlockSnapshots(old));
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region);
        assertThrows(IllegalStateException.class, () -> world.mcc$building("a generator", () -> {
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$set$restoringBlockSnapshots(world, true);
            throw failed;
        }));
        assertFalse(legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$scheduledUpdatesAreImmediate(world));
        assertFalse(legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$restoringBlockSnapshots(world));
    }
}
