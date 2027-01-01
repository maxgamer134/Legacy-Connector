package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.ArrayList;

/**
 * NEI's crafting recipe lookup screen; the static methods are what mods use, no such screen is ever open. Under JEI the lookup is JEI's: opening one for an item or fluid shows that ingredient's recipes in the
 * recipe viewer (false when no viewer is up or nothing could be shown).
 */
public class GuiCraftingRecipe extends GuiRecipe {
    /** The registered handlers. Mods read and change the list: the recipe viewer shows the handlers that are in it. */
    public static ArrayList<ICraftingHandler> craftinghandlers = new ArrayList<>();
    public static ArrayList<ICraftingHandler> serialCraftingHandlers = new ArrayList<>();

    /** The handlers of the page (NEI's screen had this field beside the one of its base class). */
    public ArrayList<ICraftingHandler> currenthandlers = new ArrayList<>();

    @Override
    public ArrayList<ICraftingHandler> getCurrentRecipeHandlers() {
        return currenthandlers;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
    }

    public static boolean openRecipeGui(String outputId, Object... results) {
        return org.kylebeep.legacyconnector.compat.nei.NeiBridge.openLookup(false, outputId, results);
    }

    /** Adds the handler, unless there is one of its kind. */
    public static void registerRecipeHandler(ICraftingHandler handler) {
        org.kylebeep.legacyconnector.compat.nei.NeiBridge.registerCraftingHandler(handler);
    }
}
