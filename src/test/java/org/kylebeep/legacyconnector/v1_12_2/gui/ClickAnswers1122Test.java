package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** 1.12.2, {@code Container.slotClick}: a click answers what lay in the slot, a shift-click what its rounds answered, every other kind of click nothing. */
class ClickAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    /** Two slots, three apples in the first. */
    public static class Box extends Container {
        final Slot full;

        public Box() {
            var inventory = new InventoryBasic("box", false, 2);
            inventory.setInventorySlotContents(0, new ItemStack(Items.APPLE, 3));
            full = addSlotToContainer(new Slot(inventory, 0, 0, 0));
            addSlotToContainer(new Slot(inventory, 1, 18, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        /** Each round moves up to {@code most} apples into the second slot. */
        int most;

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            int had = full.getStack().getCount();
            ItemStack before = full.getStack().copy();
            if (had == 0 || most == 0) return ItemStack.EMPTY;
            full.putStack(had > most ? new ItemStack(Items.APPLE, had - most) : ItemStack.EMPTY);
            return before;
        }
    }

    /** The menu of a container, only as far as it repeats a shift-click. */
    private static class Menu extends LegacyMenu1122 {
        Box box;

        Menu() {
            super(null, 0, null, null, null);
        }

        @Override
        public void mcc$modernClick(int slotId, int button, ClickType type) {
            if (type != ClickType.QUICK_MOVE) return;
            for (int round = 0; round < 9; round++) {
                ItemStack answer = box.transferStackInSlot(null, slotId);
                box.mcc$transferred(slotId, answer);
                if (answer.isEmpty() || !ItemStack.areItemsEqual(answer, box.full.getStack())) return;
            }
        }
    }

    /** A box that a window shows. */
    private static Box shown() throws ReflectiveOperationException {
        var box = new Box();
        var menu = org.kylebeep.legacyconnector.Allocated.of(Menu.class);
        menu.box = box;
        box.mcc$menu = menu;
        return box;
    }

    private static ItemStack shiftClick(int most) throws ReflectiveOperationException {
        var box = shown();
        box.most = most;
        return box.slotClick(0, 0, ClickType.QUICK_MOVE, null);
    }

    @Test
    void aShiftClickAnswersOnlyWhenItWentOn() throws ReflectiveOperationException {
        assertTrue(shiftClick(64).isEmpty()); // all at once: the slot is empty and 1.12.2 forgot the round's answer
        assertEquals(2, shiftClick(1).getCount()); // 3, 2, 1: the last round after which the slot still held apples answered 2
        assertTrue(shiftClick(0).isEmpty());
    }

    @Test
    void theOlderGamesAnsweredTheFirstRound() {
        var three = new ItemStack(Items.APPLE, 3);
        assertEquals(3, Container.mcc$shiftAnswer(ItemStack.EMPTY, three, ItemStack.EMPTY, true).getCount());
        assertEquals(3, Container.mcc$shiftAnswer(three, new ItemStack(Items.APPLE, 1), ItemStack.EMPTY, true).getCount());
    }

    @Test
    void aClickAnswersACopyOfWhatLayThere() throws ReflectiveOperationException {
        var box = shown();
        ItemStack answer = box.slotClick(0, 0, ClickType.PICKUP, null);
        assertEquals(3, answer.getCount());
        assertNotSame(box.full.getStack(), answer);
        assertTrue(box.slotClick(1, 1, ClickType.PICKUP, null).isEmpty());
        assertTrue(box.slotClick(-999, 0, ClickType.PICKUP, null).isEmpty());
    }

    @Test
    void theOtherClicksAnswerNothing() throws ReflectiveOperationException {
        var box = shown();
        assertTrue(box.slotClick(0, 0, ClickType.SWAP, null).isEmpty());
        assertTrue(box.slotClick(0, 2, ClickType.PICKUP, null).isEmpty()); // the middle button is a click of its own kind
    }
}
