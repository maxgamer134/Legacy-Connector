package org.kylebeep.legacyconnector.mixin.compat;

import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.compat.fusion.FusionModelParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium", with a translated Fusion 1.3): in chunks, a block model put together from parts with random offsets of their
 * own is drawn part by part ({@link FusionModelParts}). Two class checks for every other model; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class SodiumModelPartsMixin {
    private static final String RENDER = "renderModel(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V";

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void legacyconnector$parts(BakedModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo ci) {
        if (FusionModelParts.render(this, model, state, pos, origin)) ci.cancel();
    }

    // the place to draw at is complete here: the block's origin in the chunk plus the offset its state asks for
    @Inject(method = RENDER, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;prepareCulling(Z)V"), remap = false, require = 0)
    private void legacyconnector$partOffset(BakedModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo ci) {
        FusionModelParts.offset(this, model, origin);
    }
}
