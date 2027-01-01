package org.kylebeep.legacyconnector.v1_7_10.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** 1.7.10, {@code Container.slotClick}: a click answers what lay in the slot, a shift-click what its first round answered, every other kind of click nothing. */
class ClickAnswers1710Test {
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
            inventory.setInventorySlotContents(0, new ItemStack(Items.apple, 3));
            full = addSlotToContainer(new Slot(inventory, 0, 0, 0));
            addSlotToContainer(new Slot(inventory, 1, 18, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    /** The menu of a container whose shift-click takes two rounds. */
    private static class Menu extends LegacyMenu {
        Box box;

        Menu() {
            super(null, 0, null, null, null);
        }

        @Override
        public boolean mcc$runsOldClicks() {
            return false;
        }

        @Override
        public boolean mcc$modernClick(int slotId, int button, int mode, EntityPlayer player) {
            if (mode != 1) return true;
            box.mcc$transferred(new ItemStack(Items.apple, 3));
            box.mcc$transferred(new ItemStack(Items.apple, 1));
            return true;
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

    @Test
    void aShiftClickAnswersItsFirstRound() throws ReflectiveOperationException {
        var box = shown();
        assertEquals(3, ItemStack.mcc$get$stackSize(box.slotClick(0, 0, 1, null))); // the slot looks as before: a crafting result is there again at once
    }

    @Test
    void aClickAnswersACopyOfWhatLayThere() throws ReflectiveOperationException {
        var box = shown();
        ItemStack answer = box.slotClick(0, 0, 0, null);
        assertEquals(3, ItemStack.mcc$get$stackSize(answer));
        assertNotSame(box.full.getStack(), answer);
        assertNull(box.slotClick(1, 1, 0, null));
        assertNull(box.slotClick(-999, 0, 0, null));
    }

    @Test
    void theOtherClicksAnswerNothing() throws ReflectiveOperationException {
        var box = shown();
        assertNull(box.slotClick(0, 0, 2, null));
        assertNull(box.slotClick(0, 2, 0, null)); // the middle button is a click of its own kind
    }
}
