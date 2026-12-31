package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/** Two worn tools of an old mod become one with the damage the old game gave it, though the modern maximum is one higher than the mod's. */
class OldRepairTest {
    private static Item of1710, of1122;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var registry = OpenItemRegistry.open();
        try {
            of1710 = new LegacyItemAdapter(new legacyconnector.v1_7_10.net.minecraft.item.Item().setMaxDamage(100).setMaxStackSize(1), 0, new Item.Properties().durability(101));
            of1122 = new Legacy1122Item(new legacyconnector.v1_12_2.net.minecraft.item.Item().setMaxDamage(100).setMaxStackSize(1), 0, new Item.Properties().durability(101));
        } finally {
            registry.restore();
        }
    }

    private static ItemStack worn(Item item, int damage) {
        var stack = new ItemStack(Holder.direct(item));
        stack.setDamageValue(damage);
        return stack;
    }

    /** What the modern game makes of the two, then corrected. */
    private static int repaired(Item item, int first, int second) {
        ItemStack a = worn(item, first), b = worn(item, second);
        int max = a.getMaxDamage();
        var result = worn(item, Math.max(max - (max - first + max - second + max * 5 / 100), 0));
        LegacyDurability.combinedInGrid(List.of(ItemStack.EMPTY, a, ItemStack.EMPTY, b), result);
        return result.getDamageValue();
    }

    @Test
    void twoWornToolsAreAsWornAsInTheOldGame() {
        for (Item item : List.of(of1710, of1122)) {
            // 40 and 30 uses left and 5 for the repair, of 100
            assertEquals(25, repaired(item, 60, 70));
            assertEquals(0, repaired(item, 10, 10));
        }
        // the game's own: 250 uses, nothing to correct
        assertEquals(250 - (50 + 50 + 12), repaired(Items.IRON_PICKAXE, 200, 200));
    }

    @Test
    void theAnvilCountsWithTheModsMaximum() {
        assertEquals(100, LegacyDurability.stated(worn(of1710, 1), 101));
        assertEquals(100, LegacyDurability.stated(worn(of1122, 1), 101));
        assertEquals(LegacyDurability.UNBREAKING, LegacyDurability.stated(worn(of1710, 1), LegacyDurability.UNBREAKING));
        assertEquals(250, LegacyDurability.stated(new ItemStack(Items.IRON_PICKAXE), 250));
    }
}
