package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod uses up what is in the hand, gives the player something and writes the used-up stack back to the hand: nothing given is lost. */
class UsedUpHand1710Test {
    private final InventoryPlayer inventory = new InventoryPlayer(null);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A full inventory asks its player whether he is in creative. */
    private void ownedBySurvivalPlayer() throws Exception {
        var player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Allocated.set(player, net.minecraft.world.entity.player.Player.class, "abilities", new net.minecraft.world.entity.player.Abilities());
        var field = InventoryPlayer.class.getDeclaredField("mcc$inv");
        field.setAccessible(true);
        Allocated.set(field.get(inventory), net.minecraft.world.entity.player.Inventory.class, "player", player);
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

    /** A second stack is used up before anything is given: the one in the hand still has its slot. */
    @Test
    void anotherStackUsedUpAfterTheHandChangesNothing() {
        inventory.setInventorySlotContents(0, new ItemStack(Items.glass_bottle, 1));
        ItemStack held = inventory.getStackInSlot(0);
        ItemStack.mcc$set$stackSize(held, 0);
        ItemStack.mcc$set$stackSize(new ItemStack(Items.paper, 1), 0);
        assertTrue(inventory.addItemStackToInventory(new ItemStack(Items.diamond, 3)));
        inventory.setInventorySlotContents(0, held);
        assertEquals(3, count(inventory, net.minecraft.world.item.Items.DIAMOND));
    }

    @Test
    void afterTheClickTheSlotIsFree() {
        inventory.setInventorySlotContents(0, new ItemStack(Items.glass_bottle, 1));
        ItemStack.mcc$set$stackSize(inventory.getStackInSlot(0), 0);
        inventory.setInventorySlotContents(0, null);
        assertEquals(0, inventory.getFirstEmptyStack());
    }

    /** Nothing took the used-up stack out of the slot, and the rest is full: an item picked up later finds the room. */
    @Test
    void aTickLaterTheSlotIsFree() throws Exception {
        ownedBySurvivalPlayer();
        var bus = net.neoforged.bus.api.BusBuilder.builder().build();
        org.kylebeep.legacyconnector.core.UsedUpHand.register(bus);
        for (int i = 1; i < 36; i++) inventory.setInventorySlotContents(i, new ItemStack(Items.paper, 64));
        inventory.setInventorySlotContents(0, new ItemStack(Items.glass_bottle, 1));
        ItemStack.mcc$set$stackSize(inventory.getStackInSlot(0), 0);
        assertFalse(inventory.addItemStackToInventory(new ItemStack(Items.diamond, 3)));
        bus.post(new net.neoforged.neoforge.event.tick.LevelTickEvent.Pre(() -> true, null));
        assertEquals(0, inventory.getFirstEmptyStack());
        assertTrue(inventory.addItemStackToInventory(new ItemStack(Items.diamond, 3)));
        assertEquals(3, count(inventory, net.minecraft.world.item.Items.DIAMOND));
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
