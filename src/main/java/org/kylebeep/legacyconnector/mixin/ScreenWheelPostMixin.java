package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.kylebeep.legacyconnector.v1_12_2.client.ScreenEvents1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge posts its event after the wheel only when the screen left it alone; 1.12.2 posted it after every turn. */
@Mixin(MouseHandler.class)
public abstract class ScreenWheelPostMixin {
    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"), require = 0)
    private boolean legacyconnector$wheelPost(Screen screen, double mouseX, double mouseY, double sideways, double turned, Operation<Boolean> original) {
        boolean handled = original.call(screen, mouseX, mouseY, sideways, turned);
        ScreenEvents1122.wheelTurned(screen, mouseX, mouseY, turned);
        return handled;
    }
}
