package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BoatWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Boats float on the water-like fluid blocks of 1.7.10 mods, see {@link BoatWater1710}. */
@Mixin(Boat.class)
public abstract class BoatLegacyWater1710Mixin {
    @Shadow
    private Boat.Status status;
    @Shadow
    private Boat.Status oldStatus;

    /** Where the old water moves the boat, the game's boat only falls, as in air; to all else (paddles, riders) it stays in water. */
    @WrapMethod(method = "floatBoat")
    private void legacyconnector$oldWaterLifts(Operation<Void> original) {
        if (!BoatWater1710.moves((Boat) (Object) this)) {
            original.call();
            return;
        }
        Boat.Status now = status, before = oldStatus;
        status = oldStatus = Boat.Status.IN_AIR;
        try {
            original.call();
        } finally {
            status = now;
            oldStatus = before;
        }
    }

    @WrapOperation(method = {"getWaterLevelAbove", "checkInWater", "isUnderwater", "checkFallDamage"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"), require = 0)
    private FluidState legacyconnector$legacyWater(Level level, BlockPos pos, Operation<FluidState> original) {
        FluidState found = original.call(level, pos);
        return found.isEmpty() ? BoatWater1710.seen(level.getBlockState(pos), found) : found;
    }
}
