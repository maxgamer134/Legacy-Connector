package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.kylebeep.legacyconnector.core.glsl.UniformCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link UniformCache} (off by default) which program is really bound of uniform calls that are not its
 * programs' own, and of programs deleted or linked. */
@Mixin(GlStateManager.class)
public abstract class UniformCacheProgramMixin {
    @Inject(method = "_glUseProgram", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL20;glUseProgram(I)V", remap = false), require = 0)
    private static void legacyconnector$binding(int program, CallbackInfo ci) {
        if (UniformCache.ON) UniformCache.binding(program);
    }

    @Inject(method = {"_glUniform1(ILjava/nio/IntBuffer;)V", "_glUniform1(ILjava/nio/FloatBuffer;)V", "_glUniform2(ILjava/nio/IntBuffer;)V",
            "_glUniform2(ILjava/nio/FloatBuffer;)V", "_glUniform3(ILjava/nio/IntBuffer;)V", "_glUniform3(ILjava/nio/FloatBuffer;)V",
            "_glUniform4(ILjava/nio/IntBuffer;)V", "_glUniform4(ILjava/nio/FloatBuffer;)V", "_glUniformMatrix2(IZLjava/nio/FloatBuffer;)V",
            "_glUniformMatrix3(IZLjava/nio/FloatBuffer;)V", "_glUniformMatrix4(IZLjava/nio/FloatBuffer;)V"}, at = @At("HEAD"), require = 0)
    private static void legacyconnector$uniform(CallbackInfo ci) {
        if (UniformCache.ON) UniformCache.foreign(false);
    }

    @Inject(method = "_glUniform1i", at = @At("HEAD"), require = 0)
    private static void legacyconnector$sampler(int location, int value, CallbackInfo ci) {
        if (UniformCache.ON) UniformCache.foreign(true);
    }

    @Inject(method = {"glDeleteProgram", "glLinkProgram"}, at = @At("HEAD"), require = 0)
    private static void legacyconnector$programsChanged(int program, CallbackInfo ci) {
        if (UniformCache.ON) UniformCache.programsChanged();
    }
}
