package org.kylebeep.legacyconnector.v1_7_10.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ItemStackedOnOtherEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The clicks of an open window ask a mod's slots what 1.7.10's Container.slotClick asked, as often and in its order. */
class OpenedContainer1710Test {
    private static java.lang.reflect.Field shutdown;
    private static boolean wasShutDown;

    @AfterAll
    static void restore() throws ReflectiveOperationException {
        if (wasShutDown) shutdown.setBoolean(NeoForge.EVENT_BUS, true);
    }

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        shutdown = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        shutdown.setAccessible(true);
        wasShutDown = shutdown.getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start(); // it is shut down in a unit test and posts nothing
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Real extends Player {
        Real() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 5), "Somebody"));
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    private static int size(ItemStack stack) {
        return stack == null ? 0 : ItemStack.mcc$get$stackSize(stack);
    }

    private final List<String> asked = new ArrayList<>();
    private boolean refuses;

    private final class Asking extends Slot {
        final int limit;

        Asking(InventoryBasic inside, int index, int limit) {
            super(inside, index, 0, 0);
            this.limit = limit;
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            asked.add("take");
            return true;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            asked.add("valid");
            return !refuses;
        }

        @Override
        public int getSlotStackLimit() {
            asked.add("limit");
            return limit;
        }

        @Override
        public void putStack(ItemStack stack) {
            asked.add("put " + size(stack));
            super.putStack(stack);
        }

        @Override
        public ItemStack decrStackSize(int count) {
            asked.add("decr " + count);
            return super.decrStackSize(count);
        }

        @Override
        public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
            asked.add("pickup " + size(stack));
            super.onPickupFromSlot(player, stack);
        }
    }

    /** Slot 0 takes 64, slot 1 only 5, then the hotbar. A shift-click gives one item and leaves the slot as it is when {@code endless}. */
    private final class Box extends Container {
        final InventoryBasic inside = new InventoryBasic("Box", true, 2);
        boolean endless, retries, another;

        Box(EntityPlayer player) {
            addSlotToContainer(new Asking(inside, 0, 64));
            addSlotToContainer(new Asking(inside, 1, 5));
            for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(player.inventory, i, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public void retrySlotClick(int slot, int button, boolean shift, EntityPlayer player) {
            if (retries) asked.add("retry " + slot);
            if (another && slot == 0) slotClick(1, button, 1, player);
            super.retrySlotClick(slot, button, shift, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            asked.add("transfer " + index);
            if (asked.size() > 200) throw new IllegalStateException("asked for ever");
            return endless ? getSlot(index).getStack().copy() : null;
        }
    }

    private Real player;
    private Box box;
    private LegacyMenu menu;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        player = new Real();
        var old = (EntityPlayer) EntityBridge.wrap(player);
        box = new Box(old);
        menu = new LegacyMenu(null, 7, player.getInventory(), box, null);
        player.containerMenu = menu;
    }

    private void fill(int slot, Item item, int count) {
        box.inside.setInventorySlotContents(slot, new ItemStack(item, count, 0));
    }

    private void click(String expected, int slot, int button, ClickType type) {
        asked.clear();
        menu.clicked(slot, button, type, player);
        assertEquals(expected, String.join(", ", asked));
    }

    @Test
    void takingAll() {
        fill(0, Items.coal, 10);
        click("take, decr 10, pickup 10", 0, 0, ClickType.PICKUP);
        assertEquals(10, menu.getCarried().getCount());
        assertNull(box.inside.getStackInSlot(0));
    }

    @Test
    void aFullSlotIsAskedForItsLimitTwice() {
        menu.setCarried(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 10));
        click("valid, limit, limit, put 5", 1, 0, ClickType.PICKUP);
        assertEquals(5, menu.getCarried().getCount());
        assertEquals(5, size(box.inside.getStackInSlot(1)));
    }

    @Test
    void addingToAStack() {
        fill(0, Items.coal, 3);
        menu.setCarried(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 4));
        click("take, valid, limit", 0, 0, ClickType.PICKUP);
        assertEquals(7, size(box.inside.getStackInSlot(0)));
        assertEquals(0, menu.getCarried().getCount());
    }

    @Test
    void aKeyOfTheHotbar() {
        fill(0, Items.coal, 10);
        click("take, decr 10, put 0, pickup 10", 0, 3, ClickType.SWAP);
        assertEquals(10, player.getInventory().getItem(3).getCount());
    }

    /** The second round goes over the slots again and has to find those of the first one empty, the player's own too. */
    @Test
    void aDoubleClickEmptiesTheBagAndHasRoomLeft() {
        fill(0, Items.coal, 10);
        player.getInventory().setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 30));
        menu.setCarried(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 5));
        menu.clicked(1, 0, ClickType.PICKUP_ALL, player);
        assertEquals(45, menu.getCarried().getCount());
        assertNull(box.inside.getStackInSlot(0));
        assertEquals(0, player.getInventory().getItem(3).getCount());
    }

    @Test
    void aShiftClickThatMovesNothingEnds() {
        fill(0, Items.coal, 10);
        box.endless = true;
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        assertEquals(1, asked.stream().filter("transfer 0"::equals).count());
    }

    /** 1.7.10 asked a container's own retrySlotClick after every round that left the same item in the slot, whatever the round had moved. */
    @Test
    void aRetryOfTheModsOwnIsAskedAfterARoundThatMovedNothing() {
        fill(0, Items.coal, 10);
        box.endless = true;
        box.retries = true;
        click("take, transfer 0, retry 0", 0, 0, ClickType.QUICK_MOVE);
    }

    /** A retry of a mod's own may shift-click another slot first; the round it was asked for is still the last one. */
    @Test
    void aShiftClickInsideTheLastRetryDoesNotStartTheOuterOneAgain() {
        fill(0, Items.coal, 10);
        fill(1, Items.coal, 2);
        box.endless = true;
        box.another = true;
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        assertEquals(1, asked.stream().filter("transfer 0"::equals).count());
        assertEquals(1, asked.stream().filter("transfer 1"::equals).count());
    }

    /** Bundles and other mods' items answer before the old code, as in every window of today's game. */
    @Test
    void whoAnswersForTheTwoStacksComesFirst() {
        fill(0, Items.coal, 10);
        menu.setCarried(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        java.util.function.Consumer<ItemStackedOnOtherEvent> answers = event -> event.setCanceled(true);
        NeoForge.EVENT_BUS.addListener(ItemStackedOnOtherEvent.class, answers);
        try {
            click("", 0, 1, ClickType.PICKUP);
        } finally {
            NeoForge.EVENT_BUS.unregister(answers);
        }
        assertEquals(10, size(box.inside.getStackInSlot(0)));
        assertEquals(1, menu.getCarried().getCount());
    }

    /** The modern game does the click of a container that is not the open window; the slot still gets the whole cursor, not the part that was taken. */
    @Test
    void takingOntoTheSameItemGivesTheWholeCursor() {
        player.containerMenu = new LegacyMenu(null, 8, player.getInventory(), new Box((EntityPlayer) EntityBridge.wrap(player)), null);
        fill(0, Items.coal, 10);
        refuses = true;
        menu.setCarried(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 4));
        asked.clear();
        menu.clicked(0, 0, ClickType.PICKUP, player);
        assertEquals(14, menu.getCarried().getCount());
        assertEquals("pickup 14", asked.get(asked.size() - 1));
    }

    /** 1.7.10 left nothing where the game used a stack up; one old code counted down stays until that code clears the slot. */
    @Test
    void onlyOldCodeLeavesAStackOfNone() {
        var chest = new net.minecraft.world.SimpleContainer(3);
        for (legacyconnector.v1_7_10.net.minecraft.inventory.IInventory old : List.of(ModernInventory1710.of(chest),
                new org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInventoryTile(chest))) {
            for (int i = 0; i < 2; i++) old.setInventorySlotContents(i, new ItemStack(Items.coal, 2, 0));
            assertEquals(2, size(old.getStackInSlot(0)));
            assertEquals(2, size(old.getStackInSlot(1)));
            chest.getItem(0).shrink(2);
            old.getStackInSlot(1).splitStack(2);
            assertNull(old.getStackInSlot(0), old.getClass().getName());
            org.junit.jupiter.api.Assertions.assertNotNull(old.getStackInSlot(1), old.getClass().getName());
        }
        var mine = player.getInventory();
        var his = ((EntityPlayer) EntityBridge.wrap(player)).inventory;
        mine.selected = 2;
        for (int slot : new int[] {2, 5, 38}) {
            mine.setItem(slot, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 1));
            assertEquals(1, size(his.getStackInSlot(slot)));
            mine.getItem(slot).shrink(1);
        }
        assertEquals(0, size(his.getStackInSlot(2)));
        org.junit.jupiter.api.Assertions.assertNotNull(his.getCurrentItem(), "its own code may still read the item in use");
        assertNull(his.getStackInSlot(5));
        assertNull(his.armorItemInSlot(2));
        ItemStack seen = ItemStack.mcc$wrap(mine.getItem(5));
        if (seen != null) ItemStack.mcc$set$stackSize(seen, 0);
        assertNull(his.getStackInSlot(5), "the game used it up, not the code that writes 0 to it afterwards");
        mine.selected = 3;
        assertNull(his.getStackInSlot(2));
        org.junit.jupiter.api.Assertions.assertFalse(his.hasItemStack(new ItemStack(Items.coal, 1, 0)), "none of the slots has coal any more");
        // what a hopper and a furnace do
        chest.setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 2));
        for (legacyconnector.v1_7_10.net.minecraft.inventory.IInventory old : List.of(ModernInventory1710.of(chest), new org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInventoryTile(chest))) {
            org.junit.jupiter.api.Assertions.assertNotNull(old.getStackInSlot(2));
        }
        chest.removeItem(2, 2);
        assertNull(ModernInventory1710.of(chest).getStackInSlot(2));
    }

    /** Modern code shrinks a stack of a mod's inventory itself and then says that the container changed. */
    @Test
    void theModsOwnInventoryIsEmptiedToo() {
        var inside = new InventoryBasic("Bag", true, 2);
        for (int i = 0; i < 2; i++) inside.setInventorySlotContents(i, new ItemStack(Items.coal, 2, 0));
        var view = LegacyInventoryContainer.of(inside);
        view.getItem(0).shrink(2);
        inside.getStackInSlot(1).splitStack(2);
        view.setChanged();
        assertNull(inside.getStackInSlot(0));
        org.junit.jupiter.api.Assertions.assertNotNull(inside.getStackInSlot(1), "the mod counted that one down itself");
    }
}
