package org.kylebeep.legacyconnector.v1_7_10.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A container that lays out more or fewer slots while its window is open is followed by the menu. */
class SlotsGrow1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Changing extends legacyconnector.v1_7_10.net.minecraft.inventory.Container {
        final legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic inventory = new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic("test", false, 27);

        void lay(int count) {
            inventorySlots.clear();
            inventoryItemStacks.clear();
            for (int i = 0; i < count; i++) addSlotToContainer(new legacyconnector.v1_7_10.net.minecraft.inventory.Slot(inventory, i, 8 + 18 * i, 20));
        }

        @Override
        public boolean canInteractWith(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }
    }

    @Test
    void slotsThatComeLater() {
        var container = new Changing();
        var menu = new LegacyMenu(null, 1, new Inventory(null), container, null);
        assertEquals(0, menu.slots.size());
        container.lay(3);
        menu.initializeContents(1, List.of(new ItemStack(Items.STONE, 5), ItemStack.EMPTY, new ItemStack(Items.STICK, 7)), ItemStack.EMPTY);
        assertEquals(3, menu.slots.size());
        assertEquals(5, container.inventory.getStackInSlot(0).mcc$count());
        assertEquals(7, menu.getSlot(2).getItem().getCount());
        assertEquals(44, menu.getSlot(2).x);
        container.lay(5);
        menu.setItem(4, 2, new ItemStack(Items.STONE, 9));
        assertEquals(9, container.inventory.getStackInSlot(4).mcc$count());
    }

    @Test
    void slotsThatGo() {
        var container = new Changing();
        container.lay(5);
        var menu = new LegacyMenu(null, 1, new Inventory(null), container, null);
        var first = menu.getSlot(0);
        container.lay(2);
        menu.broadcastChanges();
        assertEquals(2, menu.slots.size());
        assertSame(first, menu.getSlot(0));
        container.lay(4);
        menu.broadcastChanges();
        assertEquals(4, menu.slots.size());
        assertEquals(3, menu.getSlot(3).index);
    }
}
