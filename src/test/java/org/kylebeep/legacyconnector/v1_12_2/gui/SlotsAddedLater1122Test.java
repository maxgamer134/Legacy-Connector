package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A container that is given slots after it was opened (a list that arrives from the server later): the open menu has them too, as the old game did. */
class SlotsAddedLater1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Somebody extends Player {
        Somebody() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 6), "Somebody"));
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

    private static final class Growing extends Container {
        private final InventoryBasic items = new InventoryBasic("test", false, 27);

        void grow(int to) {
            for (int i = inventorySlots.size(); i < to; i++) addSlotToContainer(new Slot(items, i, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static LegacyMenu1122 open(Growing container) throws ReflectiveOperationException {
        return new LegacyMenu1122(null, 1, new Inventory(new Somebody()), container, null);
    }

    @Test
    void theSlotsAreThereAtTheNextLook() throws ReflectiveOperationException {
        var container = new Growing();
        var menu = open(container);
        assertEquals(0, menu.slots.size());
        container.grow(3);
        menu.broadcastChanges();
        assertEquals(3, menu.slots.size());
        menu.broadcastChanges();
        assertEquals(3, menu.slots.size(), "only once");
        container.grow(5);
        menu.mcc$followSlots();
        assertEquals(5, menu.slots.size());
        assertEquals(4, menu.slots.get(4).index);
    }

    @Test
    void whatTheServerSendsForSuchASlotArrives() throws ReflectiveOperationException {
        var container = new Growing();
        container.grow(1);
        var menu = open(container);
        container.grow(2);
        menu.setItem(1, 1, new ItemStack(Items.DIAMOND, 7));
        assertEquals(7, menu.slots.get(1).getItem().getCount());
        assertEquals(7, container.items.getStackInSlot(1).getCount());
    }

    @Test
    void whatTheServerSentTooEarlyWaitsForItsSlot() throws ReflectiveOperationException {
        var container = new Growing();
        container.grow(1);
        var menu = open(container);
        menu.initializeContents(1, java.util.List.of(new ItemStack(Items.APPLE, 2), new ItemStack(Items.DIAMOND, 7), new ItemStack(Items.STICK, 5)), ItemStack.EMPTY);
        menu.setItem(2, 2, new ItemStack(Items.STICK, 9));
        assertEquals(1, menu.slots.size());
        container.grow(3);
        menu.mcc$followSlots();
        assertEquals(2, menu.slots.get(0).getItem().getCount());
        assertEquals(7, menu.slots.get(1).getItem().getCount());
        assertEquals(9, menu.slots.get(2).getItem().getCount(), "the last word counts");
        assertEquals(9, container.items.getStackInSlot(2).getCount());
    }

    @Test
    void slotsThatWentAwayLeaveNothingBehind() throws ReflectiveOperationException {
        var container = new Growing();
        container.grow(4);
        var menu = open(container);
        menu.slots.get(3).set(new ItemStack(Items.DIAMOND, 7));
        menu.broadcastChanges();
        container.inventorySlots.subList(2, 4).clear();
        menu.broadcastChanges();
        assertEquals(2, menu.slots.size());
        assertEquals(2, menu.remoteSlots.size());
        assertEquals(2, menu.lastSlots.size());
        container.grow(4);
        menu.mcc$followSlots();
        assertEquals(4, menu.remoteSlots.size());
        assertEquals(0, menu.remoteSlots.get(3).getCount(), "the client is sent the new slot's contents");
        menu.broadcastChanges();
        assertEquals(7, menu.remoteSlots.get(3).getCount());
    }

    @Test
    void anExchangedSlotKeepsItsNumber() throws ReflectiveOperationException {
        var container = new Growing();
        container.grow(3);
        var menu = open(container);
        container.items.setInventorySlotContents(20, new Slot(container.items, 1, 0, 0).getStack());
        menu.slots.get(1).set(new ItemStack(Items.APPLE, 2));
        container.inventorySlots.set(1, new Slot(container.items, 20, 0, 0));
        menu.slots.get(1).set(new ItemStack(Items.DIAMOND, 7));
        assertEquals(3, menu.slots.size());
        assertEquals(1, menu.slots.get(1).index);
        assertEquals(7, container.items.getStackInSlot(20).getCount());
        assertEquals(2, container.items.getStackInSlot(1).getCount());
    }

    /** What the client's game mode does around a click: it counts the slots, and after the click reads as many. */
    private static void clickAndWalk(LegacyMenu1122 menu, int slot, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        int counted = menu.slots.size();
        menu.clicked(slot, button, type, player);
        for (int i = 0; i < counted; i++) menu.slots.get(i).getItem();
    }

    @Test
    void slotsThatWentAwayStayForTheWalkOfAClick() throws ReflectiveOperationException {
        var container = new Growing();
        container.grow(4);
        var somebody = new Somebody();
        var menu = new LegacyMenu1122(null, 1, somebody.getInventory(), container, null);
        menu.slots.get(0).set(new ItemStack(Items.DIAMOND, 7));
        menu.slots.get(3).set(new ItemStack(Items.DIAMOND, 5));
        container.inventorySlots.subList(2, 4).clear();
        clickAndWalk(menu, 3, 0, net.minecraft.world.inventory.ClickType.PICKUP, somebody);
        assertEquals(4, menu.slots.size(), "until the next look");
        assertEquals(0, menu.getCarried().getCount(), "nothing is taken from a slot that went away");
        clickAndWalk(menu, 0, 0, net.minecraft.world.inventory.ClickType.PICKUP, somebody);
        assertEquals(7, menu.getCarried().getCount());
        clickAndWalk(menu, 0, 0, net.minecraft.world.inventory.ClickType.PICKUP_ALL, somebody);
        assertEquals(7, menu.getCarried().getCount(), "a double click gathers nothing there either");
        assertEquals(false, menu.canDragTo(new net.minecraft.world.inventory.Slot(null, 3, 0, 0) {{ index = 3; }}), "nor does a drag leave anything");
        menu.mcc$followSlots();
        assertEquals(2, menu.slots.size());
        assertEquals(false, menu.isValidSlotIndex(3));
    }

    @Test
    void aClickOnALateSlotIsTakenAndReachesIt() throws ReflectiveOperationException {
        var container = new Growing();
        container.grow(1);
        var somebody = new Somebody();
        var menu = new LegacyMenu1122(null, 1, somebody.getInventory(), container, null);
        container.grow(3);
        assertEquals(true, menu.isValidSlotIndex(2), "the server asks this first");
        assertEquals(false, menu.isValidSlotIndex(3));
        menu.setCarried(new ItemStack(Items.DIAMOND, 7));
        container.grow(5);
        menu.clicked(4, 0, net.minecraft.world.inventory.ClickType.PICKUP, somebody);
        assertEquals(7, container.items.getStackInSlot(4).getCount());
        assertEquals(0, menu.getCarried().getCount());
    }
}
