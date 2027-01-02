package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.kylebeep.legacyconnector.core.client.ModCursorClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A pointer a mod hid over one screen is not hidden over the next ({@code ModCursor}). */
@Mixin(Minecraft.class)
public abstract class MinecraftModCursorMixin {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void legacyconnector$pointerForTheNextScreen(Screen screen, CallbackInfo ci) {
        ModCursorClient.CURSOR.screenChanges(ModCursorClient.GAME);
    }
}
