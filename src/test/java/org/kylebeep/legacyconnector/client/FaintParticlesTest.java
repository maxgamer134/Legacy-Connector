package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.particle.ParticleRenderType;
import org.kylebeep.legacyconnector.compat.IrisFixedState;
import org.junit.jupiter.api.Test;

/** Which of the game's sheets drew faint particles in which version (read in the particle engines and sheets of the originals). */
class FaintParticlesTest {
    private static final ParticleRenderType SHEET = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT, BLOCKS = ParticleRenderType.TERRAIN_SHEET;

    @Test
    void theTranslucentSheetOf1132To1165() {
        for (String version : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.16.1"}) {
            ParticleRenderType now = FaintParticles.sheet(version, SHEET);
            assertNotSame(SHEET, now, version);
            assertTrue(now.isTranslucent(), version);
        }
        for (String version : new String[] {"", "1.17.1", "1.18.2", "1.20.1"}) assertSame(SHEET, FaintParticles.sheet(version, SHEET), version);
    }

    @Test
    void theBlockSheetOf1132Alone() {
        assertNotSame(BLOCKS, FaintParticles.sheet("1.13.2", BLOCKS));
        assertSame(BLOCKS, FaintParticles.sheet("1.14.4", BLOCKS));
        assertSame(BLOCKS, FaintParticles.sheet("1.16.5", BLOCKS));
    }

    @Test
    void aClassIsWorkedOutOnce() {
        FaintParticles.Sheets own = FaintParticles.sheets(FaintParticlesTest.class); // of no hosted mod
        assertSame(SHEET, own.translucent());
        assertSame(BLOCKS, own.blocks());
        assertSame(own, FaintParticles.sheets(FaintParticlesTest.class));
    }

    @Test
    void theOtherSheetsStay() {
        for (ParticleRenderType type : new ParticleRenderType[] {ParticleRenderType.PARTICLE_SHEET_OPAQUE, ParticleRenderType.PARTICLE_SHEET_LIT,
                ParticleRenderType.CUSTOM, ParticleRenderType.NO_RENDER}) assertSame(type, FaintParticles.sheet("1.13.2", type));
    }

    @Test
    void aModsOwnTypeHandsItsLimitToThePackWhileTheEngineDrawsIt() {
        FaintParticles.ended();
        FaintParticles.ownType(0.004F);
        assertFalse(IrisFixedState.armed(), "outside the engine's drawing nothing would take it back");
        FaintParticles.next();
        assertFalse(IrisFixedState.armed());
        FaintParticles.ownType(0.004F);
        assertTrue(IrisFixedState.armed());
        FaintParticles.next();
        assertFalse(IrisFixedState.armed(), "the next type starts without it");
        FaintParticles.ownType(-1.0F);
        assertTrue(IrisFixedState.armed());
        FaintParticles.ended();
        assertFalse(IrisFixedState.armed());
    }

    @Test
    void theProgramHasTheLimit() throws IOException {
        String base = "/assets/legacyconnector/shaders/core/particle_alpha";
        assertTrue(text(base + ".json").contains("\"AlphaLimit\""));
        assertTrue(text(base + ".fsh").contains("color.a <= AlphaLimit"));
        assertEquals(1.0F / 255.0F, FaintParticles.LIMIT, 1e-7F);
    }

    private static String text(String path) throws IOException {
        try (var in = FaintParticlesTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
