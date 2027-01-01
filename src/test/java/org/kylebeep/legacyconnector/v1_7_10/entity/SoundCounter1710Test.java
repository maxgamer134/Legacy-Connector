package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Monsters1710;

/** {@code livingSoundTime}, the counter to the next sound a mob makes by itself, is the one the game counts. */
class SoundCounter1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theGameCountsIt() throws ReflectiveOperationException {
        var mob = HostedMob1710.in(Monsters1710.Zombie.class, BlocksLevel.of(Map.of()).withWorldData());
        var host = (net.minecraft.world.entity.Mob) mob.mcc$entity;
        host.ambientSoundTime = 41;
        assertEquals(41, EntityLiving.mcc$get$livingSoundTime(mob));
        EntityLiving.mcc$set$livingSoundTime(mob, -80); // silent for the next four seconds
        assertEquals(-80, host.ambientSoundTime);
    }
}
