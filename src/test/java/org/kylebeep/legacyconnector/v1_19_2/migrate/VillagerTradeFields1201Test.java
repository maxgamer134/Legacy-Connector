package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.trading.ItemCost;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.VillagerTradeFields1201;

/** The 1.20.1 fields of the vanilla trade listings, read from the 1.21.1 objects (ATM7 run 82: BYG's trade accessors). */
class VillagerTradeFields1201Test {
    @BeforeAll
    static void boot() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    @Test
    void emeraldForItemsAnswersItsItemAndCost() {
        var trade = new VillagerTrades.EmeraldForItems(Items.STICK, 32, 16, 2);
        assertSame(Items.STICK, VillagerTradeFields1201.emeraldForItemsItem(trade));
        assertEquals(32, VillagerTradeFields1201.emeraldForItemsCost(trade));
    }

    @Test
    void itemsAndEmeraldsToItemsAnswersItsCounts() {
        var trade = new VillagerTrades.ItemsAndEmeraldsToItems(new ItemCost(Items.COD, 6), 1, new ItemStack(Items.COOKED_COD, 4), 16, 1, 0.05f, java.util.Optional.empty());
        assertSame(Items.COD, VillagerTradeFields1201.toItemsFromItem(trade).getItem());
        assertEquals(6, VillagerTradeFields1201.toItemsFromCount(trade));
        assertEquals(4, VillagerTradeFields1201.toItemsToCount(trade));
    }

    @Test
    void itemsForEmeraldsAnswersItsNumberOfItems() {
        var trade = new VillagerTrades.ItemsForEmeralds(Items.BREAD, 1, 6, 16, 1);
        assertEquals(6, VillagerTradeFields1201.forEmeraldsNumberOfItems(trade));
    }

    @Test
    void suspiciousStewAnswersItsFirstEffect() {
        var trade = new VillagerTrades.SuspiciousStewForEmerald(
                new SuspiciousStewEffects(java.util.List.of(new SuspiciousStewEffects.Entry(MobEffects.NIGHT_VISION, 100))), 15, 0.05f);
        assertSame(MobEffects.NIGHT_VISION.value(), VillagerTradeFields1201.stewEffect(trade));
        assertEquals(100, VillagerTradeFields1201.stewDuration(trade));
    }
}
