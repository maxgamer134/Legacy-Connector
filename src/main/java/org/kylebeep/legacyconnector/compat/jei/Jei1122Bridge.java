package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.compat.nei.PageFit;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * JEI 4 (Minecraft 1.12.2) -> modern JEI. JEI found 1.12 plugins by their {@code @JEIPlugin} annotation and asked them for categories, recipes,
 * catalysts and click areas; this plugin does the same with the legacy plugins and gives the modern JEI what they registered: each legacy
 * category becomes a modern one that draws as the legacy one did (its background, {@code drawExtras}, the wrapper's {@code drawInfo}, the
 * legacy drawables, all through the legacy GUI drawing) with the slots the category's {@code setRecipe} laid out. Catalysts, recipe click
 * areas of the mod's GUIs, ingredient info, extra GUI areas and hidden ingredients follow.
 * What needs no modern JEI is {@link Jei1122Host}, which EMI uses too.
 * The classes behind JEI 4's API that mods ask for by name (its runtime, list overlay, registries) are filled in here too.
 */
@JeiPlugin
public final class Jei1122Bridge extends Jei1122Host implements mezz.jei.api.IModPlugin {
    /** The JEI that runs; null before the first has started. */
    static volatile IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return JeiNames.plugin("jei1122_bridge");
    }

    @Override
    protected Page page(IRecipeCategory<IRecipeWrapper> legacy, String namespace, String path, String uid) {
        return new Category(legacy, RecipeType.create(JeiNames.category(namespace), path, Recipe.class), uid);
    }

    @Override
    protected Layout drawable(Page page, Recipe recipe, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
        return new Drawable((Category) page, recipe, focus);
    }

    @Override
    public void registerItemSubtypes(mezz.jei.api.registration.ISubtypeRegistration registration) {
        if (onEmi()) return;
        interpretSubtypes();
        eachInterpreted((item, subtype) -> registration.registerSubtypeInterpreter(item, (stack, context) -> subtype.apply(stack)));
        listEveryStack(registration);
    }

    /**
     * An item no plugin gave an interpreter: JEI 4 still listed each of its stacks that differs in damage or NBT (LucraftCore's injections, one per
     * power), while a recipe lookup asked for the item and subtype only. A 1.12.2 subtype is a modern item of its own, so lookups need nothing here.
     */
    private static void listEveryStack(mezz.jei.api.registration.ISubtypeRegistration registration) {
        for (var item : ItemBridge1122.modItems()) {
            if (Helpers.SUBTYPES.interprets(item)) continue;
            for (var modern : new java.util.LinkedHashSet<>(ItemBridge1122.variants(item).values())) {
                try {
                    registration.registerSubtypeInterpreter(modern, (stack, context) -> context == mezz.jei.api.ingredients.subtypes.UidContext.Ingredient
                            ? ListedSubtypes.of(stack) : mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE);
                } catch (IllegalArgumentException alreadyRegistered) {
                    // another mod's plugin interpreted this item first
                }
            }
        }
    }

    @Override
    public void registerIngredients(mezz.jei.api.registration.IModIngredientRegistration registration) {
        if (onEmi()) return;
        ModIngredientTypes.clear();
        registerOwnTypes();
        for (var e : Helpers.MOD_INGREDIENTS.entrySet()) registerModType(registration, e.getKey(), e.getValue());
    }

    /** A plugin's own search index becomes the storage the modern JEI searches. */
    @Override
    public void registerAdvancedSearch(mezz.jei.api.registration.IAdvancedSearchRegistration registration) {
        if (onEmi()) return;
        loadPlugins();
        for (var p : plugins) guard(p, "registerAdvancedSearch", () -> p.registerAdvancedSearch(factory -> Jei1122Search.replace(registration, factory)));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerModType(mezz.jei.api.registration.IModIngredientRegistration registration, Class<?> cls, Object[] o) {
        if (o[0] == null || o[1] == null) return;
        ModIngredientTypes.register(registration, cls, (legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper) o[0],
                (legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer) o[1], (java.util.Collection) o[2]);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        if (onEmi()) return;
        WRAPPERS.clear();
        VANILLA.clear(); // the recipes of a JEI that has ended
        collect();
        for (Page c : categories) ((Category) c).icon = icon(c, registration.getJeiHelpers().getGuiHelper());
        if (!categories.isEmpty()) registration.addRecipeCategories(categories.toArray(new mezz.jei.api.recipe.category.IRecipeCategory[0]));
    }

    private mezz.jei.api.gui.drawable.IDrawable icon(Page c, mezz.jei.api.helpers.IGuiHelper gui) {
        IDrawable own = c.ownIcon();
        return own != null ? modern(own) : gui.createDrawableItemStack(iconStack(c));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (onEmi()) return;
        for (var cat : registry.catalysts) {
            List<RecipeType<?>> types = new ArrayList<>();
            for (String uid : cat.uids()) {
                RecipeType<?> t = typeOf(uid);
                if (t != null) types.add(t);
            }
            if (types.isEmpty()) continue;
            try {
                if (cat.ingredient() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) {
                    registration.addRecipeCatalyst(Stacks1122.toModern(s), types.toArray(new RecipeType[0]));
                } else if (cat.ingredient() instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) {
                    var fluid = FluidBridge1122.toModern(f);
                    if (fluid != null && !fluid.isEmpty()) registration.addRecipeCatalyst(NeoForgeTypes.FLUID_STACK, fluid, types.toArray(new RecipeType[0]));
                } else if (cat.ingredient() instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData data) {
                    registration.addRecipeCatalyst(enchantedBook(data), types.toArray(new RecipeType[0]));
                } else if (!(cat.ingredient() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack)) {
                    ownCatalyst(registration, cat.ingredient(), types.toArray(new RecipeType[0]));
                }
            } catch (RuntimeException e) {
                LOG.debug("JEI refused a 1.12.2 catalyst for {}: {}", cat.uids(), e.toString());
            }
        }
    }

    /** A machine that is an ingredient of a mod's own type. */
    @SuppressWarnings("unchecked")
    private static <V> void ownCatalyst(IRecipeCatalystRegistration registration, V ingredient, RecipeType<?>[] types) {
        var bridged = (ModIngredientTypes.Bridged<V>) ModIngredientTypes.of(Helpers.INGREDIENTS.getIngredientType(ingredient).getIngredientClass());
        if (bridged != null) registration.addRecipeCatalyst(bridged.type(), ingredient, types);
    }

    /** The modern type of a legacy category uid: a bridged category, or one of the vanilla ones. */
    RecipeType<?> typeOf(String uid) {
        for (Page c : categories) if (c.uid.equals(uid)) return ((Category) c).type;
        return switch (uid) {
            case legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING -> RecipeTypes.CRAFTING;
            case legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.SMELTING -> RecipeTypes.SMELTING;
            case legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.FUEL -> RecipeTypes.FUELING;
            case legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.BREWING -> RecipeTypes.BREWING;
            case legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.ANVIL -> RecipeTypes.ANVIL;
            case legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.INFORMATION -> RecipeTypes.INFORMATION;
            default -> null;
        };
    }

    /** The legacy uid of one of the vanilla types, or null. */
    static String uidOf(RecipeType<?> type) {
        return type.equals(RecipeTypes.CRAFTING) ? legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING
                : type.equals(RecipeTypes.SMELTING) ? legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.SMELTING
                : type.equals(RecipeTypes.FUELING) ? legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.FUEL
                : type.equals(RecipeTypes.BREWING) ? legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.BREWING
                : type.equals(RecipeTypes.ANVIL) ? legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.ANVIL
                : type.equals(RecipeTypes.INFORMATION) ? legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.INFORMATION : null;
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (onEmi()) return;
        for (Page c : categories) if (!c.recipes.isEmpty()) registration.addRecipes(((Category) c).type, c.recipes);
        registerVanillaRecipes(registration);
        for (var info : registry.info) {
            Component[] lines = new Component[info.keys().length];
            for (int i = 0; i < lines.length; i++) lines[i] = Component.translatable(info.keys()[i]);
            List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
            List<net.neoforged.neoforge.fluids.FluidStack> fluids = new ArrayList<>();
            for (Object o : info.ingredients()) {
                if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) items.add(Stacks1122.toModern(s));
                else if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) fluids.add(FluidBridge1122.toModern(f));
            }
            try {
                if (!items.isEmpty()) registration.addItemStackInfo(items, lines);
                if (!fluids.isEmpty()) registration.addIngredientInfo(fluids, NeoForgeTypes.FLUID_STACK, lines);
            } catch (RuntimeException e) {
                LOG.debug("JEI refused 1.12.2 ingredient info: {}", e.toString());
            }
        }
    }

    /** Ghost ingredient handlers (dragging an ingredient from the list into a slot of the GUI): the modern JEI has the same hook. */
    private void registerGhosts(IGuiHandlerRegistration registration) {
        if (registry.ghosts.isEmpty()) return;
        registration.addGhostIngredientHandler(org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122.class,
                new mezz.jei.api.gui.handlers.IGhostIngredientHandler<org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122>() {
                    @Override
                    public <I> List<Target<I>> getTargetsTyped(org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122 screen,
                            mezz.jei.api.ingredients.ITypedIngredient<I> ingredient, boolean doStart) {
                        List<Target<I>> out = new ArrayList<>();
                        if (screen.legacy() == null) return out;
                        for (var t : ghostTargets(screen.legacy(), legacyIngredient(ingredient.getIngredient()), doStart)) {
                            var r = t.area();
                            var area = new net.minecraft.client.renderer.Rect2i(r.x, r.y, r.width, r.height);
                            out.add(new Target<I>() {
                                @Override
                                public net.minecraft.client.renderer.Rect2i getArea() {
                                    return area;
                                }

                                @Override
                                public void accept(I value) {
                                    t.accept().accept(legacyIngredient(value));
                                }
                            });
                        }
                        return out;
                    }

                    @Override
                    public void onComplete() {
                        ghostsDone();
                    }
                });
    }

    private static legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<Object> legacyFocus(mezz.jei.api.recipe.IFocus<?> focus) {
        var mode = focus.getRole() == RecipeIngredientRole.OUTPUT ? legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode.OUTPUT : legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode.INPUT;
        return new Helpers.Focus<>(legacyIngredient(focus.getTypedValue().getIngredient()), mode);
    }

    /** Recipe registry plugins (a plugin answering lookups itself) are the modern recipe manager plugins, for the bridged categories. */
    @Override
    public void registerAdvanced(mezz.jei.api.registration.IAdvancedRegistration registration) {
        if (onEmi()) return;
        if (registry.registryPlugins.isEmpty()) return;
        registration.addRecipeManagerPlugin(new mezz.jei.api.recipe.advanced.IRecipeManagerPlugin() {
            @Override
            public <V> List<RecipeType<?>> getRecipeTypes(mezz.jei.api.recipe.IFocus<V> focus) {
                List<RecipeType<?>> out = new ArrayList<>();
                for (String uid : pluginCategories(legacyFocus(focus))) {
                    RecipeType<?> t = typeOf(uid);
                    if (t != null && !out.contains(t)) out.add(t);
                }
                return out;
            }

            @Override
            public <T, V> List<T> getRecipes(mezz.jei.api.recipe.category.IRecipeCategory<T> category, mezz.jei.api.recipe.IFocus<V> focus) {
                return asked(category, focus);
            }

            @Override
            public <T> List<T> getRecipes(mezz.jei.api.recipe.category.IRecipeCategory<T> category) {
                return asked(category, null);
            }

            /** In a category of JEI's own, what the plugins name is shown as the modern recipe it stands for. */
            @SuppressWarnings("unchecked")
            private <T> List<T> asked(mezz.jei.api.recipe.category.IRecipeCategory<T> category, mezz.jei.api.recipe.IFocus<?> focus) {
                String uid = category instanceof Category c ? c.uid : uidOf(category.getRecipeType());
                Page page = category instanceof Category c ? c : uid == null ? null : vanilla.page(uid);
                List<T> out = new ArrayList<>();
                if (page == null) return out;
                for (Recipe r : focus == null ? pluginRecipes(page) : pluginRecipes(page, legacyFocus(focus))) {
                    if (page == category) {
                        out.add((T) r);
                        continue;
                    }
                    var modern = vanillaOf(registration.getJeiHelpers().getVanillaRecipeFactory(), r.wrapper(), uid);
                    if (modern != null && modern.getKey().equals(category.getRecipeType())) out.add((T) modern.getValue());
                }
                return out;
            }
        });
    }

    /** Recipes a plugin added to the vanilla anvil, brewing, crafting or smelting category become the modern ones. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void registerVanillaRecipes(IRecipeRegistration registration) {
        var factory = registration.getVanillaRecipeFactory();
        Map<RecipeType<?>, List<Object>> all = new java.util.LinkedHashMap<>();
        for (String uid : VanillaPages.BEFORE_MODS) {
            for (Object o : addedRecipes(uid)) {
                var made = vanillaOf(factory, o, uid);
                if (made != null) all.computeIfAbsent(made.getKey(), k -> new ArrayList<>()).add(made.getValue());
            }
        }
        all.forEach((type, recipes) -> registration.addRecipes((RecipeType) type, recipes));
    }

    /** The plugins' wrappers for categories of JEI's own, by identity, and the modern recipe each became (removing one hides it). */
    static final Map<Object, Map.Entry<RecipeType<?>, Object>> VANILLA = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The other way round: the plugin's wrapper behind a recipe JEI shows. */
    static final Map<Object, Object> WRAPPERS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The modern recipe of a wrapper, the same one each time; null when JEI has no such recipes or refuses it. */
    private static Map.Entry<RecipeType<?>, Object> vanillaOf(mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory factory, Object recipe, String uid) {
        Map.Entry<RecipeType<?>, Object> made = VANILLA.get(recipe);
        if (made != null) return made;
        try {
            var m = VanillaRecipes.modern(recipe, uid, NUMBER.getAndIncrement());
            if (m == null) return null;
            if (m.holder() != null) {
                made = Map.entry(m.holder().value() instanceof net.minecraft.world.item.crafting.CraftingRecipe ? RecipeTypes.CRAFTING : RecipeTypes.SMELTING, m.holder());
            } else if (m.first().isEmpty() || m.made().isEmpty()) {
                return null;
            } else if (m.uid().equals(legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.ANVIL)) {
                made = Map.entry(RecipeTypes.ANVIL, factory.createAnvilRecipe(m.first(), m.second(), m.made()));
            } else {
                made = Map.entry(RecipeTypes.BREWING, factory.createBrewingRecipe(m.second(), m.first().get(0), m.made().get(0)));
            }
            VANILLA.put(recipe, made);
            WRAPPERS.put(made.getValue(), recipe);
            return made;
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(recipe.getClass())) LOG.debug("JEI refused a 1.12.2 recipe {} for {}: {}", recipe.getClass().getName(), uid, e.toString());
            return null;
        }
    }

    /**
     * {@code IRecipeRegistry.addRecipe} of a wrapper for one of JEI's own categories: the modern recipe it stands for. {@code uid} is that
     * category, or null for JEI 3's call without one (JEI's own wrapper classes tell theirs).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static boolean addRuntimeVanilla(IJeiRuntime rt, Object recipe, String uid) {
        if (rt == null || recipe == null) return false;
        Map.Entry<RecipeType<?>, Object> made = VANILLA.get(recipe);
        if (made != null) {
            // added before: it was removed (hidden) since, or is still shown
            try {
                rt.getRecipeManager().unhideRecipes((RecipeType) made.getKey(), List.of(made.getValue()));
            } catch (RuntimeException e) {
                LOG.debug("JEI refused to show a 1.12.2 vanilla recipe again: {}", e.toString());
            }
            return true;
        }
        made = vanillaOf(rt.getJeiHelpers().getVanillaRecipeFactory(), recipe, uid);
        if (made == null) return false;
        try {
            rt.getRecipeManager().addRecipes((RecipeType) made.getKey(), List.of(made.getValue()));
        } catch (RuntimeException e) {
            LOG.debug("JEI refused a 1.12.2 vanilla recipe added at runtime: {}", e.toString());
        }
        return true;
    }

    private static final java.util.concurrent.atomic.AtomicInteger NUMBER = new java.util.concurrent.atomic.AtomicInteger();

    /** {@code IRecipeRegistry.removeRecipe} of such a wrapper: the modern JEI cannot drop a recipe, so it is hidden. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static boolean removeRuntimeVanilla(IJeiRuntime rt, Object recipe) {
        var made = recipe == null ? null : VANILLA.get(recipe);
        if (made == null || rt == null) return made != null;
        try {
            rt.getRecipeManager().hideRecipes((RecipeType) made.getKey(), List.of(made.getValue()));
        } catch (RuntimeException e) {
            LOG.debug("JEI refused to hide a 1.12.2 vanilla recipe: {}", e.toString());
        }
        return true;
    }

    @Override
    public void registerRecipeTransferHandlers(mezz.jei.api.registration.IRecipeTransferRegistration registration) {
        if (onEmi()) return;
        Jei1122Fill.register(registration, this);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (onEmi()) return;
        registerGhosts(registration);
        Jei1122Screens.register(registration, registry.globalHandlers, registry.screenHandlers);
        if (registry.clickAreas.isEmpty() && registry.guiHandlers.isEmpty()) return;
        registration.addGuiContainerHandler(org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122.class,
                new mezz.jei.api.gui.handlers.IGuiContainerHandler<org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122>() {
                    @Override
                    public java.util.Collection<mezz.jei.api.gui.handlers.IGuiClickableArea> getGuiClickableAreas(
                            org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122 screen, double mouseX, double mouseY) {
                        List<mezz.jei.api.gui.handlers.IGuiClickableArea> out = new ArrayList<>();
                        for (var a : clickAreas(screen.legacy())) {
                            List<RecipeType<?>> types = new ArrayList<>();
                            for (String uid : a.uids()) {
                                RecipeType<?> t = typeOf(uid);
                                if (t != null) types.add(t);
                            }
                            if (!types.isEmpty()) out.add(mezz.jei.api.gui.handlers.IGuiClickableArea.createBasic(a.x(), a.y(), a.w(), a.h(), types.toArray(new RecipeType[0])));
                        }
                        return out;
                    }

                    @Override
                    public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122 screen) {
                        List<net.minecraft.client.renderer.Rect2i> out = new ArrayList<>();
                        for (var r : extraAreas(screen.legacy())) out.add(new net.minecraft.client.renderer.Rect2i(r.x, r.y, r.width, r.height));
                        return out;
                    }
                });
    }

    /**
     * Whether a recipe uses {@code stack} for something other than moving it between containers (fill and empty recipes of buckets, bottles and
     * tanks, which machines offer for every registered fluid). Failures count as used: nothing gets hidden.
     */
    private static boolean usedByRecipes(IJeiRuntime runtime, net.neoforged.neoforge.fluids.FluidStack stack) {
        try {
            var focuses = runtime.getJeiHelpers().getFocusFactory();
            List<FluidUseRule.Recipe> recipes = new ArrayList<>();
            for (var role : new RecipeIngredientRole[] {RecipeIngredientRole.INPUT, RecipeIngredientRole.OUTPUT}) {
                var focus = focuses.createFocus(role, NeoForgeTypes.FLUID_STACK, stack);
                List<mezz.jei.api.recipe.category.IRecipeCategory<?>> categories;
                try (var found = runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get()) {
                    categories = found.toList();
                }
                for (var category : categories) collectParts(runtime, category, focus, stack, recipes);
            }
            return FluidUseRule.usedBeyondContainerMoves(recipes);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("JEI recipe lookup for a placeholder fluid failed: {}", e.toString());
            return true;
        }
    }

    private static <T> void collectParts(IJeiRuntime runtime, mezz.jei.api.recipe.category.IRecipeCategory<T> category,
            mezz.jei.api.recipe.IFocus<?> focus, net.neoforged.neoforge.fluids.FluidStack placeholder, List<FluidUseRule.Recipe> out) {
        try (var recipes = runtime.getRecipeManager().createRecipeLookup(category.getRecipeType()).limitFocus(List.of(focus)).get()) {
            for (T recipe : (Iterable<T>) recipes::iterator) {
                var supplier = runtime.getRecipeManager().getRecipeIngredients(category, recipe);
                var in = supplier.getIngredients(RecipeIngredientRole.INPUT);
                var made = supplier.getIngredients(RecipeIngredientRole.OUTPUT);
                // a recipe of one of the fluid's tagged stacks (a real potion) says nothing about the bare one
                if (java.util.stream.Stream.concat(in.stream(), made.stream()).noneMatch(i -> i.getIngredient() instanceof net.neoforged.neoforge.fluids.FluidStack f
                        && f.getFluid() == placeholder.getFluid() && f.getComponentsPatch().isEmpty())) continue;
                var parts = useOf(in.stream().map(o -> o.getIngredient()).toList(), made.stream().map(o -> o.getIngredient()).toList(), placeholder);
                out.add(parts);
                if (!FluidUseRule.onlyMovesBetweenContainers(parts)) {
                    LOG.info("The plain {} stays in the item list: a recipe of {} uses it, {} -> {}", net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(placeholder.getFluid()),
                            category.getRecipeType().getUid(), in.stream().map(i -> i.getIngredient()).toList(), made.stream().map(i -> i.getIngredient()).toList());
                    return;
                }
            }
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        if (onEmi()) return;
        Jei1122Bridge.runtime = runtime;
        viewer = new Jei1122OnJei(this, runtime);
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
        List<net.neoforged.neoforge.fluids.FluidStack> fluids = new ArrayList<>();
        List<Object> own = new ArrayList<>();
        blacklisted(items, fluids, own);
        for (var placeholder : untaggedStackDependentFluids()) {
            // JEI's hiding is global: a hidden ingredient also leaves every recipe slot it sits in, and takes the matching entries of the index-linked
            // slots with it (the Fluid Transposer's bottle fills lost their potion entry, #311). Only a placeholder no recipe uses is hidden, and its
            // bucket with it, so the fluid and its bucket follow one rule. The bare stack has a subtype of its own
            // (LegacyConnectorJeiPlugin.fluidSubtype): without it its uid is the fluid, which JEI also matches as the grouping uid of every tagged stack.
            if (usedByRecipes(runtime, placeholder)) continue;
            fluids.add(placeholder);
            var bucket = placeholder.getFluid().getBucket();
            if (bucket != net.minecraft.world.item.Items.AIR) items.add(new net.minecraft.world.item.ItemStack(bucket));
        }
        try {
            if (!items.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, items);
            if (!fluids.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(NeoForgeTypes.FLUID_STACK, fluids);
        } catch (RuntimeException e) {
            LOG.debug("JEI refused to hide 1.12.2 ingredients: {}", e.toString());
        }
        for (Object o : own) unlist(viewer, o);
        started();
    }

    @SuppressWarnings("unchecked")
    private static <V> void unlist(Jei1122Viewer viewer, V ingredient) {
        viewer.listed((Class<V>) Helpers.INGREDIENTS.getIngredientType(ingredient).getIngredientClass(), List.of(ingredient), false);
    }

    /** A legacy category as the modern JEI's. */
    static final class Category extends Page implements mezz.jei.api.recipe.category.IRecipeCategory<Recipe> {
        final RecipeType<Recipe> type;
        mezz.jei.api.gui.drawable.IDrawable icon;

        Category(IRecipeCategory<IRecipeWrapper> legacy, RecipeType<Recipe> type, String uid) {
            super(legacy, uid);
            this.type = type;
        }

        @Override
        public RecipeType<Recipe> getRecipeType() {
            return type;
        }

        @Override
        public mezz.jei.api.gui.drawable.IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Recipe recipe, IFocusGroup focuses) {
            // categories whose slots cycle through several recipes narrow them to what was looked up (Thermal's Fluid Transposer)
            legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus = null;
            try {
                var first = focuses == null ? null : focuses.getAllFocuses().stream().findFirst().orElse(null);
                if (first != null) focus = legacyFocus(first);
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(legacy.getClass())) LOG.debug("1.12.2 JEI focus of {} not passed on: {}", uid, e.toString());
            }
            PageFit fit = fit();
            PageFit.show(recipe, fit);
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.compat.nei.PageSpill.forget(recipe);
            emit(layoutOf(recipe, focus), builder, fit);
        }

        /** How a page is shown in JEI's recipe window as it is now. */
        private PageFit fit() {
            return JeiFit.of(runtime, super.getWidth(), super.getHeight());
        }

        @Override
        public int getWidth() {
            return fit().size(super.getWidth());
        }

        @Override
        public int getHeight() {
            return fit().size(super.getHeight());
        }

        @Override
        public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            PageFit fit = PageFit.shown(recipe);
            if (org.kylebeep.legacyconnector.compat.nei.PageSpill.known(recipe) == null) {
                org.kylebeep.legacyconnector.compat.nei.PageSpill.show(recipe, org.kylebeep.legacyconnector.compat.nei.PageSpill.measure(super.getWidth(),
                        super.getHeight(), fit, off -> draw(recipe, off, -10_000, -10_000)));
            }
            fit.push(graphics);
            try {
                draw(recipe, graphics, fit.full() ? mouseX : fit.x(mouseX), fit.full() ? mouseY : fit.y(mouseY));
            } finally {
                graphics.pose().popPose();
            }
        }

        @Override
        public List<Component> getTooltipStrings(Recipe recipe, IRecipeSlotsView slots, double mouseX, double mouseY) {
            PageFit fit = PageFit.shown(recipe);
            return fit.full() ? tooltip(recipe, mouseX, mouseY) : tooltip(recipe, fit.x(mouseX), fit.y(mouseY));
        }

        @Override
        @SuppressWarnings({"deprecation", "removal"})
        public boolean handleInput(Recipe recipe, double mouseX, double mouseY, com.mojang.blaze3d.platform.InputConstants.Key input) {
            PageFit fit = PageFit.shown(recipe);
            if (!fit.full()) {
                mouseX = fit.x(mouseX);
                mouseY = fit.y(mouseY);
            }
            return input.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE && click(recipe, mouseX, mouseY, input.getValue());
        }
    }

    /**
     * JEI 4's {@code IRecipeLayoutDrawable} (a recipe a mod draws on its own screen): the modern JEI's own layout drawable of the bridged
     * category and recipe, at the place the mod sets; the ingredient under the mouse is the shown ingredient of the slot there.
     */
    static final class Drawable extends Layout {
        private final Category owner;
        private final Recipe recipe;
        private final legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> legacyFocus;
        private mezz.jei.api.gui.IRecipeLayoutDrawable<Recipe> modern;

        Drawable(Category owner, Recipe recipe, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
            super(owner.legacy);
            this.owner = owner;
            this.recipe = recipe;
            this.legacyFocus = focus;
        }

        private mezz.jei.api.gui.IRecipeLayoutDrawable<Recipe> modern() {
            if (modern != null) return modern;
            var rt = runtime;
            if (rt == null) return null;
            try {
                var factory = rt.getJeiHelpers().getFocusFactory();
                mezz.jei.api.recipe.IFocusGroup focuses = factory.getEmptyFocusGroup();
                if (legacyFocus != null) {
                    var role = legacyFocus.getMode() == legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode.INPUT ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
                    Object v = legacyFocus.getValue();
                    if (v instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) {
                        focuses = factory.createFocusGroup(List.of(factory.createFocus(role, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, Stacks1122.toModern(s))));
                    } else if (v instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) {
                        focuses = factory.createFocusGroup(List.of(factory.createFocus(role, NeoForgeTypes.FLUID_STACK, FluidBridge1122.toModern(f))));
                    }
                }
                var asked = focuses;
                modern = PageFit.whole(() -> rt.getRecipeManager().createRecipeLayoutDrawable(owner, recipe, asked).orElse(null));
                if (modern != null) modern.setPosition(posX, posY);
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(owner.legacy.getClass())) LOG.warn("1.12.2 JEI category {} has no recipe layout to draw: {}", owner.uid, e.toString());
            }
            return modern;
        }

        @Override
        public void setPosition(int x, int y) {
            super.setPosition(x, y);
            if (modern != null) modern.setPosition(x, y);
        }

        @Override
        public void drawRecipe(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, int mouseX, int mouseY) {
            var gui = RenderContext.gui();
            var m = gui == null ? null : modern();
            if (m != null) PageFit.whole(() -> {
                m.drawRecipe(gui, mouseX, mouseY);
                return null;
            });
        }

        @Override
        public void drawOverlays(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, int mouseX, int mouseY) {
            var gui = RenderContext.gui();
            var m = gui == null ? null : modern();
            if (m != null) PageFit.whole(() -> {
                m.drawOverlays(gui, mouseX, mouseY);
                return null;
            });
        }

        @Override
        public boolean isMouseOver(int mouseX, int mouseY) {
            var m = modern();
            return m != null && m.isMouseOver(mouseX, mouseY);
        }

        @Override
        public Object getIngredientUnderMouse(int mouseX, int mouseY) {
            var m = modern();
            if (m == null) return null;
            return m.getRecipeSlotUnderMouse(mouseX, mouseY).flatMap(s -> s.getDisplayedIngredient())
                    .map(t -> Jei1122Screens.legacyOf(t.getIngredient())).orElse(null);
        }
    }

    private static RecipeIngredientRole role(boolean input) {
        return input ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
    }

    /** The legacy slots as modern ones. */
    static void emit(Layout layout, IRecipeLayoutBuilder builder, PageFit fit) {
        Map<Placed, IRecipeSlotBuilder> built = new IdentityHashMap<>();
        var slots = layout.placed();
        for (var p : slots) {
            if (p.kind != Kind.OWN) built.put(p, emit(p, builder, fit));
        }
        for (var together : Layout.linked(slots)) {
            try {
                builder.createFocusLink(together.stream().map(built::get).toArray(IRecipeSlotBuilder[]::new));
            } catch (RuntimeException | LinkageError ex) {
                // a JEI without focus links keeps the slots independent
            }
        }
        for (var p : slots) if (p.kind == Kind.OWN) emitOwn(p, builder, fit);
        for (var h : layout.hidden()) {
            var hidden = builder.addInvisibleIngredients(role(h.input()));
            if (h.items() != null) hidden.addItemStacks(h.items());
            else hidden.addIngredients(NeoForgeTypes.FLUID_STACK, h.fluids());
        }
        if (layout.shapeless()) builder.setShapeless();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IRecipeSlotBuilder emit(Placed p, IRecipeLayoutBuilder builder, PageFit fit) {
        IRecipeSlotBuilder slot = builder.addSlot(role(p.input), JeiFit.x(fit, p.x), JeiFit.y(fit, p.y));
        boolean fluid = p.kind == Kind.FLUID;
        if (fluid) {
            slot.setFluidRenderer(p.capacity(), p.showsCapacity(), fit.size(p.width()), fit.size(p.height()));
            slot.addIngredients(NeoForgeTypes.FLUID_STACK, (List) p.stacks);
            if (p.overlay() != null && !p.drawsItself()) slot.setOverlay(JeiFit.of(modern(p.overlay()), fit), 0, 0);
        } else {
            slot.addItemStacks((List) p.stacks);
            if (!fit.full() && !p.drawsItself()) {
                slot.setCustomRenderer(VanillaTypes.ITEM_STACK, JeiFit.of(runtime.getIngredientManager().getIngredientRenderer(VanillaTypes.ITEM_STACK), fit, p.x, p.y));
            }
        }
        if (p.drawsItself()) slot.setCustomRenderer((mezz.jei.api.ingredients.IIngredientType) (fluid ? NeoForgeTypes.FLUID_STACK : VanillaTypes.ITEM_STACK), JeiFit.of(new SlotRenderer<>(p), fit, p.x, p.y));
        int edge = fluid ? 0 : -1;
        if (p.background() != null) slot.setBackground(JeiFit.of(modern(p.background()), fit), edge, edge);
        if (p.hasTooltips()) {
            slot.addRichTooltipCallback((view, tooltip) -> tooltip.addAll(p.tooltip(fluid
                    ? view.getDisplayedIngredient(NeoForgeTypes.FLUID_STACK).orElse(null) : view.getDisplayedItemStack().orElse(null))));
        }
        return slot;
    }

    /** An item or fluid slot drawn by the renderer its category gave it. */
    private record SlotRenderer<T>(Placed slot) implements mezz.jei.api.ingredients.IIngredientRenderer<T> {
        @Override
        public void render(GuiGraphics graphics, T shown) {
            slot.draw(graphics, shown, 0, 0);
        }

        @Override
        public List<net.minecraft.network.chat.Component> getTooltip(T shown, net.minecraft.world.item.TooltipFlag flag) {
            if (!(shown instanceof net.minecraft.world.item.ItemStack stack)) return slot.described(shown, flag.isAdvanced());
            var mc = net.minecraft.client.Minecraft.getInstance();
            return stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player, flag);
        }

        @Override
        public int getWidth() {
            return slot.kind == Kind.ITEM ? 16 : slot.width();
        }

        @Override
        public int getHeight() {
            return slot.kind == Kind.ITEM ? 16 : slot.height();
        }
    }

    /** A slot of a mod's own ingredient type: the bridged modern type, drawn by the slot's own legacy renderer or the type's, at the size the slot gave. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void emitOwn(Placed p, IRecipeLayoutBuilder builder, PageFit fit) {
        var bridged = (ModIngredientTypes.Bridged) ModIngredientTypes.of(p.cls);
        if (bridged == null) return;
        IRecipeSlotBuilder slot = builder.addSlot(role(p.input), JeiFit.x(fit, p.x), JeiFit.y(fit, p.y));
        slot.addIngredients(bridged.type(), (List) p.stacks);
        slot.setCustomRenderer(bridged.type(), JeiFit.of(((ModIngredientTypes.Renderer) bridged.renderer()).in(p), fit, p.x, p.y));
    }

    /** A legacy drawable where the modern JEI draws (icons, slot backgrounds and overlays). */
    static mezz.jei.api.gui.drawable.IDrawable modern(IDrawable legacy) {
        return new mezz.jei.api.gui.drawable.IDrawable() {
            @Override
            public int getWidth() {
                return legacy.getWidth();
            }

            @Override
            public int getHeight() {
                return legacy.getHeight();
            }

            @Override
            public void draw(GuiGraphics graphics, int x, int y) {
                Jei1122Host.draw(legacy, graphics, x, y);
            }
        };
    }
}
