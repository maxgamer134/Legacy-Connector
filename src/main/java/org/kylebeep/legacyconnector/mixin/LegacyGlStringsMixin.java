package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Make immutable driver strings available to old mods whose lifecycle now runs on a loading worker. */
@Mixin(RenderSystem.class)
public abstract class LegacyGlStringsMixin {
    @Inject(method = "initRenderer", at = @At("RETURN"))
    private static void legacyconnector$captureGlStrings(int debugVerbosity, boolean debugSync, CallbackInfo ci) {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.mcc$captureDriverStrings();
        org.kylebeep.legacyconnector.core.glsl.GlslTranslator.offered(org.lwjgl.opengl.GL11C.glGetString(org.lwjgl.opengl.GL20C.GL_SHADING_LANGUAGE_VERSION));
    }
}
