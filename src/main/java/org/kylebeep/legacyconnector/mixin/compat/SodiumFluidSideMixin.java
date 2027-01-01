package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.compat.ChunkMeshRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium leaves out the side between two blocks of the same fluid and asks the
 * neighbour's block state for it ({@code BlockOcclusionCache.shouldDrawFullBlockFluidSide}). A neighbour that holds its water beside the block (see
 * {@link SodiumMeshingHeldFluidMixin}) answers that water, or a side would stand inside it. Free while nothing is held; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache", remap = false)
public abstract class SodiumFluidSideMixin {
    @WrapOperation(method = "shouldDrawFullBlockFluidSide", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"), remap = false, require = 0)
    private FluidState legacyconnector$heldFluidSide(BlockState neighbour, Operation<FluidState> original, @Local(argsOnly = true) BlockPos pos,
            @Local(argsOnly = true) Direction side) {
        FluidState own = original.call(neighbour);
        return own.isEmpty() ? ChunkMeshRules.fluidBeside(own, Minecraft.getInstance().level, pos, side) : own;
    }
}
