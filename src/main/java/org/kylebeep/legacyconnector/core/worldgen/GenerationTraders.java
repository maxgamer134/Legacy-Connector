package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;

/**
 * Traders that legacy generators place while a chunk generates (village pieces, a mod's spawnEntityInWorld during population).
 *
 * <p>A trader added to a chunk that is still generating is saved on the spot, and saving rolls its trades when it has none yet. A trade may read the
 * real level: a modern mod's book trade asks for the regional difficulty, which loads a chunk. From a generation worker that waits for the server
 * thread, which waits for this generation, and the server hangs. Vanilla's structure villagers have no profession, so they have no trades to roll;
 * 1.7.10 and 1.12.2 villagers spawn with one. Such a trader gets an empty offer list instead: an empty list is not saved, so the loaded trader rolls
 * its trades the first time they are asked for, on the server thread (1.7.10 and 1.12.2 also built a villager's list on first use).</p>
 */
public final class GenerationTraders {
    private GenerationTraders() {}

    /** Leaves the trades of {@code entity} to be rolled after load when it is a trader being added to a generating chunk. */
    public static void deferTrades(LevelAccessor target, Entity entity) {
        if (entity instanceof AbstractVillager trader && target instanceof WorldGenLevel && !(target instanceof ServerLevel)) {
            trader.offers = new MerchantOffers();
        }
    }
}
