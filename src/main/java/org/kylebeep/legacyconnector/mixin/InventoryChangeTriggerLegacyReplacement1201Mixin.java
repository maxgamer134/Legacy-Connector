package org.kylebeep.legacyconnector.mixin;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vanilla inventory-changed trigger's calls reach a 1.20.1 mod's replacement of it (a subclass with more conditions), which the criteria of that
 * type listen to ({@code CriterionLegacyReplacedTrigger1201Mixin}): in 1.20.1 the replaced field made every caller call the replacement.
 */
@Mixin(InventoryChangeTrigger.class)
public abstract class InventoryChangeTriggerLegacyReplacement1201Mixin {
    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), require = 0)
    private void legacyconnector$replacement(ServerPlayer player, Inventory inventory, ItemStack stack, CallbackInfo ci) {
        CriterionTrigger<?> replacement = MiscCompat.replacedTrigger((InventoryChangeTrigger) (Object) this);
        if (replacement != (Object) this && replacement instanceof InventoryChangeTrigger trigger) trigger.trigger(player, inventory, stack);
    }
}
