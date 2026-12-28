package org.kylebeep.legacyconnector.mixin;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.criterion.ItemUsedOnLocationTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Delivers the modern placed_block trigger to the legacy listeners of 1.12's (instances a 1.12.2 mod built with its own test). The same trigger class
 * also serves item_used_on_block and allay_drop_item_on_block: only the placed_block instance is delivered.
 */
@Mixin(ItemUsedOnLocationTrigger.class)
public abstract class LegacyCriterionListeners1122Mixin {
    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private void legacyconnector$legacyPlacedBlock(ServerPlayer player, BlockPos pos, ItemStack stack, CallbackInfo ci) {
        if ((Object) this != CriteriaTriggers.PLACED_BLOCK) return;
        try {
            legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.PLACED_BLOCK.mcc$nativeTrigger(player, pos, stack);
        } catch (LinkageError | RuntimeException failure) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Advancements1122").debug("Legacy placed_block dispatch failed", failure);
        }
    }
}
