package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.collect.ListMultiMap;
import legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil;
import org.junit.jupiter.api.Test;

/** The JEI 1.12 API members the bridge implements (no game needed: nothing here touches an item stack). */
class Jei1122ApiTest {
    record Gizmo(String name) {}

    static final class GizmoWrapper implements IRecipeWrapper {
        final Gizmo gizmo;

        GizmoWrapper(Gizmo gizmo) {
            this.gizmo = gizmo;
        }

        @Override
        public void getIngredients(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) {
            ingredients.setInput(String.class, gizmo.name());
        }
    }

    static IRecipeHandler<Gizmo> handler(boolean valid) {
        return new IRecipeHandler<>() {
            @Override
            public Class<Gizmo> getRecipeClass() {
                return Gizmo.class;
            }

            @Override
            public String getRecipeCategoryUid(Gizmo recipe) {
                return "mod.gizmo";
            }

            @Override
            public IRecipeWrapper getRecipeWrapper(Gizmo recipe) {
                return new GizmoWrapper(recipe);
            }

            @Override
            public boolean isRecipeValid(Gizmo recipe) {
                return valid;
            }
        };
    }

    @Test
    void jei3HandlersTurnRecipeObjectsIntoWrappersOfTheirCategory() {
        var registry = new Jei1122Bridge.Registry();
        registry.addRecipeHandlers(handler(true));
        registry.addRecipes(List.of(new Gizmo("a"), new Gizmo("b"), "not a recipe"));
        registry.resolvePending();
        var wrappers = registry.recipes.get("mod.gizmo");
        assertEquals(2, wrappers.size());
        assertEquals("a", ((GizmoWrapper) wrappers.get(0)).gizmo.name());
        assertTrue(registry.pendingRecipes.isEmpty());
        assertEquals(2, registry.wrapperOf.size());
    }

    @Test
    void jei3InvalidRecipesAreDropped() {
        var registry = new Jei1122Bridge.Registry();
        registry.addRecipeHandlers(handler(false));
        registry.addRecipes(List.of(new Gizmo("a")));
        registry.resolvePending();
        assertTrue(registry.recipes.isEmpty());
    }

    @Test
    void categoriesAndRecordedOnlyRegistrationsAreKept() {
        var registry = new Jei1122Bridge.Registry();
        registry.addRecipeCategories((legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<?>) null);
        assertTrue(registry.extraCategories.isEmpty());
        registry.addGhostIngredientHandler(null, null);
        registry.addRecipeRegistryPlugin(null);
        assertTrue(registry.ghosts.isEmpty());
        assertTrue(registry.registryPlugins.isEmpty());
        registry.clear();
    }

    @Test
    void createDrawableWithTextureSizeKeepsTheSizeOfThePart() {
        var plain = (Jei1122Bridge.TextureDrawable) Jei1122Bridge.Helpers.INSTANCE.createDrawable(null, 10, 20, 30, 40, 128, 64);
        assertEquals(30, plain.getWidth());
        assertEquals(40, plain.getHeight());
        assertEquals(128, plain.texWidth());
        assertEquals(64, plain.texHeight());
        var padded = (Jei1122Bridge.TextureDrawable) Jei1122Bridge.Helpers.INSTANCE.createDrawable(null, 0, 0, 30, 40, 1, 2, 3, 4);
        assertEquals(30 + 3 + 4, padded.getWidth());
        assertEquals(40 + 1 + 2, padded.getHeight());
    }

    @Test
    void transferHelperBuildsTheErrorsJei4Had() {
        var helper = Jei1122Bridge.Helpers.INSTANCE.getRecipeTransferHandlerHelper();
        assertSame(helper, Jei1122Bridge.Helpers.INSTANCE.recipeTransferHandlerHelper());
        assertEquals(IRecipeTransferError.Type.INTERNAL, helper.createInternalError().getType());
        var user = (Jei1122Transfer.Error) helper.createUserErrorWithTooltip("missing");
        assertEquals(IRecipeTransferError.Type.USER_FACING, user.getType());
        assertEquals("missing", user.message());
        var slots = (Jei1122Transfer.Error) helper.createUserErrorForSlots("slots", List.of(1, 4));
        assertEquals(List.of(1, 4), List.copyOf(slots.slots()));
        // the error class plugins build themselves (vaultopic's "Recipe not available.")
        var own = new legacyconnector.v1_12_2.mezz.jei.transfer.RecipeTransferErrorTooltip("Recipe not available.");
        assertEquals(IRecipeTransferError.Type.USER_FACING, own.getType());
        assertEquals(List.of("Recipe not available."), own.mcc$message());
    }

    @Test
    void transferRegistrationsAreRecordedPerKind() {
        List<Jei1122Transfer.Entry> into = new ArrayList<>();
        var registry = Jei1122Transfer.registry(into);
        registry.addRecipeTransferHandler(legacyconnector.v1_12_2.net.minecraft.inventory.Container.class, "mod.gizmo", 0, 2, 2, 36);
        registry.addRecipeTransferHandler(new legacyconnector.v1_12_2.mezz.jei.transfer.BasicRecipeTransferInfo<>(
                legacyconnector.v1_12_2.net.minecraft.inventory.Container.class, "mod.other", 1, 1, 2, 36));
        registry.addRecipeTransferHandler((legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler<?>) null, "x");
        assertEquals(2, into.size());
        assertEquals("mod.gizmo", into.get(0).uid());
        assertEquals("mod.other", into.get(1).uid());
    }

    @Test
    void basicTransferInfoNamesItsCategoryAndContainer() {
        var info = new legacyconnector.v1_12_2.mezz.jei.transfer.BasicRecipeTransferInfo<>(
                legacyconnector.v1_12_2.net.minecraft.inventory.Container.class, "mod.gizmo", 0, 2, 2, 36);
        assertEquals("mod.gizmo", info.getRecipeCategoryUid());
        assertSame(legacyconnector.v1_12_2.net.minecraft.inventory.Container.class, info.getContainerClass());
        assertTrue(info.canHandle(null));
    }

    @Test
    void vanillaRecipeFactoryMakesAnvilAndBrewingWrappers() {
        var factory = Jei1122Bridge.Helpers.INSTANCE.getVanillaRecipeFactory();
        var stick = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK);
        assertTrue(factory.createAnvilRecipe(stick, List.of(stick), List.of(stick)) instanceof legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper);
        assertTrue(factory.createBrewingRecipe(List.of(stick), stick, stick) instanceof legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeWrapper);
    }

    @Test
    void containsAnyStackToleratesNothing() {
        assertNull(Jei1122Bridge.Helpers.INSTANCE.containsAnyStack(null, List.of()));
        assertNull(Jei1122Bridge.Helpers.INSTANCE.containsAnyStack(List.of(), null));
    }

    @Test
    void craftingGridPlacesSmallRecipesLikeJei4() {
        assertEquals(4, Jei1122Bridge.Helpers.craftingIndex(0, 1, 1));
        assertEquals(0, Jei1122Bridge.Helpers.craftingIndex(0, 3, 3));
        assertEquals(5, Jei1122Bridge.Helpers.craftingIndex(2, 3, 1));
        assertEquals(1, Jei1122Bridge.Helpers.craftingIndex(1, 2, 2));
        assertEquals(3, Jei1122Bridge.Helpers.craftingIndex(2, 2, 2));
    }

    @Test
    void jeiInternalsPluginsReachInto() {
        var map = new ListMultiMap<String, Integer>();
        assertTrue(map.put("a", 1));
        map.put("a", 2);
        assertEquals(2, map.toImmutable().get("a").size());
        assertNotNull(ErrorUtil.checkNotNull("x", "x"));
        assertThrows(NullPointerException.class, () -> ErrorUtil.checkNotNull(null, "x"));
        assertThrows(IllegalArgumentException.class, () -> ErrorUtil.checkNotEmpty(new Object[0], "x"));
        assertNotNull(legacyconnector.v1_12_2.mezz.jei.util.Log.get());
        var area = new legacyconnector.v1_12_2.mezz.jei.gui.recipes.RecipeClickableArea(10, 20, 30, 50, "a", "b");
        assertTrue(area.checkHover(35, 15));
        assertEquals(List.of("a", "b"), area.getRecipeCategoryUids());
    }

    /** JEI 4 told the wrapper of a click in its recipe; the modern category's input hook passes mouse clicks on and ignores keys. */
    @Test
    void clicksInARecipeReachTheWrapper() {
        java.util.List<String> clicks = new java.util.ArrayList<>();
        IRecipeWrapper wrapper = new IRecipeWrapper() {
            @Override
            public void getIngredients(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) {
            }

            @Override
            public boolean handleClick(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, int mouseX, int mouseY, int mouseButton) {
                clicks.add(mouseX + "," + mouseY + ":" + mouseButton);
                return true;
            }
        };
        legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<IRecipeWrapper> legacy = new legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<>() {
            @Override public String getUid() { return "mod.gizmo"; }
            @Override public String getTitle() { return "Gizmos"; }
            @Override public String getModName() { return "mod"; }
            @Override public legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable getBackground() { return null; }
            @Override public void setRecipe(legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout layout, IRecipeWrapper w,
                    legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) { }
        };
        var category = new Jei1122Bridge.Category(legacy, mezz.jei.api.recipe.RecipeType.create("mod", "gizmo", Jei1122Bridge.Recipe.class), "mod.gizmo");
        var recipe = new Jei1122Bridge.Recipe(wrapper, category);
        assertTrue(category.handleInput(recipe, 12.7, 30.2, com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(1)));
        assertFalse(category.handleInput(recipe, 1, 1, com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(65)));
        assertEquals(java.util.List.of("12,30:1"), clicks);
    }

    /**
     * Every layout is JEI 4's {@code RecipeLayout} (plugins cast to it for the recipe's screen position, EnderIO's 3D scenes); a category that
     * read the position is laid out again where the recipe is drawn, one that did not is laid out once.
     */
    @Test
    void layoutsCarryTheScreenPositionAndCategoriesThatReadItAreRemembered() {
        java.util.List<String> seen = new java.util.ArrayList<>();
        IRecipeWrapper placed = new IRecipeWrapper() {
            @Override public void getIngredients(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) { }
        };
        IRecipeWrapper plain = new IRecipeWrapper() {
            @Override public void getIngredients(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) { }
        };
        legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<IRecipeWrapper> legacy = new legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<>() {
            @Override public String getUid() { return "mod.scene"; }
            @Override public String getTitle() { return "Scenes"; }
            @Override public String getModName() { return "mod"; }
            @Override public legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable getBackground() { return null; }
            @Override public void setRecipe(legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout layout, IRecipeWrapper w,
                    legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) {
                if (w == placed) {
                    var at = (legacyconnector.v1_12_2.mezz.jei.gui.recipes.RecipeLayout) layout;
                    seen.add(at.getPosX() + "," + at.getPosY());
                }
            }
        };
        var category = new Jei1122Bridge.Category(legacy, mezz.jei.api.recipe.RecipeType.create("mod", "scene", Jei1122Bridge.Recipe.class), "mod.scene");
        var first = new Jei1122Bridge.Recipe(placed, category);
        var second = new Jei1122Bridge.Recipe(plain, category);
        category.layoutOf(first);
        category.layoutOf(second);
        assertEquals(java.util.List.of("0,0"), seen);
        assertTrue(category.positioned.containsKey(placed));
        assertFalse(category.positioned.containsKey(plain));
        category.layOut(first, null, new Jei1122Bridge.Layout(legacy), 40, 52);
        assertEquals("40,52", seen.get(1));
        assertEquals(java.util.List.of(40, 52), java.util.Arrays.stream(category.positioned.get(placed)).boxed().toList());
    }

    /** JEI 4's own fluid renderer handed to a slot keeps its capacity and the capacity tooltip (TFC's alloy tank). */
    @Test
    void fluidRendererOfASlotGivesItsCapacity() {
        var layout = new Jei1122Bridge.Layout(null);
        var renderer = new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer(4000, true, 16, 60, null);
        layout.fluids.init(0, true, renderer, 4, 6, 16, 60, 0, 0);
        layout.fluids.init(1, false, new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer(), 30, 6, 16, 16, 0, 0);
        assertEquals(4000, layout.fluids.slots.get(0).capacity);
        assertTrue(layout.fluids.slots.get(0).showCapacity);
        assertEquals(1000, layout.fluids.slots.get(1).capacity);
        assertFalse(layout.fluids.slots.get(1).showCapacity);
    }

    /** JEI's classes the tables for 1.9.4 to 1.11.2 rename to: the offline check knows only the game's and Forge's. */
    @Test
    void theClassesOlderJeiNamesPointTo() throws ClassNotFoundException {
        for (String name : List.of("api.gui.IGuiIngredient", "plugins.vanilla.crafting.ShapelessRecipeWrapper"))
            assertNotNull(Class.forName("legacyconnector.v1_12_2.mezz.jei." + name, false, getClass().getClassLoader()));
    }
}
