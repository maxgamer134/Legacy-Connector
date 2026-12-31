package legacyconnector.v1_7_10.codechicken.nei.recipe;

import legacyconnector.v1_7_10.codechicken.nei.api.IGuiContainerOverlay;
import legacyconnector.v1_7_10.codechicken.nei.forge.IContainerClientSide;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;

/**
 * NEI's recipe screen. Under JEI there is none; handlers receive this type in {@code handleTooltip}, {@code handleItemTooltip},
 * {@code keyTyped} and {@code mouseClicked}, and 1.4.7 / 1.5.2 handlers read its {@code manager} (the drawing hub with the mouse) and the
 * screen's {@code width}, {@code xSize}, {@code height} and {@code ySize} to turn the mouse into the screen's frame. The layer's JEI
 * category hands them a stand-in that holds the recipe's own frame ({@link #getRecipePosition} is the recipe's origin).
 */
public abstract class GuiRecipe extends GuiContainer implements IContainerClientSide, IGuiContainerOverlay {
    protected GuiRecipe() {
        super(null);
    }

    /** NEI: the screen the recipe screen was opened from. */
    protected GuiRecipe(GuiContainer prevgui) {
        super(null);
        this.prevGui = prevgui;
        this.firstGui = prevgui instanceof IGuiContainerOverlay over ? over.getFirstScreen() : prevgui;
    }

    /** The recipe handlers of the open screen (there is no NEI recipe screen under JEI: the stand-in lists the one handler it is for). */
    public java.util.ArrayList<ICraftingHandler> currenthandlers = new java.util.ArrayList<>();
    /** 0 for crafting, 1 for usage recipes. */
    public int recipetype;
    public int page;
    public GuiContainer firstGui;
    public GuiContainer prevGui;

    @Override
    public GuiContainer getFirstScreen() {
        return firstGui;
    }

    public java.util.ArrayList<ICraftingHandler> getCurrentRecipeHandlers() {
        return currenthandlers;
    }

    public IRecipeHandler getHandler() {
        return currenthandlers.isEmpty() ? null : currenthandlers.get(0);
    }

    public void refreshPage() {
    }

    /** The top left corner of the given recipe slot of the screen (NEI stacked them 65 pixels apart below the title). */
    public java.awt.Point getRecipePosition(int recipe) {
        return new java.awt.Point(5, 16 + 65 * Math.max(0, recipe));
    }

    /** Whether the mouse is over the slot of the stack: NEI asked for the slot under the mouse, and the game counts a pixel around a slot to it. */
    public boolean isMouseOver(legacyconnector.v1_7_10.codechicken.nei.PositionedStack stack, int recipe) {
        if (stack == null) return false;
        java.awt.Point mouse = getRecipeMousePosition(recipe);
        int x = mouse.x - stack.relx, y = mouse.y - stack.rely;
        return x >= -1 && x < 17 && y >= -1 && y < 17;
    }

    /** The mouse from the origin of the given recipe. */
    public java.awt.Point getRecipeMousePosition(int recipe) {
        java.awt.Point mouse = legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw.getMousePosition(), origin = getRecipePosition(recipe);
        return new java.awt.Point(mouse.x - guiLeft - origin.x, mouse.y - guiTop - origin.y);
    }

    /** The recipes of the handler that are shown now. */
    public java.util.List<Integer> getRecipeIndices() {
        return java.util.List.of();
    }

    /** The screen it all started from, also one without slots. */
    public legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen getFirstScreenGeneral() {
        return firstGui;
    }
}
