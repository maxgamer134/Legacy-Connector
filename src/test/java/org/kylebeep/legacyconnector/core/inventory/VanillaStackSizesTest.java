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
    /** Filled once the game is booted: the items cannot be read before. */
    private static List<Item> touched;
    private final List<DataComponentMap> before = new java.util.ArrayList<>();

    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        touched = List.of(Items.COBBLESTONE, Items.GRAVEL, Items.WHITE_WOOL, Items.RED_WOOL, Items.BLACK_WOOL, Items.INK_SAC, Items.BONE_MEAL,
                Items.ENDER_PEARL, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.DIAMOND_SWORD, Items.BARRIER);
    }

    @BeforeEach
    void remember() {
        for (Item item : touched) before.add(item.components());
    }

    @AfterEach
    void restore() {
        for (int i = 0; i < touched.size(); i++) touched.get(i).components = before.get(i);
    }

    private static int size(Item item) {
        return new ItemStack(item).getMaxStackSize();
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.Item of1122(String name) {
        return legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:" + name);
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.Item of1710(String name) {
        return (legacyconnector.v1_7_10.net.minecraft.item.Item) legacyconnector.v1_7_10.net.minecraft.item.Item.itemRegistry.getObject("minecraft:" + name);
    }

    @Test
    void of1122() {
        of1122("cobblestone").setMaxStackSize(8192);
        assertEquals(8192, size(Items.COBBLESTONE));
        assertEquals(64, size(Items.GRAVEL), "one nobody touched");
        of1122("ender_pearl").setMaxStackSize(4096);
        assertEquals(4096, size(Items.ENDER_PEARL));
        of1122("wool").setMaxStackSize(8192);
        for (Item wool : List.of(Items.WHITE_WOOL, Items.RED_WOOL, Items.BLACK_WOOL)) assertEquals(8192, size(wool), wool.toString());
        of1122("dye").setMaxStackSize(200);
        assertEquals(200, size(Items.INK_SAC));
        assertEquals(200, size(Items.BONE_MEAL));
        assertEquals(64, size(Items.BARRIER));
    }

    @Test
    void of1710() {
        of1710("cobblestone").setMaxStackSize(1024);
        assertEquals(1024, size(Items.COBBLESTONE));
        assertEquals(64, size(Items.GRAVEL), "one nobody touched");
        of1710("wool").setMaxStackSize(100);
        for (Item wool : List.of(Items.WHITE_WOOL, Items.RED_WOOL, Items.BLACK_WOOL)) assertEquals(100, size(wool), wool.toString());
        of1710("potion").setMaxStackSize(16);
        assertEquals(16, size(Items.POTION));
        assertEquals(16, size(Items.SPLASH_POTION));
        assertEquals(1, size(Items.LINGERING_POTION), "not a form of the 1.7.10 potion");
        assertEquals(64, size(Items.BARRIER));
    }

    /** What wears stays at one per stack: today's game refuses a stack of things that wear. */
    @Test
    void whatWearsStaysAtOne() {
        of1122("diamond_sword").setMaxStackSize(8);
        of1710("diamond_sword").setMaxStackSize(8);
        assertEquals(1, size(Items.DIAMOND_SWORD));
    }
}
