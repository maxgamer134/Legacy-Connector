package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.api.IConfigureNEI;
import legacyconnector.v1_7_10.codechicken.nei.api.ItemInfo;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ICraftingHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IUsageHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NEI -> JEI bridge, JEI-independent half: runs the {@code NEI*Config} plugins legacy mods ship (found through FML's
 * class scan, as NEI found them by name), records registered recipe handlers and hidden items, and turns a handler's
 * recipes into plain data for the JEI plugin.
 */
public final class NeiBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");

    /**
     * A handler the layer builds for legacy classes that are not NEI handlers (a mod's own crafting manager): several share one handler
     * class, so each is registered, named and presented after the class it shows ({@link #keyClass}).
     */
    public interface Owned {
        Class<?> mcc$ownerClass();

        /** Which of the owner's recipe sets this handler shows, when one class has several (null: its only one). */
        default String mcc$ownerPart() {
            return null;
        }

        /**
         * The tables that craft this handler's recipes, for one that shows recipes of a mod's own tables (null: an ordinary handler, whose
         * machine is matched by name). Empty: none of its lists is a table's, and it shows no category.
         */
        default List<net.minecraft.world.item.ItemStack> mcc$stations() {
            return null;
        }
    }

    /** The class a handler stands for: its own, or for an {@link Owned} handler the legacy class it shows. */
    /** The handler's identity: its owner class, plus the recipe set for an owner with several. */
    public static String keyName(Object handler) {
        String part = handler instanceof Owned o ? o.mcc$ownerPart() : NeiHandlers.part(handler);
        return keyClass(handler).getName() + (part == null ? "" : "$" + part);
    }

    public static Class<?> keyClass(Object handler) {
        return handler instanceof Owned o && o.mcc$ownerClass() != null ? o.mcc$ownerClass() : handler.getClass();
    }

    private static boolean configsLoaded;

    /**
     * A slot of a legacy recipe: position in the handler's area and the modern stacks it cycles through. A fluid slot (NEI had none; the
     * layer's own handlers of fluid machines add them through {@link FluidSlots}) holds fluids and no stacks. {@code from}: which of the handler's
     * stacks it is ({@link SlotExtras#from}), so that its place can be asked for again (a list that scrolls moves its stacks); -1 for a slot the layer adds.
     */
    public record Slot(int x, int y, List<net.minecraft.world.item.ItemStack> stacks, List<net.neoforged.neoforge.fluids.FluidStack> fluids, int from) {
        public Slot(int x, int y, List<net.minecraft.world.item.ItemStack> stacks, List<net.neoforged.neoforge.fluids.FluidStack> fluids) {
            this(x, y, stacks, fluids, -1);
        }

        public Slot(int x, int y, List<net.minecraft.world.item.ItemStack> stacks) {
            this(x, y, stacks, List.of());
        }

        /** The same place with other items. */
        Slot with(List<net.minecraft.world.item.ItemStack> stacks) {
            return new Slot(x, y, stacks, List.of(), from);
        }
    }

    /**
     * A cached recipe that also takes or gives fluids (a refinery, a squeezer). NEI drew fluids itself and had no fluid slots; JEI indexes
     * fluid ingredients, so "uses" and "recipes" of a fluid find these recipes.
     */
    public interface FluidSlots {
        List<Slot> fluidInputs();

        List<Slot> fluidOutputs();
    }

    /**
     * A fluid slot from a legacy liquid: a 1.7.10 {@code FluidStack} or a 1.4.7-1.5.2 {@code LiquidStack}; null when the liquid has no
     * fluid on the modern side.
     */
    public static Slot fluidSlot(Object legacy, int x, int y) {
        net.neoforged.neoforge.fluids.FluidStack modern = modernFluid(legacy);
        return modern.isEmpty() ? null : new Slot(x, y, List.of(), List.of(modern));
    }

    /**
     * Shows the recipes ({@code usage} false) or uses of a modern item or fluid stack in the recipe viewer, and says whether there are any; while
     * {@link #asking} it only says so. Set by the viewer's plugin while its runtime is up, null otherwise.
     */
    public static volatile java.util.function.BiPredicate<Boolean, Object> lookupOpener;

    /**
     * NEI's {@code GuiCraftingRecipe / GuiUsageRecipe.openRecipeGui(id, objects)}: the first of the objects (legacy item stacks, fluid stacks)
     * the viewer can show is shown. False when there is no viewer or none could be shown, as NEI answered when no handler had a recipe.
     */
    public static boolean openLookup(boolean usage, Object[] legacyObjects) {
        var opener = lookupOpener;
        if (opener == null || legacyObjects == null) return false;
        for (Object o : legacyObjects) {
            Object modern = null;
            try {
                if (o instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack s) {
                    net.minecraft.world.item.ItemStack m = s.mcc$modern();
                    if (m != null && !m.isEmpty()) modern = m.copy();
                } else {
                    net.neoforged.neoforge.fluids.FluidStack f = modernFluid(o);
                    if (!f.isEmpty()) modern = f;
                }
                if (modern != null && opener.test(usage, modern)) {
                    if (PROBING.get()) WANTED.set(() -> openLookup(usage, legacyObjects));
                    return true;
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("NEI lookup of {} failed: {}", o, e.toString());
            }
        }
        return false;
    }

    /** The recipe viewer in place of NEI's overlay; set by the viewer's plugin while its runtime is up, null otherwise. */
    public static volatile NeiViewer viewer;

    /** The recipe ids whose objects are the things looked up; every other id names a kind of recipe. */
    private static final java.util.Set<String> OBJECT_IDS = java.util.Set.of("item", "liquid", "fluid");

    /**
     * NEI's {@code openRecipeGui(id, objects)} with its id. A machine's transfer area asks for a kind of recipe ("smelting", a mod's own id): NEI
     * asked every handler and showed those that had recipes for it, here their categories open. An id nobody answers falls back to its objects.
     */
    public static boolean openLookup(boolean usage, String id, Object[] legacyObjects) {
        NeiViewer shown = viewer;
        if (shown != null && id != null && !OBJECT_IDS.contains(id)) {
            List<TemplateRecipeHandler> found = new ArrayList<>();
            Object[] objects = legacyObjects == null ? new Object[0] : legacyObjects;
            for (TemplateRecipeHandler handler : usage ? NeiHandlers.shownForUses() : templateHandlers()) {
                if (!usage && NeiHandlers.onlyForUses(handler)) continue;
                try {
                    if ((usage ? handler.getUsageHandler(id, objects).numRecipes() : handler.getRecipeHandler(id, objects).numRecipes()) > 0) found.add(handler);
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("NEI handler {} failed to look up {}: {}", handler.getClass().getName(), id, e.toString());
                }
            }
            String vanilla = usage ? "fuel".equals(id) ? "smelting" : null
                    : java.util.Set.of("crafting", "smelting", "fuel", "brewing").contains(id) ? id : null;
            if ((vanilla != null || !found.isEmpty()) && shown.open(found, vanilla, PROBING.get())) {
                if (PROBING.get()) WANTED.set(() -> openLookup(usage, id, legacyObjects));
                return true;
            }
        }
        return openLookup(usage, legacyObjects);
    }

    private static final ThreadLocal<Boolean> PROBING = ThreadLocal.withInitial(() -> false);
    /** What the last lookup that was only asked for would have opened. */
    private static final ThreadLocal<Runnable> WANTED = new ThreadLocal<>();

    /** Whether lookups are only asked for now ({@link #probing}): the viewer answers and opens nothing. */
    public static boolean asking() {
        return PROBING.get();
    }

    /** Opens what the last {@link #probing} asked for; null when that was nothing. Forgotten once taken. */
    static Runnable takeWanted() {
        Runnable wanted = WANTED.get();
        WANTED.remove();
        return wanted;
    }

    /**
     * Runs a handler's key or click callback only to learn whether it would take it: a lookup it opens answers whether the viewer could
     * show the ingredient, and nothing is shown (the recipe viewer asks before it sends a click).
     */
    public static <T> T probing(java.util.function.Supplier<T> callback) {
        boolean previous = PROBING.get();
        PROBING.set(true);
        try {
            return callback.get();
        } finally {
            PROBING.set(previous);
        }
    }

    public static net.neoforged.neoforge.fluids.FluidStack modernFluid(Object legacy) {
        try {
            legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack fluid = null;
            if (legacy instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack f) fluid = f;
            else if (legacy instanceof legacyconnector.v1_6_4.net.minecraftforge.liquids.LiquidStack l) fluid = org.kylebeep.legacyconnector.v1_6_4.bridge.Liquids164.toFluid(l);
            return fluid == null ? net.neoforged.neoforge.fluids.FluidStack.EMPTY : org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.toModern(fluid);
        } catch (RuntimeException | LinkageError e) {
            return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }
    }

    /**
     * A handler's recipe, split when its result depends on which alternative of an ingredient is drawn: NEI cycled the ingredient and
     * {@code getResult()} followed it (a machine taking its tier from the frame used), while JEI cycles slots independently. One recipe
     * per distinct result, each with the alternatives that give it.
     */
    private static List<Recipe> recipesOf(TemplateRecipeHandler h, int i) {
        Recipe base = recipeOf(h, i);
        if (base.outputs().size() != 1) return List.of(base);
        for (PositionedStack ps : h.getIngredientStacks(i)) {
            if (ps == null || ps.items == null || ps.items.length < 2 || ps.items.length > 16) continue;
            ItemStack drawn = ps.item;
            List<net.minecraft.world.item.ItemStack> results = new ArrayList<>();
            List<List<net.minecraft.world.item.ItemStack>> takes = new ArrayList<>();
            try {
                for (int k = 0; k < ps.items.length; k++) {
                    ps.setPermutationToRender(k);
                    PositionedStack result = h.getResultStack(i);
                    if (result == null || result.item == null || result.items == null || result.items.length != 1) break;
                    net.minecraft.world.item.ItemStack made = result.item.mcc$modern().copy();
                    net.minecraft.world.item.ItemStack taken = ps.item.mcc$modern().copy();
                    if (made.isEmpty() || taken.isEmpty()) continue;
                    int at = 0;
                    while (at < results.size() && !net.minecraft.world.item.ItemStack.matches(results.get(at), made)) at++;
                    if (at == results.size()) {
                        results.add(made);
                        takes.add(new ArrayList<>());
                    }
                    takes.get(at).add(taken);
                }
            } finally {
                ps.item = drawn;
            }
            if (results.size() < 2) continue;
            List<Recipe> out = new ArrayList<>();
            for (int v = 0; v < results.size(); v++) {
                List<Slot> inputs = new ArrayList<>(base.inputs());
                for (int s = 0; s < inputs.size(); s++) {
                    Slot slot = inputs.get(s);
                    if (slot.x() == ps.relx && slot.y() == ps.rely) inputs.set(s, slot.with(takes.get(v)));
                }
                Slot output = base.outputs().get(0);
                out.add(new Recipe(inputs, List.of(output.with(List.of(results.get(v)))), base.others(), h, i));
            }
            return out;
        }
        return List.of(base);
    }

    /** Recipe {@code i} of a handler that has loaded its recipes, as plain data (item slots, plus the fluid slots of {@link FluidSlots} recipes). */
    private static Recipe recipeOf(TemplateRecipeHandler h, int i) {
        PositionedStack result = h.getResultStack(i);
        List<Slot> inputs = slots(h.getIngredientStacks(i), SlotExtras.INGREDIENT);
        List<Slot> outputs = slots(result == null ? List.of() : List.of(withRenderedItem(result)), SlotExtras.RESULT);
        // A stack a handler lists among its ingredients but draws in or right of the result's column is a by-product (RotaryCraft's extractor
        // lists its bonus item, tungsten flakes from tungsten solution, there): an output, so looking the item up finds the recipe
        if (result != null) {
            List<Slot> kept = new ArrayList<>(inputs.size());
            List<Slot> extra = new ArrayList<>(outputs);
            String asked = null; // the recipe as the handler's own lookups show it
            for (Slot s : inputs) {
                boolean product = s.x() >= result.relx;
                if (product) {
                    // unless the handler itself says it is used up: a machine may draw its result between its two inputs (Gany's centrifuge)
                    if (asked == null) asked = signature(new Recipe(inputs, slots(List.of(result)), List.of(), h, i));
                    product = !finds(h, i, s, true, asked) || finds(h, i, s, false, asked);
                }
                (product ? extra : kept).add(s);
            }
            if (extra.size() > outputs.size()) {
                inputs = kept;
                outputs = extra;
            }
        }
        if (i < h.arecipes.size() && h.arecipes.get(i) instanceof FluidSlots f) {
            inputs = new ArrayList<>(inputs);
            outputs = new ArrayList<>(outputs);
            for (Slot s : f.fluidInputs()) if (s != null) inputs.add(s);
            for (Slot s : f.fluidOutputs()) if (s != null) outputs.add(s);
        }
        return new Recipe(inputs, outputs, slots(h.getOtherStacks(i), SlotExtras.OTHER), h, i);
    }

    /**
     * One recipe: its slots, plus the handler instance that loaded it and its index there, so the JEI category can run the
     * handler's own drawing ({@code drawBackground(index)}, {@code drawForeground(index)}) for it as NEI did. {@code variants}: the recipes
     * of a page that stands for several ({@link RecipeGroups}), null for a recipe of its own.
     */
    public record Recipe(List<Slot> inputs, List<Slot> outputs, List<Slot> others, TemplateRecipeHandler handler,
                         int index, ResourceLocation id, RecipeGroups.Variants variants) {
        public Recipe(List<Slot> inputs, List<Slot> outputs, List<Slot> others, TemplateRecipeHandler handler, int index, ResourceLocation id) {
            this(inputs, outputs, others, handler, index, id, null);
        }

        private Recipe(List<Slot> inputs, List<Slot> outputs, List<Slot> others, TemplateRecipeHandler handler, int index) {
            this(inputs, outputs, others, handler, index, null);
        }

        private Recipe identifiedBy(NeiRecipeIds ids) {
            return new Recipe(inputs, outputs, others, handler, index, ids.next(inputs, outputs, others));
        }
    }

    private NeiBridge() {}

    /**
     * Whether the NEI handlers go to EMI through the layer's own EMI plugin: EMI is installed and the JEI there, if any, is Too Many Recipe
     * Viewers' JEI emulation on top of EMI (EMI has no per-item lookup, so through JEI's API the handlers that only answer "recipes of this
     * item" would show nothing). With the real JEI, the JEI plugin serves JEI and, through EMI's own JEI support, EMI.
     */
    public static boolean emiNative() {
        var mods = ModList.get();
        return mods != null && mods.isLoaded("emi") && (!mods.isLoaded("jei") || mods.isLoaded("toomanyrecipeviewers"));
    }

    private static final List<legacyconnector.v1_7_10.codechicken.nei.api.INEIGuiHandler> GUI_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerGuiHandler(legacyconnector.v1_7_10.codechicken.nei.api.INEIGuiHandler handler) {
        if (handler != null) GUI_HANDLERS.add(handler);
    }

    /**
     * The areas beside a legacy GUI that its mods asked NEI to keep free ({@code hideItemPanelSlot}: CoFH's side tabs opening to the right),
     * as {x, y, width, height} in screen coordinates: every item panel cell outside the GUI is asked, as NEI asked its slots.
     */
    public static List<int[]> hiddenPanelAreas(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int left, int width,
            int screenWidth, int screenHeight) {
        List<int[]> out = new ArrayList<>();
        if (GUI_HANDLERS.isEmpty()) return out;
        int cell = 18;
        for (int y = 0; y < screenHeight; y += cell) {
            for (int side = 0; side < 2; side++) {
                int from = side == 0 ? 0 : left + width, to = side == 0 ? left : screenWidth;
                int start = -1;
                for (int x = from; x < to + cell; x += cell) {
                    boolean hidden = x < to && hidden(gui, x, y, cell);
                    if (hidden && start < 0) start = x;
                    if (!hidden && start >= 0) {
                        out.add(new int[] {start, y, Math.min(x, to) - start, cell});
                        start = -1;
                    }
                }
            }
        }
        return out;
    }

    /** Whether a GUI handler wants the item panel kept off the rectangle. */
    public static boolean hidesPanel(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int x, int y, int w, int h) {
        for (var handler : GUI_HANDLERS) {
            try {
                if (handler.hideItemPanelSlot(gui, x, y, w, h)) return true;
            } catch (RuntimeException | LinkageError e) {
                GUI_HANDLERS.remove(handler);
                LOG.warn("NEI GUI handler {} failed: {}", handler.getClass().getName(), e.toString());
            }
        }
        return false;
    }

    /** Whether a GUI handler takes items dragged from the item list ({@code handleDragNDrop}); NEI's own base classes answer no. */
    public static boolean takesDrops() {
        for (var handler : GUI_HANDLERS) {
            try {
                var method = org.kylebeep.legacyconnector.util.Declared.publicMethod(handler.getClass(), "handleDragNDrop", legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer.class,
                        int.class, int.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class);
                Class<?> declared = method.getDeclaringClass();
                if (declared != legacyconnector.v1_7_10.codechicken.nei.api.INEIGuiHandler.class
                        && declared != legacyconnector.v1_7_10.codechicken.nei.api.INEIGuiAdapter.class) return true;
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                LOG.debug("NEI GUI handler {}: {}", handler.getClass().getName(), e.toString());
            }
        }
        return false;
    }

    /** An item dragged from the list and let go over the GUI (a ghost slot's filter): NEI asked each handler until one took it. */
    public static boolean dropped(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int mouseX, int mouseY,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        for (var handler : GUI_HANDLERS) {
            try {
                if (handler.handleDragNDrop(gui, mouseX, mouseY, stack.copy(), 0)) return true;
            } catch (RuntimeException | LinkageError e) {
                GUI_HANDLERS.remove(handler);
                LOG.warn("NEI GUI handler {} failed: {}", handler.getClass().getName(), e.toString());
            }
        }
        return false;
    }

    private static boolean hidden(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int x, int y, int cell) {
        return hidesPanel(gui, x, y, cell, cell);
    }

    public static void registerCraftingHandler(ICraftingHandler handler) {
        NeiHandlers.register(handler);
    }

    public static void registerUsageHandler(IUsageHandler handler) {
        NeiHandlers.register(handler);
    }

    /** The {@link #keyName}s of the handlers in NEI's lists now. */
    public static java.util.Set<String> handlerKeys() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (TemplateRecipeHandler h : NeiHandlers.shown()) out.add(keyName(h));
        return out;
    }

    /** Has the viewer follow what mods changed in NEI's handler lists. Client thread, each tick. */
    public static void followHandlers() {
        NeiHandlers.follow(viewer);
    }

    private static final List<net.minecraft.world.item.ItemStack> HIDDEN_MODERN = new ArrayList<>();

    /** A stack hidden by a 1.12.2 NEI plugin. */
    public static synchronized void hideModern(net.minecraft.world.item.ItemStack stack) {
        if (stack != null && !stack.isEmpty()) HIDDEN_MODERN.add(stack.copy());
    }

    public static void hide(ItemStack stack) {
        ItemInfo.hiddenItems.add(stack);
    }

    private static final java.util.concurrent.atomic.AtomicBoolean HIDDEN_CHANGED = new java.util.concurrent.atomic.AtomicBoolean();

    /** The hidden stacks changed: the viewer, when it is up, follows once for all the changes made until the game's next turn. */
    public static void hiddenChanged() {
        if (viewer == null) return; // it reads the list when it comes up
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || !HIDDEN_CHANGED.compareAndSet(false, true)) return;
        mc.tell(() -> {
            HIDDEN_CHANGED.set(false);
            NeiViewer shown = viewer;
            if (shown != null) shown.refreshHidden();
        });
    }

    /** Items an NEI 1.5 plugin gave an empty list of damages: they are not listed. */
    private static final java.util.Set<legacyconnector.v1_7_10.net.minecraft.item.Item> UNLISTED =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    public static void setVariants(legacyconnector.v1_7_10.net.minecraft.item.Item item, java.util.Collection<ItemStack> variants) {
        if (item == null) return;
        ItemInfo.itemOverrides.replaceValues(item, variants == null ? List.of() : variants);
        if (variants != null && variants.isEmpty()) UNLISTED.add(item);
        else UNLISTED.remove(item);
    }

    /** Puts a plugin's name for the stack in the first tooltip line, in that line's colour. */
    public static void nameTooltip(net.minecraft.world.item.ItemStack modern, List<net.minecraft.network.chat.Component> lines) {
        if (ItemInfo.nameOverrides.isEmpty() || lines.isEmpty() || modern.isEmpty()) return;
        ItemStack stack = ItemStack.mcc$wrap(modern);
        String name = stack == null || stack.getItem() == null ? null : ItemInfo.getNameOverride(stack);
        if (name != null) lines.set(0, net.minecraft.network.chat.Component.literal(name).withStyle(lines.get(0).getStyle()));
    }

    /** The stacks to add to a recipe viewer's item list. */
    public static synchronized List<net.minecraft.world.item.ItemStack> listedItems() {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (ItemStack s : ItemInfo.itemOverrides.values()) if (s != null) addModern(out, s);
        for (ItemStack s : ItemInfo.itemVariants.values()) if (s != null) addModern(out, s);
        return out;
    }

    /** The further names mods gave to stacks for the search ({@code API.setAliases}). */
    public static synchronized Map<net.minecraft.world.item.ItemStack, List<String>> aliases() {
        Map<net.minecraft.world.item.ItemStack, List<String>> out = new java.util.IdentityHashMap<>();
        for (var e : ItemInfo.itemAliases.entries()) {
            List<net.minecraft.world.item.ItemStack> modern = new ArrayList<>();
            addModern(modern, e.key);
            for (var s : modern) out.put(s, e.value);
        }
        return out;
    }

    /** The modern items whose own stacks leave the list before {@link #listedItems} are added: NEI asked an item for them only when no mod gave it others. */
    public static synchronized java.util.Set<net.minecraft.world.item.Item> relistedItems() {
        java.util.Set<net.minecraft.world.item.Item> out = new java.util.HashSet<>();
        java.util.Set<legacyconnector.v1_7_10.net.minecraft.item.Item> items = new java.util.HashSet<>(UNLISTED);
        items.addAll(ItemInfo.itemOverrides.keySet());
        for (var item : items) for (var s : modernStacks(item)) out.add(s.getItem());
        return out;
    }

    /** The plain item and what it lists of itself, as modern stacks. */
    private static List<net.minecraft.world.item.ItemStack> modernStacks(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        if (item == null) return out;
        addModern(out, new ItemStack(item));
        for (ItemStack s : ownStacks(item)) addModern(out, s);
        return out;
    }

    private static final Map<legacyconnector.v1_7_10.net.minecraft.item.Item, List<ItemStack>> OWN_STACKS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The stacks an item lists of itself. */
    private static List<ItemStack> ownStacks(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        List<ItemStack> own = OWN_STACKS.get(item);
        if (own == null) OWN_STACKS.put(item, own = List.copyOf(subItems(item)));
        return own;
    }

    /** The list of every item with what the plugins gave: their stacks in place of an item's own, and the further ones. */
    private static void relist() {
        if (ItemInfo.itemOverrides.isEmpty() && ItemInfo.itemVariants.isEmpty() && UNLISTED.isEmpty()) return;
        List<ItemStack> all = new ArrayList<>();
        java.util.Set<legacyconnector.v1_7_10.net.minecraft.item.Item> done = new java.util.HashSet<>();
        for (ItemStack s : legacyconnector.v1_7_10.codechicken.nei.ItemList.items) {
            if (s == null || s.getItem() == null) continue;
            boolean first = done.add(s.getItem());
            List<ItemStack> given = ItemInfo.itemOverrides.get(s.getItem());
            if (given.isEmpty()) {
                if (!UNLISTED.contains(s.getItem())) all.add(s);
            } else if (first) {
                for (ItemStack g : given) if (g != null && g.getItem() != null) all.add(g);
            }
            if (first) for (ItemStack v : ItemInfo.itemVariants.get(s.getItem())) if (v != null && v.getItem() != null) all.add(v);
        }
        legacyconnector.v1_7_10.codechicken.nei.ItemList.mcc$fill(all);
    }

    private static void addModern(List<net.minecraft.world.item.ItemStack> out, ItemStack stack) {
        try {
            net.minecraft.world.item.ItemStack modern = stack.mcc$modern();
            if (!modern.isEmpty()) out.add(modern.copyWithCount(1));
        } catch (RuntimeException e) {
            // unregistered item
        }
    }

    /** NEI's recipe catalysts by handler id (overlay identifier or class name). */
    private static final Map<String, List<ItemStack>> CATALYSTS = new LinkedHashMap<>();

    public static synchronized void addCatalyst(String handlerId, ItemStack stack) {
        if (handlerId != null && stack != null) CATALYSTS.computeIfAbsent(handlerId, k -> new ArrayList<>()).add(stack);
    }

    public static synchronized void removeCatalyst(String handlerId, ItemStack stack) {
        List<ItemStack> list = handlerId == null || stack == null ? null : CATALYSTS.get(handlerId);
        if (list != null) list.removeIf(s -> s.getItem() == stack.getItem() && s.getItemDamage() == stack.getItemDamage());
    }

    public static synchronized void putCatalysts(String handlerId, List<ItemStack> stacks) {
        if (handlerId != null && stacks != null) CATALYSTS.put(handlerId, new ArrayList<>(stacks.stream().filter(Objects::nonNull).toList()));
    }

    public static synchronized List<ItemStack> catalysts(String handlerId) {
        return List.copyOf(CATALYSTS.getOrDefault(handlerId, List.of()));
    }

    public static synchronized boolean isCatalyst(String handlerId, ItemStack stack) {
        if (stack != null) {
            for (ItemStack s : CATALYSTS.getOrDefault(handlerId, List.of())) if (s.getItem() == stack.getItem() && s.getItemDamage() == stack.getItemDamage()) return true;
        }
        return false;
    }

    /** The id NEI keys a handler's catalysts by: its overlay identifier, else its class name. */
    public static String handlerId(Object handler) {
        if (handler instanceof TemplateRecipeHandler t) {
            try {
                String id = t.getOverlayIdentifier();
                if (id != null) return id;
            } catch (RuntimeException | LinkageError e) {
                // no overlay id
            }
        }
        return handler == null ? null : NeiHandlers.ownClass(handler).getName();
    }

    /** Runs every NEI*Config plugin once (client only, after legacy loading). */
    /**
     * With EMI as the recipe viewer and JEI plugins hosted by Too Many Recipe Viewers ({@link #emiNative()}), each NEI handler is shown by exactly one
     * side: EMI natively, or, when EMI could not take it (its category could not be built), the JEI plugin through TMRV. Key names of the handlers
     * routed to the JEI side; filled by the EMI plugin, which runs first.
     */
    private static final java.util.Set<String> ROUTED_TO_JEI = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());
    private static volatile boolean emiPluginRan;

    public static void routeToJei(TemplateRecipeHandler handler) {
        ROUTED_TO_JEI.add(keyName(handler));
    }

    public static boolean routedToJei(TemplateRecipeHandler handler) {
        return ROUTED_TO_JEI.contains(keyName(handler));
    }

    public static void emiPluginRan() {
        emiPluginRan = true;
    }

    public static boolean hasEmiPluginRun() {
        return emiPluginRan;
    }

    public static synchronized void loadConfigs() {
        if (configsLoaded) return;
        configsLoaded = true;
        fillItemList();
        legacyconnector.v1_7_10.codechicken.nei.recipe.FurnaceRecipeHandler.mcc$findFuels();
        legacyconnector.v1_7_10.codechicken.nei.recipe.RecipeInfo.mcc$load();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        int n = 0;
        for (var file : ModList.get().getModFiles()) {
            for (var data : file.getFile().getScanResult().getClasses()) {
                String name = data.clazz().getClassName();
                String simple = name.substring(name.lastIndexOf('.') + 1);
                if (!simple.startsWith("NEI") || !simple.endsWith("Config")) continue;
                try {
                    Class<?> cls = Class.forName(name, true, loader);
                    if (legacyconnector.v1_12_2.codechicken.nei.api.IConfigureNEI.class.isAssignableFrom(cls)) {
                        var c12 = cls.getDeclaredConstructor();
                        c12.setAccessible(true);
                        ((legacyconnector.v1_12_2.codechicken.nei.api.IConfigureNEI) c12.newInstance()).loadConfig();
                        n++;
                        continue;
                    }
                    if (!IConfigureNEI.class.isAssignableFrom(cls)) continue;
                    var ctor = cls.getDeclaredConstructor();
                    ctor.setAccessible(true);
                    IConfigureNEI plugin = (IConfigureNEI) ctor.newInstance();
                    plugin.loadConfig();
                    legacyconnector.v1_7_10.codechicken.nei.NEIModContainer.plugins.add(plugin);
                    n++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    Throwable cause = e;
                    while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                    LOG.warn("NEI plugin {} failed: {}{}", name, e, cause == e ? "" : ", caused by " + cause);
                }
            }
        }
        relist();
        NeiMessages.process();
        try {
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_7_10.codechicken.nei.event.NEIRegisterHandlerInfosEvent());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("A mod failed to tell how its NEI tabs look: {}", e.toString());
        }
        org.kylebeep.legacyconnector.compat.mods.buildcraft.AssemblyTableNei.register();
        org.kylebeep.legacyconnector.compat.mods.buildcraft.RefineryNei.register();
        org.kylebeep.legacyconnector.compat.mods.forestry.ForestryNei.register();
        org.kylebeep.legacyconnector.compat.mods.railcraft.RailcraftNei.register();
        org.kylebeep.legacyconnector.compat.mods.redpower.RedPowerNei.register();
        org.kylebeep.legacyconnector.compat.mods.appliedenergistics.AppliedEnergisticsNei.register();
        LegacyCraftingManagers.register();
        discoverUnregistered(loader);
        LOG.info("Ran {} NEI plugin(s): {} recipe handler(s), {} hidden item(s)", n, NeiHandlers.shown().size(), ItemInfo.hiddenItems.size());
    }

    /**
     * Recipe handlers a mod ships but its NEI plugin never registers (a crafting-table handler whose class is complete, nothing
     * names it): every concrete class of a mod file that extends {@code TemplateRecipeHandler} and has a no-argument constructor is registered
     * for recipes and uses, as its plugin would have. A class that is a subclass or superclass of a registered handler is left out (it would show
     * that handler's recipes twice), as are the layer's own handler classes. Found from the mod files' scan data (class -> superclass).
     */
    private static void discoverUnregistered(ClassLoader loader) {
        Map<String, String> parent = new java.util.HashMap<>();
        List<String> candidates = new ArrayList<>();
        for (var file : ModList.get().getModFiles()) {
            for (var data : file.getFile().getScanResult().getClasses()) {
                String name = data.clazz().getClassName();
                if (data.parent() != null) parent.put(name, data.parent().getClassName());
                if (!name.startsWith("legacyconnector.") && !name.startsWith("org.kylebeep.")) candidates.add(name);
            }
        }
        String base = TemplateRecipeHandler.class.getName();
        List<Class<?>> registered = new ArrayList<>();
        // a handler that extends one of NEI's own does not show that one's recipes twice: those are the viewer's
        for (ICraftingHandler h : NeiHandlers.crafting()) if (!NeiHandlers.stock(h)) registered.add(h.getClass());
        for (IUsageHandler h : NeiHandlers.usage()) if (!NeiHandlers.stock(h)) registered.add(h.getClass());
        int found = 0;
        for (String name : candidates) {
            // walk the scanned superclasses; the first one outside the mods' files is a layer class (or the JDK's)
            String up = parent.get(name);
            int depth = 0;
            while (up != null && parent.containsKey(up) && !up.startsWith("legacyconnector.") && depth++ < 32) up = parent.get(up);
            if (up == null || !up.startsWith("legacyconnector.v1_7_10.codechicken.nei.")) continue;
            try {
                Class<?> layer = Class.forName(up, false, loader);
                if (!TemplateRecipeHandler.class.isAssignableFrom(layer) && !up.equals(base)) continue;
                Class<?> cls = Class.forName(name, false, loader);
                if (!TemplateRecipeHandler.class.isAssignableFrom(cls) || java.lang.reflect.Modifier.isAbstract(cls.getModifiers())
                        || cls.isInterface() || (cls.getEnclosingClass() != null && !java.lang.reflect.Modifier.isStatic(cls.getModifiers()))) continue;
                boolean related = false;
                for (Class<?> r : registered) related |= r.isAssignableFrom(cls) || cls.isAssignableFrom(r);
                if (related) continue;
                var ctor = cls.getDeclaredConstructor();
                ctor.setAccessible(true);
                TemplateRecipeHandler h = (TemplateRecipeHandler) ctor.newInstance();
                registerCraftingHandler(h);
                registerUsageHandler(h);
                registered.add(cls);
                found++;
                LOG.info("NEI handler {} ({}) was never registered by its mod; registered for recipes and uses", name, h.getRecipeName());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.debug("NEI handler candidate {} left out: {}", name, e.toString());
            }
        }
        if (found > 0) LOG.info("Registered {} NEI handler(s) their mods ship but never registered", found);
    }

    /**
     * Logs what JEI would get (server self test with {@code -Dlegacyconnector.neiDump}): per handler its recipe count, how many take or give
     * fluids and its first recipe, plus the legacy crafting stations (catalysts of the crafting category).
     */
    public static void dump() {
        try {
            loadConfigs();
            for (TemplateRecipeHandler h : templateHandlers()) {
                List<Recipe> all = recipes(h);
                int fluids = 0;
                for (Recipe r : all) {
                    boolean f = false;
                    for (Slot s : r.inputs()) f |= !s.fluids().isEmpty();
                    for (Slot s : r.outputs()) f |= !s.fluids().isEmpty();
                    if (f) fluids++;
                }
                String first = all.isEmpty() ? "-" : describe(all.get(0).inputs()) + " -> " + describe(all.get(0).outputs());
                List<String> catalysts = new ArrayList<>();
                for (ItemStack s : CATALYSTS.getOrDefault(handlerId(h), List.of())) catalysts.add(String.valueOf(s.mcc$modern()));
                LOG.info("NEI DUMP {} ({}): {} recipe(s), {} with fluids, catalysts {}, first {}", h.getRecipeName(), h.getClass().getSimpleName(),
                        all.size(), fluids, catalysts, first);
                if (all.isEmpty()) dumpLookups(h);
            }
            LOG.info("NEI DUMP crafting stations: {}", org.kylebeep.legacyconnector.v1_7_10.bridge.CraftingStations.find(
                    legacyconnector.v1_7_10.codechicken.nei.ItemList.items));
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("NEI DUMP failed", e);
        }
    }

    private static String describe(List<Slot> slots) {
        List<String> out = new ArrayList<>();
        for (Slot s : slots) {
            if (!s.stacks().isEmpty()) out.add(String.valueOf(s.stacks().get(0)));
            else if (!s.fluids().isEmpty()) out.add(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(s.fluids().get(0).getFluid()) + " " + s.fluids().get(0).getAmount() + "mB");
        }
        return out.toString();
    }

    private static List<ItemStack> subItems(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        // as NEI lists them: every item asked for its subtypes once per creative tab it is in (a block item without the
        // subtypes flag can still have them, and some blocks list theirs only for their own tab)
        List<ItemStack> subs = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>(); // a stack listed by several tabs once (NBT variants kept)
        legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs[] tabs;
        try {
            tabs = item.getCreativeTabs();
        } catch (RuntimeException | LinkageError e) {
            tabs = null;
        }
        // no tab first (what every item answers in full), then each of its tabs (blocks that list their subtypes per tab)
        List<legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs> asked = new ArrayList<>();
        asked.add(null);
        if (tabs != null) for (var t : tabs) if (t != null) asked.add(t);
        for (var tab : asked) {
            List<ItemStack> listed = new ArrayList<>();
            try {
                item.getSubItems(item, tab, listed);
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            for (ItemStack s : listed) if (s != null && s.getItem() != null && seen.add(System.identityHashCode(s.getItem()) + ":" + s.getItemDamage() + ":" + s.getTagCompound())) subs.add(s);
        }
        return subs;
    }

    /** NEI's {@code ItemList.items}: a stack per registered item and subtype (handlers look for fuels and ingredients in it). */
    private static void fillItemList() {
        List<ItemStack> all = new ArrayList<>();
        try {
            for (Object o : org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.legacyRegistry()) {
                if (!(o instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item)) continue;
                try {
                    List<ItemStack> subs = new ArrayList<>(ownStacks(item));
                    if (subs.isEmpty()) subs.add(new ItemStack(item, 1, 0));
                    all.addAll(subs);
                } catch (RuntimeException | LinkageError e) {
                    // an item that cannot list its subtypes
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not list the items for NEI's ItemList: {}", e.toString());
        }
        legacyconnector.v1_7_10.codechicken.nei.ItemList.mcc$fill(all);
    }

    /** The handlers that get a category, from NEI's public lists; one that is not NEI's template comes as a {@link PlainHandler}. */
    public static List<TemplateRecipeHandler> templateHandlers() {
        return NeiHandlers.shown();
    }

    public static synchronized List<net.minecraft.world.item.ItemStack> hiddenItems() {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (var s : HIDDEN_MODERN) out.add(s.copy());
        // subtypes their items stopped listing after init (not NEI's, but hidden the same way)
        out.addAll(org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.droppedVariantStacks());
        for (ItemStack s : ItemInfo.hiddenItems.keys()) {
            try {
                // "every tag" is the stack without one: a tag of its own would only match itself
                if (legacyconnector.v1_7_10.codechicken.nei.ItemStackMap.isWildcard(s.getTagCompound())) s = new ItemStack(s.getItem(), 1, s.getItemDamage());
                if (s.getItemDamage() == 32767) {
                    // "every damage" is no stack of the list: the item's stacks that the mod hides with it, and the item without a damage
                    for (ItemStack own : ownStacks(s.getItem())) if (ItemInfo.hiddenItems.contains(own)) addModern(out, own);
                    for (ItemStack given : ItemInfo.itemOverrides.get(s.getItem())) if (given != null && ItemInfo.hiddenItems.contains(given)) addModern(out, given);
                    for (ItemStack more : ItemInfo.itemVariants.get(s.getItem())) if (more != null && ItemInfo.hiddenItems.contains(more)) addModern(out, more);
                    java.util.Set<net.minecraft.world.item.Item> plain = new java.util.LinkedHashSet<>();
                    for (var m : modernStacks(s.getItem())) plain.add(m.getItem());
                    for (var item : plain) out.add(new net.minecraft.world.item.ItemStack(item));
                }
                net.minecraft.world.item.ItemStack m = s.mcc$modern();
                if (!m.isEmpty()) out.add(m.copy());
            } catch (RuntimeException e) {
                // unregistered item
            }
        }
        return out;
    }

    /**
     * All recipes a handler lists for its own recipe ids (NEI's "show all recipes of this type"): its overlay id, plus the ids of
     * the transfer rectangles of its machine GUI, which is where handlers that extend the shaped handler (Traincraft's workbench,
     * assembly table, open hearth furnace) keep theirs. "fuel" lists burn times, not recipes.
     */
    /**
     * Scopes opened around the load-time listing of {@link #recipes}: JEI asks once, while the game loads, for recipes NEI asked for on
     * every lookup, so a handler that shows only what the player has unlocked would list nothing. A compat scope can lift such a gate for
     * the listing (live lookups keep it).
     */
    private static final List<java.util.function.Supplier<AutoCloseable>> LISTING_SCOPES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addListingScope(java.util.function.Supplier<AutoCloseable> scope) {
        LISTING_SCOPES.add(scope);
    }

    public static List<Recipe> recipes(TemplateRecipeHandler handler) {
        if (NeiHandlers.onlyForUses(handler)) return List.of(); // it was never asked for recipes, only for what an item is used in
        List<AutoCloseable> open = new ArrayList<>();
        for (var scope : LISTING_SCOPES) {
            try {
                AutoCloseable c = scope.get();
                if (c != null) open.add(c);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("NEI listing scope failed to open", e);
            }
        }
        try {
            return listRecipes(handler);
        } finally {
            for (int i = open.size() - 1; i >= 0; i--) {
                try {
                    open.get(i).close();
                } catch (Exception e) {
                    LOG.debug("NEI listing scope failed to close", e);
                }
            }
        }
    }

    private static List<Recipe> listRecipes(TemplateRecipeHandler handler) {
        List<Recipe> out = new ArrayList<>();
        java.util.LinkedHashMap<String, Object[]> ids = new java.util.LinkedHashMap<>();
        String overlay = handler.getOverlayIdentifier();
        if (overlay != null) ids.put(overlay, new Object[0]);
        try {
            for (var rect : handler.transferRects) {
                String id = rect.mcc$outputId();
                if (id != null && !"fuel".equals(id)) ids.putIfAbsent(id, rect.mcc$results() == null ? new Object[0] : rect.mcc$results());
            }
        } catch (RuntimeException | LinkageError e) {
            // a handler whose transfer rectangles cannot be read lists only its overlay id
        }
        NeiRecipeIds recipeIds = new NeiRecipeIds(keyName(handler));
        BLANK.remove(keyName(handler));
        listInto(handler, ids, recipeIds, out);
        if (out.isEmpty()) {
            // a handler that lists everything only for an id no GUI or overlay names (NEI reached it by looking up single items): the
            // ids its own loadCraftingRecipes(String, Object...) compares against
            java.util.LinkedHashMap<String, Object[]> more = new java.util.LinkedHashMap<>();
            for (String id : lookupIds(NeiHandlers.ownClass(handler))) if (!ids.containsKey(id)) more.put(id, new Object[0]);
            listInto(handler, more, recipeIds, out);
        }
        Integer blank = BLANK.get(keyName(handler));
        if (blank != null) LOG.info("NEI handler {}: {} recipe(s) with no resolvable stack left out ({} listed)", handler.getClass().getName(), blank, out.size());
        return collapseVariants(out);
    }

    /**
     * Recipes a handler lists once per subtype of one input (Thermal's sawmill: one per metadata of a log, 16 pages for one block) that map to the
     * same modern items and give equal results are one recipe whose input slot lists every subtype, so a lookup of any of them still finds it.
     */
    static List<Recipe> collapseVariants(List<Recipe> recipes) {
        if (recipes.size() < 2) return recipes;
        Map<String, Integer> first = new java.util.LinkedHashMap<>();
        List<Recipe> out = new ArrayList<>(recipes.size());
        for (Recipe r : recipes) {
            String key = shape(r);
            Integer at = key == null ? null : first.get(key);
            Recipe merged = at == null ? null : merged(out.get(at), r);
            if (merged == null) {
                // an exact repeat (the same recipe enumerated through another transfer id) or a recipe of another shape stays a recipe of its own
                if (key != null && at == null) first.put(key, out.size());
                out.add(r);
                continue;
            }
            out.set(at, merged);
        }
        return out.size() == recipes.size() ? recipes : out;
    }

    /** What two recipes must share to be one: the handler, the exact outputs and other stacks, and the slots and items (not the components) of the inputs. */
    private static String shape(Recipe r) {
        StringBuilder b = new StringBuilder(r.handler().getClass().getName()).append('|');
        for (Slot s : r.inputs()) {
            if (!s.fluids().isEmpty()) return null;
            b.append(s.x()).append(',').append(s.y()).append(':');
            java.util.TreeSet<String> items = new java.util.TreeSet<>();
            for (var st : s.stacks()) items.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()) + "x" + st.getCount());
            b.append(items).append(';');
        }
        b.append('>');
        for (List<Slot> group : List.of(r.outputs(), r.others())) {
            for (Slot s : group) {
                b.append(s.x()).append(',').append(s.y()).append(':');
                for (var st : s.stacks()) b.append(st.getItem()).append('x').append(st.getCount()).append(st.getComponentsPatch()).append('/');
                for (var f : s.fluids()) b.append(f.getFluid()).append('x').append(f.getAmount()).append(f.getComponentsPatch()).append('/');
                b.append(';');
            }
            b.append('>');
        }
        return b.toString();
    }

    private static Recipe merged(Recipe a, Recipe b) {
        List<Slot> inputs = new ArrayList<>(a.inputs().size());
        boolean changed = false;
        for (int i = 0; i < a.inputs().size(); i++) {
            Slot x = a.inputs().get(i);
            Slot y = b.inputs().get(i);
            List<net.minecraft.world.item.ItemStack> stacks = new ArrayList<>(x.stacks());
            for (var st : y.stacks()) {
                if (stacks.stream().noneMatch(o -> net.minecraft.world.item.ItemStack.isSameItemSameComponents(o, st))) {
                    stacks.add(st);
                    changed = true;
                }
            }
            inputs.add(new Slot(x.x(), x.y(), stacks, x.fluids(), x.from()));
        }
        return changed ? new Recipe(inputs, a.outputs(), a.others(), a.handler(), a.index(), a.id()) : null;
    }

    /** Recipes left out of a category because they had no slot at all, by handler class (logged once per handler). */
    private static final Map<String, Integer> BLANK = new java.util.concurrent.ConcurrentHashMap<>();

    private static void listInto(TemplateRecipeHandler handler, Map<String, Object[]> ids, NeiRecipeIds recipeIds, List<Recipe> out) {
        for (var id : ids.entrySet()) {
            try {
                TemplateRecipeHandler h = handler.newInstance();
                h.loadCraftingRecipes(id.getKey(), id.getValue());
                for (int i = 0; i < h.numRecipes(); i++) {
                    try {
                        for (Recipe r : recipesOf(h, i)) {
                            // a recipe none of whose stacks resolved to an item (an ore name nothing registered, a stack of an absent mod) shows nothing
                            // but the handler's frame: JEI listed it as a blank page
                            if (r.inputs().isEmpty() && r.outputs().isEmpty() && r.others().isEmpty()) {
                                BLANK.merge(keyName(handler), 1, Integer::sum);
                                continue;
                            }
                            out.add(promote(handler, r).identifiedBy(recipeIds));
                        }
                    } catch (RuntimeException | LinkageError e) {
                        // skip a broken recipe
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("NEI handler {} could not list its recipes for \"{}\": {}", handler.getClass().getName(), id.getKey(), e.toString());
            }
        }
    }

    /** The string constants of a handler's {@code loadCraftingRecipes(String, Object...)} (its class or the nearest that has one). */
    private static List<String> lookupIds(Class<?> type) {
        List<String> out = new ArrayList<>();
        String asked = TemplateRecipeHandler.class.isAssignableFrom(type) ? "loadCraftingRecipes" : "getRecipeHandler";
        for (Class<?> c = type; c != null && c != TemplateRecipeHandler.class && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.") || c.getName().startsWith("org.kylebeep.")) break;
            byte[] bytes;
            try (var in = c.getClassLoader() == null ? null : c.getClassLoader().getResourceAsStream(c.getName().replace('.', '/') + ".class")) {
                if (in == null) continue;
                bytes = in.readAllBytes();
            } catch (Exception e) {
                continue;
            }
            boolean[] found = new boolean[1];
            new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    // a handler of its own kind compares them where it is asked for another one
                    if (!descriptor.startsWith("(Ljava/lang/String;[Ljava/lang/Object;)") || !name.equals(asked)) return null;
                    found[0] = true;
                    return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                        @Override
                        public void visitLdcInsn(Object value) {
                            if (value instanceof String id && !id.isBlank() && !LOOKUP_KINDS.contains(id) && !out.contains(id)) out.add(id);
                        }
                    };
                }
            }, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
            if (found[0]) break;
        }
        return out;
    }

    /** NEI's lookup kinds: these ids need the stack or fluid looked up, never list everything. */
    private static final java.util.Set<String> LOOKUP_KINDS = java.util.Set.of("item", "liquid", "fluid", "fuel");

    /**
     * A handler's getResult() may adjust the stack it shows ({@code PositionedStack.item}, the permutation drawn) without touching
     * {@code items}, as a recipe whose output depends on its ingredients does (Thermal's machine crafting sets the machine's Level from the frame).
     * A single-stack result takes the drawn stack, so JEI shows what NEI drew.
     */
    private static PositionedStack withRenderedItem(PositionedStack ps) {
        if (ps == null || ps.item == null || ps.items == null || ps.items.length != 1) return ps;
        PositionedStack copy = new PositionedStack(new ItemStack[] {ps.item}, ps.relx, ps.rely, false);
        return copy;
    }

    private static List<Slot> slots(List<PositionedStack> stacks) {
        return slots(stacks, -1);
    }

    private static List<Slot> slots(List<PositionedStack> stacks, int kind) {
        List<Slot> out = new ArrayList<>();
        if (stacks == null) return out;
        int at = -1;
        for (PositionedStack ps : stacks) {
            at++;
            if (ps == null) continue;
            List<net.minecraft.world.item.ItemStack> modern = new ArrayList<>();
            List<net.neoforged.neoforge.fluids.FluidStack> fluids = new ArrayList<>();
            for (ItemStack s : ps.items) {
                if (s == null) continue;
                if (legacyconnector.v1_7_10.codechicken.nei.recipe.StackInfo.isFluidDisplayItem(s)) {
                    var held = legacyconnector.v1_7_10.codechicken.nei.recipe.StackInfo.getFluid(s);
                    // a page that names no amount
                    if (held != null && held.amount <= 0) held = new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(held.getFluid(), 1000);
                    var fluid = modernFluid(held);
                    if (!fluid.isEmpty()) {
                        fluids.add(fluid);
                        continue;
                    }
                }
                net.minecraft.world.item.ItemStack m = s.mcc$modern();
                if (!m.isEmpty()) modern.add(m.copy());
            }
            if (!modern.isEmpty() || !fluids.isEmpty()) out.add(new Slot(ps.relx, ps.rely, modern, fluids, SlotExtras.from(kind, at)));
        }
        return out;
    }

    /**
     * What a handler is asked for: its identity ({@link #keyName}), the direction, the item and the stack's data. NEI handed a handler the stack itself,
     * and some answer by its tag (an essence jar's aspect, a tool's materials), so stacks that differ in it have answers of their own. The patch is a
     * snapshot.
     */
    private record Lookup(String handler, boolean usage, Object of, net.minecraft.core.component.DataComponentPatch data) {
        static Lookup of(TemplateRecipeHandler handler, net.minecraft.world.item.ItemStack stack, boolean usage) {
            return new Lookup(keyName(handler), usage, stack.getItem(), stack.getComponentsPatch());
        }

        static Lookup of(TemplateRecipeHandler handler, Object of, boolean usage) {
            return new Lookup(keyName(handler), usage, of, net.minecraft.core.component.DataComponentPatch.EMPTY);
        }
    }

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(NeiBridge::forgetLookups);
    }

    /** Before a viewer collects the recipes anew, and when the world is left: a reload or another server may have other recipes. */
    public static void forgetLookups() {
        LOOKUPS.clear();
        FLUID_LOOKUPS.clear();
        RAW_LOOKUPS.clear();
    }

    /** The signatures of the recipes with inputs that the lookups {@link #promote} asks give, unpromoted, by handler class, direction and item. */
    private static final Map<Lookup, java.util.Set<String>> RAW_LOOKUPS = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.util.Set<String> rawLookup(TemplateRecipeHandler handler, net.minecraft.world.item.ItemStack stack, boolean usage) {
        return rawLookup(handler, Lookup.of(handler, stack, usage), () -> ItemStack.mcc$wrap(stack), usage);
    }

    private static java.util.Set<String> rawLookup(TemplateRecipeHandler handler, Lookup key, java.util.function.Supplier<ItemStack> stack, boolean usage) {
        java.util.Set<String> cached = RAW_LOOKUPS.get(key);
        if (cached != null) return cached;
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            TemplateRecipeHandler h = handler.newInstance();
            if (usage) h.loadUsageRecipes("item", stack.get());
            else h.loadCraftingRecipes("item", stack.get());
            for (int i = 0; i < h.numRecipes(); i++) {
                try {
                    PositionedStack result = h.getResultStack(i);
                    Recipe found = new Recipe(slots(h.getIngredientStacks(i)), slots(result == null ? List.of() : List.of(result)), List.of(), h, i);
                    if (!found.inputs().isEmpty()) out.add(signature(found));
                } catch (RuntimeException | LinkageError e) {
                    // skip a broken recipe
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a handler that cannot answer for this item
        }
        RAW_LOOKUPS.put(key, out);
        return out;
    }

    private static String signature(Recipe r) {
        StringBuilder sb = new StringBuilder();
        for (Slot s : r.inputs()) sb.append(slotKey(s)).append(',');
        sb.append("->");
        for (Slot s : r.outputs()) sb.append(slotKey(s)).append(',');
        return sb.toString();
    }

    /**
     * The recipes of a handler's item lookup that JEI would not show anyway: JEI already lists the recipes registered with the category
     * for a focus (by its inputs or outputs), so a lookup result equal to one of them is dropped, or the recipe appears twice. Equal in the stacks' data
     * too: the page of a jar of one essence does not show the recipe of another's.
     */
    public static List<Recipe> withoutRegistered(List<Recipe> looked, List<Recipe> registered, net.minecraft.world.item.ItemStack focus, boolean usage) {
        if (registered.isEmpty() || looked.isEmpty()) return looked;
        Map<Object, List<Recipe>> byPage = new java.util.HashMap<>();
        for (Recipe r : registered) {
            if (r.inputs().isEmpty() && r.outputs().isEmpty()) continue;
            byPage.computeIfAbsent(page(r), k -> new ArrayList<>()).add(r);
        }
        List<Recipe> out = new ArrayList<>();
        for (Recipe r : looked) {
            boolean listed = false;
            if (!r.inputs().isEmpty() || !r.outputs().isEmpty()) {
                for (Recipe known : byPage.getOrDefault(page(r), List.of())) {
                    if (listsStack(usage ? known.inputs() : known.outputs(), focus)) {
                        listed = true;
                        break;
                    }
                }
            }
            if (!listed) out.add(r);
        }
        return out;
    }

    /** What a page shows, for finding the same one again: {@link #signature} and the data of the stacks. */
    private static Object page(Recipe r) {
        List<Object> page = new ArrayList<>();
        page.add(signature(r));
        for (List<Slot> slots : List.of(r.inputs(), r.outputs())) for (Slot s : slots) page.add(s.stacks().isEmpty() ? List.of() : data(s.stacks().get(0)));
        return page;
    }

    /** What a stack carries beside its item, count and metadata: a snapshot to compare by. */
    public static net.minecraft.core.component.DataComponentPatch data(net.minecraft.world.item.ItemStack stack) {
        return stack.getComponentsPatch().forget(type -> type == org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta());
    }

    private static boolean listsStack(List<Slot> slots, net.minecraft.world.item.ItemStack focus) {
        for (Slot s : slots) for (var st : s.stacks()) if (st.getItem() == focus.getItem() && st.getOrDefault(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta(), 0).equals(focus.getOrDefault(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta(), 0))) return true;
        return false;
    }

    private static String slotKey(Slot s) {
        if (s.stacks().isEmpty()) {
            return s.fluids().isEmpty() ? "-" : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(s.fluids().get(0).getFluid()) + "x" + s.fluids().get(0).getAmount();
        }
        var first = s.stacks().get(0);
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(first.getItem()) + "@" + first.getOrDefault(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta(), 0) + "x" + first.getCount();
    }

    /**
     * NEI's "other stacks" hold different things: what a machine merely needs or shows (a furnace's fuel, a catalyst), a recipe's further
     * ingredients (the second input of a two-input machine) and its further products (a pulverizer's by-product). A slot is an input exactly
     * when the handler's own usage lookup for that item finds this recipe, and an output when its crafting lookup does, which are the tests
     * NEI's "show uses" and "show recipes" applied. The rest stays in {@code others}, which JEI draws without indexing it: as catalysts they
     * put the recipes that make a by-product under its "uses".
     */
    private static Recipe promote(TemplateRecipeHandler handler, Recipe r) {
        if (r.others().isEmpty() || r.outputs().isEmpty() && r.inputs().isEmpty()) return r;
        String signature = signature(r);
        List<Slot> inputs = new ArrayList<>(r.inputs());
        List<Slot> outputs = new ArrayList<>(r.outputs());
        List<Slot> others = new ArrayList<>();
        for (Slot s : r.others()) {
            // the handler that holds the page: the registered one may have none loaded
            switch (role(r.handler() == null ? handler : r.handler(), r.index(), s, signature)) {
                case INPUT -> inputs.add(s);
                case OUTPUT -> outputs.add(s);
                default -> others.add(s);
            }
        }
        return others.size() == r.others().size() ? r : new Recipe(inputs, outputs, others, r.handler(), r.index());
    }

    private enum Role { INPUT, OUTPUT, OTHER }

    /** What the slots at one place of a handler's page turned out to be: the last answer and how often in a row it was the same. */
    private static final class Place {
        Role role;
        int agreed;
    }

    /** How many slots a handler was asked about for {@link #role} so far, and its places by {@code x,y}. */
    private static final class Asked {
        int slots;
        final Map<Long, Place> places = new java.util.HashMap<>();
    }

    private static final Map<String, Asked> ASKED = new java.util.concurrent.ConcurrentHashMap<>();
    /** So many slots of a handler are all asked about; after that a place that gave the same answer {@link #AGREED} times in a row keeps it. */
    private static final int ASKED_SLOTS = 500;
    private static final int AGREED = 64;

    /**
     * What a slot is, by the handler's own lookups. Most answer from an index; one that searches all its groups for each item (thousands of items, each
     * asked twice) took minutes, though its page has the same kind of stack in the same place every time.
     */
    private static Role role(TemplateRecipeHandler handler, int recipe, Slot s, String signature) {
        Asked asked = ASKED.computeIfAbsent(keyName(handler), c -> new Asked());
        synchronized (asked) {
            Place place = asked.places.computeIfAbsent((long) s.x() << 32 | s.y() & 0xFFFFFFFFL, k -> new Place());
            if (asked.slots >= ASKED_SLOTS && place.agreed >= AGREED) return place.role;
            asked.slots++;
            Role role = finds(handler, recipe, s, true, signature) ? Role.INPUT : finds(handler, recipe, s, false, signature) ? Role.OUTPUT : Role.OTHER;
            place.agreed = role == place.role ? place.agreed + 1 : 1;
            place.role = role;
            return role;
        }
    }

    private static boolean finds(TemplateRecipeHandler handler, int recipe, Slot slot, boolean usage, String signature) {
        try {
            if (!slot.stacks().isEmpty()) return rawLookup(handler, slot.stacks().get(0), usage).contains(signature);
            // NEI looked a fluid up with the item that stood for it
            ItemStack shown = shownFluid(handler, recipe, slot);
            return shown != null && rawLookup(handler, Lookup.of(handler, slotFluid(slot), usage), () -> shown.copy(), usage).contains(signature);
        } catch (RuntimeException | LinkageError e) {
            // not decidable: it stays what it was
        }
        return false;
    }

    private static String slotFluid(Slot slot) {
        return "fluid " + net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(slot.fluids().get(0).getFluid());
    }

    /** The handler's own stack in a slot that became a fluid; null for a slot the layer added. */
    private static ItemStack shownFluid(TemplateRecipeHandler handler, int recipe, Slot slot) {
        if (slot.from() < 0 || slot.fluids().isEmpty()) return null;
        List<PositionedStack> list = switch (slot.from() % 3) {
            case SlotExtras.INGREDIENT -> handler.getIngredientStacks(recipe);
            case SlotExtras.OTHER -> handler.getOtherStacks(recipe);
            default -> List.of();
        };
        int at = slot.from() / 3;
        PositionedStack of = list != null && at < list.size() ? list.get(at) : null;
        if (of != null) for (ItemStack s : of.items) if (s != null && legacyconnector.v1_7_10.codechicken.nei.recipe.StackInfo.isFluidDisplayItem(s)) return s;
        return null;
    }

    private static final Map<Lookup, List<Recipe>> LOOKUPS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The recipes a handler shows for one item, as NEI asked on a recipe/usage lookup: {@code loadCraftingRecipes("item", stack)}
     * (what makes the item) or {@code loadUsageRecipes("item", stack)} (what uses it). Handlers without a recipe list of their
     * own, such as Chisel's, only answer these. Results are cached per handler, item and direction.
     */
    /** The first failure of each handler's item lookups (handler class -> what it threw), for the NEI dump. */
    private static final Map<String, Throwable> LOOKUP_FAILURES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The NEI dump of a handler without a recipe list: every item of the list asked once (recipes of, then uses of), as the viewers do. */
    private static void dumpLookups(TemplateRecipeHandler h) {
        long start = System.nanoTime();
        int items = 0, made = 0, used = 0;
        String firstMade = "-";
        for (var legacy : legacyconnector.v1_7_10.codechicken.nei.ItemList.items) {
            if (legacy == null) continue;
            net.minecraft.world.item.ItemStack modern = legacy.mcc$modern();
            if (modern.isEmpty()) continue;
            items++;
            List<Recipe> m = lookup(h, modern, false);
            if (!m.isEmpty() && made == 0) firstMade = describe(m.get(0).inputs()) + " -> " + describe(m.get(0).outputs());
            made += m.size();
            used += lookup(h, modern, true).size();
            if (System.nanoTime() - start > 30_000_000_000L) break;
        }
        Throwable t = LOOKUP_FAILURES.get(h.getClass().getName());
        LOG.info("NEI DUMP   item lookups of {}: {} items asked in {} ms, {} recipe(s) making, {} using, first {}, first failure {}", h.getClass().getSimpleName(),
                items, (System.nanoTime() - start) / 1_000_000, made, used, firstMade, t == null ? "none" : t.toString());
        if (t != null) LOG.info("NEI DUMP   failure of {}", h.getClass().getSimpleName(), t);
    }

    public static List<Recipe> lookup(TemplateRecipeHandler handler, net.minecraft.world.item.ItemStack stack, boolean usage) {
        if (stack == null || stack.isEmpty() || !usage && NeiHandlers.onlyForUses(handler)) return List.of();
        Lookup key = Lookup.of(handler, stack, usage);
        List<Recipe> cached = LOOKUPS.get(key);
        if (cached != null) return cached;
        List<Recipe> out = new ArrayList<>();
        try {
            ItemStack legacy = ItemStack.mcc$wrap(stack);
            TemplateRecipeHandler h = handler.newInstance();
                        if (usage) h.loadUsageRecipes("item", legacy);
            else h.loadCraftingRecipes("item", legacy);
            NeiRecipeIds recipeIds = new NeiRecipeIds(keyName(handler));
            for (int i = 0; i < h.numRecipes(); i++) {
                try {
                    for (Recipe r : recipesOf(h, i)) out.add(promote(handler, r).identifiedBy(recipeIds));
                } catch (RuntimeException | LinkageError e) {
                    // skip a broken recipe
                    LOOKUP_FAILURES.putIfAbsent(handler.getClass().getName(), e);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a handler that cannot answer for this item has no recipes for it
            LOOKUP_FAILURES.putIfAbsent(handler.getClass().getName(), e);
        }
        LOOKUPS.put(key, out);
        return out;
    }

    private static final Map<Lookup, List<Recipe>> FLUID_LOOKUPS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * NEI's lookup of a FLUID ({@code loadCraftingRecipes("liquid", FluidStack)} / {@code loadUsageRecipes("liquid", FluidStack)}), which fluid machines'
     * handlers (Thermal Expansion's transposer, crucible...) answer: JEI asks it when the focus is a fluid, so "uses" of a fluid find them.
     */
    public static List<Recipe> lookupFluid(TemplateRecipeHandler handler, net.neoforged.neoforge.fluids.FluidStack fluid, boolean usage) {
        if (fluid == null || fluid.isEmpty() || !usage && NeiHandlers.onlyForUses(handler)) return List.of();
        Lookup key = Lookup.of(handler, fluid.getFluid(), usage);
        List<Recipe> cached = FLUID_LOOKUPS.get(key);
        if (cached != null) return cached;
        List<Recipe> out = new ArrayList<>();
        try {
            var legacyFluid = org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.legacyOf(fluid.getFluid());
            if (legacyFluid != null) {
                legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack legacy = new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(legacyFluid, 1000);
                TemplateRecipeHandler h = handler.newInstance();
                if (usage) h.loadUsageRecipes("liquid", legacy);
                else h.loadCraftingRecipes("liquid", legacy);
                NeiRecipeIds recipeIds = new NeiRecipeIds(keyName(handler));
                for (int i = 0; i < h.numRecipes(); i++) {
                    try {
                        for (Recipe r : recipesOf(h, i)) out.add(promote(handler, r).identifiedBy(recipeIds));
                    } catch (RuntimeException | LinkageError e) {
                        // skip a broken recipe
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a handler that does not answer fluid lookups has no recipes for it
        }
        FLUID_LOOKUPS.put(key, out);
        return out;
    }

    // ------------------------------------------------------------------ how a handler is presented (JEI category)

    /**
     * What a handler's JEI category shows: the namespace of the mod it belongs to (JEI names the category's mod after its
     * recipe type's namespace), its title and the machines that run its recipes (the category's icon and catalysts, may be
     * empty).
     */
    public record Presentation(String namespace, String title, List<net.minecraft.world.item.ItemStack> catalysts, boolean listed) {
        public Presentation(String namespace, String title, List<net.minecraft.world.item.ItemStack> catalysts) {
            this(namespace, title, catalysts, true);
        }
    }

    private static final java.util.Set<String> STOP_WORDS = java.util.Set.of("recipe", "recipes", "handler", "nei", "the", "of", "and", "for",
            "with", "shaped", "shapeless", "usage", "usages", "uses", "tile", "item", "items", "block", "blocks", "name", "gui", "custom", "mod", "template");
    /** Words of machine names: of two blocks sharing a word with the title ("Arcane Stone", "Arcane Worktable"), the machine wins. */
    private static final java.util.Set<String> MACHINE_WORDS = java.util.Set.of("table", "worktable", "workbench", "bench", "altar", "furnace",
            "machine", "crafter", "station", "press", "grinder", "crusher", "smelter", "forge", "anvil", "crucible", "infuser", "assembler",
            "extractor", "compressor", "macerator", "centrifuge", "mixer", "oven", "kiln", "cauldron", "matrix", "pedestal", "fabricator", "engineering");
    /** Words every table of a set of tables shares: a recipe set's own station is found by its other words. */
    private static final java.util.Set<String> GENERIC_STATION_WORDS = java.util.Set.of("crafting", "craft", "crafter", "smelting", "recipes");
    /** Legacy stacks of each namespace that may be a handler's machine (blocks first), built once from NEI's item list. */
    private static Map<String, List<Candidate>> candidates;

    /** {@code words}: of the shown name (scored); {@code idWords}: of the registry path (they only identify a set's own table). */
    private record Candidate(net.minecraft.world.item.ItemStack stack, java.util.Set<String> words, java.util.Set<String> idWords, boolean block) {}

    /**
     * The mod, title and machines of a handler. Machines: what the mod registered as the handler's catalysts (NEI's
     * {@code API.addRecipeCatalyst}); else the block or item of the mod whose name best matches the handler's title and class name
     * ("Crucible" for the crucible handler); else the vanilla machine of vanilla recipe ids (crafting table, furnace, brewing stand).
     * The mod: the one whose classes the handler is in, else the machine's, else the one most of its recipes' results are from.
     */
    public static synchronized Presentation present(TemplateRecipeHandler handler, List<Recipe> recipes) {
        if (handler instanceof Owned o && o.mcc$stations() != null) return presentTables(handler, o.mcc$stations());
        String title = title(handler);
        Class<?> ownerType = keyClass(handler);
        String owner = ownerNamespace(ownerType);
        List<net.minecraft.world.item.ItemStack> catalysts = new ArrayList<>();
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        ids.add(handlerId(handler));
        ids.add(ownerType.getName());
        for (String id : ids) {
            for (ItemStack s : CATALYSTS.getOrDefault(id, List.of())) {
                try {
                    net.minecraft.world.item.ItemStack m = s.mcc$modern();
                    if (!m.isEmpty()) catalysts.add(m.copyWithCount(1));
                } catch (RuntimeException | LinkageError e) {
                    // an unregistered catalyst
                }
            }
        }
        if (catalysts.isEmpty()) {
            // no machine named: the item the mod put on the handler's tab
            ItemStack icon = NeiMessages.icon(ids);
            net.minecraft.world.item.ItemStack m = icon == null ? net.minecraft.world.item.ItemStack.EMPTY : icon.mcc$modern();
            if (!m.isEmpty()) catalysts.add(m.copyWithCount(1));
        }
        String resultNamespace = commonResultNamespace(recipes);
        if (catalysts.isEmpty()) {
            java.util.LinkedHashSet<String> namespaces = new java.util.LinkedHashSet<>();
            if (owner != null) namespaces.add(owner);
            // a jar with several mods (Thermal Expansion: core items, factory machines, energy, transport) keeps its machines in a sibling mod
            namespaces.addAll(siblingNamespaces(ownerType, owner));
            if (resultNamespace != null && !resultNamespace.equals("minecraft")) namespaces.add(resultNamespace);
            net.minecraft.world.item.ItemStack match = bestMatch(namespaces, title, ownerType.getSimpleName(), java.util.Set.of());
            // no name matches: the block whose tile entity is named for the process ("Arcane Infusion": the Runic Matrix, TileInfusionMatrix)
            if (match == null) match = tileMatch(namespaces, title);
            if (match != null) catalysts.add(match);
        }
        if (catalysts.isEmpty()) {
            String id = handlerId(handler);
            net.minecraft.world.item.Item vanilla = "crafting".equals(id) ? net.minecraft.world.item.Items.CRAFTING_TABLE
                    : "smelting".equals(id) || "fuel".equals(id) ? net.minecraft.world.item.Items.FURNACE
                    : "brewing".equals(id) ? net.minecraft.world.item.Items.BREWING_STAND : null;
            if (vanilla != null) catalysts.add(new net.minecraft.world.item.ItemStack(vanilla));
        }
        // the machine's mod first: an NEI addon's handlers (Thaumcraft NEI Plugin) show the recipes of the mod whose machine runs them
        String namespace = null;
        if (!catalysts.isEmpty()) {
            String ns = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(catalysts.get(0).getItem()).getNamespace();
            if (!ns.equals("minecraft")) namespace = ns;
        }
        if (namespace == null) namespace = owner;
        if (namespace == null) namespace = resultNamespace != null && !resultNamespace.equals("minecraft") ? resultNamespace : "legacyconnector";
        return new Presentation(namespace, title, catalysts);
    }

    /**
     * The block of a mod's table a recipe list of a class is named after ({@code highElvenRecipes}: the block with id
     * {@code highelvencraftingtable}, shown as "Lindon Crafting Table"); null when no block of the mod is (the list is not a table's).
     */
    public static synchronized net.minecraft.world.item.ItemStack station(Class<?> owner, String title, String part) {
        String ns = ownerNamespace(owner);
        java.util.LinkedHashSet<String> namespaces = new java.util.LinkedHashSet<>();
        if (ns != null) namespaces.add(ns);
        namespaces.addAll(siblingNamespaces(owner, ns));
        java.util.Set<String> required = new java.util.HashSet<>();
        for (String w : words(title, true)) if (!GENERIC_STATION_WORDS.contains(w) && !MACHINE_WORDS.contains(w)) required.add(w);
        return bestMatch(namespaces, title, part, required);
    }

    /**
     * Recipes of a mod's own tables: a table's own recipes are titled as the game names the table; recipes several tables share are one
     * category with all of them as machines, titled after the tables and their common name ("Haradric, Umbaric & Gulfen Crafting Tables").
     */
    private static Presentation presentTables(TemplateRecipeHandler handler, List<net.minecraft.world.item.ItemStack> stations) {
        Class<?> ownerType = keyClass(handler);
        String owner = ownerNamespace(ownerType);
        String title = title(handler);
        if (stations.isEmpty()) return new Presentation(owner != null ? owner : "legacyconnector", title, List.of(), false);
        List<String[]> names = new ArrayList<>();
        for (net.minecraft.world.item.ItemStack st : stations) {
            String name;
            try {
                name = st.getHoverName().getString();
            } catch (RuntimeException | LinkageError e) {
                name = "";
            }
            names.add(name.isBlank() || name.contains(".name") ? new String[0] : name.trim().split("\\s+"));
        }
        if (stations.size() == 1) {
            if (names.get(0).length > 0) title = String.join(" ", names.get(0));
        } else {
            String[] first = names.get(0);
            int common = first.length;
            for (String[] n : names) {
                int k = 0;
                while (k < common && k < n.length && n[n.length - 1 - k].equalsIgnoreCase(first[first.length - 1 - k])) k++;
                common = k;
            }
            String mod = modName(ownerType);
            if (common > 0) {
                // named by its tables: "Haradric, Umbaric & Gulfen Crafting Tables"
                String bench = String.join(" ", java.util.Arrays.copyOfRange(first, first.length - common, first.length));
                List<String> own = new ArrayList<>();
                for (String[] n : names) {
                    String part = String.join(" ", java.util.Arrays.copyOfRange(n, 0, Math.max(0, n.length - common)));
                    if (!part.isEmpty() && !own.contains(part)) own.add(part);
                }
                String tables = own.size() < 2 ? String.join("", own)
                        : String.join(", ", own.subList(0, own.size() - 1)) + " & " + own.get(own.size() - 1);
                String plural = bench.endsWith("s") ? bench : bench + "s";
                title = tables.isEmpty() ? (mod != null ? mod + " " : "") + plural : tables + " " + plural;
            } else {
                // no common name ("Frozen Furnace", "Ice Oven"): all of them
                List<String> all = new ArrayList<>();
                for (String[] n : names) if (n.length > 0) all.add(String.join(" ", n));
                if (all.size() >= 2) title = String.join(", ", all.subList(0, all.size() - 1)) + " & " + all.get(all.size() - 1);
                else if (mod != null) title = mod + " " + title;
            }
        }
        List<net.minecraft.world.item.ItemStack> catalysts = new ArrayList<>();
        for (net.minecraft.world.item.ItemStack st : stations) catalysts.add(st.copyWithCount(1));
        String ns = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(catalysts.get(0).getItem()).getNamespace();
        return new Presentation(!ns.equals("minecraft") ? ns : owner != null ? owner : "legacyconnector", title, catalysts, true);
    }

    /**
     * The tables of a handler showing one of a mod's own table recipe lists ({@link Owned#mcc$stations}); null for any other handler.
     */
    public static List<net.minecraft.world.item.ItemStack> tables(TemplateRecipeHandler handler) {
        return handler instanceof Owned o ? o.mcc$stations() : null;
    }

    /** The shown name of the legacy mod a handler is of; null when unknown. */
    public static String modNameOf(TemplateRecipeHandler handler) {
        return modName(keyClass(handler));
    }

    /** The shown name of the legacy mod whose classes a class is in (as {@link #ownerNamespace} finds it). */
    private static String modName(Class<?> type) {
        try {
            String best = null;
            int bestLength = -1;
            for (var c : legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getActiveModList()) {
                Object mod = c.getMod();
                if (mod == null || c.getModId() == null) continue;
                Class<?> modType = mod.getClass();
                boolean sameJar = type.getModule().isNamed() ? modType.getModule() == type.getModule() : modType.getClassLoader() == type.getClassLoader();
                if (!sameJar) continue;
                int length = commonPrefix(type.getName(), modType.getName());
                if (length > bestLength) {
                    bestLength = length;
                    best = c.getName();
                }
            }
            return best == null || best.isBlank() ? null : best;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The handler's {@code getRecipeName()}, translated when it is a translation key; the class name when it has none. */
    private static String title(TemplateRecipeHandler handler) {
        String title;
        try {
            title = handler.getRecipeName();
        } catch (RuntimeException | LinkageError e) {
            title = null;
        }
        if (title != null && !title.isBlank() && title.indexOf(' ') < 0 && title.indexOf('.') > 0) {
            try {
                if (legacyconnector.v1_7_10.net.minecraft.util.StatCollector.canTranslate(title)) {
                    title = legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal(title);
                } else if (net.minecraft.client.resources.language.I18n.exists(title)) {
                    title = net.minecraft.client.resources.language.I18n.get(title);
                }
            } catch (RuntimeException | LinkageError e) {
                // keep the key
            }
        }
        if (title == null || title.isBlank()) {
            title = String.join(" ", words(keyClass(handler).getSimpleName(), false));
            if (title.isEmpty()) title = keyClass(handler).getSimpleName();
        }
        return title;
    }

    /**
     * The namespace of the legacy mod whose classes a class is in: of the mods in the same jar, the one whose main class shares
     * the longest package prefix with it.
     */
    private static String ownerNamespace(Class<?> type) {
        try {
            String best = null;
            int bestLength = -1;
            for (var c : legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getActiveModList()) {
                Object mod = c.getMod();
                if (mod == null || c.getModId() == null) continue;
                Class<?> modType = mod.getClass();
                boolean sameJar = type.getModule().isNamed() ? modType.getModule() == type.getModule() : modType.getClassLoader() == type.getClassLoader();
                if (!sameJar) continue;
                int length = commonPrefix(type.getName(), modType.getName());
                if (length > bestLength) {
                    bestLength = length;
                    best = c.getModId();
                }
            }
            return best == null ? null : org.kylebeep.legacyconnector.core.Ids.namespace(best);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The namespaces of the other legacy mods in the jar a class is in, nearest package first (the machine of a handler may be in any of them). */
    private static List<String> siblingNamespaces(Class<?> type, String owner) {
        List<String> out = new ArrayList<>();
        try {
            record Hit(String ns, int length) {}
            List<Hit> hits = new ArrayList<>();
            for (var c : legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getActiveModList()) {
                Object mod = c.getMod();
                if (mod == null || c.getModId() == null) continue;
                Class<?> modType = mod.getClass();
                boolean sameJar = type.getModule().isNamed() ? modType.getModule() == type.getModule() : modType.getClassLoader() == type.getClassLoader();
                if (!sameJar) continue;
                String ns = org.kylebeep.legacyconnector.core.Ids.namespace(c.getModId());
                if (!ns.equals(owner)) hits.add(new Hit(ns, commonPrefix(type.getName(), modType.getName())));
            }
            hits.sort((a, b) -> Integer.compare(b.length(), a.length()));
            for (Hit h : hits) if (!out.contains(h.ns())) out.add(h.ns());
        } catch (RuntimeException | LinkageError e) {
            // only the owner's namespace is searched
        }
        return out;
    }

    private static int commonPrefix(String a, String b) {
        int n = Math.min(a.length(), b.length()), i = 0;
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        return i;
    }

    /** The namespace most of a handler's results (first 50 recipes) are from. */
    private static String commonResultNamespace(List<Recipe> recipes) {
        Map<String, Integer> counts = new java.util.HashMap<>();
        for (int i = 0; i < recipes.size() && i < 50; i++) {
            for (Slot s : recipes.get(i).outputs()) {
                if (s.stacks().isEmpty()) continue;
                counts.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.stacks().get(0).getItem()).getNamespace(), 1, Integer::sum);
            }
        }
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    /**
     * The mod's stack whose name best matches a handler: shared significant words with the title count most, with the class
     * name less, words of the name that match neither count against it, a block wins a tie. Null without a shared word.
     */
    private static net.minecraft.world.item.ItemStack bestMatch(java.util.Collection<String> namespaces, String title, String className,
                                                                java.util.Set<String> required) {
        if (namespaces.isEmpty()) return null;
        java.util.Set<String> titleWords = new java.util.HashSet<>(words(title, true));
        java.util.Set<String> classWords = new java.util.HashSet<>(words(className, true));
        if (titleWords.isEmpty() && classWords.isEmpty()) return null;
        String gluedTitle = String.join("", words(title, true));
        Map<String, List<Candidate>> all = candidates();
        for (String ns : namespaces) {
            Candidate best = null;
            int bestScore = 0;
            for (Candidate c : all.getOrDefault(ns, List.of())) {
                if (!required.isEmpty() && required.stream().noneMatch(r -> c.words().stream().anyMatch(w -> contains(w, r)) || c.idWords().stream().anyMatch(w -> contains(w, r)))) continue;
                int score = 0, shared = 0;
                for (String w : c.words()) {
                    // a registry path without separators ("nearharadcraftingtable") holds several of the title's words
                    int inTitle = 0, inClass = 0;
                    for (String t : titleWords) if (contains(w, t)) inTitle++;
                    for (String t : classWords) if (!titleWords.contains(t) && contains(w, t)) inClass++;
                    if (inTitle + inClass > 0) {
                        score += 10 * inTitle + 4 * inClass;
                        shared += inTitle + inClass;
                    } else {
                        score -= 2;
                    }
                }
                if (shared == 0) continue;
                // the title's words in order, glued, start a candidate's id word ("highelvencrafting": "highelvencraftingtable"): its exact table
                if (c.words().equals(titleWords) || gluedTitle.length() >= 6 && c.idWords().stream().anyMatch(w -> w.startsWith(gluedTitle))) score += 100;
                if (c.block()) score += 1;
                for (String w : c.words()) for (String m : MACHINE_WORDS) if (contains(w, m)) score += 3;
                if (score > bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
            if (best != null) return best.stack().copyWithCount(1);
        }
        return null;
    }

    /**
     * The block of a mod whose tile entity's class is named for the handler's title, when no block or item name is: a machine's shown name
     * often names the device ("Runic Matrix") while its tile class and the recipes name the process ("TileInfusionMatrix", "Arcane
     * Infusion"). Scored by the title's words in the class name, its last word (the process: "infusion" of "Arcane Infusion") counting
     * double; ties go to the first block listed. Only blocks of the given mods are asked, and only when names found nothing.
     */
    private static net.minecraft.world.item.ItemStack tileMatch(java.util.Collection<String> namespaces, String title) {
        List<String> titleWords = words(title, true);
        if (titleWords.isEmpty()) return null;
        String head = titleWords.get(titleWords.size() - 1);
        List<ItemStack> items = legacyconnector.v1_7_10.codechicken.nei.ItemList.items;
        if (items == null) return null;
        for (String ns : namespaces) {
            net.minecraft.world.item.ItemStack best = null;
            int bestScore = 0;
            for (ItemStack s : items) {
                try {
                    if (!(s.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib)) continue;
                    net.minecraft.world.item.ItemStack m = s.mcc$modern();
                    if (m.isEmpty() || !net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(m.getItem()).getNamespace().equals(ns)) continue;
                    String tile = TILE_NAMES.computeIfAbsent(ib.mcc$block().getClass().getName() + "@" + s.getItemDamage(), k -> tileName(ib, s.getItemDamage()));
                    if (tile.isEmpty()) continue;
                    java.util.Set<String> tileWords = new java.util.HashSet<>(words(tile, true));
                    int score = 0;
                    for (String t : titleWords) if (tileWords.stream().anyMatch(w -> contains(w, t))) score += t.equals(head) ? 2 : 1;
                    if (score > bestScore) {
                        bestScore = score;
                        best = m.copyWithCount(1);
                    }
                } catch (RuntimeException | LinkageError e) {
                    // the next block
                }
            }
            if (best != null && bestScore >= 2) return best;
        }
        return null;
    }

    private static final Map<String, String> TILE_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The simple class name of the tile entity a block makes for a metadata, without its "Tile"/"TileEntity" prefix; "" for none. */
    private static String tileName(legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib, int damage) {
        try {
            var block = ib.mcc$block();
            int meta = ib.getMetadata(damage) & 15;
            if (!block.hasTileEntity(meta)) return "";
            Object te = block.createTileEntity(null, meta);
            if (te == null) return "";
            return te.getClass().getSimpleName().replaceFirst("^Tile(Entity)?", "");
        } catch (RuntimeException | LinkageError e) {
            return ""; // a tile entity that needs a world to be made
        }
    }

    /** Whether a candidate's word is a title word or, glued from several, holds it (words of four letters and more). */
    private static boolean contains(String word, String part) {
        return word.equals(part) || part.length() >= 4 && word.length() > part.length() && word.contains(part);
    }

    private static Map<String, List<Candidate>> candidates() {
        if (candidates != null) return candidates;
        Map<String, List<Candidate>> out = new java.util.HashMap<>();
        List<ItemStack> items = legacyconnector.v1_7_10.codechicken.nei.ItemList.items;
        if (items != null) {
            for (ItemStack s : items) {
                try {
                    net.minecraft.world.item.ItemStack m = s.mcc$modern();
                    if (m.isEmpty()) continue;
                    net.minecraft.resources.ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(m.getItem());
                    java.util.Set<String> words = new java.util.LinkedHashSet<>();
                    String name = null;
                    try {
                        name = s.getDisplayName();
                    } catch (RuntimeException | LinkageError e) {
                        // nameless subtype
                    }
                    // the registry path apart: a table may be named for a place or people ("Lindon Crafting Table") while its id and
                    // the recipe set keep the faction's name ("highelvencraftingtable", "highElvenRecipes")
                    java.util.Set<String> idWords = new java.util.LinkedHashSet<>(words(key.getPath(), true));
                    // an untranslated key ("tile.vat.name", "itemGroup.jewelryTab") is not a name
                    if (name != null && !name.isBlank() && !name.contains(".name") && !(name.indexOf(' ') < 0 && name.indexOf('.') > 0))
                        words.addAll(words(name.replaceAll("§.", ""), true));
                    else words.addAll(idWords);
                    if (words.isEmpty()) continue;
                    boolean block = s.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
                    out.computeIfAbsent(key.getNamespace(), k -> new ArrayList<>()).add(new Candidate(m.copyWithCount(1), words, idWords, block));
                } catch (RuntimeException | LinkageError e) {
                    // an item that cannot be converted
                }
            }
        }
        // items a mod keeps out of its creative tabs (and so out of NEI's list) can still be a table's block: matched by their registry path
        java.util.Set<net.minecraft.world.item.Item> listed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (List<Candidate> l : out.values()) for (Candidate c : l) listed.add(c.stack().getItem());
        for (var e : net.minecraft.core.registries.BuiltInRegistries.ITEM.entrySet()) {
            net.minecraft.resources.ResourceLocation key = e.getKey().location();
            List<Candidate> l = out.get(key.getNamespace());
            if (l == null || listed.contains(e.getValue())) continue;
            java.util.Set<String> words = new java.util.LinkedHashSet<>(words(key.getPath(), true));
            if (words.isEmpty()) continue;
            boolean block = e.getValue() instanceof net.minecraft.world.item.BlockItem;
            l.add(new Candidate(new net.minecraft.world.item.ItemStack(e.getValue()), words, words, block));
        }
        candidates = out;
        return out;
    }

    /** Lower-case words of a name ({@code "ArcaneWorkbenchHandler"}, {@code "arcane_workbench"}); without filler words if asked. */
    private static List<String> words(String text, boolean significantOnly) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String w : text.replaceAll("([a-z0-9])([A-Z])", "$1 $2").split("[^A-Za-z0-9]+")) {
            String lw = w.toLowerCase(java.util.Locale.ROOT);
            if (lw.isEmpty()) continue;
            if (significantOnly && (lw.length() < 3 || STOP_WORDS.contains(lw))) continue;
            if (!significantOnly && (lw.equals("nei") || lw.equals("handler") || lw.equals("recipe"))) continue;
            out.add(lw);
        }
        return out;
    }

    /**
     * Vertical step per page position of a handler that lays its recipes out for NEI's page (see {@link #pageShift}), 0 for most. By
     * {@link #keyName}: a recipe keeps the instance of the handler that loaded it, not the one that was measured.
     */
    private static final java.util.Map<String, Integer> PAGE_STEP = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * NEI drew several recipes of a handler on one page, each at its page position, and some handlers pack them closer than NEI spaced them:
     * the recipe at position {@code k = index % recipiesPerPage} draws its background and places its stacks {@code k * step} pixels off
     * (ChromatiCraft's handlers: {@code -24 * k}, three recipes 41 pixels apart). JEI gives each recipe a box of its own, so the second and
     * third recipe of every page slid out of theirs (over the category header). The step is measured from the recipes themselves: the median
     * top slot of each page position, used only when those medians lie exactly on one line through position 0, which nothing else produces.
     */
    public static void measurePageStep(TemplateRecipeHandler handler, List<Recipe> recipes) {
        int perPage;
        try {
            perPage = handler.recipiesPerPage();
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        if (perPage <= 1 || recipes.size() < 2) return;
        List<List<Integer>> tops = new ArrayList<>();
        for (int k = 0; k < perPage; k++) tops.add(new ArrayList<>());
        for (Recipe r : recipes) {
            int top = Integer.MAX_VALUE;
            for (Slot sl : r.inputs()) top = Math.min(top, sl.y());
            for (Slot sl : r.outputs()) top = Math.min(top, sl.y());
            for (Slot sl : r.others()) top = Math.min(top, sl.y());
            if (top != Integer.MAX_VALUE && r.index() >= 0) tops.get(r.index() % perPage).add(top);
        }
        if (tops.get(0).isEmpty() || tops.get(1).isEmpty()) return;
        int base = median(tops.get(0));
        int step = median(tops.get(1)) - base;
        if (step == 0) return;
        for (int k = 2; k < perPage; k++) {
            if (!tops.get(k).isEmpty() && median(tops.get(k)) - base != k * step) return;
        }
        PAGE_STEP.put(keyName(handler), step);
        LOG.info("NEI handler {} offsets its recipes by {} px per page position; each recipe is boxed back", handler.getClass().getName(), step);
    }

    private static int median(List<Integer> values) {
        List<Integer> sorted = new ArrayList<>(values);
        java.util.Collections.sort(sorted);
        return sorted.get(sorted.size() / 2);
    }

    /** How far the handler moved this recipe for its NEI page position (see {@link #measurePageStep}). */
    /** Fluid icons each recipe's handler drew last frame (see {@link #drawn}), in the handler's coordinates. */
    private static final Map<Recipe, List<org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.Drawn>> FLUID_ICONS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** Sprite name of each fluid's still and flowing icon; rebuilt when fluids register or an icon was not stitched yet. */
    private static volatile Map<String, legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid> fluidByIcon = Map.of();
    private static volatile int fluidByIconCount = -1;
    private static volatile long fluidByIconBuilt;

    /**
     * Keeps the fluid icons a handler drew for {@code recipe} (a machine's tank painted from the fluid's icon), so hovering them names the
     * fluid. Many 1.7.10 handlers drew the tank and gave it no tooltip.
     */
    public static void drawn(Recipe recipe, List<org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.Drawn> icons) {
        List<org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.Drawn> fluids = new ArrayList<>(2);
        for (var d : icons) {
            if (fluidOf(d.icon()) != null) fluids.add(d);
        }
        if (fluids.isEmpty()) FLUID_ICONS.remove(recipe);
        else FLUID_ICONS.put(recipe, fluids);
    }

    /** The name of the fluid drawn under the mouse ({@code x, y} in the handler's coordinates), or an empty list. */
    public static List<String> fluidTooltip(Recipe recipe, int x, int y) {
        var icons = FLUID_ICONS.get(recipe);
        if (icons == null) return List.of();
        for (var d : icons) {
            if (!d.contains(x, y)) continue;
            var fluid = fluidOf(d.icon());
            if (fluid == null) continue;
            try {
                String name = fluid.getLocalizedName();
                return List.of(name == null || name.isEmpty() ? fluid.getName() : name);
            } catch (RuntimeException | LinkageError e) {
                return List.of(fluid.getName());
            }
        }
        return List.of();
    }

    /** The fluid icons known for {@code recipe}, for the log. */
    public static String drawnFluids(Recipe recipe) {
        var icons = FLUID_ICONS.get(recipe);
        return icons == null ? "none" : String.valueOf(new ArrayList<>(icons));
    }

    /** The modern stack of the fluid drawn under the mouse ({@code x, y} in the handler's coordinates), or null. */
    public static net.neoforged.neoforge.fluids.FluidStack fluidAt(Recipe recipe, int x, int y) {
        var icons = FLUID_ICONS.get(recipe);
        if (icons == null) return null;
        for (var d : new ArrayList<>(icons)) {
            if (!d.contains(x, y)) continue;
            try {
                var fluid = fluidOf(d.icon());
                var modern = fluid == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.modernOf(fluid);
                if (modern != null && modern != net.minecraft.world.level.material.Fluids.EMPTY) return new net.neoforged.neoforge.fluids.FluidStack(modern, 1000);
            } catch (RuntimeException | LinkageError e) {
                // a fluid without a modern counterpart cannot be looked up
            }
        }
        return null;
    }

    /**
     * Where NEI's recipe screen drew recipe {@code recipe} of a handler showing {@code perPage} recipes a page: at (5, 16), each further place on the
     * page 65 pixels lower (see {@link RecipeScreen}).
     */
    static java.awt.Point recipeOrigin(int recipe, int perPage) {
        int place = recipe < 0 ? 0 : recipe % Math.max(1, perPage);
        return new java.awt.Point(5, 16 + place * 65);
    }

    private static int fluidId(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid) {
        try {
            return legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluidID(fluid);
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    /**
     * Several fluids can draw the same icon (mods reuse the water texture for fluids of their own, tinted by colour): the icon then stands for the
     * fluid it is named after ({@code water} for {@code water_still}), else for the one registered first (vanilla water and lava, the mod that made
     * the icon). Before, whichever fluid the registry map listed first won, so R or U on the water of a recipe could look up another mod's fluid
     * that no recipe uses (#293).
     */
    static boolean iconOwnerReplaces(String icon, String candidate, int candidateId, String current, int currentId) {
        boolean named = namedAfter(icon, candidate), currentNamed = namedAfter(icon, current);
        if (named != currentNamed) return named;
        return candidateId >= 0 && (currentId < 0 || candidateId < currentId);
    }

    private static boolean namedAfter(String icon, String fluid) {
        if (icon == null || fluid == null || fluid.isEmpty()) return false;
        String path = icon.substring(Math.max(icon.lastIndexOf('/'), icon.lastIndexOf(':')) + 1).toLowerCase(java.util.Locale.ROOT);
        String name = fluid.toLowerCase(java.util.Locale.ROOT);
        return path.equals(name) || path.startsWith(name + "_") || path.equals(name + "still") || path.equals(name + "flow");
    }

    private static legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluidOf(legacyconnector.v1_7_10.net.minecraft.util.IIcon icon) {
        String name;
        try {
            name = icon.mcc$modernName();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (name == null) return null;
        var fluid = fluidByIcon.get(name);
        if (fluid != null) return fluid;
        var all = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getRegisteredFluids();
        long now = System.currentTimeMillis();
        if (all.size() == fluidByIconCount && now - fluidByIconBuilt < 5000L) return null;
        Map<String, legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid> map = new java.util.HashMap<>();
        for (var f : all.values()) {
            try {
                for (var i : new legacyconnector.v1_7_10.net.minecraft.util.IIcon[] {f.getStillIcon(), f.getFlowingIcon()}) {
                    String n = i == null ? null : i.mcc$modernName();
                    if (n == null) continue;
                    var current = map.get(n);
                    if (current == null || iconOwnerReplaces(n, f.getName(), fluidId(f), current.getName(), fluidId(current))) map.put(n, f);
                }
            } catch (RuntimeException | LinkageError e) {
                // a fluid whose icons cannot be read is not found by its icon
            }
        }
        fluidByIcon = map;
        fluidByIconCount = all.size();
        fluidByIconBuilt = now;
        return map.get(name);
    }

    public static int pageShift(Recipe recipe) {
        TemplateRecipeHandler h = recipe.handler();
        Integer step = h == null || PAGE_STEP.isEmpty() ? null : PAGE_STEP.get(keyName(h));
        if (step == null || recipe.index() < 0) return 0;
        try {
            return recipe.index() % h.recipiesPerPage() * step;
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

}
