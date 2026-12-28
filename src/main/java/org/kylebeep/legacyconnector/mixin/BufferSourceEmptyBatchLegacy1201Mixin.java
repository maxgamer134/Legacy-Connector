package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EmptyBatches1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A batch without vertices still ends a 1.20.1 mod's render type ({@link EmptyBatches1201}). */
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class BufferSourceEmptyBatchLegacy1201Mixin {
    @WrapOperation(method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;build()Lcom/mojang/blaze3d/vertex/MeshData;"))
    private MeshData legacyconnector$emptyBatch(BufferBuilder builder, Operation<MeshData> original, @Local(argsOnly = true) RenderType type) {
        MeshData mesh = original.call(builder);
        if (mesh == null) EmptyBatches1201.ended(type);
        return mesh;
    }
}
