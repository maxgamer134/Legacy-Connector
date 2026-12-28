package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_14_4.migrate.LivingParts1144;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.14's {@code LivingEntityRenderer.renderModel} and {@code renderLayers}, which 1.15 wrote into {@code render}: for a 1.14.4 renderer that overrides one,
 * the override is called at that place ({@link LivingParts1144}). Every other renderer draws as before, and
 * without a 1.14.4 or 1.13.2 mod the mixin is not applied at all ({@code LegacyMixinPlugin}).
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingRenderParts1144Mixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"), require = 0)
    private void legacyconnector$posed1144(EntityModel<?> model, Entity entity, float swing, float amount, float age, float yaw, float pitch,
            Operation<Void> original, @Share("anim1144") LocalRef<float[]> anim) {
        original.call(model, entity, swing, amount, age, yaw, pitch);
        if (this instanceof LivingParts1144.OldModelPart || this instanceof LivingParts1144.OldLayersPart) anim.set(new float[] {swing, amount, age, yaw, pitch});
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
            require = 0)
    private void legacyconnector$model1144(EntityModel<?> model, PoseStack pose, VertexConsumer out, int light, int overlay, int color, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) MultiBufferSource buffers, @Local RenderType type,
            @Share("anim1144") LocalRef<float[]> anim) {
        if (this instanceof LivingParts1144.OldModelPart && anim.get() != null) {
            // the buffer is asked for again: the override may have drawn something of its own, which flushes the buffers
            LivingParts1144.model(this, entity, anim.get(), pose, buffers, light, at -> original.call(model, at, buffers.getBuffer(type), light, overlay, color));
        } else {
            original.call(model, pose, out, light, overlay, color);
        }
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"), require = 0)
    private Iterator<?> legacyconnector$layers1144(List<?> layers, Operation<Iterator<?>> original, @Local(argsOnly = true) LivingEntity entity,
            @Local(argsOnly = true, ordinal = 1) float partialTicks, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) MultiBufferSource buffers,
            @Local(argsOnly = true) int light, @Share("anim1144") LocalRef<float[]> anim) {
        if (this instanceof LivingParts1144.OldLayersPart && anim.get() != null) {
            LivingParts1144.layers(this, entity, anim.get(), partialTicks, pose, buffers, light);
            return Collections.emptyIterator();
        }
        return original.call(layers);
    }
}
