package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A hosted 1.12.2 block that uses its neighbours' brightness is drawn in it, its model and its tile entity alike ({@link NeighborLight1122}). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererNeighborLight1122Mixin {
    @Inject(method = "getLightColor(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$neighborLight(BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (NeighborLight1122.asks(state) && !state.emissiveRendering(level, pos)) {
            // a chunk is built from a copy of the world (1.12.2's ChunkCache), everything else asks the world itself
            cir.setReturnValue(NeighborLight1122.packed(level, state.getLightEmission(level, pos), pos, !(level instanceof Level)));
        }
    }
}
