package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mezz.jei.Internal;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IIngredientType;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.gui.Focus;
import legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient;
import legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredientGroup;
import legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiItemStackGroup;
import legacyconnector.v1_12_2.mezz.jei.gui.overlay.IngredientListOverlay;
import legacyconnector.v1_12_2.mezz.jei.gui.recipes.RecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.ingredients.IngredientFilter;
import legacyconnector.v1_12_2.mezz.jei.ingredients.IngredientListElement;
import legacyconnector.v1_12_2.mezz.jei.ingredients.Ingredients;
import legacyconnector.v1_12_2.mezz.jei.input.ClickedIngredient;
import legacyconnector.v1_12_2.mezz.jei.network.packets.PacketRecipeTransfer;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.startup.ForgeModIdHelper;
import legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.PotionTypes;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;

/**
 * The classes behind JEI 4's API that mods use by name. What needs a running client is not covered here: drawing, the modern JEI's search field,
 * switches and restart, the texts of tooltips, recipes added while the game runs.
 */
class Jei1122InternalsTest {
    record Gas(String name) {}

    static final IIngredientType<Gas> GAS = () -> Gas.class;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        var registry = Jei1122Bridge.Helpers.INGREDIENTS;
        registry.mcc$register(GAS, new IIngredientHelper<>() {
            @Override public String getDisplayName(Gas g) { return "Gas " + g.name(); }
            @Override public String getUniqueId(Gas g) { return g.name(); }
            @Override public String getModId(Gas g) { return "gasmod"; }
            @Override public String getErrorInfo(Gas g) { return "gas " + g; }
            @Override public boolean isValidIngredient(Gas g) { return !g.name().isEmpty(); }
        }, new IIngredientRenderer<>() {
            @Override public void render(Minecraft minecraft, int x, int y, Gas g) {}
            @Override public List<String> getTooltip(Minecraft minecraft, Gas g, ITooltipFlag flag) { return List.of("Gas " + g.name()); }
        });
        Internal.setIngredientRegistry(registry);
    }

    @Test
    void theRegistryKnowsEveryTypeAndRefusesOthers() {
        var registry = Internal.getIngredientRegistry();
        assertSame(VanillaTypes.ITEM, registry.getIngredientType(ItemStack.class));
        assertSame(GAS, registry.getIngredientType(new Gas("neon")));
        assertEquals("gas " + new Gas("neon"), registry.getIngredientHelper(new Gas("neon")).getErrorInfo(new Gas("neon")));
        assertEquals("minecraft:stick", registry.getIngredientHelper(VanillaTypes.ITEM).getWildcardId(new ItemStack(Items.STICK)));
        assertEquals("Unknown ingredient class: class java.lang.String",
                assertThrows(IllegalArgumentException.class, () -> registry.getIngredientHelper("a text")).getMessage());
        assertTrue(registry.isValidIngredient(new Gas("neon")));
        assertFalse(registry.isValidIngredient(ItemStack.EMPTY));
        assertFalse(registry.isValidIngredient("a text"));
    }

    @Test
    void aFocusIsACheckedCopy() {
        var stack = new ItemStack(Items.STICK);
        var focus = new Focus<>(IFocus.Mode.INPUT, stack);
        assertNotSame(stack, focus.getValue());
        assertSame(Items.STICK, focus.getValue().getItem());
        assertThrows(IllegalArgumentException.class, () -> new Focus<>(IFocus.Mode.INPUT, ItemStack.EMPTY));
        assertEquals("focus mode must not be null.", assertThrows(NullPointerException.class, () -> new Focus<>(null, stack)).getMessage());
        assertSame(focus, Focus.check(focus));
    }

    @Test
    void ingredientsKeepTheirSlots() {
        var ingredients = new Ingredients();
        assertTrue(ingredients.getInputs(VanillaTypes.ITEM).isEmpty());
        ingredients.setInputLists(ItemStack.class, List.of(List.of(new ItemStack(Items.STICK), new ItemStack(Items.APPLE)), List.of()));
        ingredients.setOutput(GAS, new Gas("neon"));
        assertEquals(2, ingredients.getInputs(VanillaTypes.ITEM).size());
        assertEquals(2, ingredients.getInputIngredients().get(VanillaTypes.ITEM).size());
        assertEquals(List.of(List.of(new Gas("neon"))), ingredients.getOutputs(Gas.class));
    }

    @Test
    void aBrokenRecipeIsDescribed() {
        Object recipe = new Object() {
            @Override
            public String toString() {
                return "my recipe";
            }
        };
        String info = ErrorUtil.getInfoFromBrokenCraftingRecipe(recipe, List.of(new ItemStack(Items.STICK)), new ItemStack(Items.APPLE));
        assertTrue(info.startsWith("my recipe\nOutputs:\n" + ItemStack.class.getName() + ": [["), info);
        assertTrue(info.contains("minecraft:apple]]\nInputs:\n"), info);
        assertTrue(info.endsWith("minecraft:stick]]"), info);
        assertEquals("my recipe\nFailed to get ingredients from recipe wrapper", ErrorUtil.getInfoFromRecipe(recipe, new IRecipeWrapper() {
            @Override
            public void getIngredients(IIngredients ingredients) {
                throw new IllegalStateException();
            }
        }));
        assertEquals("null", ErrorUtil.getItemStackInfo(null));
        assertEquals("things must not contain null values.",
                assertThrows(NullPointerException.class, () -> ErrorUtil.checkNotEmpty(new Object[] {null}, "things")).getMessage());
    }

    @Test
    void aListElementHasTheTextsItIsFoundBy() {
        var registry = Internal.getIngredientRegistry();
        var element = IngredientListElement.create(new Gas("neon"), registry.getIngredientHelper(GAS), registry.getIngredientRenderer(GAS), ForgeModIdHelper.getInstance(), 7);
        assertEquals("Gas neon", element.getDisplayName());
        assertEquals("gasmod", element.getModNameForSorting());
        assertEquals(7, element.getOrderIndex());
        assertTrue(element.getModNameStrings().contains("gasmod"));
        IIngredientHelper<Gas> broken = new IIngredientHelper<>() {
            @Override public String getDisplayName(Gas g) { throw new IllegalStateException(); }
            @Override public String getUniqueId(Gas g) { return ""; }
            @Override public String getErrorInfo(Gas g) { return ""; }
        };
        assertNull(IngredientListElement.create(new Gas("x"), broken, registry.getIngredientRenderer(GAS), ForgeModIdHelper.getInstance(), 0));
    }

    /** Without a running JEI nothing is displayed, but every call has an answer. */
    @Test
    void theOverlayAnswersWithoutJei() throws Exception {
        var filter = new IngredientFilter();
        var overlay = new IngredientListOverlay(filter);
        filter.setFilterText("iron");
        assertEquals("iron", filter.getFilterText());
        var field = IngredientListOverlay.class.getDeclaredField("searchField");
        field.setAccessible(true);
        var search = (legacyconnector.v1_12_2.mezz.jei.input.GuiTextFieldFilter) field.get(overlay);
        search.updateBounds(new Rectangle(10, 20, 80, 16));
        assertTrue(search.isMouseOver(10, 20));
        assertFalse(search.isMouseOver(9, 20));
        assertEquals(72, search.getWidth());
        assertFalse(overlay.isListDisplayed());
        assertNull(overlay.getIngredientUnderMouse(10, 10));
        assertTrue(overlay.getVisibleIngredients().isEmpty());
        assertThrows(NullPointerException.class, () -> filter.setFilterText(null));
        filter.setFilterText("");
    }

    @Test
    void onlyValidIngredientsAreClicked() {
        assertNull(ClickedIngredient.create(new Gas(""), null));
        var clicked = ClickedIngredient.create(new ItemStack(Items.STICK), new Rectangle(1, 2, 3, 4));
        assertEquals(new Rectangle(1, 2, 3, 4), clicked.getArea());
        assertTrue(clicked.getCheatItemStack().isEmpty());
        clicked.setAllowsCheating();
        assertSame(Items.STICK, clicked.getCheatItemStack().getItem());
        int[] handled = {0};
        clicked.setOnClickHandler(() -> handled[0]++);
        clicked.onClickHandled();
        assertEquals(1, handled[0]);
    }

    /** A category's own slot class, put into the layout's slots: it is filled through the group like the others, and JEI's class has its fields. */
    @Test
    void aCategoryMayPutItsOwnSlotsIn() throws Exception {
        var layout = new Jei1122Bridge.Layout(null);
        var items = assertInstanceOf(GuiItemStackGroup.class, layout.getItemStacks());
        for (String name : List.of("ingredientHelper", "ingredientRenderer", "cycleOffset")) {
            var field = GuiIngredientGroup.class.getDeclaredField(name);
            field.setAccessible(true);
            assertTrue(field.get(items) != null, name);
        }
        RecipeLayout.class.getDeclaredField("recipeWrapper");
        items.init(0, true, 5, 5);
        var rect = new Rectangle(30, 5, 18, 18);
        var own = new GuiIngredient<ItemStack>(1, false, Internal.getIngredientRegistry().getIngredientRenderer(VanillaTypes.ITEM),
                Internal.getIngredientRegistry().getIngredientHelper(VanillaTypes.ITEM), rect, 1, 1, 0);
        items.getGuiIngredients().put(1, own);
        items.set(0, new ItemStack(Items.STICK));
        items.set(1, List.of(new ItemStack(Items.APPLE)));
        assertEquals(2, items.getGuiIngredients().size());
        assertEquals(1, layout.items.slots.size());
        assertSame(Items.STICK, items.getGuiIngredients().get(0).getDisplayedIngredient().getItem());
        assertSame(Items.APPLE, own.getDisplayedIngredient().getItem());
        assertSame(rect, own.getRect());
        assertTrue(own.isMouseOver(100, 0, 131, 6));
        rect.setBounds(60, 5, 18, 18);
        assertFalse(own.isMouseOver(100, 0, 131, 6));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aGroupRefusesOtherTypesAndChecksItsFocus() {
        var group = new GuiIngredientGroup<ItemStack>(VanillaTypes.ITEM, null, 0);
        group.init(0, true, 0, 0);
        group.set(0, new ItemStack(Items.STICK));
        ((GuiIngredientGroup) group).set(0, List.of(new Gas("neon")));
        assertSame(Items.STICK, group.getGuiIngredients().get(0).getDisplayedIngredient().getItem());
        assertSame(group.getGuiIngredients().get(0), group.getHoveredIngredient(10, 10, 11, 11));
        assertNull(group.getHoveredIngredient(10, 10, 9, 11));
        group.set(0, (ItemStack) null);
        assertNull(group.getGuiIngredients().get(0).getDisplayedIngredient());
        IFocus<ItemStack> nothing = new IFocus<>() {
            @Override public ItemStack getValue() { return ItemStack.EMPTY; }
            @Override public Mode getMode() { return Mode.INPUT; }
        };
        assertThrows(IllegalArgumentException.class, () -> group.setOverrideDisplayFocus(nothing));
    }

    /** Hiding and removing are the same in JEI 4, and adding a hidden recipe shows it again instead of adding a second one. */
    @Test
    void aHiddenRecipeIsShownAgainWhenItIsAdded() {
        IRecipeWrapper wrapper = new IRecipeWrapper() {
            @Override public void getIngredients(IIngredients ingredients) {}
        };
        var bridge = new Jei1122Bridge();
        var first = category("test.first");
        var second = category("test.second");
        bridge.categories.add(first);
        bridge.categories.add(second);
        var recipes = Jei1122Bridge.Helpers.RECIPES;
        recipes.addRecipe(wrapper, "test.first");
        assertEquals(List.of(wrapper), recipes.getRecipeWrappers(first.legacy));
        recipes.hideRecipe(wrapper, "test.first");
        assertTrue(recipes.getRecipeWrappers(first.legacy).isEmpty());
        recipes.addRecipe(wrapper, "test.first");
        assertEquals(List.of(wrapper), recipes.getRecipeWrappers(first.legacy));
        recipes.removeRecipe(wrapper, "test.first");
        assertTrue(recipes.getRecipeWrappers(first.legacy).isEmpty());
        recipes.addRecipe(wrapper, "test.first");
        assertEquals(1, first.recipes.size());

        // in the categories' order, without hidden ones and those with nothing to show
        assertEquals(List.of(first.legacy), recipes.getRecipeCategories(List.of("test.second", "test.first")));
        recipes.addRecipe(wrapper, "test.second");
        assertEquals(List.of(first.legacy, second.legacy), recipes.getRecipeCategories(List.of("test.second", "test.first")));
        recipes.hideRecipeCategory("test.first");
        assertEquals(List.of(second.legacy), recipes.getRecipeCategories(List.of("test.second", "test.first")));
        recipes.unhideRecipeCategory("test.first");
    }

    /** A recipe object goes out of the category its handler names, as it came in: the wrapper may be in others for another reason. */
    @Test
    void aRecipeObjectLeavesItsOwnCategoryOnly() {
        IRecipeWrapper wrapper = new IRecipeWrapper() {
            @Override public void getIngredients(IIngredients ingredients) {}
        };
        var bridge = new Jei1122Bridge();
        var first = category("test.first");
        var second = category("test.second");
        bridge.categories.add(first);
        bridge.categories.add(second);
        bridge.registry.addRecipeHandlers(new legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<StringBuilder>() {
            @Override public Class<StringBuilder> getRecipeClass() { return StringBuilder.class; }
            @Override public String getRecipeCategoryUid() { return "test.first"; }
            @Override public IRecipeWrapper getRecipeWrapper(StringBuilder recipe) { return wrapper; }
            @Override public boolean isRecipeValid(StringBuilder recipe) { return true; }
        });
        var recipes = Jei1122Bridge.Helpers.RECIPES;
        var recipe = new StringBuilder("one");
        recipes.addRecipe(recipe);
        recipes.addRecipe(wrapper, "test.second");
        recipes.removeRecipe(recipe);
        assertTrue(recipes.getRecipeWrappers(first.legacy).isEmpty());
        assertEquals(List.of(wrapper), recipes.getRecipeWrappers(second.legacy));
        assertTrue(second.hidden.isEmpty());
    }

    private static Jei1122Bridge.Category category(String uid) {
        return new Jei1122Bridge.Category(new IRecipeCategory<>() {
            @Override public String getUid() { return uid; }
            @Override public String getTitle() { return uid; }
            @Override public String getModName() { return "test"; }
            @Override public IDrawable getBackground() { return null; }
            @Override public void setRecipe(IRecipeLayout layout, IRecipeWrapper wrapper, IIngredients ingredients) {}
        }, mezz.jei.api.recipe.RecipeType.create("test", uid, Jei1122Bridge.Recipe.class), uid);
    }

    @Test
    void aFocusedSlotShowsOnlyWhatIsLookedUp() {
        var slot = new GuiIngredient<ItemStack>(0, true, null, Internal.getIngredientRegistry().getIngredientHelper(VanillaTypes.ITEM), new Rectangle(0, 0, 18, 18), 1, 1, 0);
        var both = List.of(new ItemStack(Items.STICK), new ItemStack(Items.APPLE));
        slot.set(both, new Focus<>(IFocus.Mode.INPUT, new ItemStack(Items.APPLE)));
        assertSame(Items.APPLE, slot.getDisplayedIngredient().getItem());
        assertEquals(2, slot.getAllIngredients().size());
        slot.set(List.of(), null);
        assertNull(slot.getDisplayedIngredient());
        assertFalse(slot.isMouseOver(0, 0, 1, 1));
    }

    @Test
    void theOldWrappersSayWhatTheyContain() {
        var stick = List.of(new ItemStack(Items.STICK));
        var ingredients = new Ingredients();
        new AnvilRecipeWrapper(stick, List.of(new ItemStack(Items.APPLE)), stick).getIngredients(ingredients);
        assertEquals(2, ingredients.getInputs(VanillaTypes.ITEM).size());
        assertEquals(1, ingredients.getOutputs(VanillaTypes.ITEM).size());

        // the game's own types enter the registry with the layer's start, which a unit test does not run
        for (var type : List.of(PotionTypes.WATER, PotionTypes.AWKWARD, PotionTypes.SWIFTNESS))
            if (Registries1122.POTION_TYPES.getValue(type.getRegistryName()) == null) Registries1122.POTION_TYPES.register(type);
        var water = PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.WATER);
        var awkward = PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.AWKWARD);
        var swift = PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.SWIFTNESS);
        var second = new BrewingRecipeWrapper(List.of(new ItemStack(Items.SUGAR)), awkward, swift);
        assertEquals(Integer.MAX_VALUE, second.getBrewingSteps());
        var first = new BrewingRecipeWrapper(List.of(new ItemStack(Items.NETHER_WART)), water, awkward);
        assertEquals(1, first.getBrewingSteps());
        assertEquals(2, second.getBrewingSteps());
        assertEquals(4, second.getInputs().size());
        var same = new BrewingRecipeWrapper(List.of(new ItemStack(Items.SUGAR)), awkward.copy(), swift.copy());
        assertEquals(second, same);
        assertEquals(second.hashCode(), same.hashCode());
        assertNotEquals(first, second);
    }

    @Test
    void severalSetsMeanAsManyAsFit() {
        assertFalse(new PacketRecipeTransfer(Map.of(), List.of(), List.of(), 1, false, false).maxTransfer);
        assertTrue(new PacketRecipeTransfer(Map.of(), List.of(), List.of(), 5, false, false).maxTransfer);
        assertTrue(new PacketRecipeTransfer(Map.of(), List.of(), List.of(), 1, true, false).maxTransfer);
    }

    /** The list has no groups; a plugin that registers one goes on. */
    @Test
    void aGroupIsAccepted() {
        Jei1122Bridge.GROUPS.newGroup("id", "key").addAny(VanillaTypes.ITEM, s -> true).build();
    }
}
