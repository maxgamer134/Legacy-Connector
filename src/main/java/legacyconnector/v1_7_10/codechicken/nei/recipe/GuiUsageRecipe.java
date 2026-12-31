package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.ArrayList;

/** NEI's usage lookup screen: shows the ingredient's uses in the recipe viewer (see {@link GuiCraftingRecipe}). */
public class GuiUsageRecipe {
    public static ArrayList<IUsageHandler> usagehandlers = new ArrayList<>();
    public static ArrayList<IUsageHandler> serialUsageHandlers = new ArrayList<>();

    public static boolean openRecipeGui(String inputId, Object... ingredients) {
        return org.kylebeep.legacyconnector.compat.nei.NeiBridge.openLookup(true, inputId, ingredients);
    }

    /** Adds the handler, unless there is one of its kind. */
    public static void registerUsageHandler(IUsageHandler handler) {
        org.kylebeep.legacyconnector.compat.nei.NeiBridge.registerUsageHandler(handler);
    }
}
