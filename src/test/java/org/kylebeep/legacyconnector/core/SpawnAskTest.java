package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import net.minecraft.world.entity.EntitySpawnReason;
import org.junit.jupiter.api.Test;

/** A mod's spawn rule is asked for the spawns the old game had, not when a mob is put down, summoned or bred (Carry On asks with type EVENT). */
class SpawnAskTest {
    @Test
    void onlyTheSpawnersOfTheOldGameAsk() {
        var asked = EnumSet.noneOf(EntitySpawnReason.class);
        for (EntitySpawnReason type : EntitySpawnReason.values()) if (SpawnAsk.due(type)) asked.add(type);
        assertEquals(EnumSet.of(EntitySpawnReason.NATURAL, EntitySpawnReason.CHUNK_GENERATION, EntitySpawnReason.SPAWNER, EntitySpawnReason.TRIAL_SPAWNER), asked);
    }
}
