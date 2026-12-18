package org.kylepitcock.legacyconnector.v1_16_5.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;

/** Forge 36 to 40's {@code IWeatherRenderHandler} (NeoForge: {@code DimensionSpecialEffects.renderSnowAndRain}); see {@link Sky1165}. */
@FunctionalInterface
public interface IWeatherRenderHandler1165 {
    void render(int ticks, float partialTicks, ClientLevel level, Minecraft minecraft, LightTexture lightmap, double x, double y, double z);
}
