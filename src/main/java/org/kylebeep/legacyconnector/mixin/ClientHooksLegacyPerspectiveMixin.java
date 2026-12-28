package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.ClientHooks;
import org.kylebeep.legacyconnector.core.client.LegacyPerspective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A translated model with a Forge 1.16.5–1.18.2 {@code handlePerspective} gets that version's call ({@link LegacyPerspective}); others as before. */
@Mixin(value = ClientHooks.class, remap = false)
public abstract class ClientHooksLegacyPerspectiveMixin {
    @WrapOperation(method = "handleCameraTransforms",
            at = @At(value = "INVOKE", target = "Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;applyTransform(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Z)Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;"),
            require = 0)
    private static BakedModel legacyconnector$legacyPerspective(BakedModel model, ItemDisplayContext context, PoseStack pose, boolean leftHand,
            Operation<BakedModel> original) {
        if (!LegacyPerspective.legacy(model)) return original.call(model, context, pose, leftHand);
        return LegacyPerspective.apply(pose, leftHand, fresh -> original.call(model, context, fresh, leftHand));
    }
}
