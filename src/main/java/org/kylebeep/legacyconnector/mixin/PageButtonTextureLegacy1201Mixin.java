package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPageDraw1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyShaderTexture1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1's page button bound the book texture and drew its arrow from it (23 x 13 at u 0 or 23 when highlighted, v 192 forward or 205 back); a mod's
 * injector after the bind (moved by an {@code S} row to just before 1.21.1's {@code blitSprite} in {@code renderWidget}) could bind another book look.
 * 1.21.1 draws a sprite of the GUI atlas instead: when legacy code bound a texture since {@code renderWidget} began
 * ({@link LegacyShaderTexture1201}), the arrow is drawn from that texture at the 1.20.1 place; otherwise the sprite is drawn.
 */
@Mixin(PageButton.class)
public abstract class PageButtonTextureLegacy1201Mixin {
    @Shadow
    @Final
    private boolean isForward;

    @Unique
    private int legacyconnector$texMark;

    /** 1.21.1's own draw, while 1.20.1's is asked for its texture. */
    @Unique
    private Runnable legacyconnector$sprite;

    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void legacyconnector$markTexture(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        this.legacyconnector$texMark = LegacyShaderTexture1201.mark();
    }

    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/resources/Identifier;IIII)V"))
    private void legacyconnector$legacyTexture(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height,
            Operation<Void> original, GuiGraphicsExtractor same, int mouseX, int mouseY, float partialTick) {
        Identifier bound = LegacyShaderTexture1201.since(this.legacyconnector$texMark);
        if (bound == null) {
            this.legacyconnector$sprite = () -> original.call(graphics, sprite, x, y, width, height);
            try {
                ((LegacyPageDraw1201) this).legacyconnector$drawPage(graphics, mouseX, mouseY, partialTick);
            } finally {
                this.legacyconnector$sprite = null;
            }
            return;
        }
        int u = ((PageButton) (Object) this).isHoveredOrFocused() ? 23 : 0;
        int v = this.isForward ? 192 : 205;
        graphics.blit(bound, x, y, u, v, 23, 13);
    }

    /** 1.20.1's draw of the button (PageButtonDrawLegacy1201Mixin): the vanilla texture is 1.21.1's sprite, another one was chosen by a mod's hook. */
    @WrapOperation(method = "lc$drawPage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/resources/Identifier;IIIIII)V"))
    private void legacyconnector$pageTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int u, int v, int width, int height,
            Operation<Void> original) {
        if (this.legacyconnector$sprite != null && BookViewScreen.BOOK_LOCATION.equals(texture)) this.legacyconnector$sprite.run();
        else original.call(graphics, texture, x, y, u, v, width, height);
    }
}
