package org.kylebeep.legacyconnector.compat.nei;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw;
import legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;

/**
 * The stand-in for NEI's recipe screen that a handler gets in {@code handleTooltip(gui, tip, recipe)}, {@code keyTyped} and
 * {@code mouseClicked}: JEI draws the recipe, so this holds the
 * recipe's own frame. The screen is as wide and high as its GUI (no margin, so {@code (width - xSize) / 2} is 0 as the 1.4.7 / 1.5.2 handlers
 * compute their screen offset), the recipe's origin is NEI's (5, 16 + 65 per place on the page), and {@code manager.getMousePosition()} is the mouse in that frame:
 * the position JEI reports inside the recipe plus the origin. The static {@code GuiDraw.getMousePosition()} uses the same
 * frame while the handler runs.
 */
public final class RecipeScreen extends GuiRecipe {
    /** The screen of the recipe whose handler runs now: what {@code NEIClientUtils.getGuiContainer()} answers there. Only the client thread draws pages. */
    private static RecipeScreen current;

    private final int perPage;
    private final int recipe;

    /**
     * {@code recipe} is the recipe's index in its handler (-1: unknown, drawn at the page's first place). NEI drew the recipes of a page one below
     * the other, so recipe {@code k} of a page sat {@code k * 65} pixels lower: handlers that find what is under the mouse with fixed page
     * coordinates (Thermal Expansion's tanks: the second recipe's tank 65 pixels down) see the mouse where NEI had it.
     */
    public RecipeScreen(TemplateRecipeHandler handler, int recipe, int recipeX, int recipeY) {
        super();
        this.xSize = 176;
        this.ySize = 166;
        this.width = 176;
        this.height = 166;
        this.perPage = perPage(handler);
        this.recipe = recipe;
        Point origin = getRecipePosition(recipe);
        this.mcc$manager = GuiContainerManager.withMouse(this, new Point(recipeX + origin.x, recipeY + origin.y));
        // the mod's own handler: it may look for itself there
        if (!(handler instanceof PlainHandler plain)) this.currenthandlers.add(handler);
        else if (plain.shown() instanceof legacyconnector.v1_7_10.codechicken.nei.recipe.ICraftingHandler own) this.currenthandlers.add(own);
    }

    private static int perPage(TemplateRecipeHandler handler) {
        try {
            return Math.max(1, handler.recipiesPerPage());
        } catch (RuntimeException | LinkageError e) {
            return 1;
        }
    }

    @Override
    public Point getRecipePosition(int recipe) {
        return NeiBridge.recipeOrigin(recipe, perPage);
    }

    /** The mouse from the recipe's own origin. */
    @Override
    public Point getRecipeMousePosition(int recipe) {
        Point mouse = mcc$manager.getMousePosition(), origin = getRecipePosition(recipe);
        return new Point(mouse.x - origin.x, mouse.y - origin.y);
    }

    /** The viewer shows each recipe as a page of its own. */
    @Override
    public List<Integer> getRecipeIndices() {
        return recipe < 0 ? List.of() : List.of(recipe);
    }

    public static RecipeScreen current() {
        return current;
    }

    /** {@link #current} for code that asks the game for the open screen: another thread sees the real one. */
    public static RecipeScreen open() {
        RecipeScreen page = current;
        if (page == null) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null || mc.isSameThread() ? page : null;
    }

    /** Runs a handler's own code with this as NEI's open screen and its mouse. */
    public <T> T during(Supplier<T> code) {
        RecipeScreen before = current;
        current = this;
        try {
            return GuiDraw.mcc$withMousePosition(mcc$manager.getMousePosition(), code);
        } finally {
            current = before;
        }
    }

    public List<String> getTooltip(TemplateRecipeHandler handler, int recipe) {
        return during(() -> handler.handleTooltip(this, new ArrayList<>(), recipe));
    }

    /**
     * NEI's recipe screen passed the tooltip of the item under the mouse through the handler of each recipe shown; without an item, and with nothing
     * said by {@link #getTooltip}, it asked with a null stack and no lines.
     */
    public List<String> getItemTooltip(TemplateRecipeHandler handler, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, List<String> lines, int recipe) {
        List<String> out = during(() -> handler.handleItemTooltip(this, stack, new ArrayList<>(lines), recipe));
        return out == null ? List.of() : out;
    }

    /** Whether the handler has something to say there: most have NEI's own method, which hands the lines back. */
    static boolean tellsOfItems(TemplateRecipeHandler handler) {
        return TELLS.get(handler.getClass());
    }

    private static final ClassValue<Boolean> TELLS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("handleItemTooltip", GuiRecipe.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, List.class, int.class)
                        .getDeclaringClass() != TemplateRecipeHandler.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return true;
            }
        }
    };

    /** NEI's recipe screen passed a key to the handler of the recipe under the mouse ({@code keyTyped(gui, char, key, recipe)}). */
    public boolean keyTyped(TemplateRecipeHandler handler, char c, int key, int recipe) {
        return during(() -> handler.keyTyped(this, c, key, recipe));
    }

    /** NEI's recipe screen passed a click to the handler of the recipe under the mouse ({@code mouseClicked(gui, button, recipe)}). */
    public boolean mouseClicked(TemplateRecipeHandler handler, int button, int recipe) {
        return during(() -> handler.mouseClicked(this, button, recipe));
    }

    /** NEI's recipe screen passed the wheel to the handler of the recipe under the mouse ({@code mouseScrolled(gui, scroll, recipe)}, 1 up, -1 down). */
    public boolean mouseScrolled(TemplateRecipeHandler handler, int scroll, int recipe) {
        return during(() -> handler.mouseScrolled(this, scroll, recipe));
    }

    /** Draws the recipe as NEI's screen did. */
    public void draw(TemplateRecipeHandler handler, int recipe) {
        during(() -> {
            handler.drawBackground(recipe);
            handler.drawForeground(recipe);
            return null;
        });
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
    }
}
