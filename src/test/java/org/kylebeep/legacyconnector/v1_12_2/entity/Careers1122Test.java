package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.ITradeList;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerCareer;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A villager of a mod's profession has one career and offers that career's trades, all of them; a vanilla career is the modern profession it became. */
class Careers1122Test {
    private static VillagerRegistry.VillagerProfession trader;
    private static VillagerCareer baker, smith;
    private static VillagerProfession modern;

    /** A villager without a world (never constructed). */
    static final class Loose extends Villager {
        VillagerData data;
        MerchantOffers made;
        RandomSource source;

        private Loose() {
            super(EntityType.VILLAGER, null);
        }

        @Override
        public VillagerData getVillagerData() {
            return data;
        }

        @Override
        public MerchantOffers getOffers() {
            return made;
        }

        @Override
        public RandomSource getRandom() {
            return source;
        }
    }

    private static Loose villager(VillagerProfession profession, int level, long seed) throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Loose v = (Loose) ((sun.misc.Unsafe) f.get(null)).allocateInstance(Loose.class);
        v.data = new VillagerData(VillagerType.PLAINS, profession, level);
        v.made = new MerchantOffers();
        v.source = RandomSource.create(seed);
        return v;
    }

    private static ITradeList sells(Item item) {
        return (merchant, list, random) -> list.add(new MerchantRecipe(new ItemStack(Items.EMERALD), new ItemStack(item)));
    }

    @BeforeAll
    static void register() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        ((MappedRegistry<?>) BuiltInRegistries.VILLAGER_PROFESSION).unfreeze();
        VillagerRegistry.mcc$registerVanilla();
        trader = new VillagerRegistry.VillagerProfession("careers:trader", "careers:textures/trader.png", "careers:textures/zombie.png");
        baker = new VillagerCareer(trader, "careers.baker").addTrade(1, sells(Items.BREAD), sells(Items.CAKE), sells(Items.COOKIE)).addTrade(6, sells(Items.PUMPKIN_PIE));
        smith = new VillagerCareer(trader, "careers.smith").addTrade(1, sells(Items.IRON_SWORD), sells(Items.IRON_AXE), sells(Items.IRON_HOE));
        VillagerRegistry.instance().register(trader);
        modern = Professions1122.modern(trader);
    }

    private static List<VillagerTrades.ItemListing> listings(VillagerProfession profession, int level) {
        var levels = new Int2ObjectOpenHashMap<List<VillagerTrades.ItemListing>>();
        for (int i = 1; i <= 5; i++) levels.put(i, new ArrayList<>());
        VillagerTrades1122.onTrades(new VillagerTradesEvent(levels, profession));
        return levels.get(level);
    }

    @Test
    void aVillagerKeepsOneCareerAndOffersAllOfItsTrades() throws Exception {
        Set<String> seen = new HashSet<>();
        for (int seed = 0; seed < 20; seed++) {
            Loose villager = villager(modern, 1, seed);
            // as vanilla does: two of the level's listings that have an offer
            for (var listing : listings(modern, 1)) {
                var offer = villager.made.size() < 2 ? listing.getOffer(villager, villager.source) : null;
                if (offer != null) villager.made.add(offer);
            }
            assertEquals(2, villager.made.size());
            VillagerTrades1122.offersMade(villager);
            VillagerCareer career = Professions1122.career(villager);
            assertSame(career, Professions1122.career(villager));
            seen.add(career.getName());
            Set<String> sold = villager.made.stream().map(o -> BuiltInRegistries.ITEM.getKey(o.getResult().getItem()).getPath()).collect(Collectors.toSet());
            assertEquals(career == baker ? Set.of("bread", "cake", "cookie") : Set.of("iron_sword", "iron_axe", "iron_hoe"), sold);
            assertEquals(3, villager.made.size(), "no trade twice");
        }
        assertEquals(Set.of("careers.baker", "careers.smith"), seen);
    }

    @Test
    void levelsPastTheFifthJoinIt() throws Exception {
        assertEquals(1, listings(modern, 5).size());
        Loose villager = villager(modern, 5, 1);
        Professions1122.career(villager, baker);
        VillagerTrades1122.offersMade(villager);
        assertEquals(1, villager.made.size());
        assertEquals(30, villager.made.get(0).getXp());
    }

    /** Saving asks this before it makes offers: a mod's villager makes them when a player trades, as in 1.12.2. */
    @Test
    void onlyAModsVillagerWaitsForATrade() throws Exception {
        assertTrue(VillagerTrades1122.tradesOfMods(villager(modern, 1, 1)));
        assertEquals(false, VillagerTrades1122.tradesOfMods(villager(VillagerProfession.FARMER, 1, 1)));
    }

    @Test
    void theNameIsTheCareers() throws Exception {
        Loose villager = villager(modern, 1, 1);
        Professions1122.career(villager, smith);
        assertTrue(Professions1122.name(villager).toString().contains("entity.minecraft.villager.careers.trader.careers.smith"));
        assertNull(Professions1122.name(villager(VillagerProfession.FARMER, 1, 1)));
    }

    @Test
    void aTradeOfAVanillaCareerGoesToTheProfessionItBecame() throws Exception {
        VillagerCareer fisherman = VillagerRegistry.FARMER.mcc$careers().get(1);
        assertEquals("fisherman", fisherman.getName());
        int farmers = listings(VillagerProfession.FARMER, 2).size();
        fisherman.addTrade(2, sells(Items.BOW));
        assertEquals(farmers, listings(VillagerProfession.FARMER, 2).size());
        assertEquals(1, listings(VillagerProfession.FISHERMAN, 2).size());
        assertSame(fisherman, Professions1122.career(villager(VillagerProfession.FISHERMAN, 1, 1)));
        // a career a mod adds to a vanilla profession has no modern profession of its own
        assertSame(VillagerProfession.CLERIC, Professions1122.modern(new VillagerCareer(VillagerRegistry.PRIEST, "careers.monk")));
    }
}
