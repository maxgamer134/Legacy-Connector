package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Client: the chunk renderer's region answers a held fluid ({@link HeldFluids1122}, water kept in a door) as the fluid of its position, so the
 * liquid renderer's neighbour checks and {@code SectionCompilerHeldFluidHook1122r9DMixin} see it. Feature mixin of the held-fluid bridge: free
 * while nothing is held.
 */
@Mixin(RenderSectionRegion.class)
public abstract class RenderChunkRegionHeldFluidHook1122r9DMixin {
    @Shadow
    @Final
    protected Level level;

    @ModifyReturnValue(method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;", at = @At("RETURN"), require = 0)
    private FluidState legacyconnector$heldFluidRegionRead(FluidState own, BlockPos pos) {
        if (!HeldFluids1122.any() || own != null && !own.isEmpty()) return own;
        FluidState held = HeldFluids1122.at(level, pos);
        return held != null ? held : own;
    }
}
