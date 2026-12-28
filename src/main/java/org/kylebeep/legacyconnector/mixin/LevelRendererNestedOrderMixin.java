package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.client.NestedLevelRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * {@code renderSectionLayer} draws the translucent layer back to front, which it tells by comparing the layer with {@code legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent()}. A
 * mod that draws its nested views with a translucent layer of its own redirects that comparison to it; while the game's layer stands in for the mod's
 * ({@link NestedLevelRender#layer}) the comparison is with the game's again. Priority above 1000: Sodium replaces the method, and then nothing applies.
 */
@Mixin(value = LevelRenderer.class, priority = 1500)
public abstract class LevelRendererNestedOrderMixin {
    @WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderType;translucent()Lnet/minecraft/client/renderer/rendertype/RenderType;"), require = 0)
    private RenderType legacyconnector$nestedOrder(Operation<RenderType> original) {
        return NestedLevelRender.layerReplaced() ? legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent() : original.call();
    }
}
