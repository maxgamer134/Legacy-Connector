package org.kylebeep.legacyconnector.v1_7_10.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBeacon;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerChest;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerDispenser;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerFurnace;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerHopper;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerMerchant;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerWorkbench;
import legacyconnector.v1_7_10.net.minecraft.inventory.ICrafting;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code player.openContainer} of a 1.7.10 mod while one of the game's windows is open. */
class ModernContainers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T extends Container> T view(Class<T> type, AbstractContainerMenu menu, int slots) {
        T view = assertInstanceOf(type, ModernContainers1710.of(menu));
        assertSame(view, ModernContainers1710.of(menu));
        assertEquals(menu.containerId, view.windowId);
        assertEquals(slots, view.inventorySlots.size());
        for (int i = 0; i < slots; i++) assertEquals(i, view.getSlot(i).slotNumber);
        return view;
    }

    /** ContainerPlayer of 1.7.10: result, 2x2 grid, armour, then the player's 36. A sorting mod counts those back from the end. */
    @Test
    void thePlayersContainerEndsWithTheHotbar() {
        var player = new Inventory(null);
        player.setItem(9, new ItemStack(Items.STICK, 3));
        var view = view(legacyconnector.v1_7_10.net.minecraft.inventory.ContainerPlayer.class, new net.minecraft.world.inventory.InventoryMenu(player, true, null), 45);
        assertEquals(3, view.getSlot(view.inventorySlots.size() - 36).getStack().mcc$count());
        assertEquals(8, view.getSlot(44).getSlotIndex());
    }

    @Test
    void chestSharesItsStacks() {
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(5, new ItemStack(Items.STICK, 3));
        ContainerChest view = view(ContainerChest.class, ChestMenu.threeRows(7, new Inventory(null), chest), 63);
        assertEquals(27, view.getLowerChestInventory().getSizeInventory());
        assertEquals(3, view.getSlot(5).getStack().mcc$count());
        assertNull(view.getSlot(6).getStack());
        assertSame(view.getLowerChestInventory(), view.getSlot(5).inventory);
        view.putStackInSlot(5, null);
        assertEquals(true, chest.getItem(5).isEmpty());
    }

    /** 1.7.10's decrStackSize put nothing where it took the last one; a stack of 0 left there counts as a stack for the old code. */
    @Test
    void nothingStaysWhereAllWasTaken() {
        SimpleContainer chest = new SimpleContainer(3);
        for (legacyconnector.v1_7_10.net.minecraft.inventory.IInventory old : List.of(ModernInventory1710.of(chest), new org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInventoryTile(chest),
                new legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer(null))) {
            old.setInventorySlotContents(1, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.STICK, 3)));
            assertEquals(3, old.getStackInSlot(1).mcc$count());
            assertEquals(2, old.decrStackSize(1, 2).mcc$count());
            assertEquals(1, old.getStackInSlot(1).mcc$count());
            assertEquals(1, old.decrStackSize(1, 5).mcc$count());
            assertNull(old.getStackInSlot(1), old.getClass().getName());
            assertNull(old.decrStackSize(1, 1));
        }
    }

    /** A player object without a world: the furnace's menu asks its player for one. */
    private static net.minecraft.world.entity.player.Player someone() throws ReflectiveOperationException {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (net.minecraft.world.entity.player.Player) ((sun.misc.Unsafe) f.get(null)).allocateInstance(net.minecraft.server.level.ServerPlayer.class);
    }

    @Test
    void windows() throws ReflectiveOperationException {
        Inventory player = new Inventory(null);
        assertEquals(9, view(ContainerWorkbench.class, new CraftingMenu(1, player), 46).craftMatrix.getSizeInventory());
        view(ContainerFurnace.class, new net.minecraft.world.inventory.SmokerMenu(2, new Inventory(someone())), 39);
        view(ContainerRepair.class, new AnvilMenu(3, player), 39);
        view(ContainerDispenser.class, new DispenserMenu(4, player), 45);
        view(ContainerHopper.class, new HopperMenu(5, player), 41);
        view(ContainerBeacon.class, new BeaconMenu(6, player), 37);
        view(ContainerMerchant.class, new MerchantMenu(7, player), 39);
    }

    /** A mod's own GuiMerchant over the game's menu draws the old window, and the game's window is announced with the same container. */
    @Test
    void tradingSlotsFollowTheScreen() {
        MerchantMenu menu = new MerchantMenu(7, new Inventory(null));
        ContainerMerchant view = view(ContainerMerchant.class, menu, 39);
        // the places the original's own constructor gives them
        ContainerMerchant old = new ContainerMerchant(new legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer(null), null, null);
        ((ModernMenuView1710) view).mcc$oldScreen(true);
        for (int i = 0; i < 39; i++) {
            assertEquals(old.getSlot(i).xDisplayPosition, view.getSlot(i).xDisplayPosition, "x of slot " + i);
            assertEquals(old.getSlot(i).yDisplayPosition, view.getSlot(i).yDisplayPosition, "y of slot " + i);
        }
        ((ModernMenuView1710) view).mcc$oldScreen(false);
        for (int i = 0; i < 39; i++) {
            assertEquals(menu.slots.get(i).x, view.getSlot(i).xDisplayPosition, "x of slot " + i);
            assertEquals(menu.slots.get(i).y, view.getSlot(i).yDisplayPosition, "y of slot " + i);
        }
    }

    /** The places whose slot was a {@code Slot} and no subclass, as mods ask ({@code slot.getClass() == Slot.class}). */
    private static String plainSlots(Container view) {
        var out = new StringBuilder();
        for (Object slot : view.inventorySlots) {
            Class<?> c = org.kylebeep.legacyconnector.compat.jdk.GameClasses.standsFor(slot.getClass());
            out.append(c == legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class ? '+' : '-');
        }
        return out.toString();
    }

    private static final class FuelMenu extends net.minecraft.world.inventory.AbstractContainerMenu {
        FuelMenu() {
            super(null, 9);
            addSlot(new net.minecraft.world.inventory.Slot(new SimpleContainer(1), 0, 0, 0));
            addSlot(new net.minecraft.world.inventory.FurnaceFuelSlot(null, new SimpleContainer(1), 0, 0, 0));
        }

        @Override
        public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return true;
        }
    }

    /** ContainerRepair, ContainerMerchant, ContainerPlayer and ContainerFurnace of 1.7.10. */
    @Test
    void onlyPlainSlotsArePlain() {
        String player = "+".repeat(36);
        assertEquals("++-" + player, plainSlots(ModernContainers1710.of(new net.minecraft.world.inventory.AnvilMenu(3, new Inventory(null)))));
        assertEquals("++-" + player, plainSlots(ModernContainers1710.of(new MerchantMenu(7, new Inventory(null)))));
        assertEquals("-++++----" + player, plainSlots(ModernContainers1710.of(new net.minecraft.world.inventory.InventoryMenu(new Inventory(null), true, null))));
        assertEquals("++", plainSlots(ModernContainers1710.of(new FuelMenu())));
    }

    @Test
    void windowThatDidNotExist() {
        Container view = ModernContainers1710.of(new SimpleMenu());
        assertEquals(9, view.windowId);
        assertEquals(1, view.inventorySlots.size());
    }

    private static final class SimpleMenu extends AbstractContainerMenu {
        SimpleMenu() {
            super(null, 9);
            addSlot(new net.minecraft.world.inventory.Slot(new SimpleContainer(1), 0, 0, 0));
        }

        @Override
        public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return true;
        }
    }

    @Test
    void listenersHearOfChanges() {
        SimpleContainer chest = new SimpleContainer(27);
        ChestMenu menu = ChestMenu.threeRows(1, new Inventory(null), chest);
        List<Integer> changed = new ArrayList<>();
        Container view = ModernContainers1710.of(menu);
        view.addCraftingToCrafters(new ICrafting() {
            @Override
            public void sendContainerAndContentsToPlayer(Container container, List items) {
            }

            @Override
            public void sendSlotContents(Container container, int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
                changed.add(slot);
            }

            @Override
            public void sendProgressBarUpdate(Container container, int id, int value) {
            }
        });
        chest.setItem(4, new ItemStack(Items.STICK));
        ModernContainers1710.tick(menu);
        assertEquals(List.of(4), changed);
    }

    /** Recipe tweakers cast slot 0 to {@code SlotCrafting} and read the crafting player from it. */
    @Test
    void resultSlot() {
        CraftingMenu menu = new CraftingMenu(1, new Inventory(null));
        ContainerWorkbench view = view(ContainerWorkbench.class, menu, 46);
        var slot = assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.inventory.SlotCrafting.class, view.getSlot(0));
        menu.slots.get(1).container.setItem(0, new ItemStack(net.minecraft.world.item.Items.STICK, 2));
        menu.slots.get(0).container.setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 4));
        assertEquals(4, slot.getStack().mcc$count());
        slot.putStack(null);
        assertEquals(true, menu.slots.get(0).getItem().isEmpty());
        assertEquals(2, menu.slots.get(1).getItem().getCount());
    }
}
