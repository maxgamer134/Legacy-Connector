package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyShaderTexture1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1's book screen bound its page texture and then drew it; a mod's injector after the bind (moved by an {@code S} row to just before 1.21.1's
 * {@code blit(BOOK_LOCATION, ...)} in {@code renderBackground}) could bind another page look. That draw takes the texture legacy code bound since
 * {@code renderBackground} began ({@link LegacyShaderTexture1201}); without one it is vanilla's.
 */
@Mixin(BookViewScreen.class)
public abstract class BookViewScreenTextureLegacy1201Mixin {
    @Unique
    private int legacyconnector$texMark;

    @Inject(method = "renderBackground", at = @At("HEAD"))
    private void legacyconnector$markTexture(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        this.legacyconnector$texMark = LegacyShaderTexture1201.mark();
    }

    @WrapOperation(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/resources/Identifier;IIIIII)V"))
    private void legacyconnector$legacyTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int u, int v, int width, int height,
            Operation<Void> original) {
        Identifier bound = LegacyShaderTexture1201.since(this.legacyconnector$texMark);
        original.call(graphics, bound != null ? bound : texture, x, y, u, v, width, height);
    }
}
