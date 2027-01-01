package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SmokeParticle;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/**
 * getStatistics of the game's old particle manager counted every particle; the game's own are drawn by the modern one now. Each is counted once, and a manager
 * that a mod makes for itself counts its own only.
 */
class ParticleCountTest {
    @Test
    void theGamesParticlesAreCounted() throws ReflectiveOperationException {
        GameForTests.boot();
        var engine = Allocated.of(ParticleEngine.class);
        Allocated.set(engine, ParticleEngine.class, "particles", Map.of(ParticleRenderType.PARTICLE_SHEET_OPAQUE,
                new ArrayDeque<>(List.of(Allocated.of(SmokeParticle.class), Allocated.of(SmokeParticle.class), Allocated.of(SmokeParticle.class)))));
        var manager1122 = new legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager(null, null);
        var renderer1710 = new legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer(null, null);
        try (var game = new RunningGame()) {
            Allocated.set(game.minecraft, Minecraft.class, "particleEngine", engine);
            assertEquals("0", manager1122.getStatistics(), "a mod's own manager holds none of them");
            assertEquals("0", renderer1710.getStatistics(), "a mod's own renderer holds none of them");
            var game1122 = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            var before = game1122.effectRenderer;
            Allocated.set(game1122, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class, "effectRenderer", manager1122);
            try {
                assertEquals("3", manager1122.getStatistics());
            } finally {
                Allocated.set(game1122, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class, "effectRenderer", before);
            }
            assertEquals("3", legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().effectRenderer.getStatistics());
        }
    }
}
