package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.client.NestedLevelRender;
import org.kylebeep.legacyconnector.v1_7_10.client.LateItemGlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The terrain layers of a level view nested in the frame ({@link NestedLevelRender#layer}). At the call and not in {@code renderSectionLayer}: Iris
 * refuses a layer it does not know at the head of that method, and Sodium replaces its body. Priority 100: this wrap is the innermost one, so it
 * sees the layer a mod's own injector handed on. Iris has run a shader pack's deferred passes when the translucent layer is called, so item light kept
 * for after them is drawn first ({@link LateItemGlow}).
 */
@Mixin(value = LevelRenderer.class, priority = 100)
public abstract class LevelRendererNestedLayerMixin {
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/rendertype/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"),
            require = 0)
    private void legacyconnector$nestedLayer(LevelRenderer renderer, RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection,
            Operation<Void> original) {
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent()) LateItemGlow.beforeTranslucentTerrain();
        RenderType drawn = NestedLevelRender.layer(type);
        try {
            original.call(renderer, drawn, x, y, z, view, projection);
        } finally {
            NestedLevelRender.layerDone();
        }
    }
}
