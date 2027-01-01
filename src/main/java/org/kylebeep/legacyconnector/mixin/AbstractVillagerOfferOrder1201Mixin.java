package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OfferOrder1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The trades of a hosted mod's profession or merchant stand in the order of its list, as up to 1.20.1 ({@link OfferOrder1201}). */
@Mixin(AbstractVillager.class)
public abstract class AbstractVillagerOfferOrder1201Mixin {
    @Inject(method = "addOffersFromItemListings", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$offersInListOrder(MerchantOffers offers, VillagerTrades.ItemListing[] listings, int most, CallbackInfo ci) {
        AbstractVillager self = (AbstractVillager) (Object) this;
        if (!OfferOrder1201.ofHostedMod(self)) return;
        offers.addAll(OfferOrder1201.draw(listings.length, most, self.getRandom()::nextInt, i -> listings[i].getOffer(self, self.getRandom())));
        ci.cancel();
    }
}
