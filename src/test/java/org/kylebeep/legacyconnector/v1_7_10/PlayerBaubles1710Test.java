package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.BaublesApi;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** The inventory Baubles kept for each player, which mods hold, read and replace. */
class PlayerBaubles1710Test {
    private EntityPlayer player;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void somebody() throws ReflectiveOperationException {
        player = Allocated.of(EntityPlayerMP.class);
    }

    static class Ring extends Item implements IBauble {
        final List<String> calls = new ArrayList<>();
        boolean fits = true;

        @Override public BaubleType getBaubleType(ItemStack stack) { return BaubleType.RING; }
        @Override public void onWornTick(ItemStack stack, EntityLivingBase player) {}
        @Override public void onEquipped(ItemStack stack, EntityLivingBase player) { calls.add("on"); }
        @Override public void onUnequipped(ItemStack stack, EntityLivingBase player) { calls.add("off"); }
        @Override public boolean canEquip(ItemStack stack, EntityLivingBase player) { return fits; }
        @Override public boolean canUnequip(ItemStack stack, EntityLivingBase player) { return true; }
    }

    @Test
    void everyCallAnswersTheSameInventory() throws ReflectiveOperationException {
        var baubles = PlayerHandler.getPlayerBaubles(player);
        assertSame(baubles, PlayerHandler.getPlayerBaubles(player));
        assertSame(baubles, BaublesApi.getBaubles(player));
        assertInstanceOf(InventoryBaubles.class, BaublesApi.getBaubles(player));
        baubles.blockEvents = true;
        assertTrue(PlayerHandler.getPlayerBaubles(player).blockEvents);
        assertSame(player, baubles.player.get());
        assertNotSame(baubles, PlayerHandler.getPlayerBaubles(Allocated.of(EntityPlayerMP.class)));
        assertEquals("", baubles.getInventoryName());
    }

    @Test
    void baublesAreCalledWhenTheSlotIsWritten() {
        var ring = new Ring();
        var stack = new ItemStack(ring);
        IInventory baubles = BaublesApi.getBaubles(player);
        baubles.setInventorySlotContents(1, stack);
        assertEquals(List.of("on"), ring.calls);
        assertSame(stack, BaublesApi.mcc$slots(player).getStackInSlot(1));
        assertSame(stack, baubles.decrStackSize(1, 1));
        assertEquals(List.of("on", "off"), ring.calls);
        assertNull(BaublesApi.mcc$slots(player).getStackInSlot(1));

        PlayerHandler.getPlayerBaubles(player).blockEvents = true;
        baubles.setInventorySlotContents(1, stack);
        baubles.setInventorySlotContents(1, null);
        assertEquals(List.of("on", "off"), ring.calls);
        PlayerHandler.getPlayerBaubles(player).blockEvents = false;

        baubles.setInventorySlotContents(2, stack);
        ring.calls.clear();
        assertSame(stack, baubles.getStackInSlotOnClosing(2));
        assertNull(baubles.getStackInSlot(2));
        assertEquals(List.of(), ring.calls);
    }

    @Test
    void aSlotAsksTheBaubleAndItsKind() {
        var ring = new Ring();
        var stack = new ItemStack(ring);
        var baubles = BaublesApi.getBaubles(player);
        assertTrue(baubles.isItemValidForSlot(1, stack));
        assertFalse(baubles.isItemValidForSlot(3, stack));
        ring.fits = false;
        assertFalse(baubles.isItemValidForSlot(1, stack));
        assertFalse(baubles.isItemValidForSlot(1, new ItemStack(Items.stick)));
    }

    @Test
    void theArrayIsTheSlots() {
        var baubles = PlayerHandler.getPlayerBaubles(player);
        var stick = new ItemStack(Items.stick);
        baubles.stackList[0] = stick;
        PlayerHandler.mcc$writeBack(player);
        assertSame(stick, BaublesApi.mcc$slots(player).getStackInSlot(0));
        BaublesApi.mcc$slots(player).setInventorySlotContents(0, null);
        assertNull(PlayerHandler.getPlayerBaubles(player).stackList[0]);
    }

    @Test
    void aNewInventoryIsNobodysUntilItIsSet() {
        var stick = new ItemStack(Items.stick);
        BaublesApi.getBaubles(player).setInventorySlotContents(0, stick);
        var own = new InventoryBaubles(player);
        assertNull(own.getStackInSlot(0));
        var bone = new ItemStack(Items.bone);
        own.setInventorySlotContents(3, bone);
        assertNull(BaublesApi.getBaubles(player).getStackInSlot(3));

        var before = PlayerHandler.getPlayerBaubles(player);
        PlayerHandler.setPlayerBaubles(player, own);
        assertSame(own, BaublesApi.getBaubles(player));
        assertNull(BaublesApi.mcc$slots(player).getStackInSlot(0));
        assertSame(bone, BaublesApi.mcc$slots(player).getStackInSlot(3));
        assertSame(stick, before.getStackInSlot(0), "the old one keeps what it held");
        before.setInventorySlotContents(3, null);
        assertSame(bone, BaublesApi.mcc$slots(player).getStackInSlot(3));

        PlayerHandler.clearPlayerBaubles(player);
        assertNull(BaublesApi.mcc$slots(player).getStackInSlot(3));
        assertNotSame(own, BaublesApi.getBaubles(player));
    }

    /** A mod's own container gives its inventory the player's array, and sets it as the player's when it closes. */
    @Test
    void anInventoryThatSharesThePlayersArrayWritesTheSlots() {
        var shared = new InventoryBaubles(player);
        shared.stackList = PlayerHandler.getPlayerBaubles(player).stackList;
        var stick = new ItemStack(Items.stick);
        shared.setInventorySlotContents(0, stick);
        assertSame(stick, BaublesApi.mcc$slots(player).getStackInSlot(0));
        PlayerHandler.setPlayerBaubles(player, shared);
        assertSame(stick, BaublesApi.mcc$slots(player).getStackInSlot(0));
        assertSame(shared, BaublesApi.getBaubles(player));
    }

    @Test
    void itIsSavedAndReadInBaublesForm() {
        var baubles = PlayerHandler.getPlayerBaubles(player);
        baubles.setInventorySlotContents(2, new ItemStack(Items.stick));
        var tag = new NBTTagCompound();
        baubles.saveNBT(tag);
        var list = tag.getTagList("Baubles.Inventory", 10);
        assertEquals(1, list.tagCount());
        assertEquals(2, list.getCompoundTagAt(0).getByte("Slot"));

        var read = new InventoryBaubles(null);
        read.setInventorySlotContents(0, new ItemStack(Items.bone));
        read.readNBT(tag);
        assertSame(Items.stick, read.getStackInSlot(2).getItem());
        assertSame(Items.bone, read.getStackInSlot(0).getItem(), "only the slots the list names");
    }

    @Test
    void theContainerHearsOfChanges() {
        var heard = new ArrayList<IInventory>();
        var baubles = PlayerHandler.getPlayerBaubles(player);
        baubles.setEventHandler(new Container() {
            @Override public boolean canInteractWith(EntityPlayer p) { return true; }
            @Override public void onCraftMatrixChanged(IInventory inventory) { heard.add(inventory); }
        });
        baubles.setInventorySlotContents(0, new ItemStack(Items.stick));
        baubles.decrStackSize(0, 1);
        assertEquals(List.of(baubles, baubles), heard);
    }
}
