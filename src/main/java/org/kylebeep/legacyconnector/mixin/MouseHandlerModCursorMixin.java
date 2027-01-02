package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.MouseHandler;
import org.kylebeep.legacyconnector.core.client.ModCursorClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A pointer a mod freed over the world stays free through its clicks ({@code ModCursor}); whatever else grabs it ends that. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerModCursorMixin {
    @WrapWithCondition(method = "onPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;grabMouse()V"))
    private boolean legacyconnector$keepsAFreedPointer(MouseHandler handler) {
        return !ModCursorClient.CURSOR.freed();
    }

    @Inject(method = "grabMouse", at = @At("HEAD"))
    private void legacyconnector$grabbed(CallbackInfo ci) {
        ModCursorClient.CURSOR.gameGrabs();
    }
}
