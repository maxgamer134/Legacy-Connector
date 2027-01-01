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

/** getStatistics of the old particle managers counted every particle; the game's own are drawn by the modern one now. */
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
            assertEquals("3", manager1122.getStatistics());
            assertEquals("3", renderer1710.getStatistics());
        }
    }
}
