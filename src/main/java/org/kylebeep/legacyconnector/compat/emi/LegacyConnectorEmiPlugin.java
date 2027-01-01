package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.neoforge.NeoForgeEmiStack;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.OverlayFill;
import org.kylebeep.legacyconnector.compat.nei.PageButtons;
import org.kylebeep.legacyconnector.compat.nei.PageFit;
import org.kylebeep.legacyconnector.compat.nei.PageSize;
import org.kylebeep.legacyconnector.compat.nei.RecipeGroupName;
import org.kylebeep.legacyconnector.compat.nei.RecipeGroups;
import org.kylebeep.legacyconnector.compat.nei.RecipeScreen;
import org.kylebeep.legacyconnector.compat.nei.SlotExtras;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NEI -> EMI bridge, EMI half (the JEI half is {@code compat.jei.LegacyConnectorJeiPlugin}): in a pack with EMI and no JEI, every legacy
 * NEI recipe handler becomes an EMI category showing its recipes as NEI drew them (the handler's own {@code drawBackground}/
 * {@code drawForeground}, its tooltips), with the item and fluid slots where the handler put them, its machines as workstations and NEI's
 * hidden items hidden. With the real JEI installed EMI shows JEI's categories, so this plugin stays out of the way and the JEI half serves
 * both; with Too Many Recipe Viewers (JEI's API emulated on EMI) this plugin serves EMI and the JEI half lists no NEI handlers.
 *
 * <p>EMI has no per-item recipe lookup, which NEI and JEI have. A handler that lists nothing on its own (it answers only "recipes of this
 * item" and "uses of this item", as Chisel's or an aspect browser does) is asked for every item of the list once while EMI reloads, and
 * what it answers is registered.
 */
@EmiEntrypoint
public final class LegacyConnectorEmiPlugin implements EmiPlugin {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");
    private static final int HEIGHT = 65;
    /** Per handler time limit of the item-by-item lookup of a handler without a recipe list. */
    private static final long LOOKUP_BUDGET_NANOS = 4_000_000_000L;
    private static final Set<Class<?>> DRAW_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final Set<Class<?>> TOOLTIP_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The side tabs a legacy GUI opens over EMI's panels: what a mod's NEI handler hides, and what the GUI drew beside itself. */
    private static void sidePanels(net.minecraft.client.gui.screens.Screen screen, java.util.function.Consumer<dev.emi.emi.api.widget.Bounds> out) {
        List<int[]> areas = new ArrayList<>();
        if (screen instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen s && s.legacy() != null) {
            areas.addAll(NeiBridge.hiddenPanelAreas(s.legacy(), s.getGuiLeft(), s.getXSize(), s.width, s.height));
            areas.addAll(s.sidePanelAreas());
        } else if (screen instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyHostedScreen s) {
            areas.addAll(s.sidePanelAreas());
        }
        for (int[] a : areas) out.accept(new dev.emi.emi.api.widget.Bounds(a[0], a[1], a[2], a[3]));
    }

    @Override
    public void register(EmiRegistry registry) {
        // buttons legacy mods add to the game's screens (an inventory tab beside the inventory): EMI's panels keep clear of them
        registry.addGenericExclusionArea((screen, out) -> {
            for (int[] a : org.kylebeep.legacyconnector.client.LegacyWidgets.areas(screen)) out.accept(new dev.emi.emi.api.widget.Bounds(a[0], a[1], a[2], a[3]));
            if (NeiBridge.emiNative()) sidePanels(screen, out); // beside the real JEI, EMI asks the JEI half for them
            EmiSpill.areas(screen).forEach(out);
        });
        if (!NeiBridge.emiNative()) return; // the real JEI is installed: EMI shows the JEI half's categories
        NeiBridge.forgetLookups();
        boolean configs = true;
        try {
            NeiBridge.loadConfigs();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("NEI configs could not be loaded for EMI: {}", e.toString());
            configs = false;
        }
        // what NEI plugins hide and add (they do it in their configs, so after those) and subtypes their items stopped listing after init
        EmiList.register(registry);
        registry.addRecipeHandler(org.kylebeep.legacyconnector.LegacyConnector.LEGACY_MENU_1_7_10.get(), new EmiFill());
        registry.addGenericStackProvider((screen, x, y) -> underMouse(screen, x, y));
        if (!configs) return;
        Map<String, EmiRecipeCategory> shown = new java.util.HashMap<>();
        legacyComparisons(registry);
        List<Category> lookupOnly = new ArrayList<>();
        int categories = 0, recipes = 0;
        Map<String, Category> tableGroups = tableGroups();
        Set<String> given = new HashSet<>();
        for (TemplateRecipeHandler handler : NeiBridge.templateHandlers()) {
            given.add(NeiBridge.keyName(handler));
            try {
                List<NeiBridge.Recipe> listed = NeiBridge.recipes(handler);
                Category group = tableGroups.get(NeiBridge.keyName(handler));
                if (group != null && !listed.isEmpty()) {
                    // one of a mod's many tables: its recipes join the mod's crafting category, each with its table(s) under the result
                    if (group.registered == 0) {
                        registry.addCategory(group);
                        categories++;
                        for (ItemStack catalyst : group.catalysts) if (!catalyst.isEmpty()) registry.addWorkstation(group, EmiStack.of(catalyst));
                    }
                    group.registered++;
                    shown.put(NeiBridge.keyName(handler), group);
                    List<ItemStack> tables = NeiBridge.tables(handler);
                    for (NeiBridge.Recipe r : pages(listed)) {
                        registry.addRecipe(new Recipe(group, r, tables));
                        recipes++;
                    }
                    continue;
                }
                Category c = category(handler, listed);
                if (c == null) continue;
                registry.addCategory(c);
                shown.put(NeiBridge.keyName(handler), c);
                categories++;
                for (ItemStack catalyst : c.catalysts) {
                    if (!catalyst.isEmpty()) registry.addWorkstation(c, EmiStack.of(catalyst));
                }
                for (NeiBridge.Recipe r : pages(listed)) {
                    registry.addRecipe(new Recipe(c, r));
                    recipes++;
                }
                if (listed.isEmpty()) lookupOnly.add(c);
            } catch (RuntimeException | LinkageError e) {
                NeiBridge.routeToJei(handler);
                LOG.warn("NEI handler {} could not become an EMI category ({}); it is shown through the JEI plugin (Too Many Recipe Viewers) instead",
                        handler.getClass().getName(), e.toString());
            }
        }
        // legacy workbenches (automatic, advanced) craft the crafting-table recipes
        try {
            for (ItemStack station : org.kylebeep.legacyconnector.v1_7_10.bridge.CraftingStations.find(legacyconnector.v1_7_10.codechicken.nei.ItemList.items)) {
                registry.addWorkstation(VanillaEmiRecipeCategories.CRAFTING, EmiStack.of(station));
            }
            // powered furnaces smelt everything the furnace list holds
            for (ItemStack smelter : org.kylebeep.legacyconnector.v1_7_10.bridge.CraftingStations.findSmelters(legacyconnector.v1_7_10.codechicken.nei.ItemList.items)) {
                registry.addWorkstation(VanillaEmiRecipeCategories.SMELTING, EmiStack.of(smelter));
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not list the legacy crafting stations: {}", e.toString());
        }
        NeiBridge.emiPluginRan();
        NeiBridge.lookupOpener = EmiViewer::show;
        NeiBridge.viewer = new EmiViewer(shown, given);
        if (!lookupOnly.isEmpty()) registry.addDeferredRecipes(add -> lookupRecipes(lookupOnly, add));
        LOG.info("NEI -> EMI: {} categories, {} recipes ({} handlers answer only item lookups)", categories, recipes, lookupOnly.size());
    }

    /**
     * Legacy items of one kind often differ only in their legacy metadata (and NBT): EMI compares them by it, as the JEI half's subtype
     * interpreter does, so a recipe for one subtype is not shown for the others.
     */
    private static void legacyComparisons(EmiRegistry registry) {
        Comparison byMeta = Comparison.compareData(s -> org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder.recipeSubtype(s.getItemStack()));
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder) registry.setDefaultComparison(item, byMeta);
        }
    }

    /** The pages of a handler's recipes ({@link RecipeGroups}); a recipe EMI is going to leave out does not join one. */
    private static List<NeiBridge.Recipe> pages(List<NeiBridge.Recipe> recipes) {
        List<NeiBridge.Recipe> pages = RecipeGroups.pages(recipes, EmiSteps::disabled);
        if (pages.size() < recipes.size()) LOG.info("NEI handler {}: {} recipes on {} pages (recipes that differ by one item share one)",
                recipes.get(0).handler().getClass().getName(), recipes.size(), pages.size());
        return pages;
    }

    /** Fluid gauges a legacy GUI draws, and what an NEI object handler shows under the mouse: EMI's keys on them, as on a slot. */
    private static dev.emi.emi.api.stack.EmiStackInteraction underMouse(net.minecraft.client.gui.screens.Screen screen, int x, int y) {
        List<org.kylebeep.legacyconnector.compat.nei.GuiIngredients.Found> found = List.of();
        if (screen instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen s) {
            found = org.kylebeep.legacyconnector.compat.nei.GuiIngredients.under(s.legacy(), s.getGuiLeft(), s.getGuiTop(), x, y);
        } else if (screen instanceof org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122 s) {
            found = org.kylebeep.legacyconnector.compat.nei.GuiIngredients.under1122(s.legacy(), s.getGuiLeft(), s.getGuiTop(), x, y);
        }
        for (var f : found) {
            EmiStack stack = EmiViewer.stack(f.ingredient());
            // not clickable: a click on a gauge is the GUI's own
            if (!stack.isEmpty()) return new dev.emi.emi.api.stack.EmiStackInteraction(stack, null, false);
        }
        return dev.emi.emi.api.stack.EmiStackInteraction.EMPTY;
    }

    /** The recipes of handlers without a list of their own: every item of the list asked once ("recipes of", then "uses of" when nothing makes it). */
    private static void lookupRecipes(List<Category> handlers, java.util.function.Consumer<EmiRecipe> add) {
        List<ItemStack> items = new ArrayList<>();
        try {
            for (var legacy : legacyconnector.v1_7_10.codechicken.nei.ItemList.items) {
                if (legacy == null) continue;
                ItemStack modern = legacy.mcc$modern();
                if (!modern.isEmpty()) items.add(modern);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("NEI item list unavailable for EMI lookups: {}", e.toString());
            return;
        }
        for (Category c : handlers) {
            long start = System.nanoTime();
            Set<Object> seen = new HashSet<>();
            List<NeiBridge.Recipe> found = new ArrayList<>();
            boolean cut = false;
            for (boolean usage : new boolean[] {false, true}) {
                if (usage && !found.isEmpty()) break; // the crafting side already gave this handler's recipes
                for (ItemStack stack : items) {
                    if (System.nanoTime() - start > LOOKUP_BUDGET_NANOS) {
                        cut = true;
                        break;
                    }
                    for (NeiBridge.Recipe r : NeiBridge.lookup(c.handler, stack, usage)) {
                        if (seen.add(key(r))) found.add(r);
                    }
                }
                if (cut) break;
            }
            for (NeiBridge.Recipe r : pages(found)) add.accept(new Recipe(c, r));
            if (cut) LOG.warn("NEI handler {} answered item lookups too slowly; EMI shows the {} recipes found in {} s", c.handler.getClass().getName(), found.size(),
                    LOOKUP_BUDGET_NANOS / 1_000_000_000L);
            else LOG.debug("NEI handler {}: {} recipes from item lookups", c.handler.getClass().getName(), found.size());
        }
    }

    /** What a page shows, the stacks' data included: jars of two essences have a page each. */
    static Object key(NeiBridge.Recipe r) {
        List<Object> data = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (var group : List.of(r.inputs(), r.outputs(), r.others())) {
            for (NeiBridge.Slot s : group) {
                sb.append(s.x()).append(',').append(s.y()).append(':');
                for (ItemStack st : s.stacks()) {
                    sb.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem())).append('@')
                            .append(st.get(CompatComponents.legacyMeta())).append('x').append(st.getCount()).append(';');
                    data.add(NeiBridge.data(st));
                }
                for (var f : s.fluids()) sb.append(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid())).append('x').append(f.getAmount()).append(';');
                sb.append('|');
            }
            sb.append('/');
        }
        return List.of(sb.toString(), data);
    }

    /** A mod with at least this many table categories of its own shows them as one ("LOTR Crafting"). */
    private static final int TABLE_GROUP_MIN = 3;

    /**
     * A mod with many crafting tables of its own (The Lord of the Rings' fifty faction tables) would fill the category tabs with one tab per
     * table: their recipes become one category per mod, "<mod> Crafting", with every table as a workstation and each recipe's own table(s)
     * shown under its result. Keyed by handler key name; a mod with fewer tables keeps a category per table.
     */
    private static Map<String, Category> tableGroups() {
        Map<String, List<TemplateRecipeHandler>> byMod = new java.util.LinkedHashMap<>();
        for (TemplateRecipeHandler handler : NeiBridge.templateHandlers()) {
            try {
                List<ItemStack> tables = NeiBridge.tables(handler);
                if (tables == null || tables.isEmpty()) continue;
                String ns = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(tables.get(0).getItem()).getNamespace();
                byMod.computeIfAbsent(ns, k -> new ArrayList<>()).add(handler);
            } catch (RuntimeException | LinkageError e) {
                // stays a category of its own
            }
        }
        Map<String, Category> out = new java.util.HashMap<>();
        for (var e : byMod.entrySet()) {
            if (e.getValue().size() < TABLE_GROUP_MIN) continue;
            TemplateRecipeHandler first = e.getValue().get(0);
            List<ItemStack> all = new ArrayList<>();
            int height = HEIGHT;
            for (TemplateRecipeHandler h : e.getValue()) {
                for (ItemStack t : NeiBridge.tables(h)) if (all.stream().noneMatch(x -> ItemStack.isSameItemSameComponents(x, t))) all.add(t.copyWithCount(1));
                try {
                    List<NeiBridge.Recipe> listed = NeiBridge.recipes(h);
                    NeiBridge.measurePageStep(h, listed);
                    PageSize.listed(h, listed);
                    height = Math.max(height, height(h, listed));
                    for (NeiBridge.Recipe r : listed) height = Math.max(height, tableRowY(r) + 18);
                } catch (RuntimeException | LinkageError ignored) {
                    // the standard height
                }
            }
            String mod = NeiBridge.modNameOf(first);
            Component title = Component.literal((mod != null ? mod : e.getKey()) + " Crafting");
            Category group = new Category(ResourceLocation.fromNamespaceAndPath(e.getKey(), "nei_tables"), EmiStack.of(all.get(0)), title, first, all, height);
            for (TemplateRecipeHandler h : e.getValue()) out.put(NeiBridge.keyName(h), group);
            LOG.info("NEI -> EMI: {} table categories of {} shown as one, \"{}\"", e.getValue().size(), e.getKey(), title.getString());
        }
        return out;
    }

    /** Where a grouped recipe's table row goes: under its first result. */
    private static int tableRowY(NeiBridge.Recipe r) {
        if (r.outputs().isEmpty()) return 0;
        return r.outputs().get(0).y() - NeiBridge.pageShift(r) + 18;
    }

    private static Category category(TemplateRecipeHandler handler, List<NeiBridge.Recipe> recipes) {
        NeiBridge.Presentation shown = NeiBridge.present(handler, recipes);
        if (!shown.listed()) return null;
        NeiBridge.measurePageStep(handler, recipes);
        PageSize.listed(handler, recipes);
        String path = "nei_" + NeiBridge.keyName(handler).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        ItemStack iconStack = !shown.catalysts().isEmpty() ? shown.catalysts().get(0)
                : !recipes.isEmpty() && !recipes.get(0).outputs().isEmpty() && !recipes.get(0).outputs().get(0).stacks().isEmpty()
                ? recipes.get(0).outputs().get(0).stacks().get(0)
                : new ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE);
        return new Category(ResourceLocation.fromNamespaceAndPath(shown.namespace(), path), EmiStack.of(iconStack), Component.literal(shown.title()),
                handler, shown.catalysts(), height(handler, recipes));
    }

    private static int height(TemplateRecipeHandler handler, List<NeiBridge.Recipe> recipes) {
        int height = HEIGHT;
        try {
            if (handler.recipiesPerPage() <= 1) height = 2 * HEIGHT;
        } catch (RuntimeException | LinkageError e) {
            // the standard recipe height
        }
        for (NeiBridge.Recipe recipe : recipes) {
            for (NeiBridge.Slot slot : recipe.inputs()) height = Math.max(height, slot.y() - NeiBridge.pageShift(recipe) + 28);
            for (NeiBridge.Slot slot : recipe.outputs()) height = Math.max(height, slot.y() - NeiBridge.pageShift(recipe) + 28);
            for (NeiBridge.Slot slot : recipe.others()) height = Math.max(height, slot.y() - NeiBridge.pageShift(recipe) + 28);
        }
        return height;
    }

    private static final class Category extends EmiRecipeCategory {
        final Component title;
        final TemplateRecipeHandler handler;
        final List<ItemStack> catalysts;
        final int height;
        /** Handlers whose recipes joined this category (a mod's table group). */
        int registered;

        Category(ResourceLocation id, EmiStack icon, Component title, TemplateRecipeHandler handler, List<ItemStack> catalysts, int height) {
            super(id, icon);
            this.title = title;
            this.handler = handler;
            this.catalysts = catalysts;
            this.height = height;
        }

        @Override
        public Component getName() {
            return title;
        }
    }

    private static EmiIngredient ingredient(NeiBridge.Slot s) {
        List<EmiStack> stacks = new ArrayList<>();
        for (ItemStack st : s.stacks()) stacks.add(EmiStack.of(st));
        for (var f : s.fluids()) stacks.add(NeoForgeEmiStack.of(f));
        return stacks.size() == 1 ? stacks.get(0) : EmiIngredient.of(stacks);
    }

    static final class Recipe implements EmiRecipe, EmiSpill.AtEdge {
        private final Category category;
        private final NeiBridge.Recipe recipe;
        private final List<EmiIngredient> inputs = new ArrayList<>();
        private final List<EmiStack> outputs = new ArrayList<>();
        private final List<EmiIngredient> catalysts = new ArrayList<>();

        /** The tables this recipe is made at, shown under its result (a mod's table group); empty otherwise. */
        private final List<ItemStack> tables;
        /** What the page needs, once EMI asked for it. */
        private PageSize.Size size;

        Recipe(Category category, NeiBridge.Recipe recipe) {
            this(category, recipe, null);
        }

        Recipe(Category category, NeiBridge.Recipe recipe, List<ItemStack> tables) {
            this.category = category;
            this.recipe = recipe;
            this.tables = tables == null ? List.of() : tables;
            for (NeiBridge.Slot s : recipe.inputs()) inputs.add(ingredient(s));
            for (NeiBridge.Slot s : recipe.outputs()) {
                // a group's results each with their own data (as an ingredient EMI may take them for a tag of plain items)
                if (recipe.variants() != null && recipe.variants().output() >= 0) for (ItemStack st : s.stacks()) outputs.add(EmiStack.of(st));
                else outputs.addAll(ingredient(s).getEmiStacks());
            }
            // what a machine merely needs or shows (fuel, a catalyst): shown, and found under its "uses" as the JEI half does
            for (NeiBridge.Slot s : recipe.others()) catalysts.add(ingredient(s));
        }

        /** The recipe the page shows: its own, or of a page of several the one shown now. */
        NeiBridge.Recipe shown() {
            RecipeGroups.Variants v = recipe.variants();
            if (v == null) return recipe;
            int asked = EmiSteps.askedFor(v);
            return v.members().get(asked >= 0 ? asked : EmiSteps.now(v.members().size()));
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return category;
        }

        @Override
        public ResourceLocation getId() {
            return recipe.id();
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return catalysts;
        }

        @Override
        public List<EmiStack> getOutputs() {
            return outputs;
        }

        @Override
        public int getDisplayWidth() {
            return expected().size(size().width());
        }

        @Override
        public int getDisplayHeight() {
            return expected().size(height());
        }

        /** How EMI will show the page. */
        private PageFit expected() {
            return EmiPageFit.expected(category, size().width(), height());
        }

        @Override
        public int startsAt(int x, int edge) {
            return PageSize.torn(recipe) ? PageSize.atEdge(edge, expected()) : x;
        }

        /** What the page needs. */
        private int height() {
            return PageSize.torn(recipe) ? size().height() : Math.max(category.height + PageSize.top(recipe), size().height());
        }

        /** How the page is shown since it was opened last. */
        private PageFit fit = PageFit.FULL;

        PageFit fit() {
            return fit;
        }

        private PageSize.Size size() {
            PageSize.Size known = size;
            if (known != null) return known;
            known = PageSize.of(recipe);
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) size = known;
            return known;
        }

        /** Not for a page of several results: EMI would count the results of the others as left over from each craft. */
        @Override
        public boolean supportsRecipeTree() {
            return (recipe.variants() == null || recipe.variants().output() < 0) && !inputs.isEmpty() && !outputs.isEmpty();
        }

        /**
         * NEI's GuiRecipe drew the handler's background and foreground at the recipe's origin and the stacks on top; EMI's widgets are drawn
         * in the order added, relative to the recipe's origin. A slot sits one pixel up and left of its item, as EMI's 18-pixel slot frames do.
         */
        @Override
        public void addWidgets(WidgetHolder widgets) {
            RecipeGroups.Variants v = recipe.variants();
            // the page of one recipe, or of the one of the group that is shown now: the one the screen was opened for, else each in turn
            int asked = v == null ? -1 : EmiSteps.askedFor(v);
            java.util.function.IntSupplier step = v == null ? () -> 0 : asked >= 0 ? () -> asked : () -> EmiSteps.now(v.members().size());
            java.util.function.Supplier<NeiBridge.Recipe> now = v == null ? () -> recipe : () -> v.members().get(step.getAsInt());
            TemplateRecipeHandler h = recipe.handler();
            int width = widgets.getWidth(), height = widgets.getHeight();
            // EMI asked for the sizes of a whole tab before, which are those of pages laid out alike; this one may need more, and then goes into its room smaller
            size = PageSize.exact(recipe);
            PageFit fit = EmiPageFit.of(widgets, size().width(), height());
            this.fit = fit;
            org.kylebeep.legacyconnector.compat.nei.PageSpill.show(this, PageSize.spill(recipe, size().width(), height(), fit));
            widgets.addDrawable(0, 0, width, height, (graphics, mouseX, mouseY, delta) -> {
                fit.push(graphics);
                try {
                    draw(now.get(), graphics, fit.x(mouseX), fit.y(mouseY));
                } finally {
                    graphics.pose().popPose();
                }
            });
            RecipeGroupName name = v == null ? null : RecipeGroupName.of(v);
            for (int i = 0; i < recipe.inputs().size(); i++) {
                if (v != null && v.inputs().contains(i)) groupSlot(widgets, recipe.inputs().get(i), step, name);
                else slot(widgets, recipe.inputs().get(i), false);
            }
            for (int i = 0; i < recipe.outputs().size(); i++) {
                if (v != null && i == v.output()) groupSlot(widgets, recipe.outputs().get(i), step, name).recipeContext(this);
                else slot(widgets, recipe.outputs().get(i), true);
            }
            for (NeiBridge.Slot s : recipe.others()) slot(widgets, s, false).catalyst(true);
            if (!tables.isEmpty() && !recipe.outputs().isEmpty()) {
                // the table(s) this recipe is made at, under its result (cycling when several tables share the list)
                List<EmiStack> stations = new ArrayList<>();
                for (ItemStack t : tables) stations.add(EmiStack.of(t));
                NeiBridge.Slot out = recipe.outputs().get(0);
                widgets.add(new FitSlot(stations.size() == 1 ? stations.get(0) : EmiIngredient.of(stations), out.x() - PageSize.x(recipe) - 1, tableRowY(recipe) + PageSize.top(recipe) - 1, fit)).catalyst(true);
            }
            if (h != null) widgets.add(new PageInputWidget(now, width, height, fit, (mouseX, mouseY) -> tooltip(now.get(), mouseX, mouseY)));
            if (h == null) return;
            var shown = OverlayFill.Page.of(now.get());
            var buttons = PageButtons.added(PageButtons.openGui(), shown, size().width(), height());
            for (int i = 0; i < buttons.size(); i++) widgets.add(new PageButtonWidget(buttons.get(i), i, shown.frameX(), shown.frameY(), fit));
        }

        private SlotWidget slot(WidgetHolder widgets, NeiBridge.Slot s, boolean output) {
            int x = s.x() - PageSize.x(recipe) - 1, y = s.y() - PageSize.y(recipe) - 1;
            var tank = SlotExtras.tank(recipe, s);
            SlotWidget slot = widgets.add(tank == null ? new PageSlot(ingredient(s), recipe, s, x, y).fit(fit) : new PageTank(ingredient(s), recipe, s, tank, x, y).fit(fit))
                    .drawBack(false); // the handler's background has the slot
            return output ? slot.recipeContext(this) : slot;
        }

        private SlotWidget groupSlot(WidgetHolder widgets, NeiBridge.Slot s, java.util.function.IntSupplier step, RecipeGroupName name) {
            List<EmiStack> stacks = new ArrayList<>(s.stacks().size());
            for (ItemStack st : s.stacks()) stacks.add(EmiStack.of(st));
            return widgets.add(new GroupSlot(ingredient(s), recipe, s, stacks, step, name, s.x() - PageSize.x(recipe) - 1, s.y() - PageSize.y(recipe) - 1).fit(fit)).drawBack(false);
        }

        private static void draw(NeiBridge.Recipe recipe, net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY) {
            TemplateRecipeHandler h = recipe.handler();
            if (h == null) return;
            h.cycleticks = (int) (net.minecraft.Util.getMillis() / 50L);
            int left = PageSize.x(recipe), shift = PageSize.y(recipe);
            graphics.pose().pushPose();
            graphics.pose().translate((float) -left, (float) -shift, 0.0F);
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginGui(graphics);
            org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.begin();
            try {
                new RecipeScreen(h, recipe.index(), mouseX + left, mouseY + shift).draw(h, recipe.index());
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.failed();
                if (DRAW_FAILED.add(h.getClass())) LOG.warn("NEI handler {} failed to draw a recipe: {}", h.getClass().getName(), e.toString());
            } finally {
                NeiBridge.drawn(recipe, org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.end());
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
                graphics.pose().popPose();
            }
        }

        private static List<ClientTooltipComponent> tooltip(NeiBridge.Recipe recipe, int mouseX, int mouseY) {
            TemplateRecipeHandler h = recipe.handler();
            try {
                int mx = mouseX + PageSize.x(recipe), my = mouseY + PageSize.y(recipe);
                List<String> tips = org.kylebeep.legacyconnector.compat.nei.SlotExtras.pageTooltip(recipe, mx, my);
                if (tips.isEmpty()) return List.of();
                return org.kylebeep.legacyconnector.compat.nei.TipLines.components(tips);
            } catch (RuntimeException | LinkageError e) {
                if (TOOLTIP_FAILED.add(h.getClass())) LOG.warn("NEI handler {} failed to give a tooltip: {}", h.getClass().getName(), e.toString());
                return List.of();
            }
        }
    }
}
