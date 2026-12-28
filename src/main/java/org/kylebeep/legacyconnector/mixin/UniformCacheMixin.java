package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.shaders.Shader;
import com.mojang.blaze3d.opengl.Uniform;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import org.kylebeep.legacyconnector.core.glsl.UniformCache;
import org.kylebeep.legacyconnector.v1_7_10.client.DrawStats;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A uniform of a fixed-function program is not sent again unchanged ({@link UniformCache}, off by default); uploads are counted ({@link DrawStats}). */
@Mixin(Uniform.class)
public abstract class UniformCacheMixin {
    @Shadow
    @Final
    private IntBuffer intValues;

    @Shadow
    @Final
    private FloatBuffer floatValues;

    @Shadow
    @Final
    private Shader parent;

    @Unique
    private UniformCache.Sent legacyconnector$sent;

    @Inject(method = "upload", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$unchanged(CallbackInfo ci) {
        boolean skip = false;
        if (UniformCache.ON) {
            if (legacyconnector$sent == null) legacyconnector$sent = new UniformCache.Sent();
            skip = legacyconnector$sent.skip(parent, intValues, floatValues);
        }
        if (DrawStats.ON) DrawStats.uniform(!skip);
        if (skip) ci.cancel();
        else if (UniformCache.ON) UniformCache.sending(true);
    }

    @Inject(method = "upload", at = @At("RETURN"), require = 0)
    private void legacyconnector$sentNow(CallbackInfo ci) {
        if (UniformCache.ON) UniformCache.sending(false);
    }

    /** Another location holds another value. */
    @Inject(method = "setLocation", at = @At("HEAD"), require = 0)
    private void legacyconnector$moved(int location, CallbackInfo ci) {
        legacyconnector$sent = null;
    }
}
