package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import org.kylebeep.legacyconnector.core.client.UnlistedWoodSigns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A standing or wall sign, and the sign of the edit screen, whose wood type is not registered: {@link UnlistedWoodSigns}. */
@Mixin(SignRenderer.class)
public abstract class SignRendererUnlistedWoodMixin {
    @Unique
    private Map<Object, Object> legacyconnector$unlisted;

    @WrapOperation(method = "render(Lnet/minecraft/world/level/block/entity/SignBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object legacyconnector$model(Map<?, ?> models, Object wood, Operation<Object> original) {
        Object model = original.call(models, wood);
        if (model != null) return model;
        if (this.legacyconnector$unlisted == null) this.legacyconnector$unlisted = new IdentityHashMap<>();
        return this.legacyconnector$unlisted.computeIfAbsent(wood, w -> new SignRenderer.SignModel(UnlistedWoodSigns.sign()));
    }

    @WrapOperation(method = "createSignModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/geom/EntityModelSet;bakeLayer(Lnet/minecraft/client/model/geom/ModelLayerLocation;)Lnet/minecraft/client/model/geom/ModelPart;"))
    private static ModelPart legacyconnector$editedSign(EntityModelSet models, ModelLayerLocation layer, Operation<ModelPart> original) {
        try {
            return original.call(models, layer);
        } catch (IllegalArgumentException noLayer) {
            return UnlistedWoodSigns.sign();
        }
    }
}
