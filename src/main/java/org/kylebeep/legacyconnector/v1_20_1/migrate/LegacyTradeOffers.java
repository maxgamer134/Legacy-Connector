package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * {@code ItemListing.getOffer(trader, random)} as a 1.20.1 mod calls it ({@code mc-calls.tsv}). Mods that list every trade of every profession (a JEI trade
 * page) pass no trader: 1.20.1's vanilla listings sold their stack without one, while 1.21.1's {@code ItemsForEmeralds} reads {@code trader.level()} for its
 * enchantment provider and threw, so whole professions vanished from the list. Without a trader the listing gets a stand-in: a marker entity in the
 * client's level (on a client) or the server's overworld. It is no villager, so a listing that asks for the villager's type or the merchant (and gave
 * nothing for a missing trader on 1.20.1) still gives nothing. A listing that also failed without a trader on 1.20.1 (a treasure map needs a server
 * level) still fails or answers null, as the mod expects.
 */
public final class LegacyTradeOffers {
    private LegacyTradeOffers() {}

    public static MerchantOffer getOffer(VillagerTrades.ItemListing listing, Entity trader, RandomSource random) {
        if (trader == null) trader = standIn();
        return listing.getOffer(trader, random);
    }

    /** A marker entity in some level, or null before any level exists (then the listing sees null, as on 1.20.1). */
    static Entity standIn() {
        Level level = FMLLoader.getCurrent().getDist() != null && FMLLoader.getCurrent().getDist().isClient() ? Client.level() : null;
        if (level == null) {
            var server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) level = server.overworld();
        }
        return level == null ? null : EntityType.MARKER.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
    }

    /** Client-only lookup, kept out of the common class so a dedicated server never loads the client classes. */
    private static final class Client {
        static Level level() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null ? null : mc.level;
        }
    }
}
