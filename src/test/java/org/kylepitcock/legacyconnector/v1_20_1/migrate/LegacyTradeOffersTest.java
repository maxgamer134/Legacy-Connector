package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffer;
import org.junit.jupiter.api.Test;

/**
 * {@code ItemListing.getOffer} as a 1.20.1 mod calls it: a trader the mod passes reaches the listing unchanged; without one (a mod listing every trade of
 * every profession) the listing gets a stand-in from a running level, and before any level exists it sees null, as on 1.20.1.
 */
class LegacyTradeOffersTest {
    private static final class Recording implements VillagerTrades.ItemListing {
        Entity seen;
        boolean called;

        @Override
        public MerchantOffer getOffer(Entity trader, RandomSource random) {
            called = true;
            seen = trader;
            return null;
        }
    }

    @Test
    void withoutAnyLevelTheListingSeesNoTraderAsOn1201() {
        Recording listing = new Recording();
        LegacyTradeOffers.getOffer(listing, null, RandomSource.create(1));
        assertSame(true, listing.called);
        assertNull(listing.seen);
    }

    @Test
    void theTradersOwnRandomAndAbsentAnswerPassThrough() {
        Recording listing = new Recording();
        assertNull(LegacyTradeOffers.getOffer(listing, null, RandomSource.create(2)));
        assertNull(LegacyTradeOffers.standIn());
    }
}
