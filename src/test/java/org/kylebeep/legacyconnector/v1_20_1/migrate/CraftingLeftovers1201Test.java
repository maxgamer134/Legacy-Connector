package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.20.1 a recipe's leftovers were one entry per slot of the container; 1.21.1 answers for the filled part of the grid only. */
class CraftingLeftovers1201Test {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
    }

    private static class AnyCraft extends CustomRecipe {
        AnyCraft() {
            super(CraftingBookCategory.MISC);
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !input.isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return new ItemStack(Items.CAKE);
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return true;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return null;
        }
    }

    /** A mod's own recipe after its translation: its override takes the container, and the bridge hands it over. */
    private static final class ModCraft extends AnyCraft {
        Container asked;

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            asked = BridgeHelpers.container(input);
            // its super.getRemainingItems(container), then its own leftover by the container's slot number
            var left = super.getRemainingItems((CraftingInput) RecipeCompat.wholeInput(asked));
            left.set(asked.getContainerSize() - 1, new ItemStack(Items.BOWL));
            return left;
        }
    }

    private static TransientCraftingContainer grid(int width, int height, Object... slotAndItem) {
        NonNullList<ItemStack> items = NonNullList.withSize(width * height, ItemStack.EMPTY);
        for (int i = 0; i < slotAndItem.length; i += 2) items.set((Integer) slotAndItem[i], new ItemStack((Item) slotAndItem[i + 1]));
        return new TransientCraftingContainer(null, width, height, items);
    }

    private static void only(NonNullList<ItemStack> left, int size, Object... slotAndItem) {
        assertEquals(size, left.size());
        int filled = 0;
        for (int i = 0; i < slotAndItem.length; i += 2) assertSame(slotAndItem[i + 1], left.get((Integer) slotAndItem[i]).getItem(), "slot " + slotAndItem[i]);
        for (ItemStack stack : left) if (!stack.isEmpty()) filled++;
        assertEquals(slotAndItem.length / 2, filled);
    }

    @Test
    void theMiddleRowAnswersForAllNineSlots() {
        var left = RecipeCompat.getRemainingItems(new AnyCraft(), grid(3, 3, 3, Items.WHEAT, 4, Items.WHEAT, 5, Items.WHEAT));
        only(left, 9);
        left.set(8, new ItemStack(Items.BOWL)); // the list is the mod's own, as before
    }

    @Test
    void theEmptyBucketStaysInItsSlot() {
        only(RecipeCompat.getRemainingItems(new AnyCraft(), grid(3, 3, 5, Items.MILK_BUCKET, 7, Items.SUGAR)), 9, 5, Items.BUCKET);
        only(RecipeCompat.getRemainingItems(new AnyCraft(), grid(3, 3, 8, Items.WATER_BUCKET)), 9, 8, Items.BUCKET);
        only(RecipeCompat.getRemainingItems(new AnyCraft(), grid(5, 4, 7, Items.LAVA_BUCKET, 18, Items.MILK_BUCKET)), 20, 7, Items.BUCKET, 18, Items.BUCKET);
        only(RecipeCompat.getRemainingItems(new AnyCraft(), grid(3, 3, 0, Items.MILK_BUCKET, 8, Items.SUGAR)), 9, 0, Items.BUCKET);
    }

    /** A mod's grid of two by two with a slot for a tool behind it. */
    @Test
    void aSlotBesideTheGridLeavesItsBucketToo() {
        NonNullList<ItemStack> items = NonNullList.withSize(5, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.MILK_BUCKET));
        items.set(4, new ItemStack(Items.WATER_BUCKET));
        only(RecipeCompat.getRemainingItems(new AnyCraft(), new TransientCraftingContainer(null, 2, 2, items)), 5, 0, Items.BUCKET, 4, Items.BUCKET);
    }

    @Test
    void anEmptyGridHasAnEntryPerSlotToo() {
        only(RecipeCompat.getRemainingItems(new AnyCraft(), grid(3, 3)), 9);
    }

    @Test
    void aModsOwnRecipeAnswersForItsContainerOnce() {
        var recipe = new ModCraft();
        var grid = grid(3, 3, 4, Items.MILK_BUCKET);
        only(RecipeCompat.getRemainingItems(recipe, grid), 9, 4, Items.BUCKET, 8, Items.BOWL);
        assertSame(grid, recipe.asked);
    }

    /** The game's own table cuts the grid itself and reads the list by the cut grid. */
    @Test
    void theGamesTableGetsTheCutGridFromAModsRecipe() {
        only(new ModCraft().getRemainingItems(grid(3, 3, 4, Items.MILK_BUCKET, 5, Items.SUGAR).asCraftInput()), 2, 0, Items.BUCKET, 1, Items.BOWL);
    }

    @Test
    void aParentRecipeIsHandedTheModsContainer() {
        var grid = grid(3, 3, 4, Items.MILK_BUCKET);
        var input = RecipeCompat.wholeInput(grid);
        assertEquals(9, input.size());
        assertSame(grid, BridgeHelpers.container(input));
    }

    @Test
    void theManagersAnswerIsWholeWithAndWithoutARecipe() {
        var manager = new RecipeManager(RegistryAccess.EMPTY);
        var grid = grid(3, 3, 5, Items.MILK_BUCKET);
        var none = RoundCompat.getRemainingItemsFor(manager, RecipeType.CRAFTING, grid, null);
        only(none, 9, 5, Items.MILK_BUCKET);
        manager.replaceRecipes(List.of(new RecipeHolder<>(ResourceLocation.parse("x:any"), new AnyCraft())));
        only(RoundCompat.getRemainingItemsFor(manager, RecipeType.CRAFTING, grid, null), 9, 5, Items.BUCKET);
    }

    @Test
    void otherContainersAreLeftAlone() {
        var chest = new net.minecraft.world.SimpleContainer(27);
        var left = NonNullList.withSize(1, ItemStack.EMPTY);
        assertSame(left, RecipeCompat.wholeGrid(left, chest));
        assertTrue(RecipeCompat.wholeInput(chest) instanceof BridgeHelpers.ContainerInput);
    }
}
