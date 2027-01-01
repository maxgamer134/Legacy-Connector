package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.entity.EntityHost1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.ItemHost1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.ProjectileHost1122;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyEntityHost;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyItemHost;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyProjectileHost;

/** Entity.onEntityUpdate of 1.7.10 and 1.12.2: {@code posY < -64} tells the entity that it fell out of the world. */
class OldVoidTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void theOldHeightCountsWhereTheLandEndsAboveIt() {
        for (int floor : new int[] {0, -32, -64}) {
            assertFalse(OldVoid.below(-64, floor), "floor " + floor);
            assertTrue(OldVoid.below(-64.01, floor), "floor " + floor);
        }
    }

    @Test
    void landThatGoesDeeperIsNoVoid() {
        assertFalse(OldVoid.below(-128, -128));
        assertTrue(OldVoid.below(-128.01, -128));
    }

    /** The test level begins at y -64, as the overworld does. */
    @Test
    void everyHostTellsItsEntity() throws ReflectiveOperationException {
        for (Class<?> type : new Class<?>[] {EntityHost1122.class, MobHost1122.class, ItemHost1122.class, ProjectileHost1122.class}) {
            var host = (Entity) Allocated.of(type);
            var legacy = new testmod1122.FallsOut1122(host);
            Allocated.set(host, type, "legacy", legacy);
            fall(host, () -> legacy.told);
        }
        for (Class<?> type : new Class<?>[] {LegacyEntityHost.class, LegacyMobHost.class, LegacyItemHost.class, LegacyProjectileHost.class}) {
            var host = (Entity) Allocated.of(type);
            var legacy = new testmod1710.FallsOut1710(host);
            Allocated.set(host, type, "legacy", legacy);
            fall(host, () -> legacy.told);
        }
    }

    private static void fall(Entity host, java.util.function.IntSupplier told) throws ReflectiveOperationException {
        Allocated.set(host, Entity.class, "level", (Level) BlocksLevel.of(Map.of()));
        String name = host.getClass().getName();
        Allocated.set(host, Entity.class, "position", new Vec3(0, -63.9, 0));
        host.checkBelowWorld();
        assertEquals(0, told.getAsInt(), name + " stands on the lowest layer");
        Allocated.set(host, Entity.class, "position", new Vec3(0, -70, 0));
        host.checkBelowWorld();
        assertEquals(1, told.getAsInt(), name + " at y -70");
    }
}
