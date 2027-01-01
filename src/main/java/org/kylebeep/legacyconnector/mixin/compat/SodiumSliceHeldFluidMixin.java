package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.compat.ChunkMeshRules;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium's level slice answers a position's fluid from the block state it copied
 * ({@code LevelSlice.getFluidState}), which its fluid renderer reads for the neighbours (faces between two waters, heights). A block without a
 * fluid of its own answers the fluid the client level holds there ({@link HeldFluids1122}: water kept in a door), so a held water joins the water
 * beside it. See {@link SodiumMeshingHeldFluidMixin}. Free while nothing is held; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
public abstract class SodiumSliceHeldFluidMixin {
    @Shadow(remap = false)
    @Final
    private ClientLevel level;

    @ModifyReturnValue(method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;", at = @At("RETURN"),
            remap = false, require = 0)
    private FluidState legacyconnector$heldFluidSlice(FluidState own, BlockPos pos) {
        return ChunkMeshRules.fluid(own, level, pos);
    }
}
