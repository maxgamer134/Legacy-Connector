package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.particles.ParticleTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 particles asked for by their number. */
class ParticlesByNumber1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    /** 1.12.2 registered one factory for both; the specks of the water are another one's. */
    @Test
    void theDarkSpecksAreTheTownAurasParticle() {
        assertSame(ParticleTypes.MYCELIUM, LegacyParticles1122.mcc$options(8));
        assertSame(ParticleTypes.MYCELIUM, LegacyParticles1122.mcc$options(22));
        assertSame(ParticleTypes.UNDERWATER, LegacyParticles1122.mcc$options(7));
    }
}
