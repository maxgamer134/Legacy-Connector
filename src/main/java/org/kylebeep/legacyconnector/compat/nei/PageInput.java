package org.kylebeep.legacyconnector.compat.nei;

import java.util.function.BiConsumer;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keys and clicks on a recipe page of the recipe viewer (JEI, EMI), given to the NEI handler that drew the page. */
public final class PageInput {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");

    private PageInput() {}

    /**
     * The handler answers with its own lookups; the fluid of a tank it drew without one is looked up here.
     *
     * @param x           position in the handler's own frame ({@link NeiBridge#pageShift} added to y)
     * @param mouseButton the button of a click, -1 for a key
     * @param simulate    only asks whether the input would be taken; nothing opens
     * @param lookup      opens the recipes (false) or uses (true) of a fluid
     */
    public static boolean handle(NeiBridge.Recipe recipe, int x, int y, int mouseButton, boolean showRecipe, boolean showUses, boolean simulate, String keyName,
                                 BiConsumer<Boolean, FluidStack> lookup) {
        TemplateRecipeHandler handler = recipe.handler();
        boolean mouse = mouseButton >= 0;
        if (handler == null || !mouse && !showRecipe && !showUses) return false;
        try {
            TemplateRecipeHandler target = pageHandler(recipe, handler);
            replayPage(recipe, target);
            RecipeScreen gui = new RecipeScreen(target, recipe.index(), x, y);
            int code = NEIClientConfig.getKeyBinding(showRecipe ? "gui.recipe" : "gui.usage");
            Supplier<Boolean> send = mouse
                    ? () -> gui.mouseClicked(target, mouseButton, recipe.index())
                    : () -> gui.keyTyped(target, showRecipe ? 'r' : 'u', code, recipe.index());
            boolean taken = mouse ? PressedOnce.send(handler, mouseButton, simulate, send) : simulate ? NeiBridge.probing(send) : send.get();
            if (!simulate) logInput(recipe, x, y, keyName, taken);
            if (taken) return true;
            // the handler drew the tank without a lookup of its own for it (Thermal's tabs answered nothing): the fluid it drew there is looked up
            var fluid = NeiBridge.fluidAt(recipe, x, y);
            if (fluid == null) return false;
            if (!simulate) lookup.accept(mouse ? mouseButton == 1 : showUses, fluid);
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (INPUT_FAILED.add(handler.getClass())) LOG.warn("NEI handler {} failed on a key or click: {}", handler.getClass().getName(), e.toString());
            return false;
        }
    }

    /** The wheel over a page, for a list of the handler's own that scrolls. Position as in {@link #handle}; {@code scroll}: 1 up, -1 down. */
    public static boolean scroll(NeiBridge.Recipe recipe, int x, int y, int scroll) {
        TemplateRecipeHandler handler = recipe.handler();
        if (handler == null || scroll == 0) return false;
        try {
            TemplateRecipeHandler target = pageHandler(recipe, handler);
            return new RecipeScreen(target, recipe.index(), x, y).mouseScrolled(target, scroll, recipe.index());
        } catch (RuntimeException | LinkageError e) {
            if (INPUT_FAILED.add(handler.getClass())) LOG.warn("NEI handler {} failed on the mouse wheel: {}", handler.getClass().getName(), e.toString());
            return false;
        }
    }

    private static final java.util.Set<String> INPUT_SEEN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** What became of a key or click on a recipe a handler drew, said once per handler, key and answer: "clicking the tank does nothing" is told apart by it. */
    private static void logInput(NeiBridge.Recipe recipe, int x, int y, String key, boolean taken) {
        var fluid = NeiBridge.fluidAt(recipe, x, y);
        if (!INPUT_SEEN.add(recipe.handler().getClass().getName() + key + taken + (fluid != null))) return;
        if (fluid == null) {
            LOG.info("{} at {},{} of recipe {} of {}: {}; fluids drawn: {}", key, x, y, recipe.index(), recipe.handler().getClass().getName(),
                    taken ? "taken by the handler" : "no fluid there", NeiBridge.drawnFluids(recipe));
            return;
        }
        LOG.info("{} on the {} drawn at {},{} of recipe {} of {}: {}", key, net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getFluid()), x, y,
                recipe.index(), recipe.handler().getClass().getName(), taken ? "looked up by the handler" : "looked up by the layer");
    }

    /** Per loaded handler, the stand-in handler of each NEI page (see {@link #pageHandler}). */
    private static final java.util.Map<TemplateRecipeHandler, java.util.Map<Integer, TemplateRecipeHandler>> PAGE_HANDLERS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * NEI made a new handler for every lookup, and handlers keep per-frame draw state for the page they show (Thermal Expansion notes which
     * recipe sits in each of its two page places, in an array its constructor fills, and finds the tank under the mouse by it). JEI draws
     * every recipe of a lookup with one handler, so that state ends up mixed across pages. Keys and clicks therefore go to a copy per NEI
     * page: made through the handler's own no-arg constructor as NEI did, sharing every field of the loaded handler (its recipes, its lookup)
     * except arrays, which keep the constructor's fresh values. A handler without such a constructor is used as it is.
     */
    private static TemplateRecipeHandler pageHandler(NeiBridge.Recipe recipe, TemplateRecipeHandler h) {
        int perPage;
        try {
            perPage = Math.max(1, h.recipiesPerPage());
        } catch (RuntimeException | LinkageError e) {
            return h;
        }
        int page = Math.max(0, recipe.index()) / perPage;
        return PAGE_HANDLERS.computeIfAbsent(h, k -> new java.util.concurrent.ConcurrentHashMap<>()).computeIfAbsent(page, p -> copyForPage(h));
    }

    private static TemplateRecipeHandler copyForPage(TemplateRecipeHandler h) {
        try {
            var ctor = h.getClass().getDeclaredConstructor();
            ctor.setAccessible(true);
            TemplateRecipeHandler copy = (TemplateRecipeHandler) ctor.newInstance();
            for (Class<?> c = h.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (var f : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType().isArray() && f.getType().getComponentType().isPrimitive()) continue;
                    f.setAccessible(true);
                    f.set(copy, f.get(h));
                }
            }
            return copy;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("NEI handler {} has no fresh copy for its pages: {}", h.getClass().getName(), e.toString());
            return h;
        }
    }

    /**
     * NEI drew the page of the recipe under the mouse each frame, in order, before a key or click reached its handler. The page is drawn
     * again so into a buffer that is never shown, which leaves the page handler's draw state as NEI had it.
     */
    private static void replayPage(NeiBridge.Recipe recipe, TemplateRecipeHandler h) {
        int index = recipe.index();
        if (index < 0) return;
        int perPage, count;
        try {
            perPage = Math.max(1, h.recipiesPerPage());
            count = h.numRecipes();
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        int first = index - index % perPage;
        try (var buffer = new com.mojang.blaze3d.vertex.ByteBufferBuilder(1536)) {
            GuiGraphics graphics = new GuiGraphics(net.minecraft.client.Minecraft.getInstance(),
                    net.minecraft.client.renderer.MultiBufferSource.immediate(buffer));
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginGui(graphics);
            try {
                for (int i = first; i < Math.min(first + perPage, count); i++) {
                    h.drawBackground(i);
                    h.drawForeground(i);
                }
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.failed();
                if (INPUT_FAILED.add(h.getClass())) LOG.warn("NEI handler {} failed to draw a recipe page: {}", h.getClass().getName(), e.toString());
            } finally {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
            }
        }
    }

    private static final java.util.Set<Class<?>> INPUT_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
}
