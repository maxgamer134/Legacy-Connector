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
import org.kylebeep.legacyconnector.util.Declared;

/** JEI in the place of NEI's overlay. */
final class JeiViewer implements NeiViewer {
    private final IJeiRuntime runtime;
    /** The category of a handler that has recipes, null for the others. */
    private final Function<TemplateRecipeHandler, RecipeType<?>> categoryOf;
    /** The categories of the handlers by their key names. */
    private final java.util.function.Supplier<java.util.Map<String, RecipeType<?>>> handled;
    /** Those that were taken out of NEI's lists. */
    private final Set<String> away = new HashSet<>();
    /** Hidden besides what NEI's plugins hide. */
    private final List<ItemStack> alwaysHidden;
    /** What the last hiding took out of JEI's list: put back before the next one. */
    private List<ItemStack> gone = List.of();
    private Method mouseOver;

    JeiViewer(IJeiRuntime runtime, Function<TemplateRecipeHandler, RecipeType<?>> categoryOf,
            java.util.function.Supplier<java.util.Map<String, RecipeType<?>>> handled, List<ItemStack> alwaysHidden) {
        this.runtime = runtime;
        this.categoryOf = categoryOf;
        this.handled = handled;
        this.alwaysHidden = alwaysHidden;
        try {
            // the API only tells of an ingredient under the mouse, NEI's panel counted the gaps between its slots too
            mouseOver = Declared.publicMethod(runtime.getIngredientListOverlay().getClass(), "isMouseOver", double.class, double.class);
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

    /** JEI answers for the mouse as it is now. */
    @Override
    public ItemStack listItem(int x, int y) {
        return overList(x, y) ? runtime.getIngredientListOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK) : null;
    }

    private static boolean noSwitch;

    /** JEI's own switch (Ctrl+O), which its API does not name; on where it is not found. */
    @Override
    public boolean listOn() {
        if (noSwitch) return true;
        try {
            Object state = Class.forName("mezz.jei.common.Internal").getMethod("getClientToggleState").invoke(null);
            return (Boolean) Class.forName("mezz.jei.common.config.IClientToggleState").getMethod("isOverlayEnabled").invoke(state);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            noSwitch = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/NEI").debug("JEI does not say whether its list is on: {}", e.toString());
            return true;
        }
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

    /** JEI cannot take a new category while it is up: a handler that comes later than JEI is shown after its next start. */
    @Override
    public void refreshHandlers() {
        Set<String> there = NeiBridge.handlerKeys();
        handled.get().forEach((key, type) -> {
            if (there.contains(key)) {
                if (away.remove(key)) runtime.getRecipeManager().unhideRecipeCategory(type);
            } else if (away.add(key)) {
                runtime.getRecipeManager().hideRecipeCategory(type);
            }
        });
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
