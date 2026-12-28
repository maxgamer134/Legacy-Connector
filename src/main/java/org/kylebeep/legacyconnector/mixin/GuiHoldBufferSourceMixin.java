package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.v1_7_10.client.GuiHold;
import org.spongepowered.asm.mixin.Mixin;

/** Legacy rectangles held back ({@link GuiHold}) that the buffer source draws because another type begins are drawn as they would have been. */
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class GuiHoldBufferSourceMixin {
    @WrapMethod(method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V")
    private void legacyconnector$held(RenderType type, BufferBuilder builder, Operation<Void> original) {
        if (GuiHold.ends(type)) GuiHold.white(() -> original.call(type, builder));
        else original.call(type, builder);
    }
}
