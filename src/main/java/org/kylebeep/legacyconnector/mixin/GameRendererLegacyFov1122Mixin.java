package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.kylebeep.legacyconnector.v1_12_2.client.SecondView1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the game looks through a 1.12.2 mod's entity (a security camera), its zoom is the one 1.12's renderer works out, with the mod's hooks in it. */
@Mixin(GameRenderer.class)
public abstract class GameRendererLegacyFov1122Mixin {
    @Shadow @Final Minecraft minecraft;
    @Shadow private float fov;
    @Shadow private float oldFov;

    @Inject(method = "tickFov", at = @At("TAIL"), require = 0)
    private void legacyconnector$legacyFov(CallbackInfo ci) {
        if (minecraft.getCameraEntity() instanceof Host1122) fov = SecondView1122.tickFov(oldFov, fov);
    }
}
