package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** The random source of a mod's {@code hurt} call is the enchantments' while that call runs, and no longer. */
class WearRandom1201Test {
    private final RandomSource levels = RandomSource.create(1), mods = RandomSource.create(2), inner = RandomSource.create(3);

    @Test
    void theModsRandomDecidesDuringItsCallOnly() {
        assertEquals(7, WearRandom1201.with(mods, () -> {
            assertSame(mods, WearRandom1201.insteadOf(levels));
            WearRandom1201.with(inner, () -> {
                assertSame(inner, WearRandom1201.insteadOf(levels));
                return 0;
            });
            assertSame(mods, WearRandom1201.insteadOf(levels));
            return 7;
        }));
        assertSame(levels, WearRandom1201.insteadOf(levels));
    }

    @Test
    void afterAFailureTheLevelsIsBack() {
        assertThrows(IllegalStateException.class, () -> WearRandom1201.with(mods, () -> {
            throw new IllegalStateException();
        }));
        assertSame(levels, WearRandom1201.insteadOf(levels));
        WearRandom1201.with(null, () -> {
            assertSame(levels, WearRandom1201.insteadOf(levels));
            return 0;
        });
    }
}
