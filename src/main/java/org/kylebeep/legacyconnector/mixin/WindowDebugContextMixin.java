package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.Window;
import org.kylebeep.legacyconnector.client.gl.GlLog;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With {@code log.opengl} the window asks for a debug context, in which drivers say the most (OpenGL 4.6, 20.1: outside of one a driver may stay silent).
 * FML's early loading window is made before any mixin applies and keeps its plain context; the log's first lines say which one it is.
 */
@Mixin(Window.class)
public abstract class WindowDebugContextMixin {
    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
    private void legacyconnector$debugContext(CallbackInfo ci) {
        if (GlLog.wanted()) GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_DEBUG_CONTEXT, GLFW.GLFW_TRUE);
    }
}
