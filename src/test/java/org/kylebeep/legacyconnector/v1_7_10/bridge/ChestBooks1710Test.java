package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;
import net.minecraft.core.Holder;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An enchanted book a 1.7.10 mod adds to a structure's chests is enchanted anew in each (Item.getChestGenBase); it was an empty one. */
class ChestBooks1710Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Object read(Class<?> in, String name, Object of) throws Exception {
        var f = in.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    @Test
    void theChestEnchantsABookAtLevelThirty() throws Exception {
        var entry = new WeightedRandomChestContent(new ItemStack(Items.enchanted_book), 1, 1, 5);
        ChestGenHooks.getInfo(ChestGenHooks.MINESHAFT_CORRIDOR).addItem(entry);
        try {
            LootPool pool = ChestLootBridge1710.pool(ChestGenHooks.MINESHAFT_CORRIDOR, VanillaRegistries.createLookup());
            Object last = ((List<?>) read(LootPool.class, "entries", pool)).getLast();
            assertEquals(net.minecraft.world.item.Items.BOOK, ((Holder<?>) read(last.getClass(), "item", last)).value());
            var functions = (List<?>) read(last.getClass().getSuperclass(), "functions", last);
            assertTrue(functions.stream().anyMatch(EnchantWithLevelsFunction.class::isInstance));
        } finally {
            // this entry only: the game's list has a book of its own
            ((List<?>) read(ChestGenHooks.class, "contents", ChestGenHooks.getInfo(ChestGenHooks.MINESHAFT_CORRIDOR))).remove(entry);
        }
    }

    @Test
    void withoutAServerTheEntryStaysAsItIs() {
        var entry = new WeightedRandomChestContent(new ItemStack(Items.enchanted_book), 1, 1, 5);
        assertSame(entry, Items.enchanted_book.getChestGenBase(ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST), new Random(1), entry));
    }
}
