package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.kylebeep.legacyconnector.client.DrawnInOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * With Fabulous graphics the game draws the glint of a see-through item into the item target, and knows such an item by its sheet. The sheet that
 * keeps a 1.12.2 model's order ({@link DrawnInOrder}) draws into the same target, so it takes the same glint: the other one tests for an equal depth in
 * the main target, where the item is not.
 */
@Mixin(ItemRenderer.class)
public abstract class GlintOfItemsInOrderMixin {
    @ModifyExpressionValue(method = "getFoilBuffer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Sheets;translucentItemSheet()Lnet/minecraft/client/renderer/rendertype/RenderType;"), require = 0)
    private static RenderType legacyconnector$glintOfItemsInOrder(RenderType sheet, @Local(argsOnly = true) RenderType drawn) {
        return DrawnInOrder.itemSheet(drawn, sheet);
    }
}
