package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The looting number a mod's {@code dropCustomDeathLoot} gets is the one of the death being handled, as handlers changed it, not the weapon's enchantment alone. */
class LootingOfADeath1201Test {
    @Test
    void theDeathsLevelIsPassedOn() {
        GameForTests.boot();
        DeathLooting1201.begin(null, null);
        try {
            int read = DeathLooting1201.read();
            DeathLooting1201.answer(read, read + 2);
            assertEquals(read + 2, Round9Compat.looting(null));
        } finally {
            DeathLooting1201.end();
        }
        assertEquals(0, Round9Compat.looting(null));
    }
}
