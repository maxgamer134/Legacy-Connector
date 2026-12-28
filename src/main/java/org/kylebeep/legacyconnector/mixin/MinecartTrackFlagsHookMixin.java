package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyRails;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesWorld.RAIL_POWERED}, {@code RAIL_DEPOWERED}): 1.7.10 coremods decided whether the track under
 * a minecart boosts or brakes it (EntityMinecart.updateOnTrack's powered-rail flags). A no-op without such hooks.
 */
@CoremodHook
@Mixin(AbstractMinecart.class)
public abstract class MinecartTrackFlagsHookMixin {
    @ModifyVariable(method = "moveAlongTrack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;getSlopeAdjustment()D"), ordinal = 0, require = 0)
    private boolean legacyconnector$trackBoost(boolean flag, BlockPos pos, BlockState state) {
        return CoremodSitesWorld.RAIL_POWERED.listed() ? LegacyRails.railFlag(CoremodSitesWorld.RAIL_POWERED, (AbstractMinecart) (Object) this, pos, state, flag) : flag;
    }

    @ModifyVariable(method = "moveAlongTrack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;getSlopeAdjustment()D"), ordinal = 1, require = 0)
    private boolean legacyconnector$trackBrake(boolean flag1, BlockPos pos, BlockState state) {
        return CoremodSitesWorld.RAIL_DEPOWERED.listed() ? LegacyRails.railFlag(CoremodSitesWorld.RAIL_DEPOWERED, (AbstractMinecart) (Object) this, pos, state, flag1) : flag1;
    }
}
