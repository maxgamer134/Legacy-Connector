package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

/** The offer of a trader of the game that a legacy trade is a copy of. */
public final class OffersFound {
    private OffersFound() {}

    /** The one that asks for {@code buy} and sells {@code sell}, else the first that sells it (a price may have moved); null: none. A trader has many that sell an emerald. */
    public static MerchantOffer of(Iterable<MerchantOffer> offers, ItemStack buy, ItemStack sell) {
        if (sell == null || sell.isEmpty()) return null;
        MerchantOffer sold = null;
        for (MerchantOffer offer : offers) {
            if (!ItemStack.isSameItemSameComponents(offer.getResult(), sell)) continue;
            if (buy != null && ItemStack.isSameItem(offer.getBaseCostA(), buy)) return offer;
            if (sold == null) sold = offer;
        }
        return sold;
    }
}
