package org.kylebeep.legacyconnector.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesGame1122b.ENCHANTED_BOOK_TRADE}): 1.12.2 coremods make the librarian's enchanted book trade themselves
 * ({@code EntityVillager.ListEnchantedBookForEmeralds}). A no-op without such a hook.
 */
@CoremodHook
@Mixin(VillagerTrades.EnchantBookForEmeralds.class)
public abstract class VillagerBookTradeHookGame1122bMixin {
    @Inject(method = "getOffer", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodG2bEnchantedBookTrade(Entity trader, RandomSource random, CallbackInfoReturnable<MerchantOffer> cir) {
        if (!CoremodSitesGame1122b.ENCHANTED_BOOK_TRADE.listed()) return;
        MerchantOffer offer = CoremodSitesGame1122b.enchantedBookTrade(random);
        if (offer != null) cir.setReturnValue(offer);
    }
}
