package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.kylebeep.legacyconnector.v1_18_2.client.ScreenBefore1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mods of 1.18.2 and older find the world list behind a new world's screen, not the game's "Preparing" message ({@link ScreenBefore1182}). */
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldFrom1182Mixin {
    @Inject(method = "openFresh", at = @At("HEAD"))
    private static void legacyconnector$leaving(Minecraft minecraft, Screen lastScreen, CallbackInfo ci) {
        ScreenBefore1182.leaving(minecraft, lastScreen);
    }

    @WrapOperation(method = "openFresh", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private static void legacyconnector$fromTheWorldList(Minecraft mc, Screen next, Operation<Void> original) {
        ScreenBefore1182.opening(() -> original.call(mc, next));
    }
}
