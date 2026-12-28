package legacyconnector.v1_12_2.net.minecraft.entity.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.12.2 gave the vanilla careers 1.12's trade table, so mods that read a career (trade viewers, mods adding to a level) saw vanilla's
 * trades. The modern vanilla villagers keep trading natively: those trades are not added to them a second time.
 */
class VanillaCareerTrades1122Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        VillagerRegistry.mcc$registerVanilla();
    }

    private static Map<String, VillagerRegistry.VillagerCareer> careers() {
        Map<String, VillagerRegistry.VillagerCareer> all = new LinkedHashMap<>();
        for (var profession : VillagerRegistry.mcc$professions()) {
            if (!"minecraft".equals(profession.getRegistryName().getNamespace())) continue;
            for (var career : profession.mcc$careers()) all.put(career.getName(), career);
        }
        return all;
    }

    @Test
    void everyVanillaCareerHasItsLevels() {
        Map<String, Integer> levels = Map.ofEntries(Map.entry("farmer", 4), Map.entry("fisherman", 2), Map.entry("shepherd", 2), Map.entry("fletcher", 2),
                Map.entry("librarian", 6), Map.entry("cartographer", 4), Map.entry("cleric", 4), Map.entry("armor", 4), Map.entry("weapon", 3),
                Map.entry("tool", 3), Map.entry("butcher", 2), Map.entry("leather", 3), Map.entry("nitwit", 0));
        var careers = careers();
        for (var e : levels.entrySet()) {
            var career = careers.get(e.getKey());
            assertNotNull(career, e.getKey());
            assertEquals(e.getValue(), career.mcc$levels(), e.getKey());
        }
        assertEquals(4, careers.get("farmer").getTrades(0).size());
        assertEquals(16, careers.get("shepherd").getTrades(1).size());
    }

    @Test
    void everyVanillaTradeMakesAnOfferWithoutAWorld() {
        Random random = new Random(7);
        int vanilla = 0;
        for (var career : careers().values()) {
            for (int level = 0; level < career.mcc$levels(); level++) {
                for (var trade : career.getTrades(level)) {
                    if (!VillagerRegistry.mcc$vanillaTrade(trade)) continue; // another test's mod trade
                    vanilla++;
                    var list = new MerchantRecipeList();
                    trade.addMerchantRecipe(null, list, random);
                    assertEquals(1, list.size(), career.getName() + " level " + (level + 1) + " " + trade.getClass().getSimpleName());
                    assertFalse(list.get(0).getItemToSell().isEmpty());
                }
            }
        }
        // 1.12.2's table: 91 trade lists over the twelve careers that trade
        assertEquals(91, vanilla);
    }

    @Test
    void theFarmerBuysWheatAndTheCartographerSellsMaps() {
        var trades = careers().get("farmer").getTrades(0);
        var list = new MerchantRecipeList();
        var random = new Random(1);
        trades.get(0).addMerchantRecipe(null, list, random);
        var recipe = list.get(0);
        assertSame(Items.WHEAT, recipe.getItemToBuy().getItem());
        int wheat = recipe.getItemToBuy().getCount();
        assertTrue(wheat >= 18 && wheat <= 22);
        assertSame(Items.EMERALD, recipe.getItemToSell().getItem());
        // a treasure map offered without a world is the map without a target, for listings
        var cartographer = careers().get("cartographer").getTrades(3);
        assertEquals(2, cartographer.size());
        var maps = new MerchantRecipeList();
        cartographer.get(0).addMerchantRecipe(null, maps, random);
        assertSame(Items.FILLED_MAP, maps.get(0).getItemToSell().getItem());
        assertSame(Items.COMPASS, maps.get(0).getSecondItemToBuy().getItem());
    }

    @Test
    void onlyModTradesReachTheModernVillagers() {
        var farmer = careers().get("farmer");
        EntityVillager.ITradeList modTrade = new EntityVillager.EmeraldForItems(Items.BEETROOT, new EntityVillager.PriceInfo(10, 12));
        farmer.addTrade(2, modTrade);
        assertFalse(VillagerRegistry.mcc$vanillaTrade(modTrade));
        var bus = net.neoforged.bus.api.BusBuilder.builder().build();
        org.kylebeep.legacyconnector.v1_12_2.entity.VillagerTrades1122.register(bus);
        it.unimi.dsi.fastutil.ints.Int2ObjectMap<List<net.minecraft.world.item.trading.VillagerTrades.ItemListing>> trades =
                new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
        for (int level = 1; level <= 5; level++) trades.put(level, new ArrayList<>());
        bus.post(new net.neoforged.neoforge.event.village.VillagerTradesEvent(trades, net.minecraft.world.entity.npc.villager.VillagerProfession.FARMER));
        int added = 0;
        for (var level : trades.values()) added += level.size();
        assertEquals(1, added);
        assertEquals(1, trades.get(2).size());
    }
}
