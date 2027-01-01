package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Mods ask a villager for so many more trades, and count them (Village Names repeats until the number is right). */
class TradesAdded1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static MerchantOffer offer(Item buy, int count, Item sell) {
        return new MerchantOffer(new ItemCost(buy, count), new ItemStack(sell), 8, 1, 0.05F);
    }

    @Test
    void askingForOneTradeAddsOne() {
        List<MerchantOffer> offers = new ArrayList<>(List.of(offer(Items.WHEAT, 18, Items.EMERALD)));
        VillagerBridge.addChecked(offers, List.of(offer(Items.POTATO, 15, Items.EMERALD), offer(Items.CARROT, 15, Items.EMERALD)), 1);
        assertEquals(2, offers.size());
    }

    @Test
    void aTradeTheVillagerHasStaysOnceAndTheCheaperOneIsKept() {
        MerchantOffer dear = offer(Items.WHEAT, 20, Items.EMERALD), cheap = offer(Items.WHEAT, 18, Items.EMERALD);
        List<MerchantOffer> offers = new ArrayList<>(List.of(dear));
        VillagerBridge.addChecked(offers, List.of(cheap), 1);
        assertEquals(1, offers.size());
        assertSame(cheap, offers.get(0));
        VillagerBridge.addChecked(offers, List.of(dear), 1);
        assertSame(cheap, offers.get(0));
        assertEquals(1, offers.size());
    }
}
