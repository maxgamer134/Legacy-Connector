package org.kylebeep.legacyconnector.compat.emi;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host;
import org.kylebeep.legacyconnector.compat.jei.Jei1122HostTest;
import org.kylebeep.legacyconnector.compat.jei.VanillaPages;

/** 1.12.2 JEI plugins on EMI alone, against EMI's own classes. */
class Emi1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        Jei1122HostTest.game();
    }

    @Test
    void emiRunsThePluginsUnlessTheRealJeiIsThere() {
        assertTrue(Jei1122Host.onEmi(Set.of("emi")::contains));
        assertFalse(Jei1122Host.onEmi(Set.of("emi", "jei")::contains));
        assertTrue(Jei1122Host.onEmi(Set.of("emi", "jei", "toomanyrecipeviewers")::contains));
        assertFalse(Jei1122Host.onEmi(Set.of("jei")::contains));
    }

    @Test
    void aSlotShowsItsEntriesInTurnAndAnEmptyOneNone() {
        int[] shown = {2, 5};
        assertEquals(2, Emi1122Slot.at(shown, 0));
        assertEquals(5, Emi1122Slot.at(shown, 1000));
        assertEquals(2, Emi1122Slot.at(shown, 2000));
        assertEquals(-1, Emi1122Slot.at(new int[0], 1000));
    }

    @Test
    void theAskedStackNarrowsASlot() {
        List<EmiStack> stacks = List.of(EmiStack.of(Items.STICK), EmiStack.of(Items.APPLE), EmiStack.of(Items.STICK));
        assertArrayEquals(new int[] {0, 2}, Emi1122Slot.matching(stacks, EmiStack.of(Items.STICK)::isEqual));
        assertNull(Emi1122Slot.matching(stacks, EmiStack.of(Items.COAL)::isEqual));
        assertNull(Emi1122Slot.matching(stacks, null));
    }

    /** Asked for the second input of a folded recipe, the output shows the second result, not all in turn. */
    @Test
    void linkedSlotsFollowTheAskedOne() {
        var page = new Jei1122HostTest.Host().folded();
        var placed = page.layoutOf(new Jei1122Host.Recipe(new Jei1122HostTest.Folded(), page), null).placed();
        for (var slot : Emi1122Slot.of(placed, EmiStack.of(Items.APPLE)::isEqual, true)) {
            assertSame(slot.isInput() ? Items.APPLE : Items.DIAMOND, slot.getStack().getEmiStacks().get(0).getItemStack().getItem());
        }
        for (var slot : Emi1122Slot.of(placed, EmiStack.of(Items.COAL)::isEqual, false)) {
            assertSame(slot.isInput() ? Items.STICK : Items.COAL, slot.getStack().getEmiStacks().get(0).getItemStack().getItem());
        }
    }

    @Test
    void aRecipeOffersEveryAlternativeToALookup() {
        var page = new Jei1122HostTest.Host().folded();
        var recipe = new Jei1122Host.Recipe(new Jei1122HostTest.Folded(), page);
        var emi = new Emi1122Recipe(recipe, null, ResourceLocation.parse("a:b"), Jei1122Host.partsOf(recipe));
        assertEquals(1, emi.getInputs().size());
        assertEquals(2, emi.getInputs().get(0).getEmiStacks().size());
        assertEquals(List.of(Items.COAL, Items.DIAMOND), emi.getOutputs().stream().map(s -> s.getItemStack().getItem()).toList());
    }

    @Test
    void theDeepslateOreFindsTheRecipesOfTheOre() {
        var parts = Jei1122Host.partsOf(new Jei1122Host.Recipe(new Jei1122HostTest.Ore(), new Jei1122HostTest.Host().folded()));
        assertEquals(List.of(Items.COAL_ORE, Items.DEEPSLATE_COAL_ORE), parts.in().get(0).stream().map(o -> ((ItemStack) o).getItem()).toList());
        assertEquals(1, parts.made().get(0).size());
    }

    @Test
    void itemsAndFluidsKeepTheirAmountsBothWays() {
        var stack = (ItemStack) Emi1122Stacks.modern(Emi1122Stacks.of(new ItemStack(Items.STICK, 3)));
        assertSame(Items.STICK, stack.getItem());
        assertEquals(3, stack.getCount());
        var fluid = (FluidStack) Emi1122Stacks.modern(Emi1122Stacks.of(new FluidStack(Fluids.LAVA, 250)));
        assertSame(Fluids.LAVA, fluid.getFluid());
        assertEquals(250, fluid.getAmount());
        assertNull(Emi1122Stacks.modern(EmiStack.EMPTY));
        assertTrue(Emi1122Stacks.of(new Object()).isEmpty());
    }

    @Test
    void anInfoTextBreaksWhereItsTranslationSays() {
        List<net.minecraft.network.chat.Component> out = new ArrayList<>();
        Emi1122Host.lines("first\\nsecond\\n\\nlast", out);
        assertEquals(List.of("first", "second", " ", "last"), out.stream().map(net.minecraft.network.chat.Component::getString).toList());
    }

    /** EMI fills crafting slot {@code i} with input {@code i}: a two wide recipe leaves the third column out. */
    @Test
    void aSmallShapedRecipeKeepsItsRows() {
        var stick = Ingredient.of(Items.STICK);
        var coal = Ingredient.of(Items.COAL);
        var recipe = new ShapedRecipe("", CraftingBookCategory.MISC, new ShapedRecipePattern(2, 2, NonNullList.of(Ingredient.EMPTY, stick, coal, coal, stick), java.util.Optional.empty()),
                new ItemStack(Items.TORCH));
        List<EmiIngredient> grid = Emi1122Host.grid(recipe);
        assertEquals(9, grid.size());
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (!grid.get(i).isEmpty()) filled.add(i);
        assertEquals(List.of(0, 1, 3, 4), filled);
    }

    /** EMI has made the game's recipes itself: a plugin that hides one means the recipe with that id, or with those stacks. */
    @Test
    void aHiddenRecipeOfTheGameLeavesEmisPage() {
        categories();
        var viewer = new Emi1122Viewer(new Emi1122Host());
        assertNull(viewer.hiddenTwins());
        var id = ResourceLocation.parse("mod:thing");
        viewer.twinHidden("a wrapper", new VanillaPages.Twin("minecraft.crafting", Set.of(id), new Jei1122Host.Parts(List.of(), List.of())), true);
        Object anvil = new Object();
        viewer.twinHidden(anvil, torches(), true);
        var hidden = viewer.hiddenTwins();
        assertTrue(hidden.test(page(dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.CRAFTING, id, Items.APPLE, Items.TORCH)));
        assertFalse(hidden.test(page(dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.CRAFTING, ResourceLocation.parse("mod:other"), Items.STICK, Items.TORCH)));
        assertTrue(hidden.test(page(dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.ANVIL_REPAIRING, null, Items.STICK, Items.TORCH)));
        assertFalse(hidden.test(page(dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.ANVIL_REPAIRING, null, Items.STICK, Items.APPLE)));
        viewer.twinHidden(anvil, torches(), false);
        assertFalse(viewer.hiddenTwins().test(page(dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.ANVIL_REPAIRING, null, Items.STICK, Items.TORCH)));
    }

    /** Described anew each time, as the registry does it. */
    private static VanillaPages.Twin torches() {
        return new VanillaPages.Twin("minecraft.anvil", Set.of(), new Jei1122Host.Parts(List.of(List.of(new ItemStack(Items.STICK))), List.of(List.of(new ItemStack(Items.TORCH)))));
    }

    /** A plugin that hides recipes at the start and shows them later, as mods with stages do. */
    @Test
    void aHiddenRecipeOfTheGameComesBackWhenThePluginShowsIt() {
        categories();
        var viewer = new Emi1122Viewer(new Emi1122Host());
        var recipes = Jei1122HostTest.recipes(viewer);
        try {
            var stick = List.of(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK));
            var coal = List.of(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COAL));
            var apple = List.of(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.APPLE));
            var wrapper = new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper(stick, coal, apple);
            var shown = page(dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.ANVIL_REPAIRING, null, Items.STICK, Items.APPLE, Items.COAL);
            for (int i = 0; i < 2; i++) {
                recipes.hideRecipe(wrapper, "minecraft.anvil");
                assertTrue(viewer.hiddenTwins().test(shown));
                recipes.unhideRecipe(wrapper, "minecraft.anvil");
                assertNull(viewer.hiddenTwins(), "nothing is hidden any more");
            }
        } finally {
            Jei1122HostTest.recipes(null);
        }
    }

    /** EMI makes its categories when it starts. */
    private static void categories() {
        if (dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.CRAFTING == null) {
            dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.CRAFTING = new dev.emi.emi.api.recipe.EmiRecipeCategory(ResourceLocation.parse("test:crafting"), EmiStack.of(Items.STICK));
        }
        if (dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.ANVIL_REPAIRING == null) {
            dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.ANVIL_REPAIRING = new dev.emi.emi.api.recipe.EmiRecipeCategory(ResourceLocation.parse("test:anvil"), EmiStack.of(Items.COAL));
        }
    }

    private static dev.emi.emi.api.recipe.EmiRecipe page(dev.emi.emi.api.recipe.EmiRecipeCategory category, ResourceLocation id, net.minecraft.world.item.Item in,
            net.minecraft.world.item.Item out, net.minecraft.world.item.Item... more) {
        return new dev.emi.emi.api.recipe.EmiRecipe() {
            @Override public dev.emi.emi.api.recipe.EmiRecipeCategory getCategory() { return category; }
            @Override public ResourceLocation getId() { return id; }
            @Override public List<EmiIngredient> getInputs() {
                List<EmiIngredient> all = new ArrayList<>(List.of(EmiStack.of(in)));
                for (var item : more) all.add(EmiStack.of(item));
                return all;
            }

            @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(out)); }
            @Override public int getDisplayWidth() { return 0; }
            @Override public int getDisplayHeight() { return 0; }
            @Override public void addWidgets(dev.emi.emi.api.widget.WidgetHolder widgets) {}
        };
    }

    @Test
    void whatAModHidesAndListsAgainIsNotedOnce() {
        List<EmiStack> listed = new ArrayList<>(), hidden = new ArrayList<>();
        var stick = List.of(EmiStack.of(Items.STICK));
        assertTrue(Emi1122Viewer.note(stick, listed, hidden));
        assertFalse(Emi1122Viewer.note(stick, listed, hidden), "hiding it again changes nothing");
        assertEquals(1, hidden.size());
        assertTrue(Emi1122Viewer.note(stick, hidden, listed));
        assertTrue(hidden.isEmpty());
        assertEquals(1, listed.size());
    }

    @Test
    void aStackEmiAlreadyListsIsNotAddedAgain() {
        var named = new ItemStack(Items.STICK);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("a"));
        var known = List.of(EmiStack.of(Items.STICK), EmiStack.of(Items.COAL));
        var missing = EmiInside.missing(List.of(EmiStack.of(Items.STICK), EmiStack.of(named), EmiStack.of(Items.APPLE)), known);
        assertEquals(List.of(Items.STICK, Items.APPLE), missing.stream().map(s -> s.getItemStack().getItem()).toList());
        assertTrue(missing.get(0).getItemStack().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME));
    }

    @Test
    void hidingTakesTheStacksThatCompareEqual() {
        EmiStack stick = EmiStack.of(Items.STICK).comparison(c -> Comparison.DEFAULT_COMPARISON);
        Map<Object, List<EmiStack>> hidden = Map.of(stick.getKey(), List.of(stick));
        assertTrue(Emi1122Host.among(hidden, EmiStack.of(Items.STICK)));
        assertFalse(Emi1122Host.among(hidden, EmiStack.of(Items.APPLE)));
    }
}
