package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerWorkbench;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCraftResult;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.inventory.SlotCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** A crafting table whose grid lies in its tile entity and stays there when the window closes (#732): what is taken was paid for, once. */
class TableWithItsOwnGrid1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    /** The tile entity: the items, and the grids of the open windows. */
    static final class Table {
        final NonNullList<ItemStack> items = NonNullList.withSize(9, ItemStack.EMPTY);
        final Set<Grid> open = new HashSet<>();

        void changed() {
            for (Grid g : open) g.told.onCraftMatrixChanged(g);
        }
    }

    static final class Grid extends InventoryCrafting {
        final Container told;
        final Table table;

        Grid(Container told, Table table) {
            super(told, 3, 3);
            this.told = told;
            this.table = table;
        }

        @Override
        public int getSizeInventory() {
            return table == null ? 9 : table.items.size();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= getSizeInventory() ? ItemStack.EMPTY : table.items.get(slot);
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack taken = ItemStackHelper.getAndSplit(table.items, slot, amount);
            if (!taken.isEmpty()) table.changed();
            return taken;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            table.items.set(slot, stack);
            table.changed();
        }

        @Override
        public void closeInventory(EntityPlayer player) {
            table.open.remove(this);
        }
    }

    static final class Window extends ContainerWorkbench {
        Window(InventoryPlayer inventory, Table table) {
            super(inventory, inventory.player.getEntityWorld(), new BlockPos(0, 0, 0));
            inventorySlots.clear();
            inventoryItemStacks.clear();
            Grid grid = new Grid(this, table);
            craftMatrix = grid;
            table.open.add(grid);
            craftResult = new InventoryCraftResult();
            addSlotToContainer(new SlotCrafting(inventory.player, craftMatrix, (IInventory) craftResult, 0, 124, 35));
            for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(craftMatrix, i, 30 + i % 3 * 18, 17 + i / 3 * 18));
            for (int i = 9; i < 36; i++) addSlotToContainer(new Slot(inventory, i, 0, 0));
            for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(inventory, i, 0, 0));
            table.changed();
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            craftMatrix.closeInventory(player);
        }
    }

    private Player player;

    private LegacyMenu1122 open(Table table) {
        var legacy = (EntityPlayer) EntityBridge1122.wrap(player);
        return new LegacyMenu1122(null, 1, player.getInventory(), new Window(EntityPlayer.mcc$get$inventory(legacy), table), null);
    }

    private int splinters(LegacyMenu1122 menu) {
        return player.getInventory().countItem(Items.GOLD_NUGGET) + menu.getCarried().getCount();
    }

    private void world() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.recipes = new RecipeManager(level.registryAccess());
        level.recipes.replaceRecipes(List.of(new RecipeHolder<>(net.minecraft.resources.Identifier.parse("a:splinters"), new ShapedRecipe("",
                CraftingBookCategory.MISC, ShapedRecipePattern.of(Map.of('#', Ingredient.of(Items.GOLD_INGOT)), "#"),
                new net.minecraft.world.item.ItemStack(Items.GOLD_NUGGET, 9)))));
        player = AServerPlayer.source(level);
    }

    @Test
    void oneIngotIsNineNuggets() throws ReflectiveOperationException {
        for (var how : new ContainerInput[] {ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.SWAP}) {
            world();
            Table table = new Table();
            var menu = open(table);
            menu.getSlot(3).set(new net.minecraft.world.item.ItemStack(Items.GOLD_INGOT));
            assertEquals(9, menu.getSlot(0).getItem().getCount(), how.name());
            menu.clicked(0, how == ContainerInput.SWAP ? 4 : 0, how, player);
            assertEquals(9, splinters(menu), how.name());
            assertEquals(true, table.items.get(2).isEmpty(), how.name());
            assertEquals(true, menu.getSlot(0).getItem().isEmpty(), how.name());
            menu.removed(player);
            menu = open(table);
            assertEquals(true, menu.getSlot(0).getItem().isEmpty(), how.name());
        }
    }

    /** A double click gathers equal stacks from the grid and the inventory, not another crafting from the result slot. */
    @Test
    void aDoubleClickLeavesTheResult() throws ReflectiveOperationException {
        world();
        Table table = new Table();
        var menu = open(table);
        menu.getSlot(3).set(new net.minecraft.world.item.ItemStack(Items.GOLD_INGOT, 3));
        player.getInventory().setItem(20, new net.minecraft.world.item.ItemStack(Items.GOLD_NUGGET, 5));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        menu.clicked(0, 0, ContainerInput.PICKUP_ALL, player); // the next result lies there: both games gather only at an empty slot
        assertEquals(9, menu.getCarried().getCount());
        assertEquals(2, table.items.get(2).getCount());
        menu.clicked(10, 0, ContainerInput.PICKUP_ALL, player);
        assertEquals(14, menu.getCarried().getCount());
        assertEquals(2, table.items.get(2).getCount());
    }
}
