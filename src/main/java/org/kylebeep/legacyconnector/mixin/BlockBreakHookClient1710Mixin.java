package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBreaking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesBreaking.Client}): the head of 1.7.10's {@code PlayerControllerMP.clickBlock} and the place in front of
 * {@code removedByPlayer} in {@code onPlayerDestroyBlock}. Applied only when a coremod hooks one of the two ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(value = MultiPlayerGameMode.class, priority = 1100)
public abstract class BlockBreakHookClient1710Mixin {
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodClicked(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (CoremodSitesBreaking.Client.clicked(pos, side)) cir.setReturnValue(false);
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/level/material/FluidState;)Z"),
            require = 0)
    private boolean legacyconnector$coremodRemoved(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid, Operation<Boolean> original) {
        return !CoremodSitesBreaking.Client.removed(pos) && original.call(state, level, pos, player, willHarvest, fluid);
    }
}
