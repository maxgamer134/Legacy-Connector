package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Forge 36 to 40's {@code ISkyRenderHandler} (NeoForge: {@code DimensionSpecialEffects.renderSky}); set on a dimension's effects ({@link Sky1165}). */
@FunctionalInterface
public interface ISkyRenderHandler1165 {
    void render(int ticks, float partialTicks, PoseStack pose, ClientLevel level, Minecraft minecraft);
}
