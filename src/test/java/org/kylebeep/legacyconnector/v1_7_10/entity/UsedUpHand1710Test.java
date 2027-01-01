package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod uses up what is in the hand, gives the player something and writes the used-up stack back to the hand: nothing given is lost. */
class UsedUpHand1710Test {
    private final InventoryPlayer inventory = new InventoryPlayer(null);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static int count(InventoryPlayer inventory, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            var stack = inventory.getStackInSlot(i);
            if (stack != null && stack.mcc$modern().is(item)) n += stack.mcc$count();
        }
        return n;
    }

    @Test
    void whatAModGivesForTheLastOneStays() {
        inventory.setInventorySlotContents(0, new ItemStack(Items.glass_bottle, 1));
        ItemStack held = inventory.getStackInSlot(0);
        ItemStack.mcc$set$stackSize(held, 0);
        assertEquals(1, inventory.getFirstEmptyStack());
        assertTrue(inventory.addItemStackToInventory(new ItemStack(Items.diamond, 3)));
        inventory.setInventorySlotContents(0, held);
        assertEquals(3, count(inventory, net.minecraft.world.item.Items.DIAMOND));
        assertEquals(0, count(inventory, net.minecraft.world.item.Items.BARRIER));
    }

    @Test
    void afterTheClickTheSlotIsFree() {
        inventory.setInventorySlotContents(0, new ItemStack(Items.glass_bottle, 1));
        ItemStack.mcc$set$stackSize(inventory.getStackInSlot(0), 0);
        inventory.setInventorySlotContents(0, null);
        assertEquals(0, inventory.getFirstEmptyStack());
    }

    @Test
    void whatTheGameUsedUpLeavesTheSlotFree() {
        inventory.setInventorySlotContents(0, new ItemStack(Items.glass_bottle, 1));
        inventory.getStackInSlot(0).mcc$modern().shrink(1);
        assertEquals(0, inventory.getFirstEmptyStack());
        assertTrue(inventory.addItemStackToInventory(new ItemStack(Items.diamond, 3)));
        assertTrue(inventory.getStackInSlot(0).mcc$modern().is(net.minecraft.world.item.Items.DIAMOND));
    }

    @Test
    void anotherSlotUsedUpIsFree() {
        inventory.setInventorySlotContents(1, new ItemStack(Items.glass_bottle, 1));
        ItemStack.mcc$set$stackSize(inventory.getStackInSlot(1), 0);
        assertEquals(0, inventory.getFirstEmptyStack());
    }
}
