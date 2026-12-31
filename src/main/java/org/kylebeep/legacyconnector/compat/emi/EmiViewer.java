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

    /** The handlers EMI was given, also those it shows no category for. */
    private final java.util.Set<String> handlers;

    EmiViewer(Map<String, EmiRecipeCategory> categories, java.util.Set<String> handlers) {
        this.categories = categories;
        this.handlers = handlers;
    }

    /** EMI has no switch for a category: it collects its recipes again, which happens beside the game. */
    @Override
    public void refreshHandlers() {
        if (handlers.equals(NeiBridge.handlerKeys())) return;
        try {
            Class.forName("dev.emi.emi.runtime.EmiReloadManager").getMethod("reload").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/NEI").warn("EMI could not follow a change of NEI's handlers: {}", e.toString());
        }
        handlers.clear();
        handlers.addAll(NeiBridge.handlerKeys());
    }

    /** {@link NeiBridge#lookupOpener}: the recipes or uses of an item or fluid stack; false when there are none. */
    static boolean show(boolean usage, Object ingredient) {
        EmiStack stack = stack(ingredient);
        if (stack.isEmpty() || !answered(usage, stack)) return false;
        if (NeiBridge.asking()) return true;
        if (usage) EmiApi.displayUses(stack);
        else EmiApi.displayRecipes(stack);
        return true;
    }

    /** What EMI looks through for the same lookup: what the stack is in, for uses also what it is the machine of. */
    private static boolean answered(boolean usage, EmiStack stack) {
        var recipes = EmiApi.getRecipeManager();
        if (!usage) return !recipes.getRecipesByOutput(stack).isEmpty();
        if (!recipes.getRecipesByInput(stack).isEmpty()) return true;
        for (EmiRecipeCategory c : recipes.getCategories()) {
            for (var station : recipes.getWorkstations(c)) if (station.getEmiStacks().contains(stack) && !recipes.getRecipes(c).isEmpty()) return true;
        }
        return false;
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

    @Override
    public ItemStack listItem(int x, int y) {
        var over = EmiApi.getHoveredStack(x, y, false);
        List<EmiStack> stacks = over.isEmpty() ? List.of() : over.getStack().getEmiStacks();
        return stacks.isEmpty() ? null : stacks.get(0).getItemStack();
    }

    @Override
    public boolean listOn() {
        return EmiInside.config("enabled", true);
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
