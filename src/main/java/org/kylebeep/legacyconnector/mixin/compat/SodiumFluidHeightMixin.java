package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.compat.ChunkMeshRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium's fluid renderer asks the block state, not the level, for the fluid whose
 * height it draws ({@code DefaultFluidRenderer.fluidHeight}). Water held beside a block (see {@link SodiumMeshingHeldFluidMixin}) had no height
 * there and was not seen. Free while nothing is held; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
public abstract class SodiumFluidHeightMixin {
    @WrapOperation(method = "fluidHeight", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"), remap = false, require = 0)
    private FluidState legacyconnector$heldFluidHeight(BlockState state, Operation<FluidState> original, @Local(argsOnly = true) BlockPos pos) {
        return ChunkMeshRules.fluid(original.call(state), Minecraft.getInstance().level, pos);
    }
}
