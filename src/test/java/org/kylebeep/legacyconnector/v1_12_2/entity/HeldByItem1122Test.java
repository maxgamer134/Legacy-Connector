package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** {@code InventoryPlayer.hasItemStack} compares the item and its damage, not what else is on it. */
class HeldByItem1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @Test
    void anItemIsFoundByItemAndDamage() {
        var inventory = new InventoryPlayer(null);
        var named = new ItemStack(Items.IRON_SWORD, 1, 3);
        named.setStackDisplayName("Blade");
        inventory.setInventorySlotContents(4, named);
        assertTrue(inventory.hasItemStack(new ItemStack(Items.IRON_SWORD, 1, 3)));
        assertFalse(inventory.hasItemStack(new ItemStack(Items.IRON_SWORD, 1, 4)));
    }
}
