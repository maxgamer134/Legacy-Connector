package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.StoppedTicks;

/** A mob whose every tick fails stands still, stays in the world and is saved ({@link StoppedTicks}). */
class StoppedMob1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
    }

    static int ticks;
    static boolean works;

    public static class Broken extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        public Broken(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }

        @Override
        public void onUpdate() {
            ticks++;
            if (!works) throw new IllegalStateException("a setting is missing");
        }
    }

    private static Entity mob(BlocksLevel level) throws Exception {
        return HostedMob1122.in(Broken.class, level).mcc$entity;
    }

    @Test
    void aMobWhoseTicksFailStandsStill() throws Exception {
        BlocksLevel level = BlocksLevel.of(Map.of()).withWorldData();
        ticks = 0;
        works = false;
        Entity host = mob(level);
        for (int i = 0; i < StoppedTicks.FAILURES + 50; i++) host.tick();
        assertFalse(host.isRemoved());
        assertEquals(StoppedTicks.FAILURES, ticks, "then the mod is not asked any more");
        assertTrue(host.shouldBeSaved());

        // loaded again in the same session: one try
        ticks = 0;
        Entity again = mob(level);
        again.setUUID(host.getUUID());
        for (int i = 0; i < 5; i++) again.tick();
        assertEquals(1, ticks);

        // at the next start, when what was missing is there, it goes on
        org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
        ticks = 0;
        works = true;
        Entity next = mob(level);
        next.setUUID(host.getUUID());
        for (int i = 0; i < 5; i++) next.tick();
        assertEquals(5, ticks);
    }

    @Test
    void itCanStillDie() throws Exception {
        BlocksLevel level = BlocksLevel.of(Map.of()).withWorldData();
        works = false;
        var host = (net.minecraft.world.entity.LivingEntity) mob(level);
        for (int i = 0; i < StoppedTicks.FAILURES; i++) host.tick();
        host.invulnerableTime = 5;
        host.tick();
        assertEquals(4, host.invulnerableTime, "the next blow counts");
        host.setHealth(0);
        for (int i = 0; i < 19; i++) host.tick();
        assertFalse(host.isRemoved());
        host.tick();
        assertTrue(host.isRemoved());
    }
}
