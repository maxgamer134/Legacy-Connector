package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's animal is told once that it has grown up, in the tick its age gets to 0. */
class GrowingUp1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Calf extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow {
        int grown;

        public Calf(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }

        @Override
        public void onGrowingAdult() {
            assertEquals(0, getGrowingAge());
            grown++;
        }
    }

    @Test
    void itIsToldOnce() throws ReflectiveOperationException {
        var calf = HostedMob1122.of(Calf.class);
        HostedMob1122.host(calf).still = true;
        calf.setGrowingAge(-2);
        calf.onLivingUpdate();
        assertEquals(-1, calf.getGrowingAge());
        assertEquals(0, calf.grown);
        calf.onLivingUpdate();
        assertEquals(1, calf.grown);
        calf.onLivingUpdate();
        assertEquals(1, calf.grown);
        calf.setGrowingAge(2);
        calf.onLivingUpdate();
        calf.onLivingUpdate();
        assertEquals(0, calf.getGrowingAge());
        assertEquals(1, calf.grown, "the wait after breeding ends without it");
    }
}
