package org.kylebeep.legacyconnector.core.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An old mod or script that gives one of the game's own items another stack size, as CraftTweaker's {@code <minecraft:cobblestone>.maxStackSize = 8192} does. */
class VanillaStackSizesTest {
    private static final List<Item> TOUCHED = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
    private final List<DataComponentMap> before = new java.util.ArrayList<>();

    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void remember() {
        for (Item item : TOUCHED) before.add(item.components());
    }

    @AfterEach
    void restore() {
        for (int i = 0; i < TOUCHED.size(); i++) TOUCHED.get(i).components = before.get(i);
    }

    private static int size(Item item) {
        return new ItemStack(item).getMaxStackSize();
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.Item of1710(String name) {
        return (legacyconnector.v1_7_10.net.minecraft.item.Item) legacyconnector.v1_7_10.net.minecraft.item.Item.itemRegistry.getObject("minecraft:" + name);
    }

    @Test
    void of1710() {
        of1710("potion").setMaxStackSize(16);
        assertEquals(16, size(Items.POTION));
        assertEquals(16, size(Items.SPLASH_POTION));
        assertEquals(1, size(Items.LINGERING_POTION), "not a form of the 1.7.10 potion");
    }
}
