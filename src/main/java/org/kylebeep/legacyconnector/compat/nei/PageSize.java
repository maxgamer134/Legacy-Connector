package org.kylebeep.legacyconnector.compat.nei;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.client.hud.HudLayout;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * How large a recipe of an NEI handler is. NEI gave each recipe 166 pixels of its page and let the handler draw past them (ChromatiCraft's casting
 * table is 214 wide, with the result in the part outside). JEI and EMI put their own lists right beside a recipe, so there it needs its real size:
 * its slots, and what the handler draws. The drawing is measured by running it once, far below the screen.
 */
public final class PageSize {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");
    /** What NEI gave a recipe. */
    public static final int WIDTH = 166;
    /** The size of a GUI texture: what goes further (a shade over the whole screen) says nothing about the page. */
    static final int MOST = 256;
    /** How far below the screen the measured drawing goes. */
    private static final int FAR = 100_000;
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();

    public record Size(int width, int height) {
        Size with(Size other) {
            return new Size(Math.max(width, other.width), Math.max(height, other.height));
        }

        Size with(Inset inset) {
            return new Size(width + inset.left, height + inset.top);
        }
    }

    /** What a handler draws left of its recipe and above it, beyond the margin: the recipe stands that much further right and down. */
    record Inset(int left, int top) {}

    private static final Inset NONE = new Inset(0, 0);
    /** Around a recipe the viewers leave this much free (NEI's own recipe began 5 pixels from the border of its page). */
    private static final int MARGIN = 4;
    private static final Map<String, Inset> INSETS = new ConcurrentHashMap<>();
    private static final Map<String, NeiBridge.Recipe> FIRST = new ConcurrentHashMap<>();
    /** The handlers whose background breaks out of NEI's window ({@link TornArt}): their page keeps the window's width, and the rest goes over it. */
    private static final Set<String> TORN = ConcurrentHashMap.newKeySet();

    /** By handler and the places of the slots: recipes laid out alike have the same background. Client thread only. */
    private static final Map<String, Map<List<Integer>, Size>> KNOWN = new HashMap<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            FIRST.clear();
            INSETS.clear();
            TORN.clear();
            KNOWN.clear();
        });
    }

    private PageSize() {}

    /** The recipes a handler has in a viewer. The first of them says for all how far the handler draws to the left and up. */
    public static void listed(TemplateRecipeHandler handler, List<NeiBridge.Recipe> recipes) {
        String key = NeiBridge.keyName(handler);
        if (recipes.isEmpty()) FIRST.remove(key);
        else FIRST.put(key, recipes.get(0));
        INSETS.remove(key);
        TORN.remove(key);
    }

    /** Added to a position in the viewer's page this gives the one in the handler's own frame; taken off a slot's place, where the viewer shows it. */
    public static int x(NeiBridge.Recipe recipe) {
        return -inset(recipe).left;
    }

    /** As {@link #x}, with the handler's own step per place on NEI's page. */
    public static int y(NeiBridge.Recipe recipe) {
        return NeiBridge.pageShift(recipe) - inset(recipe).top;
    }

    /** How much further down the rows of a page stand. */
    public static int top(NeiBridge.Recipe recipe) {
        return inset(recipe).top;
    }

    /** Known once a page is laid out on the client thread, which is before the viewer draws one. */
    private static Inset inset(NeiBridge.Recipe recipe) {
        if (recipe.handler() == null) return NONE;
        String key = NeiBridge.keyName(recipe.handler());
        Inset known = INSETS.get(key);
        if (known != null) return known;
        if (!RenderSystem.isOnRenderThread()) return NONE;
        NeiBridge.Recipe first = FIRST.getOrDefault(key, recipe);
        List<TornArt.Quad> background = new ArrayList<>();
        int[][] drawn = drawn(first, background);
        boolean torn = TornArt.torn(background, PageSize::art);
        if (torn) TORN.add(key);
        known = torn ? NONE : before(drawn, perPage(first.handler()), NeiBridge.pageShift(first));
        INSETS.put(key, known);
        return known;
    }

    /** Whether the page's background is drawn to go over the edge of the window. */
    public static boolean torn(NeiBridge.Recipe recipe) {
        inset(recipe);
        return recipe.handler() != null && TORN.contains(NeiBridge.keyName(recipe.handler()));
    }

    /** Where a page as in {@link #torn} starts in a viewer, so that the viewer's window ends where NEI's did beside it. {@code edge}: the window's right side. */
    public static int atEdge(int edge, PageFit fit) {
        return edge - fit.size(TornArt.RIGHT);
    }

    /** Of a page as in {@link #torn}: the window NEI had around it, as high as its rows. */
    static Size window(NeiBridge.Recipe page) {
        int bottom = 0;
        for (NeiBridge.Recipe recipe : members(page)) {
            int shift = NeiBridge.pageShift(recipe);
            for (var list : List.of(recipe.inputs(), recipe.outputs(), recipe.others())) {
                for (NeiBridge.Slot slot : list) if (slot.y() - shift + 18 <= MOST) bottom = Math.max(bottom, slot.y() - shift + 18);
            }
        }
        return new Size(WIDTH, bottom);
    }

    /** What the page has past a frame of this size, shown so. Client thread. */
    public static PageSpill spill(NeiBridge.Recipe recipe, int width, int height, PageFit fit) {
        if (!torn(recipe)) return PageSpill.NONE;
        int[][] drawn = drawn(recipe);
        int x = x(recipe), y = y(recipe);
        for (int[] b : drawn) {
            if (b == null) continue;
            b[0] -= x;
            b[2] -= x;
            b[1] -= y;
            b[3] -= y;
        }
        return PageSpill.of(drawn, width, height, fit);
    }

    private static TornArt.Art art(net.minecraft.resources.ResourceLocation texture) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty()) return null;
        java.awt.image.BufferedImage image;
        try (var in = resource.get().open()) {
            image = javax.imageio.ImageIO.read(in);
        } catch (java.io.IOException e) {
            return null;
        }
        if (image == null) return null;
        return new TornArt.Art() {
            @Override
            public int width() {
                return image.getWidth();
            }

            @Override
            public int height() {
                return image.getHeight();
            }

            @Override
            public boolean solid(int x, int y) {
                return image.getRGB(x, y) >>> 24 > 25; // what the old game's alpha test let through
            }
        };
    }

    /** {@code drawn} as in {@link #needed}: a background of several on a page may reach over the one before, which is not the recipe's either. */
    static Inset before(int[][] drawn, int perPage, int shift) {
        int left = 0, top = 0;
        for (int i = 0; i < drawn.length; i++) {
            if (drawn[i] == null) continue;
            left = Math.max(left, beyond(drawn[i][0]));
            if (i > 0 || perPage <= 1) top = Math.max(top, beyond(drawn[i][1] - shift));
        }
        return new Inset(left, top);
    }

    /** A texture is no more than {@link #MOST} wide, so a page starts no further out than what is left of it beside the recipe. */
    private static int beyond(int start) {
        return start < WIDTH - MOST ? 0 : Math.max(0, -MARGIN - start);
    }

    /** {width, height} of a page that is this large and has these slots {x, y, width, height}: as large as they reach, with their 1 pixel frame. */
    public static int[] withSlots(int width, int height, List<int[]> slots) {
        int w = width, h = height;
        for (int[] slot : slots) {
            w = Math.max(w, slot[0] + slot[2] + 1);
            h = Math.max(h, slot[1] + slot[3] + 1);
        }
        return new int[] {w, h};
    }

    /** The size of a page, from the recipes laid out like it that were measured (the first of them is measured here). */
    public static Size of(NeiBridge.Recipe page) {
        if (torn(page)) return window(page);
        Size size = new Size(WIDTH, 0);
        for (NeiBridge.Recipe recipe : members(page)) {
            Inset inset = inset(recipe);
            size = size.with(slots(recipe).with(inset));
            if (recipe.handler() == null || !RenderSystem.isOnRenderThread()) continue;
            Size known = known(recipe).get(layout(recipe));
            size = size.with((known != null ? known : measure(recipe)).with(inset));
        }
        return size;
    }

    /** The size of this very page (a text may be longer than in the recipes laid out like it). */
    public static Size exact(NeiBridge.Recipe page) {
        if (torn(page)) return window(page);
        Size size = new Size(WIDTH, 0);
        for (NeiBridge.Recipe recipe : members(page)) {
            Inset inset = inset(recipe);
            size = size.with(slots(recipe).with(inset));
            if (recipe.handler() != null && RenderSystem.isOnRenderThread()) size = size.with(measure(recipe).with(inset));
        }
        return size;
    }

    private static List<NeiBridge.Recipe> members(NeiBridge.Recipe page) {
        return page.variants() == null ? List.of(page) : page.variants().members();
    }

    private static Map<List<Integer>, Size> known(NeiBridge.Recipe recipe) {
        return KNOWN.computeIfAbsent(NeiBridge.keyName(recipe.handler()), k -> new HashMap<>());
    }

    static List<Integer> layout(NeiBridge.Recipe recipe) {
        int shift = NeiBridge.pageShift(recipe);
        List<Integer> places = new ArrayList<>();
        for (var list : List.of(recipe.inputs(), recipe.outputs(), recipe.others())) {
            for (NeiBridge.Slot slot : list) {
                places.add(slot.x());
                places.add(slot.y() - shift);
            }
            places.add(Integer.MIN_VALUE);
        }
        return places;
    }

    /** What the slots with their frames need. Their rows are counted in the category's height, with room for a label below. */
    static Size slots(NeiBridge.Recipe recipe) {
        int right = 0;
        for (var list : List.of(recipe.inputs(), recipe.outputs(), recipe.others())) {
            for (NeiBridge.Slot slot : list) if (slot.x() + 17 <= MOST) right = Math.max(right, slot.x() + 17);
        }
        return new Size(right, 0);
    }

    private static Size measure(NeiBridge.Recipe recipe) {
        Size size = needed(drawn(recipe), perPage(recipe.handler()), NeiBridge.pageShift(recipe));
        known(recipe).merge(layout(recipe), size, Size::with);
        return size;
    }

    /**
     * {@code drawn} holds the bounds {left, top, right, bottom} of the background and of the foreground, null for one that drew nothing. Of several
     * recipes on a page each background may reach under the next one's, which NEI drew over it: that part is not the recipe's.
     */
    static Size needed(int[][] drawn, int perPage, int shift) {
        int width = 0, height = 0;
        for (int i = 0; i < drawn.length; i++) {
            if (drawn[i] == null) continue;
            width = Math.max(width, Math.min(MOST, drawn[i][2]));
            if (i > 0 || perPage <= 1) height = Math.max(height, Math.min(MOST, drawn[i][3] - shift));
        }
        return new Size(width, height);
    }

    private static int perPage(TemplateRecipeHandler handler) {
        try {
            return handler.recipiesPerPage();
        } catch (RuntimeException | LinkageError e) {
            return 1;
        }
    }

    /** The bounds {left, top, right, bottom} of a recipe's background and of its foreground in the handler's coordinates; null where nothing is drawn. */
    public static int[][] drawn(NeiBridge.Recipe recipe) {
        return drawn(recipe, null);
    }

    /** {@code background}, when given, gets the textured parts of the background. */
    private static int[][] drawn(NeiBridge.Recipe recipe, List<TornArt.Quad> background) {
        TemplateRecipeHandler h = recipe.handler();
        int[][] out = new int[2][];
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        graphics.pose().translate(0.0F, FAR, 0.0F);
        RenderContext.beginGui(graphics);
        int clock = h.cycleticks;
        h.cycleticks = 0; // a page has the same size whatever the time
        try {
            RecipeScreen screen = new RecipeScreen(h, recipe.index(), -FAR, -FAR); // the mouse is on nothing
            for (int i = 0; i < 2; i++) {
                boolean foreground = i == 1;
                int[] b = HudLayout.measure(() -> screen.during(() -> {
                    if (foreground) h.drawForeground(recipe.index());
                    else h.drawBackground(recipe.index());
                    return null;
                }), foreground || background == null ? null : (texture, x0, y0, x1, y1, u0, v0, u1, v1) ->
                        background.add(new TornArt.Quad(texture, x0, y0 - FAR, x1, y1 - FAR, u0, v0, u1, v1)));
                if (b != null) out[i] = new int[] {b[0], b[1] - FAR, b[0] + b[2], b[1] + b[3] - FAR};
            }
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (FAILED.add(h.getClass())) LOG.warn("NEI handler {}: a recipe could not be measured: {}", h.getClass().getName(), e.toString());
        } finally {
            h.cycleticks = clock;
            RenderContext.end();
            graphics.flush();
        }
        return out;
    }

    /** One size for all recipes of a category (JEI): as large as the largest of them. */
    public static final class Frame {
        private final List<NeiBridge.Recipe> recipes;
        private Size size;
        private boolean measured;
        private NeiBridge.Recipe next;

        public Frame(int height, List<NeiBridge.Recipe> recipes) {
            this.recipes = recipes;
            this.size = new Size(WIDTH, height);
        }

        /** The viewer lays this page out and then asks for the size. It also lays out all recipes for its search and asks nothing: so nothing is measured here. */
        public void layingOut(NeiBridge.Recipe page) {
            if (RenderSystem.isOnRenderThread()) next = page;
        }

        /** {@code open}: the viewer runs; before, it only looks whether the category has a size. */
        public Size size(boolean open) {
            if (!open || !RenderSystem.isOnRenderThread()) return size;
            if (!measured) {
                measured = true;
                if (!recipes.isEmpty()) size = torn(recipes.get(0)) ? new Size(WIDTH, 0) : new Size(size.width, size.height + top(recipes.get(0)));
                for (NeiBridge.Recipe r : recipes) size = size.with(of(r));
            }
            if (next != null) {
                size = size.with(exact(next));
                next = null;
            }
            return size;
        }
    }
}
