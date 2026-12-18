package org.kylepitcock.legacyconnector.v1_16_5.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Forge 36 to 40's {@code IWeatherParticleRenderHandler} (NeoForge: {@code DimensionSpecialEffects.tickRain}); see {@link Sky1165}. */
@FunctionalInterface
public interface IWeatherParticleRenderHandler1165 {
    void render(int ticks, ClientLevel level, Minecraft minecraft, Camera camera);
}
