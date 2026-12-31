package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.neoforge.NeoForgeEmiStack;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.EmiStack;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.NeiViewer;

/** EMI in the place of NEI's overlay, in a pack without JEI. */
final class EmiViewer implements NeiViewer {
    /** The categories of the NEI handlers by their key names. */
    private final Map<String, EmiRecipeCategory> categories;

    EmiViewer(Map<String, EmiRecipeCategory> categories) {
        this.categories = categories;
    }

    /** {@link NeiBridge#lookupOpener}: the recipes or uses of an item or fluid stack. */
    static boolean show(boolean usage, Object ingredient) {
        EmiStack stack = stack(ingredient);
        if (stack.isEmpty()) return false;
        if (usage) EmiApi.displayUses(stack);
        else EmiApi.displayRecipes(stack);
        return true;
    }

    static EmiStack stack(Object ingredient) {
        return ingredient instanceof ItemStack s ? EmiStack.of(s) : ingredient instanceof FluidStack f ? NeoForgeEmiStack.of(f) : EmiStack.EMPTY;
    }

    @Override
    public String searchText() {
        return EmiApi.getSearchText();
    }

    @Override
    public void searchText(String text) {
        EmiApi.setSearchText(text == null ? "" : text);
    }

    @Override
    public boolean searchFocused() {
        return EmiApi.isSearchFocused();
    }

    /** EMI only tells of the stack at a position: the gaps between them do not count. */
    @Override
    public boolean overList(int x, int y) {
        return !EmiApi.getHoveredStack(x, y, false).isEmpty();
    }

    /** EMI opens one category at a time: the first that has recipes. */
    @Override
    public boolean open(List<TemplateRecipeHandler> handlers, String vanilla, boolean probe) {
        EmiRecipeCategory found = vanilla == null ? null : switch (vanilla) {
            case "crafting" -> VanillaEmiRecipeCategories.CRAFTING;
            case "smelting" -> VanillaEmiRecipeCategories.SMELTING;
            case "fuel" -> VanillaEmiRecipeCategories.FUEL;
            case "brewing" -> VanillaEmiRecipeCategories.BREWING;
            default -> null;
        };
        for (TemplateRecipeHandler handler : handlers) {
            if (found != null) break;
            EmiRecipeCategory c = categories.get(NeiBridge.keyName(handler));
            if (c != null && !EmiApi.getRecipeManager().getRecipes(c).isEmpty()) found = c;
        }
        if (found == null) return false;
        if (!probe) EmiApi.displayRecipeCategory(found);
        return true;
    }

    @Override
    public void refreshHidden() {
        EmiList.refresh();
    }
}
