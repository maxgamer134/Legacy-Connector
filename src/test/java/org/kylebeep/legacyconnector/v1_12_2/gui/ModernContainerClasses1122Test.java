package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBeacon;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBrewingStand;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerChest;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerDispenser;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerFurnace;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHopper;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerMerchant;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerRepair;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerShulkerBox;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 mod asks {@code player.openContainer instanceof ContainerChest} (or Workbench, Merchant) about the game's own menus (#178). */
class ModernContainerClasses1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void chest() {
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(5, new ItemStack(Items.STICK, 3));
        ChestMenu menu = ChestMenu.threeRows(1, new Inventory(null), chest);
        ContainerChest view = assertInstanceOf(ContainerChest.class, ModernContainer1122.of(menu));
        assertSame(view, ModernContainer1122.of(menu));
        assertEquals(63, view.inventorySlots.size());
        assertEquals(27, view.getLowerChestInventory().getSizeInventory());
        assertEquals(3, view.getLowerChestInventory().getStackInSlot(5).getCount());
        assertSame(view.getLowerChestInventory(), view.inventorySlots.get(5).inventory);
    }

    @Test
    void workbench() {
        CraftingMenu menu = new CraftingMenu(1, new Inventory(null));
        ContainerWorkbench view = assertInstanceOf(ContainerWorkbench.class, ModernContainer1122.of(menu));
        assertEquals(46, view.inventorySlots.size());
        assertEquals(9, view.craftMatrix.getSizeInventory());
        menu.slots.get(3).container.setItem(2, new ItemStack(Items.STICK, 7));
        assertEquals(7, view.craftMatrix.getStackInSlot(2).getCount());
        assertEquals(true, view.craftResult.isEmpty());
    }

    /** The places whose slot was a {@code Slot} and no subclass, as mods ask ({@code slot.getClass() == Slot.class}). */
    private static String plainSlots(Container view) {
        var out = new StringBuilder();
        for (Object slot : view.inventorySlots) {
            Class<?> c = org.kylebeep.legacyconnector.compat.jdk.GameClasses.standsFor(slot.getClass());
            out.append(c == legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class ? '+' : '-');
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

    /** ContainerRepair, ContainerMerchant, ContainerPlayer and ContainerFurnace of 1.12.2. */
    @Test
    void onlyPlainSlotsArePlain() {
        String player = "+".repeat(36);
        assertEquals("++-" + player, plainSlots(ModernContainer1122.of(new net.minecraft.world.inventory.AnvilMenu(3, new Inventory(null)))));
        assertEquals("++-" + player, plainSlots(ModernContainer1122.of(new MerchantMenu(7, new Inventory(null)))));
        assertEquals("-++++----" + player + "-", plainSlots(ModernContainer1122.of(new net.minecraft.world.inventory.InventoryMenu(new Inventory(null), true, null))));
        assertEquals("+-", plainSlots(ModernContainer1122.of(new FuelMenu())));
    }

    @Test
    void merchant() {
        MerchantMenu menu = new MerchantMenu(1, new Inventory(null));
        ContainerMerchant view = assertInstanceOf(ContainerMerchant.class, ModernContainer1122.of(menu));
        assertEquals(39, view.inventorySlots.size());
        assertEquals(3, view.getMerchantInventory().getSizeInventory());
    }

    /** A mod's own GuiMerchant over the game's menu draws the old window, and the game's window is announced with the same container. */
    @Test
    void tradingSlotsFollowTheScreen() {
        MerchantMenu menu = new MerchantMenu(1, new Inventory(null));
        Container view = ModernContainer1122.of(menu);
        ((ModernMenuView1122) view).mcc$oldScreen(true);
        int[][] old = {{0, 36, 53}, {1, 62, 53}, {2, 120, 53}, {3, 8, 84}, {11, 152, 84}, {29, 152, 120}, {30, 8, 142}, {38, 152, 142}};
        for (int[] at : old) {
            assertEquals(at[1], view.inventorySlots.get(at[0]).xPos, "x of slot " + at[0]);
            assertEquals(at[2], view.inventorySlots.get(at[0]).yPos, "y of slot " + at[0]);
        }
        ((ModernMenuView1122) view).mcc$oldScreen(false);
        for (int i = 0; i < 39; i++) assertEquals(menu.slots.get(i).x, view.inventorySlots.get(i).xPos, "x of slot " + i);
    }

    private static <T extends Container> T view(Class<T> type, net.minecraft.world.inventory.AbstractContainerMenu menu, int slots) {
        T view = assertInstanceOf(type, ModernContainer1122.of(menu));
        assertSame(view, ModernContainer1122.of(menu));
        assertEquals(menu.containerId, view.windowId);
        assertEquals(slots, view.inventorySlots.size());
        for (int i = 0; i < slots; i++) assertEquals(i, view.inventorySlots.get(i).slotNumber);
        return view;
    }

    @Test
    void plainInventories() {
        Inventory player = new Inventory(null);
        view(ContainerHopper.class, new net.minecraft.world.inventory.HopperMenu(3, player), 41);
        view(ContainerDispenser.class, new net.minecraft.world.inventory.DispenserMenu(4, player), 45);
        view(ContainerShulkerBox.class, new net.minecraft.world.inventory.ShulkerBoxMenu(5, player), 63);
        view(ContainerBeacon.class, new net.minecraft.world.inventory.BeaconMenu(6, player), 37);
    }

    @Test
    void anvil() {
        var menu = new net.minecraft.world.inventory.AnvilMenu(2, new Inventory(null));
        ContainerRepair view = view(ContainerRepair.class, menu, 39);
        menu.setMaximumCost(12);
        assertEquals(0, view.maximumCost);
        assertSame(view, ModernContainer1122.of(menu));
        assertEquals(12, view.maximumCost);
        assertSame(view.inventorySlots.get(0).inventory, view.inventorySlots.get(1).inventory);
    }

    @Test
    void enchantingTable() throws ReflectiveOperationException {
        // the menu asks its player for the enchantment seed: a player object without a world is enough
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        var player = (net.minecraft.world.entity.player.Player) ((sun.misc.Unsafe) f.get(null)).allocateInstance(net.minecraft.server.level.ServerPlayer.class);
        var menu = new net.minecraft.world.inventory.EnchantmentMenu(2, new Inventory(player));
        ContainerEnchantment view = view(ContainerEnchantment.class, menu, 38);
        assertSame(view.tableInventory, view.inventorySlots.get(1).inventory);
        assertEquals(2, view.tableInventory.getSizeInventory());
        menu.costs[1] = 9;
        assertEquals(9, view.enchantLevels[1]);
        assertEquals(-1, view.enchantClue[0]);
    }

    /** Recipe tweakers cast slot 0 to {@code SlotCrafting} and read the crafting player from it. */
    @Test
    void resultSlot() throws ReflectiveOperationException {
        var menu = new CraftingMenu(1, new Inventory(null));
        ContainerWorkbench view = view(ContainerWorkbench.class, menu, 46);
        var slot = assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.inventory.SlotCrafting.class, view.inventorySlots.get(0));
        menu.slots.get(1).container.setItem(0, new ItemStack(Items.STICK, 2));
        menu.slots.get(0).container.setItem(0, new ItemStack(Items.DIAMOND, 4));
        assertEquals(4, slot.getStack().getCount());
        slot.putStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        assertEquals(true, menu.slots.get(0).getItem().isEmpty());
        assertEquals(2, menu.slots.get(1).getItem().getCount());
    }

    /** A crafting table hook stores on the game's menu, the mod reads on {@code player.openContainer}. */
    @Test
    void addedFieldOfTheWorkbench() {
        var menu = new CraftingMenu(1, new Inventory(null));
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.put(menu, "owner", "test$added");
        assertEquals("owner", org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.get(ModernContainer1122.of(menu), "test$added"));
    }

    /** {@code ItemCraftedEvent.craftMatrix}: the grid the player crafted in, never null (#732). */
    @Test
    void craftedGrid() {
        var menu = new CraftingMenu(1, new Inventory(null));
        var modern = menu.slots.get(1).container;
        modern.setItem(4, new ItemStack(Items.STICK, 2));
        var grid = assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting.class, CraftedGrid1122.of(menu, modern));
        assertEquals(3, grid.getWidth());
        assertEquals(2, grid.getStackInSlot(4).getCount());
        assertSame(grid, CraftedGrid1122.of(menu, new CraftedGrid1122(grid)));
        assertEquals(27, CraftedGrid1122.of(menu, new SimpleContainer(27)).getSizeInventory());
        assertEquals(0, CraftedGrid1122.of(menu, null).getSizeInventory());
    }
}
