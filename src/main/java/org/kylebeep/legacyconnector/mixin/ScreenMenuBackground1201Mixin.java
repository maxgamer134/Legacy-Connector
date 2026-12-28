package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyScreenBackground1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A menu shown while no world is loaded draws the tile a 1.19.2/1.20.1 mod put in place of the dirt background ({@link MenuBackgrounds1201}), tiled at 32
 * and darkened as 1.19.2/1.20.1 drew the dirt (colour 64/255). Nothing written, or a world loaded: the game's own background.
 *
 * <p>An old mod's screen gets the background of its version ({@link LegacyScreenBackground1201}): no panorama, no blur, and the gradient or the dirt where
 * 1.21.1 draws its texture. The three calls stay in place, so hooks on {@code renderMenuBackground} and the background event still run.
 */
@Mixin(Screen.class)
public abstract class ScreenMenuBackground1201Mixin {
    @Shadow
    protected Minecraft minecraft;

    /** The background asked for now is an old mod's screen's own ({@code renderMenuBackground} is also called for a part of a screen, by lists and tabs). */
    @Unique
    private boolean legacyconnector$oldBackground;

    /**
     * Up to Forge 1.20.1 the HUD left blending on (each layer began with {@code setupOverlayRenderState(true, false)}, the last ones draw nothing most of
     * the time), and an old screen that draws translucent shapes itself relies on it. 1.21.1's HUD ends with blending off: such shapes came out solid.
     */
    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void legacyconnector$blendingAsTheOldHudLeftIt(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (minecraft == null || minecraft.level == null || !LegacyScreenBackground1201.old(getClass())) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    @WrapWithCondition(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;renderPanorama(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V"))
    private boolean legacyconnector$noPanorama(Screen screen, GuiGraphicsExtractor graphics, float partialTick) {
        return !LegacyScreenBackground1201.old(getClass());
    }

    @WrapWithCondition(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;renderBlurredBackground(F)V"))
    private boolean legacyconnector$noBlur(Screen screen, float partialTick) {
        return !LegacyScreenBackground1201.old(getClass());
    }

    @WrapOperation(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void legacyconnector$oldMenuBackground(Screen screen, GuiGraphicsExtractor graphics, Operation<Void> original) {
        legacyconnector$oldBackground = LegacyScreenBackground1201.old(getClass());
        try {
            original.call(screen, graphics);
        } finally {
            legacyconnector$oldBackground = false;
        }
    }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacyBackground(GuiGraphicsExtractor graphics, int x, int y, int width, int height, CallbackInfo ci) {
        if (legacyconnector$oldBackground) {
            LegacyScreenBackground1201.draw((Screen) (Object) this, graphics);
            ci.cancel();
            return;
        }
        Identifier tile = MenuBackgrounds1201.menuBackground();
        if (tile == null || minecraft == null || minecraft.level != null) return;
        graphics.setColor(0.25F, 0.25F, 0.25F, 1.0F);
        graphics.blit(tile, x, y, 0, 0.0F, 0.0F, width, height, 32, 32);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        ci.cancel();
    }
}
