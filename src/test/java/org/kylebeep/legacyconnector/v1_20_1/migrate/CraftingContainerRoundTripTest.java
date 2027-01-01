package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A mod's inventory built on the vanilla crafting container, used for its own recipe type, reaches its recipe as itself (a drying basin's fluid
 * inventory was handed back as a copy and the recipe's cast failed, pack client run 40).
 */
class CraftingContainerRoundTripTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A machine inventory that extends the vanilla grid and carries more. */
    static final class MachineInventory extends TransientCraftingContainer {
        MachineInventory(ItemStack stack) {
            super(null, 1, 1, NonNullList.of(ItemStack.EMPTY, stack));
        }
    }

    @Test
    void aModsRecipeTypeGetsTheContainerItself() {
        MachineInventory inv = new MachineInventory(new ItemStack(Items.DIRT));
        RecipeType<?> drying = new RecipeType<>() {};
        var input = BridgeHelpers.input(drying, inv);
        assertSame(inv, BridgeHelpers.container(input));
    }

    /** Tinkers' stations (1.16.5) look for a recipe with a container that has no slots; 1.21.1 finds nothing for an empty input without asking a recipe. */
    @Test
    void aContainerWithoutSlotsStillAsksItsRecipes() {
        var inv = new net.minecraft.world.SimpleContainer(0);
        RecipeType<net.minecraft.world.item.crafting.Recipe<BridgeHelpers.ContainerInput>> building = new RecipeType<>() {};
        var recipe = new net.minecraft.world.item.crafting.Recipe<BridgeHelpers.ContainerInput>() {
            @Override
            public boolean matches(BridgeHelpers.ContainerInput input, net.minecraft.world.level.Level level) {
                return BridgeHelpers.container(input) == inv;
            }

            @Override
            public ItemStack assemble(BridgeHelpers.ContainerInput input, net.minecraft.core.HolderLookup.Provider registries) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean canCraftInDimensions(int width, int height) {
                return true;
            }

            @Override
            public ItemStack getResultItem(net.minecraft.core.HolderLookup.Provider registries) {
                return ItemStack.EMPTY;
            }

            @Override
            public net.minecraft.world.item.crafting.RecipeSerializer<?> getSerializer() {
                return null;
            }

            @Override
            public RecipeType<?> getType() {
                return building;
            }
        };
        var manager = new net.minecraft.world.item.crafting.RecipeManager(net.minecraft.core.RegistryAccess.EMPTY);
        var holder = new net.minecraft.world.item.crafting.RecipeHolder<>(net.minecraft.resources.ResourceLocation.parse("x:tool"), recipe);
        manager.replaceRecipes(java.util.List.of(holder));
        var input = (BridgeHelpers.ContainerInput) BridgeHelpers.input(building, inv);
        assertSame(holder, manager.getRecipeFor(building, input, null).orElse(null));
    }

    @Test
    void vanillaCraftingStillGetsACraftingInputAndTheContainerComesBack() {
        MachineInventory inv = new MachineInventory(new ItemStack(Items.DIRT));
        var input = BridgeHelpers.input(RecipeType.CRAFTING, inv);
        assertInstanceOf(CraftingInput.class, input);
        assertSame(inv, BridgeHelpers.container(input));
    }

    @Test
    void theSharedEmptyInputIsNobodysContainer() {
        MachineInventory empty = new MachineInventory(ItemStack.EMPTY);
        var input = BridgeHelpers.input(RecipeType.CRAFTING, empty);
        if (input != CraftingInput.EMPTY) assertSame(empty, BridgeHelpers.container(input), "a fresh empty input still finds its container");
        assertInstanceOf(BridgeHelpers.GridContainer.class, BridgeHelpers.container(CraftingInput.EMPTY), "the shared empty input is never mapped");
        assertNotSame(empty, BridgeHelpers.container(CraftingInput.EMPTY));
    }

    /**
     * ATM9 heap census: a mod's lookup tested every crafting recipe against one legacy grid and each test made a new input and origin entry. The
     * grid gives the same input while it holds the same stacks, and a new one as soon as a stack is replaced or changed in place.
     */
    @Test
    void anUnchangedGridGivesTheSameInputAndAChangedOneANewOne() {
        ItemStack dirt = new ItemStack(Items.DIRT);
        NonNullList<ItemStack> items = NonNullList.of(ItemStack.EMPTY, dirt);
        TransientCraftingContainer inv = new TransientCraftingContainer(null, 1, 1, items);
        var first = BridgeHelpers.input(RecipeType.CRAFTING, inv);
        assertSame(first, BridgeHelpers.input(RecipeType.CRAFTING, inv), "the same stacks: the same input");
        dirt.grow(1);
        var grown = BridgeHelpers.input(RecipeType.CRAFTING, inv);
        assertNotSame(first, grown, "a stack changed in place: a new input");
        org.junit.jupiter.api.Assertions.assertEquals(2, ((CraftingInput) grown).getItem(0).getCount());
        items.set(0, new ItemStack(Items.STONE)); // the grid's own list (setItem tells a menu this test has none of)
        var replaced = BridgeHelpers.input(RecipeType.CRAFTING, inv);
        assertNotSame(grown, replaced, "a stack replaced: a new input");
        assertSame(Items.STONE, ((CraftingInput) replaced).getItem(0).getItem());
        assertSame(inv, BridgeHelpers.container(replaced));
    }

    /** 1.16.5's smithing recipes read two slots, the item and the addition; 1.21.1's read the template before them. */
    @Test
    void aSmithingContainerOfTwoSlotsIsItemAndAddition() {
        var inv = new net.minecraft.world.SimpleContainer(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.NETHERITE_INGOT));
        var input = assertInstanceOf(net.minecraft.world.item.crafting.SmithingRecipeInput.class, BridgeHelpers.input(RecipeType.SMITHING, inv));
        org.junit.jupiter.api.Assertions.assertTrue(input.template().isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(input.base().is(Items.DIAMOND_SWORD));
        org.junit.jupiter.api.Assertions.assertTrue(input.addition().is(Items.NETHERITE_INGOT));
    }
}
