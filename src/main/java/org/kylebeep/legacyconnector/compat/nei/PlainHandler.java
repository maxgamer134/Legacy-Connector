package org.kylebeep.legacyconnector.compat.nei;

import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.api.IOverlayHandler;
import legacyconnector.v1_7_10.codechicken.nei.api.IRecipeOverlayRenderer;
import legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ICraftingHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IUsageHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * A handler that implements NEI's interfaces itself instead of extending {@link TemplateRecipeHandler}. NEI only knew the interfaces: it asked the
 * registered handler, got another one that holds the recipes of the lookup, and called that for everything on the page. This does the same.
 */
final class PlainHandler extends TemplateRecipeHandler implements NeiBridge.Owned {
    /** The registered handlers, either may be null. */
    final ICraftingHandler crafting;
    final IUsageHandler usage;
    /** The handler the last lookup gave. */
    private IRecipeHandler found;
    private int updated = -1;

    PlainHandler(ICraftingHandler crafting, IUsageHandler usage) {
        this.crafting = crafting;
        this.usage = usage;
    }

    IRecipeHandler source() {
        return crafting != null ? crafting : usage;
    }

    /** The mod's handler of this page. */
    IRecipeHandler shown() {
        return found != null ? found : source();
    }

    @Override
    public Class<?> mcc$ownerClass() {
        return source().getClass();
    }

    @Override
    public String mcc$ownerPart() {
        return NeiHandlers.part(source());
    }

    @Override
    public TemplateRecipeHandler newInstance() {
        return new PlainHandler(crafting, usage);
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        found = crafting == null ? null : crafting.getRecipeHandler(outputId, results);
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        loadCraftingRecipes("item", result);
    }

    @Override
    public void loadUsageRecipes(String inputId, Object... ingredients) {
        found = usage == null ? null : usage.getUsageHandler(inputId, ingredients);
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        loadUsageRecipes("item", ingredient);
    }

    @Override
    public int numRecipes() {
        return found == null ? 0 : found.numRecipes();
    }

    @Override
    public String getRecipeName() {
        return shown().getRecipeName();
    }

    /** Only the template binds one. */
    @Override
    public String getGuiTexture() {
        return null;
    }

    @Override
    public String getOverlayIdentifier() {
        return shown().getOverlayIdentifier();
    }

    @Override
    public String getHandlerId() {
        return source().getHandlerId();
    }

    /** The viewers set the clock instead of ticking the page, so the handler gets the ticks that went by before it draws. */
    private void update() {
        int now = cycleticks;
        if (updated >= 0) for (int i = Math.min(now - updated, 20); i > 0; i--) shown().onUpdate();
        updated = now;
    }

    @Override
    public void drawBackground(int recipe) {
        update();
        shown().drawBackground(recipe);
    }

    @Override
    public void drawForeground(int recipe) {
        shown().drawForeground(recipe);
    }

    @Override
    public void drawBackground(GuiContainerManager manager, int recipe) {
        update();
        shown().drawBackground(manager, recipe);
    }

    @Override
    public void drawForeground(GuiContainerManager manager, int recipe) {
        shown().drawForeground(manager, recipe);
    }

    @Override
    public List<PositionedStack> getIngredientStacks(int recipe) {
        return shown().getIngredientStacks(recipe);
    }

    @Override
    public PositionedStack getResultStack(int recipe) {
        return shown().getResultStack(recipe);
    }

    @Override
    public List<PositionedStack> getOtherStacks(int recipe) {
        return shown().getOtherStacks(recipe);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        shown().onUpdate();
    }

    @Override
    public boolean hasOverlay(GuiContainer gui, Container container, int recipe) {
        return shown().hasOverlay(gui, container, recipe);
    }

    @Override
    public IRecipeOverlayRenderer getOverlayRenderer(GuiContainer gui, int recipe) {
        return shown().getOverlayRenderer(gui, recipe);
    }

    @Override
    public IOverlayHandler getOverlayHandler(GuiContainer gui, int recipe) {
        return shown().getOverlayHandler(gui, recipe);
    }

    @Override
    public int recipiesPerPage() {
        return shown().recipiesPerPage();
    }

    @Override
    public int getRecipeHeight(int recipe) {
        return shown().getRecipeHeight(recipe);
    }

    @Override
    public List<String> handleTooltip(GuiRecipe gui, List<String> tip, int recipe) {
        return shown().handleTooltip(gui, tip, recipe);
    }

    @Override
    public List<String> handleItemTooltip(GuiRecipe gui, ItemStack stack, List<String> tip, int recipe) {
        return shown().handleItemTooltip(gui, stack, tip, recipe);
    }

    @Override
    public boolean keyTyped(GuiRecipe gui, char c, int key, int recipe) {
        return shown().keyTyped(gui, c, key, recipe);
    }

    @Override
    public boolean mouseClicked(GuiRecipe gui, int button, int recipe) {
        return shown().mouseClicked(gui, button, recipe);
    }

    @Override
    public boolean mouseScrolled(GuiRecipe gui, int scroll, int recipe) {
        return shown().mouseScrolled(gui, scroll, recipe);
    }
}
