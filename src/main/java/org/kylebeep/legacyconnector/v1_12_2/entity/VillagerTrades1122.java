package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.IMerchant;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerCareer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.trading.MerchantOffer;
import org.slf4j.LoggerFactory;

/**
 * The trades of the careers of 1.8 to 1.12.2 ({@code VillagerCareer.addTrade}) as modern villager trades (career levels past five join level five).
 * Trades added to a vanilla career go to the modern profession that career became, beside its own; 1.12's own trades of those careers are not added.
 * A villager of a mod's profession has one of its careers ({@link Professions1122#career}), trades that career's list only, and offers, as in
 * those versions, all trades of a level instead of the two vanilla picks.
 */
public final class VillagerTrades1122 {
    private static final int LEVELS = 5;
    /** Villager experience of a trade by level, vanilla's scale: with one point for each trade the second level took ten trades and the fifth 250. */
    private static final int[] EXPERIENCE = {2, 10, 15, 25, 30};

    private VillagerTrades1122() {}

    public static void register(net.neoforged.bus.api.IEventBus game) {
        game.addListener(VillagerTrades1122::onTrades);
    }

    static void onTrades(net.neoforged.neoforge.event.village.VillagerTradesEvent e) {
        for (VillagerRegistry.VillagerProfession profession : VillagerRegistry.mcc$professions()) {
            for (VillagerCareer career : profession.mcc$careers()) {
                if (Professions1122.modern(career) != e.getType()) continue;
                for (int level = 1; level <= LEVELS; level++) {
                    // 1.12's own trades of the vanilla careers: the modern vanilla villager already trades natively
                    for (var trade : trades(career, level)) if (!VillagerRegistry.mcc$vanillaTrade(trade)) e.getTrades().get(level).add(new CareerTrade(career, trade, level));
                }
            }
        }
    }

    /** The trades a career unlocks at a modern level (1 to 5). */
    static List<EntityVillager.ITradeList> trades(VillagerCareer career, int level) {
        List<EntityVillager.ITradeList> out = new ArrayList<>();
        for (int i = level - 1; i < (level == LEVELS ? career.mcc$levels() : level); i++) {
            var trades = career.getTrades(i);
            if (trades != null) out.addAll(trades);
        }
        return out;
    }

    /** A modern trade listing that asks the legacy trade list for one trade; it has none for a villager of another career. */
    record CareerTrade(VillagerCareer career, EntityVillager.ITradeList trade, int level) implements ItemListing {
        @Override
        public MerchantOffer getOffer(Entity trader, RandomSource random) {
            if (trader instanceof Villager villager && Professions1122.legacy(villager.getVillagerData().getProfession()) != null) {
                if (Professions1122.career(villager) != career) return null;
                var offers = offers(trade, level, trader, random);
                if (offers.isEmpty()) return null;
                pickedFor(villager).put(trade, offers);
                return offers.get(0);
            }
            var offers = offers(trade, level, trader, random);
            return offers.isEmpty() ? null : offers.get(0);
        }
    }

    /** The trades vanilla has picked for the villager whose offers are being made, with the offers they made. */
    private record Picked(WeakReference<Villager> villager, int level, Map<EntityVillager.ITradeList, List<MerchantOffer>> trades) {}

    private static final ThreadLocal<Picked> PICKED = new ThreadLocal<>();

    private static Map<EntityVillager.ITradeList, List<MerchantOffer>> pickedFor(Villager villager) {
        int level = villager.getVillagerData().getLevel();
        Picked now = PICKED.get();
        if (now == null || now.level() != level || now.villager().get() != villager) {
            now = new Picked(new WeakReference<>(villager), level, new IdentityHashMap<>());
            PICKED.set(now);
        }
        return now.trades();
    }

    /** Whether this villager's trades are those of a mod's career. */
    public static boolean tradesOfMods(Villager villager) {
        return Professions1122.legacy(villager.getVillagerData().getProfession()) != null;
    }

    /**
     * A villager has made the offers of its level: one with a legacy career gets the rest of the level's trades, and all of them stand in the order the
     * career has them, as 1.12.2 went through its list. A trade may make several offers.
     */
    public static void offersMade(Villager villager) {
        if (villager.level() != null && villager.level().isClientSide()) return;
        VillagerCareer career = Professions1122.career(villager);
        if (career == null || Professions1122.legacy(villager.getVillagerData().getProfession()) == null) return;
        int level = villager.getVillagerData().getLevel();
        var picked = pickedFor(villager);
        PICKED.remove();
        var all = villager.getOffers();
        for (var made : picked.values()) all.removeIf(offer -> offer == made.get(0));
        for (var trade : trades(career, Math.max(1, Math.min(LEVELS, level)))) {
            var made = picked.get(trade);
            all.addAll(made != null ? made : offers(trade, level, villager, villager.getRandom()));
        }
    }

    private static List<MerchantOffer> offers(EntityVillager.ITradeList trade, int level, Entity trader, RandomSource random) {
        try {
            MerchantRecipeList list = new MerchantRecipeList();
            IMerchant merchant = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(trader) instanceof IMerchant m ? m : null;
            trade.addMerchantRecipe(merchant, list, new java.util.Random(random.nextLong()));
            List<MerchantOffer> out = new ArrayList<>();
            for (MerchantRecipe recipe : list) {
                MerchantOffer made = recipe.mcc$toModern();
                if (made == null) continue;
                out.add(made.getXp() == 0 ? made : new MerchantOffer(made.getItemCostA(), made.getItemCostB(), made.getResult(), made.getUses(), made.getMaxUses(),
                        EXPERIENCE[Math.max(1, Math.min(LEVELS, level)) - 1], made.getPriceMultiplier()));
            }
            return out;
        } catch (RuntimeException | LinkageError ex) {
            LoggerFactory.getLogger("LegacyConnector/Villagers").debug("A 1.12.2 trade list failed: {}", ex.toString());
            return List.of();
        }
    }
}
