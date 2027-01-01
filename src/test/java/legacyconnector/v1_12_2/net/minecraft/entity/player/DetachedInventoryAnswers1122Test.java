package legacyconnector.v1_12_2.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 inventory without a player ({@code new InventoryPlayer(null)}) works by itself, as the original class did. */
class DetachedInventoryAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void stacksJoinTheHeldOneThenTheOtherHandThenTheRest() {
        var inv = new InventoryPlayer(null);
        InventoryPlayer.mcc$set$currentItem(inv, 3);
        inv.setInventorySlotContents(1, new ItemStack(Items.STICK, 60));
        inv.setInventorySlotContents(40, new ItemStack(Items.STICK, 60));
        assertEquals(40, inv.storeItemStack(new ItemStack(Items.STICK)));
        inv.setInventorySlotContents(3, new ItemStack(Items.STICK, 60));
        assertEquals(3, inv.storeItemStack(new ItemStack(Items.STICK)));
        var more = new ItemStack(Items.STICK, 10);
        assertTrue(inv.addItemStackToInventory(more));
        assertTrue(more.isEmpty());
        assertEquals("64 64 62", inv.getStackInSlot(3).getCount() + " " + inv.getStackInSlot(40).getCount() + " " + inv.getStackInSlot(1).getCount());
    }

    /** {@code add}: a damaged item never joins another and needs a slot of its own. */
    @Test
    void aDamagedItemTakesASlotForItself() {
        var inv = new InventoryPlayer(null);
        for (int i = 0; i < 35; i++) inv.setInventorySlotContents(i, new ItemStack(Items.STICK, 64));
        var sword = new ItemStack(Items.DIAMOND_SWORD, 1, 7);
        assertTrue(inv.addItemStackToInventory(sword));
        assertTrue(sword.isEmpty());
        assertEquals(7, inv.getStackInSlot(35).getItemDamage());
        var second = new ItemStack(Items.DIAMOND_SWORD, 1, 7);
        assertFalse(inv.addItemStackToInventory(second));
        assertEquals(1, second.getCount());
    }

    @Test
    void theWheelTheCursorAndTheCountOfChanges() {
        var inv = new InventoryPlayer(null);
        inv.changeCurrentItem(1);
        assertEquals(8, InventoryPlayer.mcc$get$currentItem(inv));
        inv.changeCurrentItem(-5);
        assertEquals(0, InventoryPlayer.mcc$get$currentItem(inv));
        var held = new ItemStack(Items.APPLE);
        inv.setItemStack(held);
        assertSame(held, inv.getItemStack());
        int before = inv.getTimesChanged();
        inv.markDirty();
        assertEquals(before + 1, inv.getTimesChanged());
    }

    /** {@code setPickedItemStack}: what lies in the back changes places with the hand. */
    @Test
    void aPickedItemComesToTheHand() {
        var inv = new InventoryPlayer(null);
        var apple = new ItemStack(Items.APPLE);
        inv.setInventorySlotContents(20, apple);
        assertEquals(20, inv.getSlotFor(new ItemStack(Items.APPLE)));
        inv.setPickedItemStack(new ItemStack(Items.APPLE));
        assertEquals(0, InventoryPlayer.mcc$get$currentItem(inv));
        assertSame(apple, inv.getStackInSlot(0));
        assertTrue(inv.getStackInSlot(20).isEmpty());
        inv.deleteStack(apple);
        assertTrue(inv.getStackInSlot(0).isEmpty());
    }
}
