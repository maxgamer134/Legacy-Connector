package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fish bite in the water of old mods. In a 1.7.10 mod's the hook is lifted by {@code LegacyBlockCore.thingInWater}, reckoned with the game's fall and drag
 * in air, so what the game's bobbing hook adds to its motion is left out there; in a 1.12.2 mod's, which had that bobbing, it stays.
 */
@Mixin(FishingHook.class)
public abstract class FishingHookModsWater1710Mixin {
    private static final String SET = "Lnet/minecraft/world/entity/projectile/FishingHook;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V";
    /** In a 1.7.10 mod's water in this tick. */
    @Unique
    private boolean legacyconnector$oldLift;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState legacyconnector$modsWater(Level level, BlockPos pos, Operation<FluidState> original) {
        FluidState found = original.call(level, pos);
        FluidState water = MaterialWater1710.fished(level.getBlockState(pos), found);
        legacyconnector$oldLift = found.isEmpty() && !water.isEmpty();
        return water;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = SET, ordinal = 1))
    private void legacyconnector$noBrake(FishingHook hook, Vec3 motion, Operation<Void> original) {
        if (!legacyconnector$oldLift) original.call(hook, motion);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/FishingHook;setDeltaMovement(DDD)V"))
    private void legacyconnector$noBobbing(FishingHook hook, double x, double y, double z, Operation<Void> original) {
        if (!legacyconnector$oldLift) original.call(hook, x, y, z);
    }

    /** What pulls at a hook with a fish on it: a fifth of three random numbers' product, on the server. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = SET, ordinal = 2))
    private void legacyconnector$oldPull(FishingHook hook, Vec3 motion, Operation<Void> original) {
        if (!legacyconnector$oldLift) {
            original.call(hook, motion);
        } else if (!hook.level().isClientSide) {
            var random = hook.getRandom();
            original.call(hook, hook.getDeltaMovement().add(0.0D, -(random.nextFloat() * random.nextFloat() * random.nextFloat()) * 0.2D, 0.0D));
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z", ordinal = 1))
    private boolean legacyconnector$falls(FluidState state, TagKey<Fluid> tag, Operation<Boolean> original) {
        return original.call(state, tag) && !legacyconnector$oldLift;
    }

    @WrapOperation(method = "catchingFish", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean legacyconnector$wake(BlockState state, Block water, Operation<Boolean> original) {
        FluidState found = state.getFluidState();
        return original.call(state, water) || MaterialWater1710.fished(state, found) != found;
    }

    @WrapOperation(method = "getOpenWaterTypeForBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState legacyconnector$openWater(BlockState state, Operation<FluidState> original) {
        return MaterialWater1710.fished(state, original.call(state));
    }
}
