package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.entity.monster.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code EntityLiving.despawnEntity} of 1.7.10 and 1.12.2: {@code (entityAge & 31) == 31}, and never for a mob that is kept. */
class DespawnAskTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onceInThirtyTwoTicksAndNeverBesideAPlayer() throws ReflectiveOperationException {
        var zombie = Allocated.of(Zombie.class);
        int asked = 0;
        for (int idle = 1; idle <= 320; idle++) {
            zombie.setNoActionTime(idle);
            if (DespawnAsk.due(zombie)) asked++;
        }
        assertEquals(10, asked);
        zombie.setNoActionTime(1); // what it is beside a player
        assertFalse(DespawnAsk.due(zombie));
        zombie.setNoActionTime(30); // counted up to 31 in the tick that asks
        assertTrue(DespawnAsk.due(zombie));
        zombie.setPersistenceRequired();
        assertFalse(DespawnAsk.due(zombie));
    }
}
