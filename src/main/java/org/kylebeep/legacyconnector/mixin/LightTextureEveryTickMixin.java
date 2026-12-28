package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.kylebeep.legacyconnector.client.LightMapTicks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game's {@code tick} ends with the same mark; it is set first where a hosted mod needs it, as a performance mod may leave the tick out ({@link LightMapTicks}). */
@Mixin(LightTexture.class)
public abstract class LightTextureEveryTickMixin {
    @Shadow private boolean updateLightTexture;
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "tick", at = @At("HEAD"))
    private void legacyconnector$everyTick(CallbackInfo ci) {
        if (LightMapTicks.needed(minecraft.level)) updateLightTexture = true;
    }
}
