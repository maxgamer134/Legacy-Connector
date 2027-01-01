package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.compat.ChunkMeshRules;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium meshes sections in its own task, from block states it copied into a
 * level slice, so a fluid held beside a block ({@link HeldFluids1122}: water 1.12.2 fluid-in-block code keeps in a door, which has no
 * waterlogged state on 1.21.1) would not be drawn. The task asks each block state for its fluid
 * ({@code ChunkBuilderMeshingTask.execute}: {@code blockState.getFluidState()}, then its fluid renderer); a block without one answers the fluid
 * the client level holds at the loop's position ({@code blockPos}, the first mutable position local). The fluid renderer's neighbour reads
 * go through {@link SodiumSliceHeldFluidMixin}. Free while nothing is held; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class SodiumMeshingHeldFluidMixin {
    @WrapOperation(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", remap = false),
            remap = false, require = 0)
    private FluidState legacyconnector$heldFluidMeshing(BlockState state, Operation<FluidState> original, @Local(ordinal = 0) BlockPos.MutableBlockPos pos) {
        return ChunkMeshRules.fluid(original.call(state), net.minecraft.client.Minecraft.getInstance().level, pos);
    }
}
