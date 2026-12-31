package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.screens.Screen;
import org.kylebeep.legacyconnector.v1_12_2.client.ScreenEvents1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge posts its event after a key only when the screen left the key alone; 1.12.2 posted it after every key. */
@Mixin(KeyboardHandler.class)
public abstract class ScreenInputPostMixin {
    @WrapOperation(method = "lambda$keyPress$5", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(III)Z"), require = 0)
    private static boolean legacyconnector$pressedPost(Screen screen, int key, int scanCode, int modifiers, Operation<Boolean> original) {
        boolean handled = original.call(screen, key, scanCode, modifiers);
        if (handled) ScreenEvents1122.keyHandled(screen, key, true);
        return handled;
    }

    @WrapOperation(method = "lambda$keyPress$5", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyReleased(III)Z"), require = 0)
    private static boolean legacyconnector$releasedPost(Screen screen, int key, int scanCode, int modifiers, Operation<Boolean> original) {
        boolean handled = original.call(screen, key, scanCode, modifiers);
        if (handled) ScreenEvents1122.keyHandled(screen, key, false);
        return handled;
    }
}
