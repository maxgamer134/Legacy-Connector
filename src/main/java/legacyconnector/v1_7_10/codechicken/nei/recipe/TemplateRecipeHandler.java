package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw;
import legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig;
import legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.api.IOverlayHandler;
import legacyconnector.v1_7_10.codechicken.nei.api.IRecipeOverlayRenderer;
import legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager;
import legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerInputHandler;
import legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerTooltipHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/**
 * NEI's base recipe handler, behaving as in NEI 1.0.5: subclasses fill {@link #arecipes} from
 * {@code loadCraftingRecipes}/{@code loadUsageRecipes}. Under Legacy Connector the recipes are shown in JEI, which calls
 * {@link #drawBackground}/{@link #drawForeground} inside the recipe area with NEI's origin (the handler's 166-wide area, where
 * its {@link PositionedStack}s are placed), so the machine picture, gauges and text a handler draws appear as in NEI.
 */
public abstract class TemplateRecipeHandler implements ICraftingHandler, IUsageHandler {
    /** From the clock's time, so that the first item of a cycle is another one each time. */
    public int cycleticks = Math.abs((int) System.currentTimeMillis());
    public ArrayList<CachedRecipe> arecipes = new ArrayList<>();
    public LinkedList<RecipeTransferRect> transferRects = new LinkedList<>();

    public TemplateRecipeHandler() {
        loadTransferRects();
        try {
            RecipeTransferRectHandler.registerRectsToGuis(getRecipeTransferRectGuis(), transferRects);
        } catch (RuntimeException | LinkageError e) {
            // a GUI class that does not load costs the handler its click areas, not its recipes (it cost NEI the handler)
            org.apache.logging.log4j.LogManager.getLogger("NotEnoughItems").debug("No transfer areas for {}: {}", getClass().getName(), e.toString());
        }
    }

    public void loadTransferRects() {
    }

    public void loadCraftingRecipes(String outputId, Object... results) {
        if ("item".equals(outputId) && results.length > 0 && results[0] instanceof ItemStack s) loadCraftingRecipes(s);
    }

    public void loadCraftingRecipes(ItemStack result) {
    }

    public void loadUsageRecipes(String inputId, Object... ingredients) {
        if ("item".equals(inputId) && ingredients.length > 0 && ingredients[0] instanceof ItemStack s) loadUsageRecipes(s);
    }

    public void loadUsageRecipes(ItemStack ingredient) {
    }

    public abstract String getGuiTexture();

    public String getOverlayIdentifier() {
        return null;
    }

    public void drawExtras(int recipe) {
    }

    /** NEI 1.4.7's form of {@link #drawExtras(int)} (handlers of that version override this one; the others get the 1.7.10 call). */
    public void drawExtras(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager manager, int recipe) {
        drawExtras(recipe);
    }

    /** NEI 1.4.7: {@link #drawProgressBar(int, int, int, int, int, int, int, int)} through the manager. */
    public void drawProgressBar(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager manager, int x, int y, int tx, int ty, int w, int h, int ticks, int direction) {
        drawProgressBar(x, y, tx, ty, w, h, ticks, direction);
    }

    /** NEI 1.4.7: {@link #drawProgressBar(int, int, int, int, int, int, float, int)} through the manager. */
    public void drawProgressBar(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager manager, int x, int y, int tx, int ty, int w, int h, float completion, int direction) {
        drawProgressBar(x, y, tx, ty, w, h, completion, direction);
    }

    /** NEI: a bar filling over {@code ticks} ticks, restarting (driven by {@link #cycleticks}). */
    public void drawProgressBar(int x, int y, int tx, int ty, int w, int h, int ticks, int direction) {
        drawProgressBar(x, y, tx, ty, w, h, ticks <= 0 ? 0.0F : (cycleticks % ticks) / (float) ticks, direction);
    }

    /**
     * NEI: draws the part {@code completion} of the texture region (tx, ty, w, h) at (x, y), growing right (0), down (1), left (2)
     * or up (3); directions 4-7 are the same directions emptying instead of filling.
     */
    public void drawProgressBar(int x, int y, int tx, int ty, int w, int h, float completion, int direction) {
        if (direction > 3) {
            completion = 1.0F - completion;
            direction %= 4;
        }
        int var = (int) (completion * (direction % 2 == 0 ? w : h));
        switch (direction) {
            case 0 -> mcc$drawTexturedModalRect(x, y, tx, ty, var, h);
            case 1 -> mcc$drawTexturedModalRect(x, y, tx, ty, w, var);
            case 2 -> mcc$drawTexturedModalRect(x + w - var, y, tx + w - var, ty, var, h);
            case 3 -> mcc$drawTexturedModalRect(x, y + h - var, tx, ty + h - var, w, var);
            default -> {
            }
        }
    }

    /**
     * NEI's {@code GuiDraw.changeTexture(String)}: {@code new ResourceLocation(path)} bound through the texture manager. A path with a leading
     * slash is a 1.4.7 / 1.5.2 one ({@code /mods/thermalexpansion/gfx/gui_smelter.png}, {@code /gui/furnace.png}) and is resolved as that
     * version's {@code RenderEngine.bindTexture(String)} resolves it.
     */
    public static void mcc$changeTexture(String texture) {
        if (texture == null || texture.isEmpty()) return;
        var tm = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
        if (texture.charAt(0) == '/') {
            var location = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(texture);
            if (location != null) tm.bindTexture(location);
            return;
        }
        tm.bindTexture(MCC$TEXTURES.computeIfAbsent(texture, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation::new));
    }

    private static final java.util.Map<String, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation> MCC$TEXTURES =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final legacyconnector.v1_7_10.net.minecraft.client.gui.Gui MCC$GUI = new legacyconnector.v1_7_10.net.minecraft.client.gui.Gui();

    /** NEI's {@code GuiDraw.drawTexturedModalRect}: a region of the bound 256x256 texture. */
    public static void mcc$drawTexturedModalRect(int x, int y, int u, int v, int w, int h) {
        if (w <= 0 || h <= 0) return;
        MCC$GUI.drawTexturedModalRect(x, y, u, v, w, h);
    }

    public List<Class<? extends GuiContainer>> getRecipeTransferRectGuis() {
        Class<? extends GuiContainer> gui = getGuiClass();
        List<Class<? extends GuiContainer>> out = new ArrayList<>();
        if (gui != null) out.add(gui);
        return out;
    }

    public Class<? extends GuiContainer> getGuiClass() {
        return null;
    }

    public TemplateRecipeHandler newInstance() {
        try {
            var ctor = getClass().getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot create " + getClass().getName(), e);
        }
    }

    @Override
    public ICraftingHandler getRecipeHandler(String outputId, Object... results) {
        TemplateRecipeHandler h = newInstance();
        h.loadCraftingRecipes(outputId, results);
        return h;
    }

    @Override
    public IUsageHandler getUsageHandler(String inputId, Object... ingredients) {
        TemplateRecipeHandler h = newInstance();
        h.loadUsageRecipes(inputId, ingredients);
        return h;
    }

    @Override
    public int numRecipes() {
        return arecipes.size();
    }

    @Override
    public void drawBackground(int recipe) {
        drawBackground(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.INSTANCE, recipe);
    }

    @Override
    public void drawForeground(int recipe) {
        drawForeground(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.INSTANCE, recipe);
    }

    /** NEI: the region (5, 11, 166x65) of the handler's GUI texture at the origin (1.4.7 / 1.5.2 handlers override this shape). */
    @Override
    public void drawBackground(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager manager, int recipe) {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        String texture = getGuiTexture();
        if (texture == null) return;
        mcc$changeTexture(texture);
        mcc$drawTexturedModalRect(0, 0, 5, 11, 166, 65);
    }

    /** NEI: the GUI texture bound again (progress bars are cut from it), then {@link #drawExtras}. */
    @Override
    public void drawForeground(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager manager, int recipe) {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(2896); // GL_LIGHTING
        mcc$changeTexture(getGuiTexture());
        drawExtras(manager, recipe);
    }

    @Override
    public List<PositionedStack> getIngredientStacks(int recipe) {
        return arecipes.get(recipe).getIngredients();
    }

    @Override
    public PositionedStack getResultStack(int recipe) {
        return arecipes.get(recipe).getResult();
    }

    @Override
    public List<PositionedStack> getOtherStacks(int recipe) {
        return arecipes.get(recipe).getOtherStacks();
    }

    @Override
    public void onUpdate() {
        cycleticks++;
    }

    @Override
    public boolean hasOverlay(GuiContainer gui, Container container, int recipe) {
        return RecipeInfo.hasDefaultOverlay(gui, getOverlayIdentifier()) || RecipeInfo.hasOverlayHandler(gui, getOverlayIdentifier());
    }

    @Override
    public IRecipeOverlayRenderer getOverlayRenderer(GuiContainer gui, int recipe) {
        var positioner = RecipeInfo.getStackPositioner(gui, getOverlayIdentifier());
        return positioner == null ? null : new legacyconnector.v1_7_10.codechicken.nei.api.DefaultOverlayRenderer(getIngredientStacks(recipe), positioner);
    }

    @Override
    public IOverlayHandler getOverlayHandler(GuiContainer gui, int recipe) {
        return RecipeInfo.getOverlayHandler(gui, getOverlayIdentifier());
    }

    @Override
    public int recipiesPerPage() {
        return 2;
    }

    @Override
    public List<String> handleTooltip(GuiRecipe gui, List<String> tip, int recipe) {
        return tip;
    }

    @Override
    public List<String> handleItemTooltip(GuiRecipe gui, ItemStack stack, List<String> tip, int recipe) {
        return tip;
    }

    @Override
    public boolean keyTyped(GuiRecipe gui, char c, int key, int recipe) {
        if (key == NEIClientConfig.getKeyBinding("gui.recipe")) return transferRect(gui, recipe, false);
        return key == NEIClientConfig.getKeyBinding("gui.usage") && transferRect(gui, recipe, true);
    }

    @Override
    public boolean mouseScrolled(GuiRecipe gui, int scroll, int recipe) {
        return false;
    }

    @Override
    public boolean mouseClicked(GuiRecipe gui, int button, int recipe) {
        return (button == 0 || button == 1) && transferRect(gui, recipe, button == 1);
    }

    /** Opens what the transfer area of the recipe under the mouse names. */
    private boolean transferRect(GuiRecipe gui, int recipe, boolean usage) {
        Point origin = gui.getRecipePosition(recipe);
        return transferRect(gui, transferRects, origin.x, origin.y, usage);
    }

    private static boolean transferRect(GuiContainer gui, Collection<RecipeTransferRect> rects, int offsetx, int offsety, boolean usage) {
        return mcc$open(rects, mcc$mouseIn(gui, offsetx, offsety), usage);
    }

    /** Opens the first area at the point (in the recipe area's frame) that leads to something. */
    static boolean mcc$open(Collection<RecipeTransferRect> rects, Point mouse, boolean usage) {
        for (RecipeTransferRect r : rects) {
            if (r.rect.contains(mouse) && (usage ? GuiUsageRecipe.openRecipeGui(r.outputId, r.results) : GuiCraftingRecipe.openRecipeGui(r.outputId, r.results))) return true;
        }
        return false;
    }

    private static Point mcc$mouseIn(GuiContainer gui, int offsetx, int offsety) {
        Point mouse = GuiDraw.getMousePosition();
        return new Point(mouse.x - gui.mcc$guiLeft() - offsetx, mouse.y - gui.mcc$guiTop() - offsety);
    }

    /**
     * The transfer areas of the machine GUIs themselves: every handler puts its rectangles on the GUIs it names, where a left click or the recipe
     * key opens the recipes and a right click or the usage key the uses. The hosting screen asks for the GUI that is open.
     */
    public static class RecipeTransferRectHandler implements IContainerInputHandler, IContainerTooltipHandler {
        // handlers are also made off the client thread (a viewer that indexes in the background)
        private static final Map<Class<? extends GuiContainer>, Set<RecipeTransferRect>> guiMap = new ConcurrentHashMap<>();

        public static void registerRectsToGuis(List<Class<? extends GuiContainer>> classes, List<RecipeTransferRect> rects) {
            if (classes == null) return;
            for (Class<? extends GuiContainer> gui : classes) guiMap.computeIfAbsent(gui, c -> ConcurrentHashMap.newKeySet()).addAll(rects);
        }

        static Set<RecipeTransferRect> mcc$areas(Class<? extends GuiContainer> gui) {
            return guiMap.getOrDefault(gui, Set.of());
        }

        public boolean canHandle(GuiContainer gui) {
            return guiMap.containsKey(gui.getClass());
        }

        private boolean transferRect(GuiContainer gui, boolean usage) {
            int[] offset = RecipeInfo.getGuiOffset(gui);
            return TemplateRecipeHandler.transferRect(gui, guiMap.get(gui.getClass()), offset[0], offset[1], usage);
        }

        @Override
        public boolean lastKeyTyped(GuiContainer gui, char keyChar, int keyCode) {
            if (!canHandle(gui)) return false;
            if (keyCode == NEIClientConfig.getKeyBinding("gui.recipe")) return transferRect(gui, false);
            return keyCode == NEIClientConfig.getKeyBinding("gui.usage") && transferRect(gui, true);
        }

        @Override
        public boolean mouseClicked(GuiContainer gui, int mousex, int mousey, int button) {
            return canHandle(gui) && (button == 0 || button == 1) && transferRect(gui, button == 1);
        }

        @Override
        public List<String> handleTooltip(GuiContainer gui, int mousex, int mousey, List<String> currenttip) {
            if (!canHandle(gui) || !currenttip.isEmpty() || !GuiContainerManager.shouldShowTooltip(gui)) return currenttip;
            int[] offset = RecipeInfo.getGuiOffset(gui);
            Point mouse = mcc$mouseIn(gui, offset[0], offset[1]);
            for (RecipeTransferRect r : guiMap.get(gui.getClass())) {
                if (r.rect.contains(mouse)) {
                    currenttip.add(mcc$tooltip());
                    break;
                }
            }
            return currenttip;
        }

        /** NEI's "Recipes" came from its own language file, which is not there: the viewer's word for it. */
        private static String mcc$tooltip() {
            for (String key : new String[] {"nei.recipe.tooltip", "jei.tooltip.show.recipes"}) {
                String text = legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal(key);
                if (!text.equals(key)) return text;
            }
            return "Recipes";
        }

        @Override
        public void onKeyTyped(GuiContainer gui, char keyChar, int keyID) {
        }

        @Override
        public void onMouseClicked(GuiContainer gui, int mousex, int mousey, int button) {
        }

        @Override
        public void onMouseUp(GuiContainer gui, int mousex, int mousey, int button) {
        }

        @Override
        public boolean keyTyped(GuiContainer gui, char keyChar, int keyID) {
            return false;
        }

        @Override
        public boolean mouseScrolled(GuiContainer gui, int mousex, int mousey, int scrolled) {
            return false;
        }

        @Override
        public void onMouseScrolled(GuiContainer gui, int mousex, int mousey, int scrolled) {
        }

        @Override
        public void onMouseDragged(GuiContainer gui, int mousex, int mousey, int button, long heldTime) {
        }
    }

    /** One recipe of the handler: result, ingredients and other stacks (fuel, catalysts) with their positions. */
    public abstract class CachedRecipe {
        final long offset = System.currentTimeMillis();

        public CachedRecipe() {
        }

        public abstract PositionedStack getResult();

        public List<PositionedStack> getIngredients() {
            List<PositionedStack> out = new ArrayList<>();
            PositionedStack s = getIngredient();
            if (s != null) out.add(s);
            return out;
        }

        public PositionedStack getIngredient() {
            return null;
        }

        public List<PositionedStack> getOtherStacks() {
            List<PositionedStack> out = new ArrayList<>();
            PositionedStack s = getOtherStack();
            if (s != null) out.add(s);
            return out;
        }

        public PositionedStack getOtherStack() {
            return null;
        }

        public List<PositionedStack> getCycledIngredients(int cycle, List<PositionedStack> ingredients) {
            for (int i = 0; i < ingredients.size(); i++) randomRenderPermutation(ingredients.get(i), cycle + i);
            return ingredients;
        }

        public void randomRenderPermutation(PositionedStack stack, long cycle) {
            Random rand = new Random(cycle + offset);
            stack.setPermutationToRender(Math.abs(rand.nextInt()) % Math.max(1, stack.items.length));
        }

        /**
         * Shows the looked-up stack, with its own damage and tag, where the recipe takes it. NEI also cut {@code items} down to that stack; here the slot
         * keeps its alternatives: the recipe viewer picks the one looked up itself, and a recipe with a shortened slot would no longer be known as the
         * one its category already lists and appear a second time.
         */
        public void setIngredientPermutation(Collection<PositionedStack> ingredients, ItemStack ingredient) {
            for (PositionedStack stack : ingredients) {
                for (int i = 0; i < stack.items.length; i++) {
                    if (NEIServerUtils.areStacksSameTypeCrafting(ingredient, stack.items[i])) {
                        stack.item = stack.items[i].copy();
                        stack.item.setItemDamage(ingredient.getItemDamage());
                        if (ingredient.hasTagCompound()) stack.item.setTagCompound((NBTTagCompound) ingredient.getTagCompound().copy());
                        break;
                    }
                }
            }
        }

        public boolean contains(Collection<PositionedStack> ingredients, ItemStack ingredient) {
            for (PositionedStack stack : ingredients) if (stack.contains(ingredient)) return true;
            return false;
        }

        public boolean containsWithNBT(Collection<PositionedStack> ingredients, ItemStack ingredient) {
            for (PositionedStack stack : ingredients) if (stack.containsWithNBT(ingredient)) return true;
            return false;
        }

        /** NEI 1.6: whether any ingredient slot accepts the item with this legacy id. */
        public boolean contains(Collection<PositionedStack> ingredients, int ingredientId) {
            return contains(ingredients, Item.getItemById(ingredientId));
        }

        public boolean contains(Collection<PositionedStack> ingredients, Item ingredient) {
            for (PositionedStack stack : ingredients) if (stack.contains(ingredient)) return true;
            return false;
        }
    }

    /** Clickable area in a machine GUI that opens this handler's recipes. */
    public static class RecipeTransferRect {
        Rectangle rect;
        String outputId;
        Object[] results;

        public RecipeTransferRect(Rectangle rect, String outputId, Object... results) {
            this.rect = rect;
            this.outputId = outputId;
            this.results = results;
        }

        public String mcc$outputId() {
            return outputId;
        }

        public Object[] mcc$results() {
            return results;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof RecipeTransferRect r && rect.equals(r.rect);
        }

        @Override
        public int hashCode() {
            return rect.hashCode();
        }
    }
}
