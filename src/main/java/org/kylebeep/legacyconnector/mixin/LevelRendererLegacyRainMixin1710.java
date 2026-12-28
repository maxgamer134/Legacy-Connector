package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.LevelRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Legacy mods that replaced {@code Minecraft.entityRenderer} with a subclass (see {@link LegacyRendererOverrides}): the rain and snow go through its
 * {@code renderRainSnow}, which calls the modern weather as its {@code super}. A no-op without such a subclass.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererLegacyRainMixin1710 {
    @WrapMethod(method = "renderSnowAndRain", require = 0)
    private void legacyconnector$legacyRain(LightTexture light, float partialTick, double camX, double camY, double camZ, Operation<Void> original) {
        if (!LegacyRendererOverrides.rain(partialTick, () -> original.call(light, partialTick, camX, camY, camZ))) {
            original.call(light, partialTick, camX, camY, camZ);
        }
    }
}
