package org.kylebeep.legacyconnector.compat.jei;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.NeiViewer;

/** JEI in the place of NEI's overlay. */
final class JeiViewer implements NeiViewer {
    private final IJeiRuntime runtime;
    /** The category of a handler that has recipes, null for the others. */
    private final Function<TemplateRecipeHandler, RecipeType<?>> categoryOf;
    /** Hidden besides what NEI's plugins hide. */
    private final List<ItemStack> alwaysHidden;
    /** What the last hiding took out of JEI's list: put back before the next one. */
    private List<ItemStack> gone = List.of();
    private Method mouseOver;

    JeiViewer(IJeiRuntime runtime, Function<TemplateRecipeHandler, RecipeType<?>> categoryOf, List<ItemStack> alwaysHidden) {
        this.runtime = runtime;
        this.categoryOf = categoryOf;
        this.alwaysHidden = alwaysHidden;
        try {
            // the API only tells of an ingredient under the mouse, NEI's panel counted the gaps between its slots too
            mouseOver = runtime.getIngredientListOverlay().getClass().getMethod("isMouseOver", double.class, double.class);
            mouseOver.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mouseOver = null;
        }
    }

    @Override
    public String searchText() {
        return runtime.getIngredientFilter().getFilterText();
    }

    @Override
    public void searchText(String text) {
        runtime.getIngredientFilter().setFilterText(text == null ? "" : text);
    }

    @Override
    public boolean searchFocused() {
        return runtime.getIngredientListOverlay().hasKeyboardFocus();
    }

    @Override
    public boolean overList(int x, int y) {
        var overlay = runtime.getIngredientListOverlay();
        if (!overlay.isListDisplayed()) return false;
        if (mouseOver != null) {
            try {
                return (Boolean) mouseOver.invoke(overlay, (double) x, (double) y);
            } catch (ReflectiveOperationException | RuntimeException e) {
                mouseOver = null;
            }
        }
        return overlay.getIngredientUnderMouse().isPresent();
    }

    @Override
    public boolean open(List<TemplateRecipeHandler> handlers, String vanilla, boolean probe) {
        List<RecipeType<?>> types = new ArrayList<>();
        if (vanilla != null) {
            switch (vanilla) {
                case "crafting" -> types.add(RecipeTypes.CRAFTING);
                case "smelting" -> types.add(RecipeTypes.SMELTING);
                case "fuel" -> types.add(RecipeTypes.FUELING);
                case "brewing" -> types.add(RecipeTypes.BREWING);
                default -> { }
            }
        }
        for (TemplateRecipeHandler handler : handlers) {
            RecipeType<?> type = categoryOf.apply(handler);
            if (type != null && !types.contains(type)) types.add(type);
        }
        if (types.isEmpty()) return false;
        if (!probe) runtime.getRecipesGui().showTypes(types);
        return true;
    }

    @Override
    public void refreshHidden() {
        var manager = runtime.getIngredientManager();
        if (!gone.isEmpty()) manager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, gone);
        gone = List.of();
        List<ItemStack> hidden = new ArrayList<>(NeiBridge.hiddenItems());
        hidden.replaceAll(ListedSubtypes::hidingAnyDamage);
        hidden.addAll(alwaysHidden);
        if (hidden.isEmpty()) return;
        List<ItemStack> before = new ArrayList<>(manager.getAllIngredients(VanillaTypes.ITEM_STACK));
        manager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hidden);
        var helper = manager.getIngredientHelper(VanillaTypes.ITEM_STACK);
        Set<Object> left = new HashSet<>();
        for (ItemStack s : manager.getAllIngredients(VanillaTypes.ITEM_STACK)) left.add(helper.getUid(s, UidContext.Ingredient));
        before.removeIf(s -> left.contains(helper.getUid(s, UidContext.Ingredient)));
        gone = before;
    }
}
