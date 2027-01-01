package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** 1.12.2, {@code Container.slotClick}: which stack {@code Slot.onTake} is given, so what becomes of a mod's changes to it, for each way of taking. */
class StackTakenFromSlot1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Somebody extends Player {
        final List<net.minecraft.world.item.ItemStack> dropped = new ArrayList<>();

        Somebody() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 7), "Somebody"));
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public ItemEntity drop(net.minecraft.world.item.ItemStack stack, boolean around, boolean named) {
            dropped.add(stack);
            return null;
        }
    }

    /** Three result slots: each writes its maker onto what is taken, and takes {@code toll} of it for itself. */
    private static class Results extends Container {
        final InventoryBasic items = new InventoryBasic("test", false, 3);
        final List<Integer> given = new ArrayList<>();
        final List<Integer> swapped = new ArrayList<>();
        int toll;

        Results() {
            for (int i = 0; i < 3; i++) {
                addSlotToContainer(new Slot(items, i, 18 * i, 0) {
                    @Override
                    public boolean isItemValid(ItemStack stack) {
                        return false;
                    }

                    @Override
                    public void onSwapCraft(int amount) {
                        swapped.add(amount);
                    }

                    @Override
                    public ItemStack onTake(EntityPlayer player, ItemStack stack) {
                        given.add(stack.getCount());
                        var tag = new NBTTagCompound();
                        tag.setString("maker", "somebody");
                        stack.setTagCompound(tag);
                        stack.shrink(toll);
                        return super.onTake(player, stack);
                    }
                });
            }
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    /** A container with its own click method that hands every click on. */
    private static final class Clicking extends Results {
        @Override
        public ItemStack slotClick(int slot, int button, legacyconnector.v1_12_2.net.minecraft.inventory.ClickType type, EntityPlayer player) {
            return super.slotClick(slot, button, type, player);
        }
    }

    private Somebody player;
    private Results results;
    private LegacyMenu1122 menu;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        open(new Results());
    }

    private void open(Results container) throws ReflectiveOperationException {
        player = new Somebody();
        results = container;
        menu = new LegacyMenu1122(null, 1, player.getInventory(), container, null);
        player.containerMenu = menu;
    }

    private void lies(int slot, int count) {
        results.items.setInventorySlotContents(slot, new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.APPLE, count));
    }

    private static void is(int count, boolean made, net.minecraft.world.item.ItemStack stack) {
        assertEquals(count, stack.getCount());
        assertEquals(made, made(stack), "the maker on " + stack);
    }

    private static boolean made(net.minecraft.world.item.ItemStack stack) {
        var tag = Stacks1122.fromModern(stack).getTagCompound();
        return tag != null && "somebody".equals(tag.getString("maker"));
    }

    @Test
    void aClickGivesTheStackInTheHand() {
        lies(0, 5);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        is(5, true, menu.getCarried());
        assertEquals(List.of(5), results.given);
        assertTrue(results.items.getStackInSlot(0).isEmpty());
    }

    @Test
    void halfOfIt() {
        lies(0, 5);
        menu.clicked(0, 1, ClickType.PICKUP, player);
        is(3, true, menu.getCarried());
        assertEquals(2, results.items.getStackInSlot(0).getCount());
        assertFalse(results.items.getStackInSlot(0).hasTagCompound(), "what stays is not written to");
    }

    @Test
    void whatTheModTakesOffIsGoneFromTheHand() {
        results.toll = 2;
        lies(0, 5);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        is(3, true, menu.getCarried());
        assertTrue(results.items.getStackInSlot(0).isEmpty());
    }

    @Test
    void aClickWithTheSameItemInTheHandGivesTheWholeHand() {
        menu.setCarried(new net.minecraft.world.item.ItemStack(Items.APPLE, 4));
        lies(0, 5);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        assertEquals(List.of(9), results.given);
        is(9, true, menu.getCarried());
        assertTrue(results.items.getStackInSlot(0).isEmpty());
    }

    @Test
    void aNumberKeyGivesTheStackInTheInventory() {
        results.toll = 1;
        lies(0, 5);
        menu.clicked(0, 4, ClickType.SWAP, player);
        is(4, true, player.getInventory().getItem(4));
        assertEquals(List.of(5), results.swapped, "how many were made, told before they are taken");
        assertEquals(List.of(5), results.given);
        assertTrue(results.items.getStackInSlot(0).isEmpty());
    }

    @Test
    void throwingGivesTheStackThatIsThrown() {
        lies(0, 5);
        menu.clicked(0, 0, ClickType.THROW, player);
        assertEquals(4, results.items.getStackInSlot(0).getCount());
        results.toll = 1;
        menu.clicked(0, 1, ClickType.THROW, player);
        assertEquals(2, player.dropped.size());
        is(1, true, player.dropped.get(0));
        is(3, true, player.dropped.get(1));
        assertTrue(results.items.getStackInSlot(0).isEmpty());
    }

    /** The old game adds what it took to the hand first: the slot then gets a stack nobody keeps. */
    @Test
    void aDoubleClickGivesAStackNobodyKeeps() {
        results.toll = 1;
        menu.setCarried(new net.minecraft.world.item.ItemStack(Items.APPLE, 1));
        lies(0, 2);
        lies(1, 3);
        menu.clicked(2, 0, ClickType.PICKUP_ALL, player);
        assertEquals(List.of(2, 3), results.given);
        is(6, false, menu.getCarried());
        assertTrue(results.items.getStackInSlot(0).isEmpty());
        assertTrue(results.items.getStackInSlot(1).isEmpty());
    }

    @Test
    void theSameThroughAContainersOwnClickMethod() throws ReflectiveOperationException {
        open(new Clicking());
        results.toll = 1;
        menu.setCarried(new net.minecraft.world.item.ItemStack(Items.APPLE, 1));
        lies(0, 2);
        menu.clicked(2, 0, ClickType.PICKUP_ALL, player);
        is(3, false, menu.getCarried());
        lies(0, 2);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        assertEquals(List.of(2, 5), results.given);
        is(4, true, menu.getCarried());
    }
}
