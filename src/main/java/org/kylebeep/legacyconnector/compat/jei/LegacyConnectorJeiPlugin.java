package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.PageInput;
import org.kylebeep.legacyconnector.compat.nei.PageFit;
import org.kylebeep.legacyconnector.compat.nei.PageSize;
import org.kylebeep.legacyconnector.compat.nei.RecipeGroupName;
import org.kylebeep.legacyconnector.compat.nei.RecipeGroups;
import org.kylebeep.legacyconnector.compat.nei.RecipeScreen;
import org.kylebeep.legacyconnector.compat.nei.SlotExtras;
import org.kylebeep.legacyconnector.compat.nei.TechnicalItems;

/**
 * NEI -> JEI bridge, JEI half: every legacy NEI recipe handler becomes a JEI category showing its recipes as NEI drew them
 * (the handler's own {@code drawBackground}/{@code drawForeground}: machine picture, gauges, progress bars, text), with the
 * item slots where the handler put them. Items hidden through NEI are hidden.
 */
@JeiPlugin
public final class LegacyConnectorJeiPlugin implements IModPlugin {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/NEI");
    /** NEI's recipe area: two recipes of 65 pixels a page; a handler showing one recipe a page has the height of both. */
    private static final int HEIGHT = 65;
    /** Handlers whose drawing threw (logged once each). */
    private static final java.util.Set<Class<?>> DRAW_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<Class<?>> TOOLTIP_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final List<Category> categories = new ArrayList<>();

    @Override
    public ResourceLocation getPluginUid() {
        return JeiNames.plugin("nei_bridge");
    }

    /**
     * Legacy items of one kind often differ only in their NBT (a filled bucket, a configured part): without this JEI
     * collapses them into one ingredient and reports the rest as duplicates. In the ingredient list NBT and damage tell them
     * apart ({@link ListedSubtypes}); when matching recipes only the legacy metadata does, so changing NBT (charge, damage) cannot break a lookup.
     */
    @Override
    public void registerItemSubtypes(mezz.jei.api.registration.ISubtypeRegistration registration) {
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (!(item instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder)) continue;
            registration.registerSubtypeInterpreter(item, (stack, context) -> {
                if (context == mezz.jei.api.ingredients.subtypes.UidContext.Ingredient) return ListedSubtypes.of(stack);
                Integer meta = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder.recipeSubtype(stack);
                return meta == null ? mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE : "#" + meta;
            });
        }
    }

    /**
     * A legacy fluid whose stacks carry a tag (Thermal's potion fluid keeps the potion in it) is one ingredient per tag: without this JEI folds
     * every potion into one fluid ingredient, shows them cycling on one page and answers "recipes for this potion" with all of them.
     */
    @Override
    public <T> void registerFluidSubtypes(mezz.jei.api.registration.ISubtypeRegistration registration, mezz.jei.api.helpers.IPlatformFluidHelper<T> helper) {
        java.util.Set<net.minecraft.world.level.material.Fluid> placeholders = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        try {
            for (var stack : Jei1122Bridge.untaggedStackDependentFluids()) placeholders.add(stack.getFluid());
        } catch (RuntimeException | LinkageError e) {
            // no placeholders: their bare stacks keep the plain uid
        }
        for (net.minecraft.world.level.material.Fluid fluid : net.minecraft.core.registries.BuiltInRegistries.FLUID) {
            if (!(fluid instanceof net.minecraft.world.level.material.FlowingFluid) && !fluid.isSource(fluid.defaultFluidState())) continue;
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.legacyOf(fluid) == null) continue;
            boolean placeholder = placeholders.contains(fluid);
            try {
                registration.registerSubtypeInterpreter(mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK, fluid,
                        (net.neoforged.neoforge.fluids.FluidStack stack, mezz.jei.api.ingredients.subtypes.UidContext context) -> {
                            var custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                            return fluidSubtype(placeholder, custom == null || custom.isEmpty() ? null : custom.copyTag().toString());
                        });
            } catch (IllegalArgumentException alreadyRegistered) {
                // another mod's plugin interpreted this fluid first
            }
        }
    }

    /** Subtype data of the bare stack of a placeholder fluid (see {@link #fluidSubtype}). */
    static final String UNTAGGED = "untagged";

    /**
     * The subtype of a legacy fluid stack: its tag, or nothing. The bare stack of a placeholder fluid (one that exists only with a tag, Thermal's
     * potion fluid) gets a subtype of its own: JEI's uid of a stack without subtype is the fluid itself, which is also the grouping uid of every
     * tagged stack of that fluid, so hiding the bare placeholder hid every potion with it (the Fluid Transposer's bottle fills, #311).
     */
    static String fluidSubtype(boolean placeholder, String tag) {
        if (tag != null) return tag;
        return placeholder ? UNTAGGED : mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE;
    }

    /** Further names mods gave to stacks for the search ({@code API.setAliases}). */
    @Override
    public void registerIngredientAliases(mezz.jei.api.registration.IIngredientAliasRegistration registration) {
        if (NeiBridge.emiNative()) return;
        NeiBridge.loadConfigs();
        NeiBridge.aliases().forEach((stack, names) -> registration.addAliases(VanillaTypes.ITEM_STACK, stack, names));
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        categories.clear();
        // the EMI plugin shows the NEI handlers (compat.emi.LegacyConnectorEmiPlugin); this side only those it could not take (NeiBridge.routeToJei)
        boolean emi = NeiBridge.emiNative();
        if (emi && !NeiBridge.hasEmiPluginRun()) {
            LOG.warn("JEI plugins ran before EMI's: the NEI handlers are shown by EMI only");
            return;
        }
        if (!emi) NeiBridge.forgetLookups(); // beside EMI, its plugin did it
        NeiBridge.loadConfigs();
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        java.util.Set<String> paths = new java.util.HashSet<>();
        for (TemplateRecipeHandler handler : NeiBridge.templateHandlers()) {
            if (emi && !NeiBridge.routedToJei(handler)) continue;
            try {
                List<NeiBridge.Recipe> recipes = NeiBridge.recipes(handler);
                String path = "nei_" + NeiBridge.keyName(handler).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
                while (!paths.add(path)) path += "_"; // names that only differ in signs
                // under the mod's namespace (JEI names a category's mod after it), with the mod's machine as icon and catalyst
                NeiBridge.Presentation shown = NeiBridge.present(handler, recipes);
                if (!shown.listed()) continue;
                RecipeType<NeiBridge.Recipe> type = RecipeType.create(JeiNames.category(shown.namespace()), path, NeiBridge.Recipe.class);
                net.minecraft.world.item.ItemStack iconStack = !shown.catalysts().isEmpty() ? shown.catalysts().get(0)
                        : !recipes.isEmpty() && !recipes.get(0).outputs().isEmpty() && !recipes.get(0).outputs().get(0).stacks().isEmpty()
                        ? recipes.get(0).outputs().get(0).stacks().get(0)
                        : new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE);
                IDrawable icon = gui.createDrawableItemStack(iconStack);
                NeiBridge.measurePageStep(handler, recipes);
                PageSize.listed(handler, recipes);
                categories.add(new Category(type, Component.literal(shown.title()), new PageSize.Frame(height(handler, recipes), recipes), icon, recipes, handler, shown.catalysts()));
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("NEI handler {} could not become a JEI category: {}", handler.getClass().getName(), e.toString());
            }
        }
        if (!categories.isEmpty()) registration.addRecipeCategories(categories.toArray(new IRecipeCategory[0])); // JEI rejects an empty list
    }

    private static int height(TemplateRecipeHandler handler, List<NeiBridge.Recipe> recipes) {
        int height = HEIGHT;
        try {
            if (handler.recipiesPerPage() <= 1) height = 2 * HEIGHT;
        } catch (RuntimeException | LinkageError e) {
            // use the standard recipe height
        }
        // Extra output rows need room for their slots and the labels a handler draws underneath them.
        for (NeiBridge.Recipe recipe : recipes) {
            int shift = NeiBridge.pageShift(recipe);
            for (NeiBridge.Slot slot : recipe.inputs()) height = Math.max(height, slot.y() - shift + 28);
            for (NeiBridge.Slot slot : recipe.outputs()) height = Math.max(height, slot.y() - shift + 28);
            for (NeiBridge.Slot slot : recipe.others()) height = Math.max(height, slot.y() - shift + 28);
        }
        return height;
    }

    /** What mods registered with NEI to move a recipe into their GUI. */
    @Override
    public void registerRecipeTransferHandlers(mezz.jei.api.registration.IRecipeTransferRegistration registration) {
        if (NeiBridge.emiNative()) return;
        List<RecipeType<NeiBridge.Recipe>> types = new ArrayList<>();
        for (Category c : categories) types.add(c.type);
        NeiTransfer.register(registration, types, (recipe, slots) -> shown(recipe, () -> slots.findSlotByName(GROUP_SLOT)));
    }

    /** The machines that run each category's recipes (JEI lists them beside the category and under the machine's uses). */
    @Override
    public void registerRecipeCatalysts(mezz.jei.api.registration.IRecipeCatalystRegistration registration) {
        for (Category c : categories) {
            for (net.minecraft.world.item.ItemStack catalyst : c.catalysts) {
                try {
                    registration.addRecipeCatalyst(catalyst, c.type);
                } catch (RuntimeException e) {
                    LOG.debug("JEI refused catalyst {} of {}: {}", catalyst, c.type.getUid(), e.toString());
                }
            }
        }
        // legacy workbenches (automatic, advanced) craft the crafting-table recipes: their uses list them, as a crafting table's do
        if (NeiBridge.emiNative()) return;
        try {
            for (net.minecraft.world.item.ItemStack station : org.kylebeep.legacyconnector.v1_7_10.bridge.CraftingStations.find(
                    legacyconnector.v1_7_10.codechicken.nei.ItemList.items)) {
                registration.addRecipeCatalyst(station, mezz.jei.api.constants.RecipeTypes.CRAFTING);
            }
            // powered furnaces (RedPower's Blulectric Furnace) smelt everything the furnace list holds
            for (net.minecraft.world.item.ItemStack smelter : org.kylebeep.legacyconnector.v1_7_10.bridge.CraftingStations.findSmelters(
                    legacyconnector.v1_7_10.codechicken.nei.ItemList.items)) {
                registration.addRecipeCatalyst(smelter, mezz.jei.api.constants.RecipeTypes.SMELTING);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not list the legacy crafting stations: {}", e.toString());
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        for (Category c : categories) if (!c.recipes.isEmpty()) registration.addRecipes(c.type, pages(c.recipes));
    }

    /**
     * The pages of a handler's recipes ({@link RecipeGroups}). An item hidden from recipe viewers does not join one: JEI and EMI leave out what
     * shows it, and the rest of the page must not go with it.
     */
    private static List<NeiBridge.Recipe> pages(List<NeiBridge.Recipe> recipes) {
        List<NeiBridge.Recipe> pages = RecipeGroups.pages(recipes, s -> s.is(HIDDEN));
        if (pages.size() < recipes.size()) LOG.debug("NEI handler {}: {} recipes on {} pages (recipes that differ by one item share one)",
                recipes.get(0).handler().getClass().getName(), recipes.size(), pages.size());
        return pages;
    }

    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> HIDDEN = net.minecraft.tags.ItemTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "hidden_from_recipe_viewers"));

    /** The name of a grouped page's slot that steps through the items. */
    private static final String GROUP_SLOT = "legacyconnector_group";
    /** With the number of the slot in the handler's lists: its name for JEI. */
    private static final String SLOT = "legacyconnector_slot_";

    /** The recipe a page shows now: its own, or of a grouped page the one whose item its slot shows. */
    private static NeiBridge.Recipe shown(NeiBridge.Recipe page, java.util.function.Supplier<java.util.Optional<? extends mezz.jei.api.gui.ingredient.IRecipeSlotView>> slot) {
        RecipeGroups.Variants v = page.variants();
        if (v == null) return page;
        int at = -1;
        try {
            // with EMI the page is drawn by EMI's JEI support, which draws the slots itself and hands over JEI's, which show another item
            if (net.neoforged.fml.ModList.get().isLoaded("emi")) at = org.kylebeep.legacyconnector.compat.emi.EmiSteps.shownByJemi(v);
            else at = slot.get().flatMap(mezz.jei.api.gui.ingredient.IRecipeSlotView::getDisplayedItemStack).map(v::indexOf).orElse(-1);
        } catch (RuntimeException | LinkageError e) {
            // a viewer that cannot say what it shows: the first recipe
        }
        return v.members().get(Math.max(0, at));
    }

    /** NEI asked its handlers per item ("recipes of this", "uses of this"); JEI does the same through this plugin. */
    @Override
    public void registerAdvanced(mezz.jei.api.registration.IAdvancedRegistration registration) {
        try {
            JeiPageButtons.register(registration, (recipe, slots) -> shown(recipe, () -> slots.findSlotByName(GROUP_SLOT)));
        } catch (LinkageError e) {
            LOG.info("This version of JEI takes no buttons beside a recipe; those of NEI add-ons are left out");
        }
        registration.addRecipeManagerPlugin(new mezz.jei.api.recipe.advanced.IRecipeManagerPlugin() {
            @Override
            public <V> List<RecipeType<?>> getRecipeTypes(mezz.jei.api.recipe.IFocus<V> focus) {
                List<RecipeType<?>> out = new ArrayList<>();
                if (focus.getRole() != RecipeIngredientRole.INPUT && focus.getRole() != RecipeIngredientRole.OUTPUT) return out;
                for (Category c : categories) if (!lookupFor(c, focus).isEmpty()) out.add(c.type);
                return out;
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T, V> List<T> getRecipes(IRecipeCategory<T> category, mezz.jei.api.recipe.IFocus<V> focus) {
                if (!(category instanceof Category c)) return List.of();
                if (focus.getRole() != RecipeIngredientRole.INPUT && focus.getRole() != RecipeIngredientRole.OUTPUT) return List.of();
                return (List<T>) pages(lookupFor(c, focus));
            }

            @Override
            public <T> List<T> getRecipes(IRecipeCategory<T> category) {
                return List.of();
            }
        });
    }

    /** The handler's lookup for the focused item or fluid. */
    private static List<NeiBridge.Recipe> lookupFor(Category c, mezz.jei.api.recipe.IFocus<?> focus) {
        boolean usage = focus.getRole() == RecipeIngredientRole.INPUT;
        Object value = focus.getTypedValue().getIngredient();
        if (value instanceof net.neoforged.neoforge.fluids.FluidStack fluid) return NeiBridge.lookupFluid(c.handler, fluid, usage);
        net.minecraft.world.item.ItemStack stack = stackOf(focus);
        return stack == null ? List.of() : lookupBeyondRegistered(c, stack, usage);
    }

    /** The handler's item lookup minus the recipes JEI lists itself from the category's registered recipes (those would show twice). */
    private static List<NeiBridge.Recipe> lookupBeyondRegistered(Category c, net.minecraft.world.item.ItemStack stack, boolean usage) {
        return NeiBridge.withoutRegistered(NeiBridge.lookup(c.handler, stack, usage), c.recipes, stack, usage);
    }

    private static net.minecraft.world.item.ItemStack stackOf(mezz.jei.api.recipe.IFocus<?> focus) {
        Object value = focus.getTypedValue().getIngredient();
        return value instanceof net.minecraft.world.item.ItemStack s ? s : null;
    }

    /** NEI's drag and drop onto a legacy GUI: each of its slots is a place to let an item from JEI's list go, where a mod's NEI handler takes drops. */
    private static final class NeiDrops implements mezz.jei.api.gui.handlers.IGhostIngredientHandler<org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen screen,
                mezz.jei.api.ingredients.ITypedIngredient<I> ingredient, boolean doStart) {
            List<Target<I>> out = new ArrayList<>();
            var legacy = screen.legacy();
            if (legacy == null || ingredient.getItemStack().isEmpty() || !NeiBridge.takesDrops()) return out;
            for (Object o : legacy.inventorySlots.inventorySlots) {
                var slot = (legacyconnector.v1_7_10.net.minecraft.inventory.Slot) o;
                int x = screen.getGuiLeft() + slot.xDisplayPosition - 1, y = screen.getGuiTop() + slot.yDisplayPosition - 1;
                var area = new net.minecraft.client.renderer.Rect2i(x, y, 18, 18);
                out.add(new Target<I>() {
                    @Override
                    public net.minecraft.client.renderer.Rect2i getArea() {
                        return area;
                    }

                    @Override
                    public void accept(I value) {
                        if (value instanceof net.minecraft.world.item.ItemStack stack) {
                            NeiBridge.dropped(legacy, area.getX() + 9, area.getY() + 9,
                                    legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack.copy()));
                        }
                    }
                });
            }
            return out;
        }

        @Override
        public void onComplete() {
        }
    }

    /** JEI keeps its item list out of the side tabs that open over it: what a mod's NEI handler hides, and what the GUI drew beside itself. */
    @Override
    public void registerGuiHandlers(mezz.jei.api.registration.IGuiHandlerRegistration registration) {
        // buttons legacy mods add to the game's screens (an inventory tab beside the inventory): JEI's panels keep clear of them
        registration.addGlobalGuiHandler(new mezz.jei.api.gui.handlers.IGlobalGuiHandler() {
            @Override
            public java.util.Collection<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas() {
                List<net.minecraft.client.renderer.Rect2i> out = new java.util.ArrayList<>();
                for (int[] a : org.kylebeep.legacyconnector.client.LegacyWidgets.areas(net.minecraft.client.Minecraft.getInstance().screen)) {
                    out.add(new net.minecraft.client.renderer.Rect2i(a[0], a[1], a[2], a[3]));
                }
                if (jeiRuntime != null && net.minecraft.client.Minecraft.getInstance().screen == (Object) jeiRuntime.getRecipesGui()) out.addAll(JeiSpill.areas());
                return out;
            }
        });
        registration.addGuiContainerHandler(org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen.class,
                new mezz.jei.api.gui.handlers.IGuiContainerHandler<org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen>() {
                    @Override
                    public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen screen) {
                        List<net.minecraft.client.renderer.Rect2i> out = new ArrayList<>();
                        if (screen.legacy() == null) return out;
                        for (int[] a : NeiBridge.hiddenPanelAreas(screen.legacy(), screen.getGuiLeft(), screen.getXSize(), screen.width, screen.height)) {
                            out.add(new net.minecraft.client.renderer.Rect2i(a[0], a[1], a[2], a[3]));
                        }
                        for (int[] a : screen.sidePanelAreas()) out.add(new net.minecraft.client.renderer.Rect2i(a[0], a[1], a[2], a[3]));
                        return out;
                    }

                    /** Fluid gauges the GUI draws, and what an NEI object handler shows under the mouse: R and U on them, as on a slot. */
                    @Override
                    public java.util.Optional<? extends mezz.jei.api.runtime.IClickableIngredient<?>> getClickableIngredientUnderMouse(
                            mezz.jei.api.gui.builder.IClickableIngredientFactory factory,
                            org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen screen, double mouseX, double mouseY) {
                        return LegacyGuiIngredients.first(factory, org.kylebeep.legacyconnector.compat.nei.GuiIngredients.under(screen.legacy(), screen.getGuiLeft(),
                                screen.getGuiTop(), mouseX, mouseY));
                    }
                });
        // 1.12.2 machine GUIs: the fluid gauges answer R and U like a JEI tab's fluid does
        registration.addGhostIngredientHandler(org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen.class, new NeiDrops());
        registration.addGuiContainerHandler(org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122.class,
                new mezz.jei.api.gui.handlers.IGuiContainerHandler<org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122>() {
                    @Override
                    public java.util.Optional<? extends mezz.jei.api.runtime.IClickableIngredient<?>> getClickableIngredientUnderMouse(
                            mezz.jei.api.gui.builder.IClickableIngredientFactory factory,
                            org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122 screen, double mouseX, double mouseY) {
                        return LegacyGuiIngredients.first(factory, org.kylebeep.legacyconnector.compat.nei.GuiIngredients.under1122(screen.legacy(), screen.getGuiLeft(),
                                screen.getGuiTop(), mouseX, mouseY));
                    }
                });
        // screens with their own copy of GuiContainer (Forestry's) open their ledgers over the list too
        registration.addGuiContainerHandler(org.kylebeep.legacyconnector.v1_7_10.client.LegacyHostedScreen.class,
                new mezz.jei.api.gui.handlers.IGuiContainerHandler<org.kylebeep.legacyconnector.v1_7_10.client.LegacyHostedScreen>() {
                    @Override
                    public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(org.kylebeep.legacyconnector.v1_7_10.client.LegacyHostedScreen screen) {
                        List<net.minecraft.client.renderer.Rect2i> out = new ArrayList<>();
                        for (int[] a : screen.sidePanelAreas()) out.add(new net.minecraft.client.renderer.Rect2i(a[0], a[1], a[2], a[3]));
                        return out;
                    }
                });
    }

    /** JEI's runtime while it is up (key mappings for the NEI input of recipe pages). */
    private static volatile IJeiRuntime jeiRuntime;

    /** The right side of JEI's recipe window, 0 when it is not open. */
    static int recipeWindowEdge() {
        IJeiRuntime runtime = jeiRuntime;
        var screen = net.minecraft.client.Minecraft.getInstance().screen;
        if (runtime == null || screen == null) return 0;
        return runtime.getScreenHelper().getGuiProperties(screen).map(p -> p.guiLeft() + p.guiXSize()).orElse(0);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        if (NeiBridge.emiNative()) return;
        jeiRuntime = runtime;
        NeiBridge.lookupOpener = (usage, ingredient) -> show(runtime, usage, ingredient);
        var relisted = NeiBridge.relistedItems();
        if (!relisted.isEmpty()) {
            List<net.minecraft.world.item.ItemStack> own = new ArrayList<>();
            for (var s : runtime.getIngredientManager().getAllIngredients(VanillaTypes.ITEM_STACK)) if (relisted.contains(s.getItem())) own.add(s);
            if (!own.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, own);
        }
        List<net.minecraft.world.item.ItemStack> listed = NeiBridge.listedItems();
        if (!listed.isEmpty()) runtime.getIngredientManager().addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, listed);
        JeiViewer viewer = new JeiViewer(runtime, this::shownCategory, this::handlerCategories, TechnicalItems.unnamed());
        viewer.refreshHidden();
        NeiBridge.viewer = viewer;
    }

    @Override
    public void onRuntimeUnavailable() {
        jeiRuntime = null;
        NeiBridge.lookupOpener = null;
        NeiBridge.viewer = null;
        Jei1122Overlay.ended();
    }

    private java.util.Map<String, RecipeType<?>> handlerCategories() {
        java.util.Map<String, RecipeType<?>> out = new java.util.HashMap<>();
        for (Category c : categories) out.put(NeiBridge.keyName(c.handler), c.type);
        return out;
    }

    /** The JEI category that lists the handler's recipes, null when it has none to list. */
    private RecipeType<?> shownCategory(TemplateRecipeHandler handler) {
        String key = NeiBridge.keyName(handler);
        for (Category c : categories) if (!c.recipes.isEmpty() && NeiBridge.keyName(c.handler).equals(key)) return c.type;
        return null;
    }

    /** NEI's {@code openRecipeGui}: JEI's recipes (output focus) or uses (input focus) of an item or fluid stack; false when there are none. */
    private static boolean show(IJeiRuntime runtime, boolean usage, Object ingredient) {
        RecipeIngredientRole role = usage ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
        var focuses = runtime.getJeiHelpers().getFocusFactory();
        mezz.jei.api.recipe.IFocus<?> focus;
        if (ingredient instanceof net.minecraft.world.item.ItemStack s) focus = focuses.createFocus(role, VanillaTypes.ITEM_STACK, s);
        else if (ingredient instanceof net.neoforged.neoforge.fluids.FluidStack f) focus = focuses.createFocus(role, mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK, f);
        else return false;
        if (!answered(runtime, focus)) {
            if (ingredient instanceof net.neoforged.neoforge.fluids.FluidStack f) logEmptyFluidLookup(role, f);
            return false;
        }
        if (!NeiBridge.asking()) runtime.getRecipesGui().show(focus);
        return true;
    }

    /** Whether any category has a recipe for it. */
    private static boolean answered(IJeiRuntime runtime, mezz.jei.api.recipe.IFocus<?> focus) {
        try (var found = runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get()) {
            return found.findAny().isPresent();
        } catch (RuntimeException | LinkageError e) {
            return true; // JEI then finds out itself
        }
    }

    private static final java.util.Set<String> EMPTY_FLUID_LOOKUPS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A fluid a legacy handler asked JEI about that no recipe category answers (JEI then shows nothing): said once per fluid and role, with the stack that was asked. */
    private static void logEmptyFluidLookup(RecipeIngredientRole role, net.neoforged.neoforge.fluids.FluidStack stack) {
        String key = role + ":" + net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(stack.getFluid());
        if (EMPTY_FLUID_LOOKUPS.add(key)) LOG.info("NEI lookup of {} (amount {}, components {}) as {}: JEI has no recipe category for it", key, stack.getAmount(), stack.getComponentsPatch(), role);
    }

    /**
     * NEI handed the keys and clicks of its recipe screen to the handler of the recipe under the mouse ({@code keyTyped(gui, char, key, recipe)},
     * {@code mouseClicked(gui, button, recipe)}); handlers answered with their own lookups (Thermal Expansion: the fluid of a tank it drew, through
     * {@code GuiCraftingRecipe.openRecipeGui("liquid", fluid)}). JEI's show-recipe / show-uses keys arrive as NEI's {@code gui.recipe} /
     * {@code gui.usage} keys, mouse buttons as themselves. JEI asks first whether a click would be taken (simulate) and only then sends it: the
     * handler hears it the first time, with its lookups only probed ({@link NeiBridge#probing}), and what it wanted opens the second time.
     */
    private record NeiInput(java.util.function.Supplier<NeiBridge.Recipe> page, NeiBridge.Recipe whole, Category category) implements mezz.jei.api.gui.inputs.IJeiInputHandler {
        @Override
        public net.minecraft.client.gui.navigation.ScreenRectangle getArea() {
            return new net.minecraft.client.gui.navigation.ScreenRectangle(0, 0, category.getWidth(), category.getHeight());
        }

        @Override
        public boolean handleInput(double mouseX, double mouseY, mezz.jei.api.gui.inputs.IJeiUserInput input) {
            IJeiRuntime runtime = jeiRuntime;
            if (runtime == null) return false;
            var key = input.getKey();
            boolean mouse = key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE;
            boolean showRecipe = input.is(runtime.getKeyMappings().getShowRecipe());
            boolean showUses = input.is(runtime.getKeyMappings().getShowUses());
            if (!mouse && !showRecipe && !showUses) return false;
            NeiBridge.Recipe recipe = page.get();
            PageFit fit = PageFit.shown(whole);
            return PageInput.handle(recipe, fit.x(mouseX) + PageSize.x(recipe), fit.y(mouseY) + PageSize.y(recipe), mouse ? key.getValue() : -1,
                    showRecipe, showUses, input.isSimulate(), key.getName(), (usage, fluid) -> show(runtime, usage, fluid));
        }

        @Override
        public boolean handleMouseScrolled(double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
            NeiBridge.Recipe recipe = page.get();
            PageFit fit = PageFit.shown(whole);
            return PageInput.scroll(recipe, fit.x(mouseX) + PageSize.x(recipe), fit.y(mouseY) + PageSize.y(recipe), (int) Math.signum(scrollDeltaY));
        }
    }

    /** The slots of a page whose handler may move them (a list that scrolls), put where the handler has them each frame. */
    private static final class MovingSlots implements mezz.jei.api.gui.widgets.IRecipeWidget {
        private final NeiBridge.Recipe recipe;
        private final int left, shift;
        private final List<NeiBridge.Slot> slots = new ArrayList<>();
        private final List<mezz.jei.api.gui.ingredient.IRecipeSlotDrawable> drawn = new ArrayList<>();

        MovingSlots(NeiBridge.Recipe recipe, mezz.jei.api.gui.ingredient.IRecipeSlotDrawablesView view) {
            this.recipe = recipe;
            this.left = PageSize.x(recipe);
            this.shift = PageSize.y(recipe);
            for (var list : List.of(recipe.inputs(), recipe.outputs(), recipe.others())) {
                for (NeiBridge.Slot slot : list) {
                    if (slot.from() < 0) continue;
                    view.findSlotByName(SLOT + slot.from()).ifPresent(d -> {
                        slots.add(slot);
                        drawn.add(d);
                    });
                }
            }
        }

        @Override
        public net.minecraft.client.gui.navigation.ScreenPosition getPosition() {
            return new net.minecraft.client.gui.navigation.ScreenPosition(0, 0);
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            if (slots.isEmpty()) return;
            var places = SlotExtras.places(recipe, slots);
            PageFit fit = PageFit.shown(recipe);
            for (int i = 0; i < drawn.size(); i++) drawn.get(i).setPosition(JeiFit.x(fit, places.get(i).x - left), JeiFit.y(fit, places.get(i).y - shift));
        }
    }

    /** What NEI wrote over a slot: the chance of a by-product, an item that stays. */
    private record SlotTexts(NeiBridge.Recipe recipe, NeiBridge.Slot slot) implements IDrawable {
        @Override
        public int getWidth() {
            return 16;
        }

        @Override
        public int getHeight() {
            return 16;
        }

        @Override
        public void draw(GuiGraphics graphics, int x, int y) {
            SlotExtras.draw(recipe, slot, graphics, x, y);
        }
    }

    private record Category(RecipeType<NeiBridge.Recipe> type, Component title, PageSize.Frame frame, IDrawable icon,
                            List<NeiBridge.Recipe> recipes, TemplateRecipeHandler handler,
                            List<net.minecraft.world.item.ItemStack> catalysts) implements IRecipeCategory<NeiBridge.Recipe> {
        @Override
        public RecipeType<NeiBridge.Recipe> getRecipeType() {
            return type;
        }

        @Override
        public ResourceLocation getRegistryName(NeiBridge.Recipe recipe) {
            return recipe.id();
        }

        @Override
        public Component getTitle() {
            return title;
        }

        @Override
        public int getWidth() {
            var size = frame.size(jeiRuntime != null);
            return JeiFit.of(jeiRuntime, size.width(), size.height()).size(size.width());
        }

        @Override
        public int getHeight() {
            var size = frame.size(jeiRuntime != null);
            return JeiFit.of(jeiRuntime, size.width(), size.height()).size(size.height());
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void createRecipeExtras(mezz.jei.api.gui.widgets.IRecipeExtrasBuilder builder, NeiBridge.Recipe recipe, IFocusGroup focuses) {
            if (recipe.handler() == null) return;
            builder.addInputHandler(new NeiInput(() -> shown(recipe, () -> builder.getRecipeSlots().findSlotByName(GROUP_SLOT)), recipe, this));
            builder.addWidget(new MovingSlots(recipe, builder.getRecipeSlots()));
        }

        /** The form newer JEI calls (19.7x: its default does nothing, and the form above is the older entry point). */
        public void createRecipeExtras(mezz.jei.api.gui.widgets.IRecipeExtrasBuilder builder, NeiBridge.Recipe recipe, IRecipeSlotsView slots,
                                       IFocusGroup focuses) {
            createRecipeExtras(builder, recipe, focuses);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, NeiBridge.Recipe recipe, IFocusGroup focuses) {
            frame.layingOut(recipe);
            var size = frame.size(jeiRuntime != null);
            PageFit fit = JeiFit.of(jeiRuntime, size.width(), size.height());
            PageFit.show(recipe, fit);
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.compat.nei.PageSpill.forget(recipe);
            int left = PageSize.x(recipe), shift = PageSize.y(recipe);
            RecipeGroups.Variants v = recipe.variants();
            List<mezz.jei.api.gui.builder.IRecipeSlotBuilder> stepping = new ArrayList<>();
            for (int i = 0; i < recipe.inputs().size(); i++) {
                var slot = slot(builder, recipe, RecipeIngredientRole.INPUT, recipe.inputs().get(i), left, shift, fit);
                if (v != null && v.inputs().contains(i)) stepping.add(slot);
            }
            for (int i = 0; i < recipe.outputs().size(); i++) {
                var slot = slot(builder, recipe, RecipeIngredientRole.OUTPUT, recipe.outputs().get(i), left, shift, fit);
                if (v != null && i == v.output()) stepping.add(slot);
            }
            if (v != null) {
                stepping.get(0).setSlotName(GROUP_SLOT);
                // a looked-up item shows with its own result; without a lookup JEI steps the lists by one clock
                try {
                    if (stepping.size() > 1) builder.createFocusLink(stepping.toArray(new mezz.jei.api.gui.builder.IRecipeSlotBuilder[0]));
                } catch (IllegalArgumentException e) {
                    // JEI refuses slots of unequal length (it dropped a stack): the page stays
                    LOG.debug("JEI could not link the slots of a page of {} recipes: {}", v.members().size(), e.toString());
                }
                // also for all of a tag: JEI names a tag itself only when the slot has its items in the tag's own order, and then by the technical name
                List<Component> name = RecipeGroupName.of(v).lines();
                mezz.jei.api.gui.ingredient.IRecipeSlotRichTooltipCallback lines = (view, tooltip) -> name.forEach(tooltip::add);
                for (var slot : stepping) slot.addRichTooltipCallback(lines);
            }
            for (NeiBridge.Slot s : recipe.others()) slot(builder, recipe, RecipeIngredientRole.RENDER_ONLY, s, left, shift, fit);
        }

        private static mezz.jei.api.gui.builder.IRecipeSlotBuilder slot(IRecipeLayoutBuilder builder, NeiBridge.Recipe recipe, RecipeIngredientRole role,
                                                                           NeiBridge.Slot s, int left, int shift, PageFit fit) {
            int x = s.x() - left, y = s.y() - shift;
            var slot = builder.addSlot(role, JeiFit.x(fit, x), JeiFit.y(fit, y));
            if (!fit.full() && !s.stacks().isEmpty()) {
                var type = mezz.jei.api.constants.VanillaTypes.ITEM_STACK;
                slot.setCustomRenderer(type, JeiFit.of(jeiRuntime.getIngredientManager().getIngredientRenderer(type), fit, x, y));
            }
            if (!s.stacks().isEmpty()) slot.addItemStacks(s.stacks());
            if (!s.fluids().isEmpty()) {
                slot.addIngredients(mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK, s.fluids());
                int amount = s.fluids().get(0).getAmount();
                var tank = SlotExtras.tank(recipe, s);
                if (tank == null) slot.setFluidRenderer(Math.max(1000, amount), false, fit.size(16), fit.size(16));
                else slot.setFluidRenderer(tank.getCapacity() > 0 ? tank.getCapacity() : Math.max(1, amount), false, fit.size(tank.width), fit.size(tank.height));
            }
            if (recipe.handler() == null) return slot;
            if (s.from() >= 0) slot.setSlotName(SLOT + s.from()); // a group's first slot is renamed after this: its pages do not move
            slot.setOverlay(JeiFit.of(new SlotTexts(recipe, s), fit), 0, 0);
            slot.addRichTooltipCallback((view, tooltip) -> {
                List<String> lines = SlotExtras.tooltip(recipe, s, view.getDisplayedItemStack().orElse(null));
                if (!lines.isEmpty()) org.kylebeep.legacyconnector.core.PrivateUseColors.components(lines).forEach(tooltip::add);
            });
            return slot;
        }

        /**
         * NEI asked a handler for tooltip lines while the mouse was over its recipe ({@code handleTooltip(gui, lines, recipe)}: the energy
         * gauge of a machine says how much it holds). The handler gets a stand-in for its recipe screen holding the mouse in the recipe's
         * frame (see {@link RecipeScreen}).
         */
        @Override
        public List<Component> getTooltipStrings(NeiBridge.Recipe page, IRecipeSlotsView slots, double mouseX, double mouseY) {
            NeiBridge.Recipe recipe = shown(page, () -> slots.findSlotByName(GROUP_SLOT));
            TemplateRecipeHandler h = recipe.handler();
            if (h == null) return List.of();
            try {
                PageFit fit = PageFit.shown(page);
                int mx = fit.x(mouseX) + PageSize.x(recipe), my = fit.y(mouseY) + PageSize.y(recipe);
                List<String> tips = SlotExtras.pageTooltip(recipe, mx, my);
                if (tips.isEmpty()) return List.of();
                return org.kylebeep.legacyconnector.core.PrivateUseColors.components(tips);
            } catch (RuntimeException | LinkageError e) {
                if (TOOLTIP_FAILED.add(h.getClass())) LOG.warn("NEI handler {} failed to give a tooltip: {}", h.getClass().getName(), e.toString());
                return List.of();
            }
        }

        /**
         * NEI's GuiRecipe translated to the recipe's origin and called the handler's {@code drawBackground(i)} and
         * {@code drawForeground(i)} (which binds the GUI texture and calls {@code drawExtras(i)}); JEI's pose is at the same
         * origin here. They run as legacy GUI drawing (GL11, Tessellator, texture binds through the legacy render context), so
         * handlers that bind their texture themselves (DragonAPI's {@code ReikaTextureHelper}, raw GL ids) draw as in their
         * machine GUIs. NEI advanced {@code cycleticks} every tick: progress bars animate from the clock.
         */
        @Override
        public void draw(NeiBridge.Recipe page, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            NeiBridge.Recipe recipe = shown(page, () -> slots.findSlotByName(GROUP_SLOT));
            TemplateRecipeHandler h = recipe.handler();
            if (h == null) return;
            h.cycleticks = (int) (net.minecraft.Util.getMillis() / 50L);
            int left = PageSize.x(recipe), shift = PageSize.y(recipe);
            PageFit fit = PageFit.shown(page);
            if (org.kylebeep.legacyconnector.compat.nei.PageSpill.known(page) == null) {
                var size = frame.size(jeiRuntime != null);
                org.kylebeep.legacyconnector.compat.nei.PageSpill.show(page, PageSize.spill(recipe, size.width(), size.height(), fit));
            }
            fit.push(graphics);
            graphics.pose().translate((float) -left, (float) -shift, 0.0F);
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginGui(graphics);
            org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.begin();
            try {
                new RecipeScreen(h, recipe.index(), fit.x(mouseX) + left, fit.y(mouseY) + shift).draw(h, recipe.index());
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.failed();
                if (DRAW_FAILED.add(h.getClass())) LOG.warn("NEI handler {} failed to draw a recipe: {}", h.getClass().getName(), e.toString());
            } finally {
                NeiBridge.drawn(recipe, org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.end());
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
                graphics.pose().popPose();
            }
        }
    }
}
