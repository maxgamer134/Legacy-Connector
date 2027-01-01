package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import org.kylebeep.legacyconnector.core.client.UnlistedWoodSigns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A hanging sign whose wood type is not registered: {@link UnlistedWoodSigns}. */
@Mixin(HangingSignRenderer.class)
public abstract class HangingSignRendererUnlistedWoodMixin {
    @Unique
    private Map<Object, Object> legacyconnector$unlistedHanging;

    @WrapOperation(method = "render(Lnet/minecraft/world/level/block/entity/SignBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object legacyconnector$model(Map<?, ?> models, Object wood, Operation<Object> original) {
        Object model = original.call(models, wood);
        if (model != null) return model;
        if (this.legacyconnector$unlistedHanging == null) this.legacyconnector$unlistedHanging = new IdentityHashMap<>();
        return this.legacyconnector$unlistedHanging.computeIfAbsent(wood, w -> new HangingSignRenderer.HangingSignModel(UnlistedWoodSigns.hangingSign()));
    }
}
