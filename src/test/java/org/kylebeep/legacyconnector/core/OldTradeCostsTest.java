package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.ItemCost;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class OldTradeCostsTest {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindTradeRule();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static ItemStack tagged(String... keys) {
        CompoundTag tag = new CompoundTag();
        for (String key : keys) tag.putInt(key, 1);
        ItemStack s = new ItemStack(Items.PAPER, 2);
        if (keys.length > 0) s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return s;
    }

    private static boolean takes(ItemCost cost, ItemStack given) {
        return OldTradeCosts.takes(cost, given, cost.test(given));
    }

    @Test
    void upTo1710AnyStackOfTheItemPays() {
        ItemCost cost = OldTradeCosts.anyKind(tagged("dim"));
        assertEquals(2, cost.count());
        assertEquals(1, cost.itemStack().get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("dim", 0), "the window shows the mod's own stack");
        assertTrue(takes(cost, tagged()));
        assertTrue(takes(cost, tagged("other")));
        assertFalse(takes(cost, new ItemStack(Items.STONE)));
        assertFalse(takes(cost, ItemStack.EMPTY));
    }

    @Test
    void from18ThePricesTagIsHeldByTheStack() {
        ItemCost cost = OldTradeCosts.tagHeld(tagged("a"));
        assertTrue(takes(cost, tagged("a")));
        assertTrue(takes(cost, tagged("a", "b")));
        assertFalse(takes(cost, tagged("b")));
        assertFalse(takes(cost, tagged()));
        ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(3);
        assertFalse(takes(OldTradeCosts.tagHeld(new ItemStack(Items.IRON_SWORD)), worn), "a worn tool is not the asked one");
        assertTrue(takes(OldTradeCosts.tagHeld(worn), worn));
    }

    @Test
    void aTradeOfTheGameKeepsItsOwnTest() {
        ItemCost cost = new ItemCost(Items.PAPER, 1);
        assertTrue(OldTradeCosts.takes(cost, tagged(), true));
        assertFalse(OldTradeCosts.takes(cost, tagged(), false));
    }
}
