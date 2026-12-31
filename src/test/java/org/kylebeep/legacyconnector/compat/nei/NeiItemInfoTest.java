package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.ItemStackMap;
import legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils;
import legacyconnector.v1_7_10.codechicken.nei.api.API;
import legacyconnector.v1_7_10.codechicken.nei.api.ItemInfo;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What mods tell NEI about items, in the public maps of its {@code ItemInfo}, and the two helpers they compare and unpack stacks with. */
class NeiItemInfoTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void forget() {
        ItemInfo.nameOverrides.clear();
        ItemInfo.itemOverrides.clear();
        ItemInfo.itemVariants.clear();
        ItemInfo.hiddenItems.clear();
        API.setItemListEntries(Items.dye, null);
    }

    private static ItemStack dye(int damage) {
        return new ItemStack(Items.dye, 1, damage);
    }

    private static List<net.minecraft.world.item.Item> modern(List<net.minecraft.world.item.ItemStack> stacks) {
        List<net.minecraft.world.item.Item> out = new ArrayList<>();
        for (var s : stacks) out.add(s.getItem());
        return out;
    }

    @Test
    void aNameIsInThePublicMapAndOnTheTooltip() {
        API.setOverrideName(dye(4), "blue stone");
        assertEquals("blue stone", ItemInfo.getNameOverride(dye(4)));
        assertNull(ItemInfo.getNameOverride(dye(3)));
        List<Component> lines = new ArrayList<>(List.of(Component.literal("Lapis Lazuli")));
        NeiBridge.nameTooltip(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI), lines);
        assertEquals("blue stone", lines.get(0).getString());
        ItemInfo.nameOverrides.remove(dye(4)); // another mod takes it back
        lines.set(0, Component.literal("Lapis Lazuli"));
        NeiBridge.nameTooltip(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI), lines);
        assertEquals("Lapis Lazuli", lines.get(0).getString());
    }

    @Test
    void aGivenStackStandsInPlaceOfTheItemsOwn() {
        assertEquals(java.util.Set.of(), NeiBridge.relistedItems());
        API.addItemListEntry(dye(4));
        assertEquals(1, ItemInfo.itemOverrides.get(Items.dye).size());
        var gone = NeiBridge.relistedItems();
        assertTrue(gone.contains(net.minecraft.world.item.Items.LAPIS_LAZULI), "removed before the given ones are added");
        assertTrue(gone.contains(net.minecraft.world.item.Items.BONE_MEAL), "every subtype is an item of its own here");
        assertEquals(List.of(net.minecraft.world.item.Items.LAPIS_LAZULI), modern(NeiBridge.listedItems()));
    }

    @Test
    void noStacksListTheItemsOwnAgain() {
        API.setItemListEntries(Items.dye, List.of(dye(4)));
        API.setItemListEntries(Items.dye, List.of());
        assertEquals(List.of(), NeiBridge.listedItems());
        assertEquals(java.util.Set.of(), NeiBridge.relistedItems());
    }

    @Test
    void everyDamageHidesEverySubtype() {
        API.hideItem(dye(32767));
        var hidden = modern(NeiBridge.hiddenItems());
        assertTrue(hidden.contains(net.minecraft.world.item.Items.LAPIS_LAZULI));
        assertTrue(hidden.contains(net.minecraft.world.item.Items.BONE_MEAL));
        assertFalse(ItemInfo.isHidden(Items.coal));
        ItemInfo.hiddenItems.add(ItemStackMap.wildcard(Items.coal));
        assertTrue(ItemInfo.isHidden(Items.coal));
    }

    @Test
    void theAmountIsComparedBeforeTheDamage() {
        assertTrue(NEIServerUtils.compareStacks(new ItemStack(Items.dye, 1, 9), new ItemStack(Items.dye, 2, 3)) < 0);
        assertTrue(NEIServerUtils.compareStacks(dye(9), dye(3)) > 0);
        assertEquals(0, NEIServerUtils.compareStacks(dye(3), dye(3)));
        assertEquals(-1, NEIServerUtils.compareStacks(null, dye(3)));
        assertEquals(1, NEIServerUtils.compareStacks(dye(3), null));
        assertEquals(Integer.signum(Item.getIdFromItem(Items.coal) - Item.getIdFromItem(Items.dye)), Integer.signum(NEIServerUtils.compareStacks(new ItemStack(Items.coal, 64), dye(3))));
    }

    @Test
    void onlyStacksAreUnpacked() {
        ItemStack[] stacks = {dye(1), dye(2)};
        assertSame(stacks, NEIServerUtils.extractRecipeItems(stacks));
        assertArrayEquals(new ItemStack[] {stacks[0]}, NEIServerUtils.extractRecipeItems(stacks[0]));
        assertArrayEquals(new ItemStack[] {stacks[1], null}, NEIServerUtils.extractRecipeItems(Arrays.asList(stacks[1], null)));
        assertThrows(ClassCastException.class, () -> NEIServerUtils.extractRecipeItems("ingotIron"));
        assertThrows(ClassCastException.class, () -> NEIServerUtils.extractRecipeItems(Items.coal));
        assertThrows(ClassCastException.class, () -> NEIServerUtils.extractRecipeItems(null));
        assertEquals(1, NEIServerUtils.mcc$stacks(Items.coal).length, "the layer's own handlers unpack what recipes hold");
    }
}
