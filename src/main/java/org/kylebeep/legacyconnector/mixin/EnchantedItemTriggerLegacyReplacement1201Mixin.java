package org.kylebeep.legacyconnector.mixin;

import net.minecraft.advancements.criterion.EnchantedItemTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantedItemTrigger;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vanilla enchanted-item trigger's calls (the enchanting table, other mods) reach a 1.20.1 mod's replacement of it, which the criteria of that type
 * listen to ({@code CriterionLegacyReplacedTrigger1201Mixin}): in 1.20.1 the replaced field made every caller call the replacement.
 */
@Mixin(EnchantedItemTrigger.class)
public abstract class EnchantedItemTriggerLegacyReplacement1201Mixin {
    @Inject(method = "trigger", at = @At("HEAD"), require = 0)
    private void legacyconnector$replacement(ServerPlayer player, ItemStack stack, int levels, CallbackInfo ci) {
        Object replacement = MiscCompat.replacedTrigger((EnchantedItemTrigger) (Object) this);
        if (replacement instanceof LegacyEnchantedItemTrigger legacy) legacy.trigger(player, stack, levels);
        else if (replacement != (Object) this && replacement instanceof EnchantedItemTrigger subclass) subclass.trigger(player, stack, levels);
    }
}
