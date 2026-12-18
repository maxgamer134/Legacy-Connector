package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Forge 36 to 40's {@code ICloudRenderHandler} (NeoForge: {@code DimensionSpecialEffects.renderClouds}); see {@link Sky1165}. */
@FunctionalInterface
public interface ICloudRenderHandler1165 {
    void render(int ticks, float partialTicks, PoseStack pose, ClientLevel level, Minecraft minecraft, double viewX, double viewY, double viewZ);
}
