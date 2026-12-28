package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.TabButtonCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A tab sheet a 1.20.1 mod set ({@code TabButton.TEXTURE_LOCATION}, see {@link TabButtonCompat}) is drawn in place of the sprite; otherwise the sprite draws. */
@Mixin(TabButton.class)
abstract class TabButtonLegacySheetMixin {
    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/resources/Identifier;IIII)V"))
    private void legacyconnector$legacySheet(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int width, int height, Operation<Void> original) {
        if (!TabButtonCompat.drawLegacy((TabButton) (Object) this, g, x, y, width, height)) original.call(g, sprite, x, y, width, height);
    }
}
