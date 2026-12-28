package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Client: the section compile draws a held fluid ({@link HeldFluids1122}, water kept in a door) where it draws a block's own fluid: the
 * compile asks the block state for its fluid; a block without one answers the fluid its region holds at the position
 * ({@code RenderChunkRegionHeldFluidHook1122r9DMixin}), and the vanilla liquid renderer draws it. With Sodium this compile does not run (its
 * meshing task is covered by a compat mixin). Feature mixin of the held-fluid bridge: free while nothing is held.
 */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerHeldFluidHook1122r9DMixin {
    /** {@code blockstate.getFluidState()} of the block loop; the third BlockPos local in scope is the loop's position. */
    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"), require = 0)
    private FluidState legacyconnector$heldFluidCompile(BlockState state, Operation<FluidState> original, @Local(argsOnly = true) RenderSectionRegion region,
            @Local(ordinal = 2) BlockPos pos) {
        FluidState own = original.call(state);
        if (!own.isEmpty() || !HeldFluids1122.any() || region == null || pos == null) return own;
        FluidState held = region.getFluidState(pos);
        return held == null ? own : held;
    }
}
