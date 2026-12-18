package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A menu shown while no world is loaded draws the tile a 1.19.2/1.20.1 mod put in place of the dirt background ({@link MenuBackgrounds1201}), tiled at 32
 * and darkened as 1.19.2/1.20.1 drew the dirt (colour 64/255). Nothing written, or a world loaded: the game's own background.
 */
@Mixin(Screen.class)
public abstract class ScreenMenuBackground1201Mixin {
    @Shadow
    protected Minecraft minecraft;

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacyBackground(GuiGraphics graphics, int x, int y, int width, int height, CallbackInfo ci) {
        ResourceLocation tile = MenuBackgrounds1201.menuBackground();
        if (tile == null || minecraft == null || minecraft.level != null) return;
        graphics.setColor(0.25F, 0.25F, 0.25F, 1.0F);
        graphics.blit(tile, x, y, 0, 0.0F, 0.0F, width, height, 32, 32);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        ci.cancel();
    }
}
