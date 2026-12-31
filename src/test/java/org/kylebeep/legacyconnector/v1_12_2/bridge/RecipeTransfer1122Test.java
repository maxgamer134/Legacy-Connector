package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** JEI 4's server side of a plugin's recipe transfer: the grid gets the sets, the inventory gives the items and takes back the grid's rest. */
class RecipeTransfer1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Slots 0-8: the grid; 9-17: the inventory. */
    private static AbstractContainerMenu menu(SimpleContainer container) {
        return new AbstractContainerMenu(null, 0) {
            {
                for (int i = 0; i < 18; i++) addSlot(new Slot(container, i, 0, 0));
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
    }

    private static final List<Integer> GRID = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8);
    private static final List<Integer> INVENTORY = List.of(9, 10, 11, 12, 13, 14, 15, 16, 17);

    private static RecipeTransfer1122.Request request(Map<Integer, Integer> map, boolean max, boolean complete) {
        return new RecipeTransfer1122.Request(map, GRID, INVENTORY, max, complete);
    }

    @Test
    void oneSetMovesOneItemPerGridSlotAndClearsTheRestOfTheGridIntoTheInventory() {
        SimpleContainer c = new SimpleContainer(18);
        c.setItem(9, new ItemStack(Items.OAK_PLANKS, 3));
        c.setItem(2, new ItemStack(Items.STICK, 1));
        var menu = menu(c);
        assertEquals(1, RecipeTransfer1122.transfer(null, menu, request(Map.of(0, 9, 1, 9), false, true)));
        assertEquals(1, c.getItem(0).getCount());
        assertEquals(Items.OAK_PLANKS, c.getItem(1).getItem());
        assertEquals(1, c.getItem(9).getCount());
        assertTrue(c.getItem(2).isEmpty(), "the grid is cleared");
        boolean stickBack = false;
        for (int i = 9; i < 18; i++) stickBack |= c.getItem(i).is(Items.STICK);
        assertTrue(stickBack, "the grid's other item went to the inventory");
    }

    @Test
    void maxTransferMovesAsManyWholeSetsAsTheItemsAllow() {
        SimpleContainer c = new SimpleContainer(18);
        c.setItem(9, new ItemStack(Items.OAK_PLANKS, 64));
        c.setItem(10, new ItemStack(Items.OAK_PLANKS, 64));
        var menu = menu(c);
        assertEquals(64, RecipeTransfer1122.transfer(null, menu, request(Map.of(0, 9, 1, 9), true, true)));
        assertEquals(64, c.getItem(0).getCount());
        assertEquals(64, c.getItem(1).getCount());
        assertTrue(c.getItem(9).isEmpty() && c.getItem(10).isEmpty());
    }

    @Test
    void wholeSetsOnlyMovesNothingWhenASetIsIncomplete() {
        SimpleContainer c = new SimpleContainer(18);
        c.setItem(9, new ItemStack(Items.OAK_PLANKS, 1));
        var menu = menu(c);
        assertEquals(0, RecipeTransfer1122.transfer(null, menu, request(Map.of(0, 9, 1, 9), false, true)));
        assertEquals(1, c.getItem(9).getCount());
        assertTrue(c.getItem(0).isEmpty() && c.getItem(1).isEmpty());
    }

    @Test
    void partialSetsFillWhatTheItemsAllow() {
        SimpleContainer c = new SimpleContainer(18);
        c.setItem(9, new ItemStack(Items.OAK_PLANKS, 1));
        var menu = menu(c);
        assertEquals(1, RecipeTransfer1122.transfer(null, menu, request(Map.of(0, 9, 1, 9), false, false)));
        assertEquals(1, c.getItem(0).getCount());
        assertTrue(c.getItem(1).isEmpty());
        assertTrue(c.getItem(9).isEmpty());
    }

    @Test
    void aSlotOutsideTheContainerOrASourceOutsideTheGivenSlotsChangesNothing() {
        SimpleContainer c = new SimpleContainer(18);
        c.setItem(9, new ItemStack(Items.OAK_PLANKS, 3));
        var menu = menu(c);
        assertEquals(0, RecipeTransfer1122.transfer(null, menu, new RecipeTransfer1122.Request(Map.of(0, 9), GRID, List.of(9, 99), false, true)));
        assertEquals(0, RecipeTransfer1122.transfer(null, menu, new RecipeTransfer1122.Request(Map.of(0, 9), GRID, List.of(10), false, true)));
        assertEquals(3, c.getItem(9).getCount());
    }

    /** The first input goes into the first crafting slot, which is slot 1 of a crafting table. */
    @Test
    void theInputsAreNumberedFromTheFirstCraftingSlot() {
        SimpleContainer c = new SimpleContainer(18);
        c.setItem(12, new ItemStack(Items.OAK_PLANKS, 3));
        var request = new RecipeTransfer1122.Request(Map.of(0, 12, 3, 12), List.of(1, 2, 3, 4, 5, 6, 7, 8, 9), List.of(10, 11, 12, 13, 14, 15, 16, 17), false, true);
        assertEquals(1, RecipeTransfer1122.transfer(null, menu(c), request));
        assertEquals(1, c.getItem(1).getCount());
        assertEquals(1, c.getItem(4).getCount());
        assertTrue(c.getItem(0).isEmpty() && c.getItem(3).isEmpty());
        assertEquals(1, c.getItem(12).getCount());
        assertEquals(0, RecipeTransfer1122.transfer(null, menu(c), new RecipeTransfer1122.Request(Map.of(9, 12), request.craftingSlots(), request.inventorySlots(), false, true)));
    }

    @Test
    void theRequestSurvivesThePacket() throws Exception {
        var bytes = RecipeTransfer1122.encode(Map.of(0, 9, 4, 12), GRID, INVENTORY, true, false);
        var r = RecipeTransfer1122.decode(bytes);
        assertEquals(Map.of(0, 9, 4, 12), r.recipeMap());
        assertEquals(GRID, r.craftingSlots());
        assertEquals(INVENTORY, r.inventorySlots());
        assertTrue(r.maxTransfer());
        assertTrue(!r.requireCompleteSets());
    }
}
