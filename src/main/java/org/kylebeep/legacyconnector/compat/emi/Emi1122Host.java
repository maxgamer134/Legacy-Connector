package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.render.EmiRenderable;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.api.widget.Bounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.LegacyConnector;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host;
import org.kylebeep.legacyconnector.compat.jei.VanillaRecipes;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyScreen1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The 1.12.2 JEI plugins on EMI: what they register ({@link Jei1122Host}) as EMI's categories, recipes, workstations and handlers.
 *
 * <p>EMI asks its plugins on a thread of its own, while mods expect the client's: everything of theirs runs there, the recipes in short pieces so
 * that the game goes on. EMI cannot change its recipes or its list between two reloads, so what a plugin hides or adds while the game runs is kept
 * here and shown by a reload that asks the plugins nothing again ({@link Emi1122Viewer}).
 */
final class Emi1122Host extends Jei1122Host {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/EMI1122");
    /** How long one piece of recipes may hold up the client. */
    private static final long PIECE_NANOS = 20_000_000L;
    /** JEI 4's colours of the places a dragged ingredient can be dropped on, and of the one under the mouse. */
    private static final int TARGET = 0x4013C90A, TARGET_HOVERED = 0x804CC919;

    private final Emi1122Viewer viewer = new Emi1122Viewer(this);
    private final Map<Recipe, Emi1122Recipe> made = new IdentityHashMap<>();
    /** Set for the next registration when only what is kept here changed. */
    private volatile boolean refreshing;
    /** The plugins have run since EMI last asked: its next registration takes what they gave (client thread). */
    private boolean collected;
    private boolean listening;

    void refreshNext() {
        refreshing = true;
    }

    /** A legacy category and EMI's for it. */
    static final class EmiPage extends Page {
        final EmiRecipeCategory category;

        EmiPage(IRecipeCategory<IRecipeWrapper> legacy, ResourceLocation id, String uid, java.util.function.Function<Page, ItemStack> machine) {
            super(legacy, uid);
            var own = ownIcon();
            EmiRenderable icon = own != null ? (graphics, x, y, delta) -> drawn(own, graphics, x + (16 - own.getWidth()) / 2, y + (16 - own.getHeight()) / 2)
                    : new EmiRenderable() {
                        private EmiStack stack;

                        @Override
                        public void render(GuiGraphics graphics, int x, int y, float delta) {
                            if (stack == null) stack = EmiStack.of(machine.apply(EmiPage.this)); // its machines are registered after it
                            stack.render(graphics, x, y, delta, EmiIngredient.RENDER_ICON);
                        }
                    };
            this.category = new EmiRecipeCategory(id, icon) {
                @Override
                public Component getName() {
                    return getTitle();
                }
            };
        }
    }

    static void drawn(IDrawable legacy, GuiGraphics graphics, int x, int y) {
        Jei1122Host.draw(legacy, graphics, x, y);
    }

    @Override
    protected Page page(IRecipeCategory<IRecipeWrapper> legacy, String namespace, String path, String uid) {
        return new EmiPage(legacy, ResourceLocation.fromNamespaceAndPath(namespace.replace('/', '_'), path), uid, this::iconStack);
    }

    @Override
    protected Layout drawable(Page page, Recipe recipe, IFocus<?> focus) {
        return new Emi1122Drawable(page, recipe, focus);
    }

    // ------------------------------------------------------------------ registration

    /** Runs on the client's thread and waits for it. */
    private static void onClient(Runnable run) {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.isSameThread()) run.run();
        else OnThread.run(mc, run, 1000);
    }

    private static void step(String what, Runnable run) {
        try {
            run.run();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("1.12.2 JEI plugins on EMI: {} failed", what, e);
        }
    }

    void register(EmiRegistry registry) {
        boolean again = refreshing;
        refreshing = false;
        long start = System.nanoTime();
        onClient(() -> {
            if (!again && !collected) collectAll();
            collected = false;
            viewer.registering();
        });
        onClient(() -> {
            step("subtypes", () -> comparisons(registry));
            step("own ingredients", () -> ownIngredients(registry));
            step("categories", () -> categories(registry));
        });
        Set<Fluid> used = new HashSet<>();
        int count = recipes(registry, used);
        onClient(() -> {
            step("vanilla recipes", () -> vanilla(registry));
            step("info pages", () -> infoPages(registry));
            step("the ingredient list", () -> list(registry, used));
            step("screens", () -> screens(registry));
        });
        if (!categories.isEmpty()) {
            LOG.info("1.12.2 JEI plugins on EMI: {} categories, {} recipes{} in {} ms", categories.size(), count, again ? " (shown again after a change)" : "",
                    (System.nanoTime() - start) / 1_000_000L);
        }
    }

    void startEarly() {
        collectAll();
        collected = true;
    }

    private void collectAll() {
        made.clear();
        viewer.starting(true);
        step("subtype interpreters", this::interpretSubtypes);
        step("ingredient types", () -> {
            registerOwnTypes();
            Emi1122Stacks.TYPES.clear();
            for (var type : ownTypes()) {
                Emi1122Stacks.TYPES.put(type.cls(), type);
                OWN_TYPES.add(type.cls());
            }
        });
        step("registration", this::collect);
        running(viewer);
        step("start", this::started);
        viewer.starting(false);
    }

    /** What tells two stacks of one item or fluid apart. EMI lists every stack that differs in any way by itself; this is for lookups. */
    private static void comparisons(EmiRegistry registry) {
        eachInterpreted((item, subtype) -> registry.setDefaultComparison(item, Comparison.compareData(s -> subtype.apply(s.getItemStack()))));
        Comparison byTag = Comparison.compareData(s -> {
            var tag = s.get(DataComponents.CUSTOM_DATA);
            return tag == null || tag.isEmpty() ? "" : tag.copyTag().toString();
        });
        for (var legacy : FluidBridge1122.fluidTypes().values()) {
            Fluid modern = FluidBridge1122.modernOf(legacy);
            if (modern != null) registry.setDefaultComparison(modern, byTag);
        }
    }

    private void ownIngredients(EmiRegistry registry) {
        registry.addIngredientSerializer(Emi1122Stacks.Own.class, Emi1122Stacks.SERIALIZER);
        for (var type : Emi1122Stacks.TYPES.values()) for (Object o : type.all()) registry.addEmiStack(new Emi1122Stacks.Own(type, o));
    }

    private void categories(EmiRegistry registry) {
        for (Page page : categories) if (!categoryHidden(page.uid)) registry.addCategory(((EmiPage) page).category);
        for (var catalyst : catalysts()) {
            EmiStack stack = Emi1122Stacks.ofLegacy(catalyst.ingredient());
            if (stack.isEmpty()) continue;
            for (String uid : catalyst.uids()) {
                var category = categoryOf(uid);
                if (category != null && !categoryHidden(uid)) registry.addWorkstation(category, stack);
            }
        }
    }

    /** EMI's category of a legacy uid: a plugin's, or one of the vanilla ones; null for others. */
    EmiRecipeCategory categoryOf(String uid) {
        for (Page page : categories) if (page.uid.equals(uid)) return ((EmiPage) page).category;
        return vanillaCategories().get(uid);
    }

    static Map<String, EmiRecipeCategory> vanillaCategories() {
        Map<String, EmiRecipeCategory> out = new LinkedHashMap<>();
        out.put(VanillaRecipeCategoryUid.CRAFTING, VanillaEmiRecipeCategories.CRAFTING);
        out.put(VanillaRecipeCategoryUid.SMELTING, VanillaEmiRecipeCategories.SMELTING);
        out.put(VanillaRecipeCategoryUid.FUEL, VanillaEmiRecipeCategories.FUEL);
        out.put(VanillaRecipeCategoryUid.BREWING, VanillaEmiRecipeCategories.BREWING);
        out.put(VanillaRecipeCategoryUid.ANVIL, VanillaEmiRecipeCategories.ANVIL_REPAIRING);
        out.put(VanillaRecipeCategoryUid.INFORMATION, VanillaEmiRecipeCategories.INFO);
        return out;
    }

    /** The legacy category EMI's stands for. */
    IRecipeCategory<?> legacyOf(EmiRecipeCategory category) {
        for (Page page : categories) if (((EmiPage) page).category == category) return page.legacy();
        String uid = category.getId().toString();
        for (var e : vanillaCategories().entrySet()) {
            if (e.getValue() != category) continue;
            uid = e.getKey();
            var page = vanilla.page(uid);
            if (page != null) return page.legacy();
        }
        return otherCategory(uid, category.getName().getString(), category.getId().getNamespace(), 134, 60);
    }

    /** The recipes of the categories, in pieces; notes the placeholder fluids a recipe really uses. */
    private int recipes(EmiRegistry registry, Set<Fluid> used) {
        List<Map.Entry<Recipe, ResourceLocation>> all = new ArrayList<>();
        var placeholders = new ArrayList<FluidStack>();
        onClient(() -> step("recipe lists", () -> {
            placeholders.addAll(untaggedStackDependentFluids());
            for (Page page : categories) {
                if (categoryHidden(page.uid)) continue;
                List<Recipe> list = new ArrayList<>(page.shown());
                // EMI asks no plugin about a single ingredient: what a registry plugin lists on its own is all it can show
                list.addAll(pluginRecipes(page));
                var id = ((EmiPage) page).category.getId();
                int n = 0;
                for (Recipe r : list) all.add(Map.entry(r, ResourceLocation.fromNamespaceAndPath("legacyconnector", "/jei1122/" + id.getNamespace() + "/" + id.getPath() + "/" + n++)));
            }
        }));
        Iterator<Map.Entry<Recipe, ResourceLocation>> left = all.iterator();
        while (left.hasNext()) {
            onClient(() -> {
                long end = System.nanoTime() + PIECE_NANOS;
                while (left.hasNext() && System.nanoTime() < end) {
                    var next = left.next();
                    try {
                        Recipe recipe = next.getKey();
                        Emi1122Recipe out = made.get(recipe);
                        if (out == null) {
                            var parts = partsOf(recipe);
                            out = new Emi1122Recipe(recipe, ((EmiPage) recipe.category()).category, next.getValue(), parts);
                            for (FluidStack plain : placeholders) if (usesPlain(parts, plain)) out.usesPlain.add(plain.getFluid());
                            made.put(recipe, out);
                        }
                        used.addAll(out.usesPlain);
                        registry.addRecipe(out);
                    } catch (RuntimeException | LinkageError e) {
                        LOG.debug("EMI refused a 1.12.2 recipe of {}: {}", next.getKey().category().uid, e.toString());
                    }
                }
            });
        }
        return all.size();
    }

    // ------------------------------------------------------------------ the viewer's own categories

    /** The plugins' wrappers behind recipes on EMI's own pages. */
    private final Map<ResourceLocation, Object> wrappers = new java.util.concurrent.ConcurrentHashMap<>();

    /** A recipe on a page of EMI's own as JEI 4's: as the plugin gave it, or made from what it shows; null when it cannot be one. */
    Recipe legacyOf(EmiRecipe recipe, String uid) {
        var page = vanilla.page(uid);
        if (page == null) return null;
        if (recipe.getId() != null && wrappers.get(recipe.getId()) instanceof IRecipeWrapper own) return new Recipe(own, page);
        List<List<Object>> in = new ArrayList<>();
        for (EmiIngredient slot : recipe.getInputs()) in.add(Emi1122Stacks.slot(slot));
        return vanilla.recipeOf(uid, in, Emi1122Stacks.slots(recipe.getOutputs()));
    }

    private void vanilla(EmiRegistry registry) {
        wrappers.clear();
        int n = 0;
        for (String uid : List.of(VanillaRecipeCategoryUid.CRAFTING, VanillaRecipeCategoryUid.SMELTING, VanillaRecipeCategoryUid.ANVIL, VanillaRecipeCategoryUid.BREWING)) {
            for (Object o : addedRecipes(uid)) {
                try {
                    if (!viewer.vanillaHidden(o)) add(registry, o, VanillaRecipes.modern(o, uid, n), n);
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("EMI refused a 1.12.2 recipe for {}: {}", uid, e.toString());
                }
                n++;
            }
            var page = vanilla.page(uid);
            if (page != null) for (Recipe r : pluginRecipes(page)) add(registry, r.wrapper(), VanillaRecipes.modern(r.wrapper(), uid, n), n++);
        }
        n = 1_000_000; // past those of the registration
        for (var e : viewer.vanillaAdded()) add(registry, e.getKey(), e.getValue(), n++);
        var hidden = viewer.hiddenTwins();
        if (hidden != null) registry.removeRecipes(hidden);
        // a category of the game a plugin hid: EMI shows none that has no recipes
        for (var e : vanillaCategories().entrySet()) if (categoryHidden(e.getKey())) registry.removeRecipes(r -> r.getCategory() == e.getValue());
    }

    private void add(EmiRegistry registry, Object wrapper, VanillaRecipes.Modern m, int n) {
        if (m == null) return;
        ResourceLocation id = m.holder() != null ? m.holder().id() : ResourceLocation.fromNamespaceAndPath("legacyconnector", "/jei1122/" + m.uid().replaceAll("[^a-z0-9_./-]", "_") + "/" + n);
        EmiRecipe out = null;
        if (m.holder() != null && m.holder().value() instanceof CraftingRecipe crafting) {
            out = new EmiCraftingRecipe(grid(crafting), EmiStack.of(crafting.getResultItem(RegistryAccess.EMPTY)), id, !(crafting instanceof ShapedRecipe));
        } else if (m.holder() != null) {
            out = EmiInside.cooking(m.holder().value());
        } else if (VanillaRecipeCategoryUid.ANVIL.equals(m.uid())) {
            if (!m.first().isEmpty() && !m.made().isEmpty()) out = new Emi1122Anvil(m, id);
        } else if (!m.first().isEmpty() && !m.made().isEmpty()) {
            out = EmiInside.brewing(EmiStack.of(m.first().get(0)), EmiIngredient.of(Emi1122Stacks.of(m.second())), EmiStack.of(m.made().get(0)), id);
        }
        if (out == null) return;
        wrappers.put(id, wrapper);
        registry.addRecipe(out);
    }

    /** The slots of a crafting table a recipe fills: a shaped one in rows of three. */
    static List<EmiIngredient> grid(CraftingRecipe recipe) {
        List<EmiIngredient> out = new ArrayList<>();
        if (!(recipe instanceof ShapedRecipe shaped)) {
            for (Ingredient i : recipe.getIngredients()) out.add(EmiIngredient.of(i));
            return out;
        }
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                int at = x + y * shaped.getWidth();
                out.add(x < shaped.getWidth() && y < shaped.getHeight() ? EmiIngredient.of(shaped.getIngredients().get(at)) : EmiStack.EMPTY);
            }
        }
        return out;
    }

    private void infoPages(EmiRegistry registry) {
        int n = 0;
        for (var info : info()) {
            List<EmiIngredient> stacks = new ArrayList<>();
            for (Object o : info.ingredients()) {
                EmiStack s = Emi1122Stacks.ofLegacy(o);
                if (!s.isEmpty()) stacks.add(s);
            }
            List<Component> lines = new ArrayList<>();
            for (String key : info.keys()) lines(net.minecraft.locale.Language.getInstance().getOrDefault(key), lines);
            var id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "/jei1122/info/" + n++);
            if (!stacks.isEmpty()) registry.addRecipe(new EmiInfoRecipe(stacks, lines, id));
        }
    }

    /** JEI 4 broke a text where its translation says {@code \n} and kept empty lines; EMI's page does neither. */
    static void lines(String text, List<Component> out) {
        for (String line : text.split("\\\\n")) out.add(Component.literal(line.isEmpty() ? " " : line));
    }

    // ------------------------------------------------------------------ the ingredient list

    private void list(EmiRegistry registry, Set<Fluid> used) {
        for (EmiStack s : EmiInside.missing(viewer.listed(), EmiInside.known())) registry.addEmiStack(s);
        List<EmiStack> hide = new ArrayList<>(viewer.unlisted());
        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        List<Object> own = new ArrayList<>();
        blacklisted(items, fluids, own);
        for (Object o : own) hide.add(Emi1122Stacks.ofLegacy(o));
        for (FluidStack placeholder : untaggedStackDependentFluids()) {
            if (used.contains(placeholder.getFluid())) continue;
            fluids.add(placeholder);
            var bucket = placeholder.getFluid().getBucket();
            if (bucket != Items.AIR) items.add(new ItemStack(bucket));
        }
        hide.addAll(Emi1122Stacks.of(items));
        hide.addAll(Emi1122Stacks.of(fluids));
        Map<Object, List<EmiStack>> byKey = new HashMap<>();
        for (EmiStack s : hide) if (!s.isEmpty()) byKey.computeIfAbsent(s.getKey(), k -> new ArrayList<>()).add(s);
        viewer.hidden(byKey);
        if (!byKey.isEmpty()) registry.removeEmiStacks(s -> among(byKey, s));
    }

    static boolean among(Map<Object, List<EmiStack>> byKey, EmiStack stack) {
        for (EmiStack h : byKey.getOrDefault(stack.getKey(), List.of())) if (h.isEqual(stack)) return true;
        return false;
    }

    // ------------------------------------------------------------------ the mods' screens

    /** The legacy GUI a screen shows, or null. */
    static legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen legacyGui(Screen screen) {
        return screen instanceof LegacyContainerScreen1122 c ? c.legacy() : screen instanceof LegacyScreen1122 s ? s.legacy() : null;
    }

    private void screens(EmiRegistry registry) {
        registry.addGenericScreenBoundsProvider(screen -> {
            var r = placeOf(legacyGui(screen));
            return r == null ? null : new Bounds(r.x, r.y, r.width, r.height);
        });
        registry.addGenericExclusionArea((screen, out) -> {
            if (screen instanceof LegacyContainerScreen1122 c) for (var r : extraAreas(c.legacy())) out.accept(new Bounds(r.x, r.y, r.width, r.height));
            for (var r : globalAreas()) out.accept(new Bounds(r.x, r.y, r.width, r.height));
        });
        registry.addGenericStackProvider((screen, x, y) -> {
            Object legacy = ingredientAt(legacyGui(screen), x, y);
            EmiStack stack = Emi1122Stacks.ofLegacy(legacy);
            return stack.isEmpty() ? EmiStackInteraction.EMPTY : new EmiStackInteraction(stack, null, false);
        });
        registry.addGenericDragDropHandler(new Drops());
        registry.addRecipeHandler(LegacyConnector.LEGACY_MENU_1_12_2.get(), new Emi1122Fill(this));
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener(this::clicked);
        NeoForge.EVENT_BUS.addListener(this::rendered);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> viewer.tick());
    }

    /** Ingredients dragged from EMI's list onto a legacy GUI (JEI 4's ghost ingredients). */
    private final class Drops implements EmiDragDropHandler<Screen> {
        private Screen screen;
        private EmiIngredient dragged;
        private List<Target> targets = List.of();

        private List<Target> targets(Screen on, EmiIngredient stack) {
            if (on != screen || stack != dragged) {
                screen = on;
                dragged = stack;
                var gui = legacyGui(on);
                Object legacy = gui == null ? null : Emi1122Stacks.legacy(stack);
                targets = legacy == null ? List.of() : ghostTargets(gui, legacy, true);
            }
            return targets;
        }

        @Override
        public void render(Screen on, EmiIngredient stack, GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            for (Target t : targets(on, stack)) {
                var r = t.area();
                graphics.fill(r.x, r.y, r.x + r.width, r.y + r.height, r.contains(mouseX, mouseY) ? TARGET_HOVERED : TARGET);
            }
        }

        @Override
        public boolean dropStack(Screen on, EmiIngredient stack, int x, int y) {
            List<Target> all = targets(on, stack);
            screen = null;
            dragged = null;
            targets = List.of();
            if (all.isEmpty()) return false;
            try {
                for (Target t : all) {
                    if (!t.area().contains(x, y)) continue;
                    t.accept().accept(Emi1122Stacks.legacy(stack));
                    return true;
                }
                return false;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("A 1.12.2 screen failed to take a dragged ingredient: {}", e.toString());
                return true;
            } finally {
                ghostsDone();
            }
        }
    }

    /** The categories the area under the mouse opens; empty where none is. */
    private List<EmiRecipeCategory> clickable(Screen screen, double x, double y) {
        if (!(screen instanceof LegacyContainerScreen1122 c)) return List.of();
        int dx = (int) x - c.getGuiLeft(), dy = (int) y - c.getGuiTop();
        for (ClickArea a : clickAreas(c.legacy())) {
            if (dx < a.x() || dy < a.y() || dx >= a.x() + a.w() || dy >= a.y() + a.h()) continue;
            List<EmiRecipeCategory> out = new ArrayList<>();
            for (String uid : a.uids()) {
                var category = categoryOf(uid);
                if (category != null) out.add(category);
            }
            if (!out.isEmpty()) return out;
        }
        return List.of();
    }

    private void clicked(ScreenEvent.MouseButtonPressed.Pre event) {
        var open = clickable(event.getScreen(), event.getMouseX(), event.getMouseY());
        if (!open.isEmpty() && EmiInside.show(open)) event.setCanceled(true);
    }

    private void rendered(ScreenEvent.Render.Post event) {
        if (clickable(event.getScreen(), event.getMouseX(), event.getMouseY()).isEmpty()) return;
        event.getGuiGraphics().renderTooltip(Minecraft.getInstance().font, Component.translatableWithFallback("jei.tooltip.show.recipes", "Show Recipes"),
                event.getMouseX(), event.getMouseY());
    }

}
