package org.kylebeep.legacyconnector.mixin;

import net.minecraft.advancements.criterion.EnterBlockTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Delivers the modern enter_block trigger to the legacy listeners of 1.12's (instances a 1.12.2 mod built with its own test). */
@Mixin(EnterBlockTrigger.class)
public abstract class LegacyEnterBlockListeners1122Mixin {
    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/block/state/BlockState;)V", at = @At("HEAD"))
    private void legacyconnector$legacyEnterBlock(ServerPlayer player, BlockState state, CallbackInfo ci) {
        try {
            legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.ENTER_BLOCK.mcc$nativeTrigger(player, state);
        } catch (LinkageError | RuntimeException failure) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Advancements1122").debug("Legacy enter_block dispatch failed", failure);
        }
    }
}
