package org.kylebeep.legacyconnector.v1_7_10.gui;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Container.slotClick of a container no window shows (a mod's machine or test clicks in it), as 1.7.10's bytecode has it. */
class UnopenedContainer1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Real extends Player {
        Real() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 4), "Somebody"));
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

    private static final class Clicker extends EntityPlayer {
        final List<ItemStack> dropped = new ArrayList<>();

        Clicker(Player modern) {
            super(modern);
        }

        @Override
        public EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean trace) {
            dropped.add(stack.copy());
            return null;
        }
    }

    /** Six slots of a box, the last two for coal only, then the hotbar. */
    private static final class Box extends Container {
        final InventoryBasic box = new InventoryBasic("Box", true, 6);
        /** What the slots of the box take. */
        int limit = 64;

        Box(EntityPlayer player) {
            for (int i = 0; i < 6; i++) {
                boolean fuel = i > 3;
                addSlotToContainer(new Slot(box, i, 0, 0) {
                    @Override
                    public boolean isItemValid(ItemStack stack) {
                        return !fuel || stack.getItem() == Items.coal;
                    }

                    @Override
                    public int getSlotStackLimit() {
                        return limit;
                    }
                });
            }
            for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(player.inventory, i, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = getSlot(index);
            if (!slot.getHasStack()) return null;
            ItemStack stack = slot.getStack(), before = stack.copy();
            if (!(index < 6 ? mergeItemStack(stack, 6, 15, false) : mergeItemStack(stack, 0, 6, false))) return null;
            if (ItemStack.mcc$get$stackSize(stack) == 0) slot.putStack(null);
            else slot.onSlotChanged();
            return before;
        }
    }

    private Clicker player;
    private Box box;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        player = new Clicker(new Real());
        box = new Box(player);
    }

    private void put(int slot, Item item, int count) {
        box.getSlot(slot).putStack(new ItemStack(item, count, 0));
    }

    private void slot(int slot, Item item, int count) {
        is(box.getSlot(slot).getStack(), item, count);
    }

    private void held(Item item, int count) {
        is(player.inventory.getItemStack(), item, count);
    }

    private static void is(ItemStack stack, Item item, int count) {
        if (count == 0) {
            assertNull(stack);
            return;
        }
        assertNotNull(stack);
        assertSame(item, stack.getItem());
        assertEquals(count, ItemStack.mcc$get$stackSize(stack));
    }

    @Test
    void takingAndPlacing() {
        put(0, Items.coal, 9);
        is(box.slotClick(0, 1, 0, player), Items.coal, 9);
        slot(0, Items.coal, 4);
        held(Items.coal, 5);
        box.slotClick(1, 1, 0, player);
        slot(1, Items.coal, 1);
        held(Items.coal, 4);
        box.slotClick(1, 0, 0, player);
        slot(1, Items.coal, 5);
        held(Items.coal, 0);
        box.slotClick(0, 0, 0, player);
        slot(0, Items.coal, 0);
        held(Items.coal, 4);
        put(2, Items.stick, 7);
        box.slotClick(2, 0, 0, player);
        slot(2, Items.coal, 4);
        held(Items.stick, 7);
        box.slotClick(4, 0, 0, player);
        slot(4, Items.stick, 0);
        held(Items.stick, 7);
    }

    /** 1.7.10 adds "less than none" to the slot: what is over its limit goes to the hand. */
    @Test
    void aSlotOverItsLimitGivesTheRestToTheHand() {
        for (int button = 0; button < 2; button++) {
            box.limit = 1;
            put(0, Items.coal, 16);
            player.inventory.setItemStack(new ItemStack(Items.coal, 4, 0));
            box.slotClick(0, button, 0, player);
            slot(0, Items.coal, 1);
            held(Items.coal, 19);
        }
    }

    private int count(Item item) {
        int n = 0;
        List<ItemStack> all = new ArrayList<>(player.dropped);
        for (Object slot : box.inventorySlots) all.add(((Slot) slot).getStack());
        all.add(player.inventory.getItemStack());
        for (ItemStack stack : all) if (stack != null && stack.getItem() == item) n += ItemStack.mcc$get$stackSize(stack);
        return n;
    }

    /** Every click, with every kind of stack in the slot, the hand and the hotbar: as many items after it as before. */
    @Test
    void noClickLosesOrMakesItems() {
        int[] counts = {0, 1, 4, 16, 64};
        for (int limit : new int[] {1, 16, 64}) for (Item in : new Item[] {Items.coal, Items.stick}) for (int there : counts) for (int hand : counts)
            for (int key : new int[] {0, 5}) for (int at : new int[] {0, 4, 6}) for (int mode : new int[] {0, 1, 2, 4, 5, 6}) for (int button = 0; button < 2; button++) {
                box = new Box(player);
                box.limit = limit;
                player.dropped.clear();
                for (int i = 6; i < 15; i++) box.getSlot(i).putStack(null);
                if (there > 0) put(at, in, there);
                if (key > 0) put(7, Items.stick, key);
                player.inventory.setItemStack(hand == 0 ? null : new ItemStack(Items.coal, hand, 0));
                int coal = count(Items.coal), sticks = count(Items.stick);
                if (mode == 5) {
                    box.slotClick(-999, Container.func_94534_d(0, button), 5, player);
                    for (int i : new int[] {at, 1, 2}) box.slotClick(i, Container.func_94534_d(1, button), 5, player);
                    box.slotClick(-999, Container.func_94534_d(2, button), 5, player);
                } else {
                    box.slotClick(at, button, mode, player);
                }
                String click = "limit " + limit + ", " + there + " " + (in == Items.coal ? "coal" : "sticks") + " in slot " + at + ", " + hand + " coal in the hand, " + key
                        + " sticks in the hotbar, mode " + mode + ", button " + button;
                assertEquals(coal, count(Items.coal), click);
                assertEquals(sticks, count(Items.stick), click);
            }
    }

    @Test
    void quickMoveGoesOnUntilAllIsMoved() {
        put(0, Items.stick, 64);
        is(box.slotClick(0, 0, 1, player), Items.stick, 64);
        slot(0, Items.stick, 0);
        slot(6, Items.stick, 64);
        box.slotClick(6, 0, 1, player);
        slot(0, Items.stick, 64);
        slot(6, Items.stick, 0);
        assertNull(box.slotClick(3, 0, 1, player));
    }

    @Test
    void aHotbarKeySwaps() {
        put(0, Items.coal, 3);
        box.slotClick(0, 2, 2, player);
        slot(0, Items.coal, 0);
        slot(8, Items.coal, 3);
        put(0, Items.stick, 5);
        box.slotClick(0, 2, 2, player); // the coal goes to a free place, as in 1.7.10
        slot(0, Items.stick, 0);
        slot(8, Items.stick, 5);
        slot(6, Items.coal, 3);
        box.slotClick(4, 2, 2, player);
        slot(4, Items.stick, 0);
        slot(8, Items.stick, 5);
    }

    @Test
    void throwing() {
        put(0, Items.coal, 3);
        box.slotClick(0, 0, 4, player);
        slot(0, Items.coal, 2);
        box.slotClick(0, 1, 4, player);
        slot(0, Items.coal, 0);
        player.inventory.setItemStack(new ItemStack(Items.stick, 4, 0));
        box.slotClick(-999, 1, 0, player);
        held(Items.stick, 3);
        box.slotClick(-999, 0, 0, player);
        held(Items.stick, 0);
        assertEquals(List.of(1, 2, 1, 3), player.dropped.stream().map(s -> ItemStack.mcc$get$stackSize(s)).toList());
    }

    @Test
    void draggingSplitsTheStack() {
        player.inventory.setItemStack(new ItemStack(Items.stick, 10, 0));
        box.slotClick(-999, Container.func_94534_d(0, 0), 5, player);
        for (int i : new int[] {0, 1, 2, 4}) box.slotClick(i, Container.func_94534_d(1, 0), 5, player);
        box.slotClick(-999, Container.func_94534_d(2, 0), 5, player);
        for (int i = 0; i < 3; i++) slot(i, Items.stick, 3);
        slot(4, Items.stick, 0);
        held(Items.stick, 1);
    }

    @Test
    void aDoubleClickCollects() {
        put(0, Items.coal, 64);
        put(1, Items.coal, 10);
        put(2, Items.coal, 10);
        put(3, Items.stick, 10);
        player.inventory.setItemStack(new ItemStack(Items.coal, 1, 0));
        box.slotClick(5, 0, 6, player);
        held(Items.coal, 64);
        slot(1, Items.coal, 0);
        slot(2, Items.coal, 0);
        slot(0, Items.coal, 21);
        slot(3, Items.stick, 10);
    }

    /** The mode in bits 2 and 3, the stage below. */
    @Test
    void theDragHelpersOfTheOlderVersions() {
        int mask = Container.func_94534_d(2, 1);
        assertEquals(1, Container.func_94529_b(mask));
        assertEquals(2, Container.func_94532_c(mask));
    }
}
