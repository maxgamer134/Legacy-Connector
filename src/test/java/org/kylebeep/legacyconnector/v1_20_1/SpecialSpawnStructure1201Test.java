package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.EntitySpawnReason;
import org.junit.jupiter.api.Test;

/**
 * Forge up to 1.19.2 posted {@code SpecialSpawn} (NeoForge's {@code FinalizeSpawnEvent} after the rename) from spawners and natural spawning, never for
 * the mobs a structure template places during chunk generation; 1.20.1 mods get every finalize event. A 1.18.2 handler that ran there deadlocked
 * world creation (a synchronous chunk load from a generation thread).
 */
class SpecialSpawnStructure1201Test {
    @Test
    void modsBeforeTheFinalizeEventDoNotSeeStructureSpawns() {
        for (String v : new String[] {"1.16.5", "1.17.1", "1.18.2", "1.19.2"}) {
            assertFalse(LoadGuard1201.specialSpawnPosted(v, EntitySpawnReason.STRUCTURE), v);
            assertTrue(LoadGuard1201.specialSpawnPosted(v, EntitySpawnReason.NATURAL), v);
            assertTrue(LoadGuard1201.specialSpawnPosted(v, EntitySpawnReason.SPAWNER), v);
        }
    }

    @Test
    void modsOfTheFinalizeEventSeeEverySpawn() {
        assertTrue(LoadGuard1201.specialSpawnPosted("1.20.1", EntitySpawnReason.STRUCTURE));
        assertTrue(LoadGuard1201.specialSpawnPosted("1.20.1", EntitySpawnReason.NATURAL));
    }
}
