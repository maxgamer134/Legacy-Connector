package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.kylebeep.legacyconnector.core.client.ContainerBackgrounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells {@link ContainerBackgrounds} about the dark gradient of the screens that draw it without NeoForge's background event: books, signs, command
 * blocks and the container screens of 1.13.2 to 1.20.1 mods, which draw it where the mod asks for it.
 */
@Mixin(Screen.class)
public abstract class ScreenTransparentBackgroundEventMixin {
    @Inject(method = "renderTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("TAIL"), require = 0)
    private void legacyconnector$backgroundDrawn(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        ContainerBackgrounds.drawn((Screen) (Object) this, graphics);
    }
}
