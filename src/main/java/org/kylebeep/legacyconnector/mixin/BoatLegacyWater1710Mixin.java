package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BoatWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Boats float on the water-like fluid blocks of 1.7.10 mods, see {@link BoatWater1710}. */
@Mixin(Boat.class)
public abstract class BoatLegacyWater1710Mixin {
    @WrapOperation(method = {"getWaterLevelAbove", "checkInWater", "isUnderwater", "checkFallDamage"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"), require = 0)
    private FluidState legacyconnector$legacyWater(Level level, BlockPos pos, Operation<FluidState> original) {
        FluidState found = original.call(level, pos);
        return found.isEmpty() ? BoatWater1710.seen(level.getBlockState(pos), found) : found;
    }
}
