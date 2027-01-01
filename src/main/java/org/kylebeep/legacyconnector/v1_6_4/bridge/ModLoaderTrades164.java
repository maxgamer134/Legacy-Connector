package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import legacyconnector.v1_6_4.net.minecraft.src.TradeEntry;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;

/**
 * The trades ModLoader mods gave a profession. As in Forge, one handler per profession, registered with its first trade; the entries draw in the order
 * they came. Forge 1.3.2 to 1.6.4 then handed the item's durability on where its number belonged, so most trades there offered nothing usable; ModLoader
 * itself, and Forge since 1.7, take the item. So does this.
 */
public final class ModLoaderTrades164 implements VillagerRegistry.IVillageTradeHandler {
    /** An entry and its item, looked up when a villager asks: other mods may still make items after the trade was added. */
    private record Trade(TradeEntry entry, Supplier<Item> item) {}

    private static final ModLoaderTrades164[] BY_PROFESSION = new ModLoaderTrades164[6];

    private final List<Trade> trades = new CopyOnWriteArrayList<>();

    private ModLoaderTrades164() {}

    /** A profession outside 0 to 5 fails as it did there. */
    public static synchronized void add(int profession, TradeEntry entry) {
        ModLoaderTrades164 handler = BY_PROFESSION[profession];
        if (handler == null) {
            handler = BY_PROFESSION[profession] = new ModLoaderTrades164();
            VillagerRegistry.instance().registerVillageTradeHandler(profession, handler);
        }
        handler.trades.add(new Trade(entry, Ids.later(entry.id)));
    }

    @Override
    public void manipulateTradesForVillager(EntityVillager villager, MerchantRecipeList list, Random random) {
        for (Trade trade : trades) {
            Item item = trade.item.get();
            if (item == null) continue; // the number belongs to nothing
            TradeEntry e = trade.entry;
            if (e.buying) VillagerRegistry.addEmeraldBuyRecipe(villager, list, random, item, e.chance, e.min, e.max);
            else VillagerRegistry.addEmeraldSellRecipe(villager, list, random, item, e.chance, e.min, e.max);
        }
    }
}
