package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Container.slotClick of a container no window shows (a mod's machine or test clicks in it), as 1.12.2's bytecode has it. */
class UnopenedContainer1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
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

    private static final class Clicker extends EntityPlayer {
        final List<ItemStack> dropped = new ArrayList<>();
        boolean creative;

        Clicker(Player modern) {
            super(modern);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return creative;
        }

        @Override
        public EntityItem dropItem(ItemStack stack, boolean trace) {
            dropped.add(stack.copy());
            return null;
        }
    }

    /** Six slots of a box, the last two for coal only and two at a time, then the hotbar. */
    private static final class Box extends Container {
        final InventoryBasic box = new InventoryBasic("Box", true, 6);
        /** What the first four slots take. */
        int limit = 64;

        Box(EntityPlayer player) {
            for (int i = 0; i < 6; i++) {
                boolean fuel = i > 3;
                addSlotToContainer(new Slot(box, i, 0, 0) {
                    @Override
                    public boolean isItemValid(ItemStack stack) {
                        return !fuel || stack.getItem() == Items.COAL;
                    }

                    @Override
                    public int getItemStackLimit(ItemStack stack) {
                        return fuel ? 2 : Math.min(limit, super.getItemStackLimit(stack));
                    }
                });
            }
            for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(EntityPlayer.mcc$get$inventory(player), i, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = getSlot(index);
            if (!slot.getHasStack()) return ItemStack.EMPTY;
            ItemStack stack = slot.getStack(), before = stack.copy();
            if (!(index < 6 ? mergeItemStack(stack, 6, 15, false) : mergeItemStack(stack, 0, 4, false))) return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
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

    private ItemStack click(int slot, int button, ClickType type) {
        return box.slotClick(slot, button, type, player);
    }

    private void put(int slot, Item item, int count) {
        box.getSlot(slot).putStack(new ItemStack(item, count, 0));
    }

    private void slot(int slot, Item item, int count) {
        is(box.getSlot(slot).getStack(), item, count);
    }

    private void held(Item item, int count) {
        is(EntityPlayer.mcc$get$inventory(player).getItemStack(), item, count);
    }

    private static void is(ItemStack stack, Item item, int count) {
        assertEquals(count, stack.isEmpty() ? 0 : stack.getCount());
        if (count > 0) assertSame(item, stack.getItem());
    }

    @Test
    void takingAndPlacing() {
        put(0, Items.COAL, 9);
        is(click(0, 1, ClickType.PICKUP), Items.COAL, 9);
        slot(0, Items.COAL, 4);
        held(Items.COAL, 5);
        click(1, 1, ClickType.PICKUP);
        slot(1, Items.COAL, 1);
        held(Items.COAL, 4);
        click(1, 0, ClickType.PICKUP);
        slot(1, Items.COAL, 5);
        held(Items.COAL, 0);
        click(0, 0, ClickType.PICKUP);
        slot(0, Items.COAL, 0);
        held(Items.COAL, 4);
        put(2, Items.STICK, 7);
        click(2, 0, ClickType.PICKUP);
        slot(2, Items.COAL, 4);
        held(Items.STICK, 7);
        click(4, 0, ClickType.PICKUP);
        slot(4, Items.STICK, 0);
        held(Items.STICK, 7);
    }

    @Test
    void aSlotTakesNoMoreThanItsLimit() {
        EntityPlayer.mcc$get$inventory(player).setItemStack(new ItemStack(Items.COAL, 5, 0));
        click(4, 0, ClickType.PICKUP);
        slot(4, Items.COAL, 2);
        held(Items.COAL, 3);
        click(4, 0, ClickType.PICKUP);
        slot(4, Items.COAL, 2);
        held(Items.COAL, 3);
    }

    /** 1.12.2 adds "less than none" to the slot: what is over its limit goes to the hand. */
    @Test
    void aSlotOverItsLimitGivesTheRestToTheHand() {
        for (int button = 0; button < 2; button++) {
            box.limit = 1;
            put(0, Items.COAL, 16);
            EntityPlayer.mcc$get$inventory(player).setItemStack(new ItemStack(Items.COAL, 4, 0));
            click(0, button, ClickType.PICKUP);
            slot(0, Items.COAL, 1);
            held(Items.COAL, 19);
        }
    }

    private int count(Item item) {
        int n = 0;
        List<ItemStack> all = new ArrayList<>(player.dropped);
        for (Slot slot : box.inventorySlots) all.add(slot.getStack());
        all.add(EntityPlayer.mcc$get$inventory(player).getItemStack());
        for (ItemStack stack : all) if (!stack.isEmpty() && stack.getItem() == item) n += stack.getCount();
        return n;
    }

    /** Every click, with every kind of stack in the slot, the hand and the hotbar: as many items after it as before. */
    @Test
    void noClickLosesOrMakesItems() {
        int[] counts = {0, 1, 4, 16, 64};
        List<String> wrong = new ArrayList<>();
        ClickType[] types = {ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW, ClickType.QUICK_CRAFT, ClickType.PICKUP_ALL};
        for (int limit : new int[] {1, 16, 64}) for (Item in : new Item[] {Items.COAL, Items.STICK}) for (int there : counts) for (int hand : counts)
            for (int key : new int[] {0, 5}) for (int at : new int[] {0, 4, 6}) for (ClickType type : types) for (int button = 0; button < 2; button++) {
                box = new Box(player);
                box.limit = limit;
                player.dropped.clear();
                for (int i = 6; i < 15; i++) box.getSlot(i).putStack(ItemStack.EMPTY);
                if (there > 0) put(at, in, there);
                if (key > 0) put(7, Items.STICK, key);
                EntityPlayer.mcc$get$inventory(player).setItemStack(hand == 0 ? ItemStack.EMPTY : new ItemStack(Items.COAL, hand, 0));
                int coal = count(Items.COAL), sticks = count(Items.STICK);
                if (type == ClickType.QUICK_CRAFT) {
                    click(-999, Container.getQuickcraftMask(0, button), type);
                    for (int i : new int[] {at, 1, 2}) click(i, Container.getQuickcraftMask(1, button), type);
                    click(-999, Container.getQuickcraftMask(2, button), type);
                } else {
                    click(at, button, type);
                }
                String click = "limit " + limit + ", " + there + " " + (in == Items.COAL ? "coal" : "sticks") + " in slot " + at + ", " + hand + " coal in the hand, " + key
                        + " sticks in the hotbar, " + type + ", button " + button;
                int coalNow = count(Items.COAL), sticksNow = count(Items.STICK);
                if (coalNow != coal || sticksNow != sticks) wrong.add(click + ": coal " + coal + " -> " + coalNow + ", sticks " + sticks + " -> " + sticksNow);
            }
        assertEquals(List.of(), wrong.subList(0, Math.min(12, wrong.size())), wrong.size() + " clicks");
    }

    @Test
    void quickMoveGoesOnUntilAllIsMoved() {
        put(0, Items.STICK, 64);
        // 1.12.2 answers the last stack after which there was more to move: none when all went at once
        assertTrue(click(0, 0, ClickType.QUICK_MOVE).isEmpty());
        slot(0, Items.STICK, 0);
        slot(6, Items.STICK, 64);
        click(6, 0, ClickType.QUICK_MOVE);
        slot(0, Items.STICK, 64);
        slot(6, Items.STICK, 0);
        assertTrue(click(3, 0, ClickType.QUICK_MOVE).isEmpty());
    }

    @Test
    void aHotbarKeySwaps() {
        put(0, Items.COAL, 3);
        click(0, 2, ClickType.SWAP);
        slot(0, Items.COAL, 0);
        slot(8, Items.COAL, 3);
        put(0, Items.STICK, 5);
        click(0, 2, ClickType.SWAP); // 1.12.2 puts the coal in the slot; 1.7.10 looked for a free place
        slot(0, Items.COAL, 3);
        slot(8, Items.STICK, 5);
        click(4, 2, ClickType.SWAP);
        slot(4, Items.STICK, 0);
        slot(8, Items.STICK, 5);
        put(7, Items.COAL, 5);
        click(5, 1, ClickType.SWAP);
        slot(5, Items.COAL, 2);
        slot(7, Items.COAL, 3);
    }

    @Test
    void throwing() {
        put(0, Items.COAL, 3);
        click(0, 0, ClickType.THROW);
        slot(0, Items.COAL, 2);
        click(0, 1, ClickType.THROW);
        slot(0, Items.COAL, 0);
        EntityPlayer.mcc$get$inventory(player).setItemStack(new ItemStack(Items.STICK, 4, 0));
        click(-999, 1, ClickType.PICKUP);
        held(Items.STICK, 3);
        click(-999, 0, ClickType.PICKUP);
        held(Items.STICK, 0);
        assertEquals(List.of(1, 2, 1, 3), player.dropped.stream().map(ItemStack::getCount).toList());
    }

    @Test
    void draggingSplitsTheStack() {
        EntityPlayer.mcc$get$inventory(player).setItemStack(new ItemStack(Items.STICK, 10, 0));
        click(-999, Container.getQuickcraftMask(0, 0), ClickType.QUICK_CRAFT);
        for (int i : new int[] {0, 1, 2, 4}) click(i, Container.getQuickcraftMask(1, 0), ClickType.QUICK_CRAFT);
        click(-999, Container.getQuickcraftMask(2, 0), ClickType.QUICK_CRAFT);
        for (int i = 0; i < 3; i++) slot(i, Items.STICK, 3);
        slot(4, Items.STICK, 0);
        held(Items.STICK, 1);
    }

    @Test
    void aDoubleClickCollects() {
        put(0, Items.COAL, 64);
        put(1, Items.COAL, 10);
        put(2, Items.COAL, 10);
        put(3, Items.STICK, 10);
        EntityPlayer.mcc$get$inventory(player).setItemStack(new ItemStack(Items.COAL, 1, 0));
        click(5, 0, ClickType.PICKUP_ALL);
        held(Items.COAL, 64);
        slot(1, Items.COAL, 0);
        slot(2, Items.COAL, 0);
        slot(0, Items.COAL, 21);
        slot(3, Items.STICK, 10);
    }

    @Test
    void aCreativePlayerCopiesAStack() {
        put(0, Items.COAL, 3);
        click(0, 2, ClickType.CLONE);
        held(Items.COAL, 0);
        player.creative = true;
        click(0, 2, ClickType.CLONE);
        held(Items.COAL, 64);
        slot(0, Items.COAL, 3);
    }
}
