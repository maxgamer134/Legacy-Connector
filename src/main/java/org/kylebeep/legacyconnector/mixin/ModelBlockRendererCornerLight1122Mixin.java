package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.client.CornerLight1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Slanted faces of old mods' block models are lit corner by corner, as their Forge did ({@link CornerLight1122}); the game draws the rest. */
@Mixin(ModelBlockRenderer.class)
public abstract class ModelBlockRendererCornerLight1122Mixin {
    @ModifyVariable(method = "renderModelFaceAO", at = @At("HEAD"), argsOnly = true, require = 0)
    private List<BakedQuad> legacyconnector$smoothCorners(List<BakedQuad> quads, @Local(argsOnly = true) BlockAndTintGetter level,
            @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) PoseStack pose,
            @Local(argsOnly = true) VertexConsumer out, @Local(argsOnly = true) int overlay) {
        return CornerLight1122.draw(quads, true, level, state, pos, pose, out, overlay);
    }

    @ModifyVariable(method = "renderModelFaceFlat", at = @At("HEAD"), argsOnly = true, require = 0)
    private List<BakedQuad> legacyconnector$flatCorners(List<BakedQuad> quads, @Local(argsOnly = true) BlockAndTintGetter level,
            @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) PoseStack pose,
            @Local(argsOnly = true) VertexConsumer out, @Local(argsOnly = true, ordinal = 1) int overlay) {
        return CornerLight1122.draw(quads, false, level, state, pos, pose, out, overlay);
    }
}
