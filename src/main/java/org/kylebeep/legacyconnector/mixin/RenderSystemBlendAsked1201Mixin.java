package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Blend1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Blend1201} what blending the game and the mods last asked for, so a 1.20.1 mod shader without blending does not leave it off for them. */
@Mixin(RenderSystem.class)
public abstract class RenderSystemBlendAsked1201Mixin {
    @Inject(method = "enableBlend", at = @At("HEAD"), require = 0)
    private static void legacyconnector$blendOn1201(CallbackInfo ci) {
        Blend1201.asked(true);
    }

    @Inject(method = "disableBlend", at = @At("HEAD"), require = 0)
    private static void legacyconnector$blendOff1201(CallbackInfo ci) {
        Blend1201.asked(false);
    }
}
