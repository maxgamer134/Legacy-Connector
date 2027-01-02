package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mezz.jei.api.IModPlugin;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableAnimated;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableStatic;
import legacyconnector.v1_12_2.mezz.jei.api.gui.ITickTimer;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IIngredientType;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapperFactory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.PrivateUseColors;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * The plugins mods wrote for JEI 4 (Minecraft 1.12.2), for whichever recipe viewer is installed. This part finds and runs them, keeps what they
 * register, lays their recipes out and draws them, and is JEI 4's helpers to them. It names no class of a modern viewer: {@link Jei1122Bridge}
 * shows it in JEI, {@code compat.emi.Emi1122Plugin} in EMI, and what only the running viewer knows is asked of {@link #viewer}.
 */
public abstract class Jei1122Host {
    /**
     * Whether EMI runs the plugins ({@code compat.emi.Emi1122Host}): EMI is installed, and what answers as JEI, if anything, is Too Many Recipe
     * Viewers' emulation on EMI. That one skips a JEI plugin's recipes, catalysts and screens when the same mod has an EMI plugin, as this one has.
     */
    public static boolean onEmi(java.util.function.Predicate<String> loaded) {
        return loaded.test("emi") && (!loaded.test("jei") || loaded.test("toomanyrecipeviewers"));
    }

    static boolean onEmi() {
        var mods = net.neoforged.fml.ModList.get();
        return mods != null && onEmi(mods::isLoaded);
    }

    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/JEI1122");
    static final java.util.Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** The mods' own ingredient types the viewer took. */
    public static final java.util.Set<Class<?>> OWN_TYPES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    final List<IModPlugin> plugins = new ArrayList<>();
    private boolean loaded;
    public final List<Page> categories = new ArrayList<>();
    final Registry registry = new Registry();
    /** JEI 4's own categories, for the plugins that ask for them. */
    public final VanillaPages vanilla = new VanillaPages(this);
    /** The host of the viewer that runs the plugins, for the legacy runtime's recipe lookups. */
    static volatile Jei1122Host current;
    /** The running viewer; null before the first has started. */
    static volatile Jei1122Viewer viewer;

    protected Jei1122Host() {
        current = this;
        Jei1122Recipes.changed();
    }

    /** The viewer's form of a legacy category. */
    protected abstract Page page(IRecipeCategory<IRecipeWrapper> legacy, String namespace, String path, String uid);

    /** The layout behind JEI 4's {@code IRecipeLayoutDrawable}: a recipe a mod draws on its own screen. */
    protected abstract Layout drawable(Page page, Recipe recipe, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus);

    /** The viewer runs from now on: plugins asking JEI 4's runtime ask it. */
    protected static void running(Jei1122Viewer v) {
        viewer = v;
    }

    /** JEI 4's {@code BookmarkList.add}: the viewer's own bookmark action for that ingredient. */
    public static boolean mcc$bookmark(Object legacyIngredient) {
        var v = viewer;
        return v != null && v.bookmark(legacyIngredient);
    }

    final void loadPlugins() {
        if (loaded) return;
        loaded = true;
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        try {
            for (var data : legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get().getAll("mezz.jei.api.JEIPlugin")) names.add(data.getClassName());
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No 1.12.2 annotation table: {}", e.toString());
            return;
        }
        for (String name : names) {
            try {
                Class<?> c = Class.forName(name, true, Thread.currentThread().getContextClassLoader());
                if (!IModPlugin.class.isAssignableFrom(c)) continue;
                var ctor = c.getDeclaredConstructor();
                ctor.setAccessible(true);
                plugins.add((IModPlugin) ctor.newInstance());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("1.12.2 JEI plugin {} could not be created: {}", name, e.toString());
            }
        }
        if (!plugins.isEmpty()) LOG.info("1.12.2 JEI plugins: {}", plugins.stream().map(p -> p.getClass().getName()).toList());
    }

    /** The registration of a mod's own ingredient types, under both names JEI 4 gave it. */
    private static final class ModIngredients implements legacyconnector.v1_12_2.mezz.jei.api.IModIngredientRegistration,
            legacyconnector.v1_12_2.mezz.jei.api.ingredients.IModIngredientRegistration {
        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.IJeiHelpers getJeiHelpers() {
            return Helpers.INSTANCE;
        }

        @Override
        public <V> void register(IIngredientType<V> type, java.util.Collection<V> all,
                legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper<V> helper,
                legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> renderer) {
            if (type == null) return;
            Helpers.MOD_INGREDIENTS.put(type.getIngredientClass(), new Object[] {helper, renderer, all});
            Helpers.INGREDIENTS.mcc$register(type, helper, renderer);
        }
    }

    public final List<Jei1122Transfer.Entry> transfers() {
        return registry.transfers;
    }

    /** What the legacy plugins told JEI 4 about item subtypes, given to the viewer for the modern items of each legacy item. */
    static final class Subtypes implements legacyconnector.v1_12_2.mezz.jei.api.ISubtypeRegistry {
        /** Replaced as a whole: a recipe lookup reads it for every stack, a plugin writes it once at the start. */
        private volatile Map<legacyconnector.v1_12_2.net.minecraft.item.Item, ISubtypeInterpreter> interpreters = Map.of();

        /** The stack's tag as text with its keys in order: a recipe's result was read back from the data pack, so its equal tag can list them in another one. */
        static String tagText(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            var tag = stack.getTagCompound();
            return tag == null || tag.mcc$modern().isEmpty() ? ISubtypeInterpreter.NONE : tag.mcc$modern().toString();
        }

        @Override
        public void useNbtForSubtypes(legacyconnector.v1_12_2.net.minecraft.item.Item... items) {
            if (items == null) return;
            for (var item : items) {
                registerSubtypeInterpreter(item, Subtypes::tagText);
            }
        }

        @Override
        public synchronized void registerSubtypeInterpreter(legacyconnector.v1_12_2.net.minecraft.item.Item item, ISubtypeInterpreter interpreter) {
            // JEI 4 kept the first and logged the second; for some of the game's items that was its own
            if (item == null || interpreter == null || interpreters.containsKey(item) || legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.VanillaSubtypes.of(item) != null) return;
            Map<legacyconnector.v1_12_2.net.minecraft.item.Item, ISubtypeInterpreter> more = new java.util.LinkedHashMap<>(interpreters);
            more.put(item, interpreter);
            interpreters = more;
        }

        /** A plugin's, or for the game's own items JEI 4's; the viewer tells those apart by itself, so {@link #apply} has only the plugins'. */
        @Override
        public ISubtypeInterpreter getSubtypeInterpreter(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            if (stack == null || stack.isEmpty()) return null;
            var own = interpreters.get(stack.getItem());
            return own != null ? own : legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.VanillaSubtypes.of(stack.getItem());
        }

        /** What names the stack's subtype ("" for a plain one), or null when nothing interprets the item. */
        @Override
        public String getSubtypeInfo(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            var interpreter = getSubtypeInterpreter(stack);
            if (interpreter == null) return null;
            try {
                String info = interpreter.apply(stack);
                return info == null ? ISubtypeInterpreter.NONE : info;
            } catch (RuntimeException | LinkageError e) {
                return ISubtypeInterpreter.NONE;
            }
        }

        @Override
        public boolean hasSubtypeInterpreter(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            return getSubtypeInterpreter(stack) != null;
        }

        String infoOf(net.minecraft.world.item.ItemStack modern) {
            String info = getSubtypeInfo(Stacks1122.fromModern(modern));
            return info == null ? ISubtypeInterpreter.NONE : info;
        }

        boolean interprets(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
            return interpreters.containsKey(item);
        }

        /** Every modern item of the legacy items a plugin interprets; {@link #infoOf} tells its stacks apart. */
        void apply(java.util.function.Consumer<net.minecraft.world.item.Item> register) {
            java.util.Set<net.minecraft.world.item.Item> registered = new java.util.HashSet<>(); // two legacy items may be one today
            for (var item : interpreters.keySet()) {
                java.util.Set<net.minecraft.world.item.Item> modern = new java.util.LinkedHashSet<>();
                try {
                    var base = ItemBridge1122.modern(item, 0);
                    if (base != null) modern.add(base);
                    for (int meta : ItemBridge1122.subtypeMetas(item)) {
                        var m = ItemBridge1122.modern(item, meta);
                        if (m != null) modern.add(m);
                    }
                    for (var m : modern) if (registered.add(m)) register.accept(m);
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("No JEI subtypes for {}: {}", item, e.toString());
                }
            }
        }
    }

    static void guard(IModPlugin plugin, String what, Runnable run) {
        watched("plugin " + plugin.getClass().getName() + ": " + what, () -> {
            try {
                run.run();
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.12.2 JEI plugin {} failed in {}", plugin.getClass().getName(), what, e);
            }
        });
    }

    /** Names a step that stalls the viewer's start (an endless or very slow loop over a mod's own recipes) while it is still running. */
    static void watched(String what, Runnable run) {
        Thread caller = Thread.currentThread();
        java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.CompletableFuture.delayedExecutor(10, java.util.concurrent.TimeUnit.SECONDS).execute(() -> {
            if (done.get()) return;
            LOG.warn("1.12.2 JEI {} has been running for 10 seconds, at:{}", what,
                    java.util.Arrays.stream(caller.getStackTrace()).limit(25).map(f -> "\n    at " + f).collect(java.util.stream.Collectors.joining()));
        });
        long start = System.nanoTime();
        try {
            run.run();
        } finally {
            done.set(true);
            long ms = (System.nanoTime() - start) / 1_000_000;
            if (ms > 2000) LOG.info("1.12.2 JEI {} took {} ms", what, ms);
        }
    }

    /** What tells the stacks of an item apart, as the plugins say ({@link Helpers#SUBTYPES}). */
    protected final void interpretSubtypes() {
        loadPlugins();
        for (IModPlugin p : plugins) guard(p, "registerItemSubtypes", () -> p.registerItemSubtypes(Helpers.SUBTYPES));
    }

    /** The interpreted items, each with what names the subtype of its stacks. */
    protected static void eachInterpreted(java.util.function.BiConsumer<net.minecraft.world.item.Item, java.util.function.Function<net.minecraft.world.item.ItemStack, String>> register) {
        Helpers.SUBTYPES.apply(item -> register.accept(item, Helpers.SUBTYPES::infoOf));
    }

    /** The mods' own ingredient types ({@link Helpers#MOD_INGREDIENTS}); the viewer adds those it takes to {@link #OWN_TYPES}. */
    protected final void registerOwnTypes() {
        loadPlugins();
        Helpers.MOD_INGREDIENTS.clear();
        OWN_TYPES.clear();
        Helpers.BLACKLIST.clear(); // each start of JEI 4 asked the plugins for it again
        Helpers.fuels = null;
        Helpers.potionIngredients = null;
        Helpers.INGREDIENTS.mcc$reset();
        legacyconnector.v1_12_2.mezz.jei.Internal.setIngredientRegistry(Helpers.INGREDIENTS);
        legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.setModIdHelper(legacyconnector.v1_12_2.mezz.jei.startup.ForgeModIdHelper.getInstance());
        if (legacyconnector.v1_12_2.mezz.jei.JustEnoughItems.getProxy() instanceof legacyconnector.v1_12_2.mezz.jei.startup.ProxyCommonClient proxy) proxy.mcc$plugins(plugins);
        for (IModPlugin p : plugins) {
            guard(p, "registerIngredients", () -> {
                var modIngredients = new ModIngredients();
                p.registerIngredients((legacyconnector.v1_12_2.mezz.jei.api.IModIngredientRegistration) modIngredients);
                p.registerIngredients((legacyconnector.v1_12_2.mezz.jei.api.ingredients.IModIngredientRegistration) modIngredients);
            });
        }
    }

    /** A mod's own ingredient type as the mod gave it to JEI 4. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public record OwnType(Class<?> cls, legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper helper,
            legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer renderer, java.util.Collection<?> all) {
        public void draw(GuiGraphics graphics, Object ingredient, int x, int y) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            drawOwn(renderer, graphics, ingredient);
            graphics.pose().popPose();
        }

        public List<Component> tooltip(Object ingredient, boolean advanced) {
            return tooltipOfOwn(renderer, ingredient, advanced);
        }

        /** What cheat mode gives for it; empty for most. */
        public net.minecraft.world.item.ItemStack cheatStack(Object ingredient) {
            var stack = helper.getCheatItemStack(ingredient);
            return stack == null || stack.isEmpty() ? net.minecraft.world.item.ItemStack.EMPTY : Stacks1122.toModern(stack);
        }
    }

    /** The types {@link #registerOwnTypes} got; those without a helper or renderer cannot be shown. */
    protected static List<OwnType> ownTypes() {
        List<OwnType> out = new ArrayList<>();
        for (var e : Helpers.MOD_INGREDIENTS.entrySet()) {
            Object[] o = e.getValue();
            if (o[0] == null || o[1] == null) continue;
            out.add(new OwnType(e.getKey(), (legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper<?>) o[0],
                    (legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<?>) o[1], o[2] == null ? List.of() : List.copyOf((java.util.Collection<?>) o[2])));
        }
        return out;
    }

    /** A legacy ingredient renderer at the pose's origin. */
    static <V> void drawOwn(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> legacy, GuiGraphics graphics, V ingredient) {
        RenderContext.beginGui(graphics);
        try {
            legacy.render(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), 0, 0, ingredient);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (FAILED.add(legacy.getClass())) LOG.debug("1.12.2 JEI renderer {} failed: {}", legacy.getClass().getName(), e.toString());
        } finally {
            RenderContext.end();
        }
    }

    static <V> List<Component> tooltipOfOwn(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> legacy, V ingredient, boolean advanced) {
        List<Component> out = new ArrayList<>();
        try {
            var lines = legacy.getTooltip(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), ingredient,
                    legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.mcc$of(advanced));
            if (lines != null) out.addAll(PrivateUseColors.components(lines));
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(legacy.getClass())) LOG.debug("1.12.2 JEI tooltip of {} failed: {}", legacy.getClass().getName(), e.toString());
        }
        return out;
    }

    /** Entries of the list that open into several ingredients: the modern viewers have none, so the ingredients of a group stay listed one by one. */
    static final legacyconnector.v1_12_2.mezz.jei.api.ICollapsibleGroupRegistry GROUPS = (id, translationKey) -> new legacyconnector.v1_12_2.mezz.jei.api.ICollapsibleGroupRegistry.Builder() {
        @Override
        public <T> legacyconnector.v1_12_2.mezz.jei.api.ICollapsibleGroupRegistry.Builder addAny(IIngredientType<T> ingredientType, java.util.function.Predicate<T> matcher) {
            return this;
        }

        @Override
        public void build() {
            LOG.debug("1.12.2 JEI group {} is not collapsed: the viewer has no groups", id);
        }
    };

    /** Runs the plugins' registration: the categories with their recipes, and all else into {@link #registry}. */
    protected final void collect() {
        loadPlugins();
        categories.clear();
        registry.clear();
        vanilla.clear();
        Jei1122Recipes.changed();
        List<IRecipeCategory<?>> legacy = new ArrayList<>();
        for (IModPlugin p : plugins) {

            guard(p, "registerCategories", () -> p.registerCategories(new legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategoryRegistration() {
                @Override
                public void addRecipeCategories(IRecipeCategory<?>... recipeCategories) {
                    for (var c : recipeCategories) if (c != null) legacy.add(c);
                }

                @Override
                public legacyconnector.v1_12_2.mezz.jei.api.IJeiHelpers getJeiHelpers() {
                    return Helpers.INSTANCE;
                }
            }));
        }
        // JEI 4 had categories, recipes and catalysts from register(); a viewer may ask for them in another order
        for (IModPlugin p : plugins) {
            guard(p, "onJeiHelpersAvailable", () -> p.onJeiHelpersAvailable(Helpers.INSTANCE)); // JEI 2: plugins keep both for register()
            guard(p, "onItemRegistryAvailable", () -> p.onItemRegistryAvailable(OldItems.INSTANCE));
            guard(p, "register", () -> p.register(registry));
        }
        for (IModPlugin p : plugins) guard(p, "registerCollapsibleGroups", () -> p.registerCollapsibleGroups(GROUPS));
        legacy.addAll(registry.extraCategories);
        registry.resolvePending();
        java.util.Set<String> paths = new java.util.HashSet<>();
        var mods = new java.util.LinkedHashMap<String, String>();
        for (var mod : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getModList()) mods.put(mod.getModId(), mod.getName());
        for (IRecipeCategory<?> c : legacy) {
            try {
                String uid = c.getUid();
                String said = c.getModName(), mod = org.kylebeep.legacyconnector.core.CreatorMods.ofCategory(said, uid, mods);
                String ns = mod != null ? sanitize(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.modernModId(mod))
                        : sanitize(said == null || said.isBlank() ? "legacy" : said);
                String path = sanitize(uid);
                if (!paths.add(ns + ":" + path)) continue;
                @SuppressWarnings("unchecked")
                var cat = (IRecipeCategory<IRecipeWrapper>) c;
                categories.add(page(cat, ns, path, uid));
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.12.2 JEI category {} could not be added: {}", c.getClass().getName(), e.toString());
            }
        }
        for (Page c : categories) watched("recipes of category " + c.uid, () -> c.recipes.addAll(wrappers(c)));
        if (!categories.isEmpty()) LOG.info("1.12.2 JEI categories: {}", categories.stream().map(c -> c.uid + " (" + c.recipes.size() + ")").toList());
    }

    /** The recipes added for a category as wrappers (a recipe object of the mod goes through the factory it registered with handleRecipes). */
    private List<Recipe> wrappers(Page c) {
        List<Recipe> out = new ArrayList<>();
        for (Object o : registry.recipes.getOrDefault(c.uid, List.of())) {
            if (o == null) continue;
            IRecipeWrapper w = registry.wrapper(o, c.uid);
            if (w != null) out.add(new Recipe(w, c));
            else if (FAILED.add(o.getClass())) LOG.warn("1.12.2 JEI recipe {} of {} has no wrapper; dropped", o.getClass().getName(), c.uid);
        }
        return out;
    }

    /** The item that stands for a category without an icon of its own: its first machine, else a crafting table. */
    protected final net.minecraft.world.item.ItemStack iconStack(Page c) {
        for (var cat : registry.catalysts) {
            if (cat.uids.contains(c.uid) && cat.ingredient instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) return Stacks1122.toModern(s);
        }
        return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE);
    }

    private static String sanitize(String s) {
        String out = s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
        return out.isEmpty() ? "category" : out;
    }

    /** Whether a category of that name is there: a mod's, or one of the vanilla ones. */
    final boolean knows(String uid) {
        for (Page c : categories) if (c.uid.equals(uid)) return true;
        return VanillaPages.ALL.contains(uid);
    }

    /** The legacy form of what the viewer holds (items and fluids are the shim's, a mod's own types are the same objects). */
    public static Object legacyIngredient(Object modern) {
        if (modern instanceof net.minecraft.world.item.ItemStack s) return Stacks1122.fromModern(s);
        if (modern instanceof net.neoforged.neoforge.fluids.FluidStack f) return FluidBridge1122.fromModern(f);
        return modern;
    }

    /** A place of a legacy GUI an ingredient can be dropped on. */
    public record Target(java.awt.Rectangle area, java.util.function.Consumer<Object> accept) {}

    /** Where the ghost handlers registered for the GUI take the ingredient (a legacy one); {@code start}: it is being dragged, not only pointed at. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final List<Target> ghostTargets(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen gui, Object legacy, boolean start) {
        List<Target> out = new ArrayList<>();
        if (gui == null) return out;
        var ghosts = Helpers.OVERLAY == null ? new legacyconnector.v1_12_2.mezz.jei.gui.ghost.GhostIngredientDragManager() : Helpers.OVERLAY.mcc$ghosts();
        boolean told = false;
        for (Ghost g : registry.ghosts) {
            if (!g.guiClass().isInstance(gui)) continue;
            try {
                var targets = ((legacyconnector.v1_12_2.mezz.jei.api.gui.IGhostIngredientHandler) g.handler()).getTargets(gui, legacy, start);
                if (targets == null || targets.isEmpty()) continue;
                if (!told) {
                    told = true;
                    if (start) ghosts.mcc$start(Jei1122Overlay.drag(g.handler(), targets, legacy));
                    else ghosts.mcc$hover(legacy);
                }
                for (Object o : targets) {
                    var t = (legacyconnector.v1_12_2.mezz.jei.api.gui.IGhostIngredientHandler.Target) o;
                    out.add(new Target(t.getArea(), t::accept));
                }
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(g.handler().getClass())) LOG.warn("1.12.2 JEI ghost handler {} failed: {}", g.handler().getClass().getName(), e.toString());
            }
        }
        return out;
    }

    /** The drag ended, on a target or beside them. */
    public final void ghostsDone() {
        if (Helpers.OVERLAY != null) Helpers.OVERLAY.mcc$ghosts().mcc$ended();
        for (Ghost g : registry.ghosts) {
            try {
                g.handler().onComplete();
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("1.12.2 JEI ghost handler {} onComplete failed: {}", g.handler().getClass().getName(), e.toString());
            }
        }
    }

    /** The areas of a legacy GUI that open recipes, relative to the GUI. */
    public final List<ClickArea> clickAreas(Object gui) {
        List<ClickArea> out = new ArrayList<>();
        if (gui != null) for (var a : registry.clickAreas) if (a.guiClass.isInstance(gui)) out.add(a);
        return out;
    }

    /** What the plugins keep clear of the viewer beside a legacy GUI (side tabs), in screen coordinates. */
    public final List<java.awt.Rectangle> extraAreas(legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer gui) {
        List<java.awt.Rectangle> out = new ArrayList<>();
        if (gui == null) return out;
        for (var h : registry.guiHandlers) {
            try {
                if (!h.getGuiContainerClass().isInstance(gui)) continue;
                @SuppressWarnings("unchecked")
                var handler = (legacyconnector.v1_12_2.mezz.jei.api.gui.IAdvancedGuiHandler<legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer>) h;
                var areas = handler.getGuiExtraAreas(gui);
                if (areas != null) for (var r : areas) out.add(new java.awt.Rectangle(r.x, r.y, r.width, r.height));
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(h.getClass())) LOG.warn("1.12.2 JEI GUI handler {} failed: {}", h.getClass().getName(), e.toString());
            }
        }
        return out;
    }

    /** The ingredient a plugin says is under the mouse on a legacy screen (a tank it draws itself), as the legacy object, or null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final Object ingredientAt(Object gui, int mouseX, int mouseY) {
        for (var h : registry.guiHandlers) {
            try {
                if (!h.getGuiContainerClass().isInstance(gui)) continue;
                Object o = ((legacyconnector.v1_12_2.mezz.jei.api.gui.IAdvancedGuiHandler) h)
                        .getIngredientUnderMouse((legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer) gui, mouseX, mouseY);
                if (o != null) return o;
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(h.getClass())) LOG.warn("1.12.2 JEI GUI handler {} failed: {}", h.getClass().getName(), e.toString());
            }
        }
        for (var h : registry.globalHandlers) {
            try {
                Object o = h.getIngredientUnderMouse(mouseX, mouseY);
                if (o != null) return o;
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(h.getClass())) LOG.warn("1.12.2 JEI global GUI handler {} failed: {}", h.getClass().getName(), e.toString());
            }
        }
        return null;
    }

    /** What the global handlers keep clear of the viewer on any screen. */
    public final List<java.awt.Rectangle> globalAreas() {
        List<java.awt.Rectangle> out = new ArrayList<>();
        for (var h : registry.globalHandlers) {
            try {
                var areas = h.getGuiExtraAreas();
                if (areas != null) for (var r : areas) if (r != null) out.add(new java.awt.Rectangle(r.x, r.y, r.width, r.height));
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(h.getClass())) LOG.warn("1.12.2 JEI global GUI handler {} failed: {}", h.getClass().getName(), e.toString());
            }
        }
        return out;
    }

    /** Where a plugin's screen handler says the screen's own part is, so that the viewer may stand beside it; null when none says so. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final java.awt.Rectangle placeOf(Object gui) {
        for (var e : registry.screenHandlers) {
            if (gui == null || !e.getKey().isInstance(gui)) continue;
            try {
                var p = (legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiProperties) ((legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiScreenHandler) e.getValue())
                        .apply((legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen) gui);
                return p == null ? null : new java.awt.Rectangle(p.getGuiLeft(), p.getGuiTop(), p.getGuiXSize(), p.getGuiYSize());
            } catch (RuntimeException | LinkageError ex) {
                if (FAILED.add(e.getValue().getClass())) LOG.warn("1.12.2 JEI screen handler {} failed: {}", e.getValue().getClass().getName(), ex.toString());
                return null;
            }
        }
        return null;
    }

    /** What the registry plugins (answering lookups themselves) list for the category without being asked for an ingredient; none that was hidden. */
    public final List<Recipe> pluginRecipes(Page c) {
        return pluginRecipes(c, null);
    }

    /** The same for what is looked up. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final List<Recipe> pluginRecipes(Page c, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
        if (registry.registryPlugins.isEmpty()) return List.of();
        List<Recipe> out = new ArrayList<>();
        for (var p : registry.registryPlugins) {
            try {
                List<?> wrappers = focus == null ? p.getRecipeWrappers((IRecipeCategory) c.legacy) : p.getRecipeWrappers((IRecipeCategory) c.legacy, focus);
                if (wrappers != null) for (Object w : wrappers) if (!c.hidden.contains(w)) out.add(new Recipe((IRecipeWrapper) w, c));
            } catch (RuntimeException | LinkageError e) {
                pluginFailed(p, e);
            }
        }
        return out;
    }

    /** The categories the registry plugins name for what is looked up. */
    final java.util.Set<String> pluginCategories(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (var p : registry.registryPlugins) {
            try {
                var uids = p.getRecipeCategoryUids(focus);
                if (uids != null) out.addAll(uids);
            } catch (RuntimeException | LinkageError e) {
                pluginFailed(p, e);
            }
        }
        return out;
    }

    private static void pluginFailed(Object plugin, Throwable e) {
        if (FAILED.add(plugin.getClass())) LOG.warn("1.12.2 JEI registry plugin {} failed: {}", plugin.getClass().getName(), e.toString());
    }

    /** What a recipe takes and makes by its wrapper (JEI 4 found recipes by these, not by the slots), as the viewer's stacks, slot by slot. */
    public record Parts(List<List<Object>> in, List<List<Object>> made) {}

    public static Parts partsOf(Recipe recipe) {
        var ingredients = new Ingredients();
        try {
            recipe.wrapper().getIngredients(ingredients);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(recipe.wrapper().getClass())) LOG.warn("1.12.2 JEI recipe {} of {} does not tell its ingredients: {}", recipe.wrapper().getClass().getName(), recipe.category().uid, e.toString());
        }
        var in = modernLists(ingredients.inputs);
        in.forEach(Layout::addDeepslate);
        return new Parts(in, modernLists(ingredients.outputs));
    }

    private static List<List<Object>> modernLists(Map<Class<?>, List<List<?>>> byType) {
        List<List<Object>> out = new ArrayList<>();
        for (var e : byType.entrySet()) {
            for (List<?> slot : e.getValue()) {
                List<Object> stacks = new ArrayList<>();
                for (Object o : slot) {
                    if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) {
                        if (!s.isEmpty()) stacks.add(Stacks1122.toModern(s));
                    } else if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) {
                        var modern = FluidBridge1122.toModern(f);
                        if (modern != null && !modern.isEmpty()) stacks.add(modern);
                    } else if (o != null && OWN_TYPES.contains(e.getKey())) {
                        stacks.add(o);
                    }
                }
                if (!stacks.isEmpty()) out.add(stacks);
            }
        }
        return out;
    }

    /** Whether the recipe uses a placeholder fluid for something other than moving it between containers ({@link FluidUseRule}). */
    public static boolean usesPlain(Parts parts, net.neoforged.neoforge.fluids.FluidStack placeholder) {
        List<Object> in = parts.in().stream().flatMap(List::stream).toList(), made = parts.made().stream().flatMap(List::stream).toList();
        if (java.util.stream.Stream.concat(in.stream(), made.stream()).noneMatch(o -> o instanceof net.neoforged.neoforge.fluids.FluidStack f
                && f.getFluid() == placeholder.getFluid() && f.getComponentsPatch().isEmpty())) return false;
        return !FluidUseRule.onlyMovesBetweenContainers(useOf(in, made, placeholder));
    }

    static FluidUseRule.Recipe useOf(List<?> in, List<?> made, net.neoforged.neoforge.fluids.FluidStack placeholder) {
        var kept = FluidUseRule.onBothSides(itemsOf(in), itemsOf(made));
        return new FluidUseRule.Recipe(usesOf(in, kept, placeholder), usesOf(made, kept, placeholder));
    }

    private static List<net.minecraft.world.item.Item> itemsOf(List<?> side) {
        List<net.minecraft.world.item.Item> out = new ArrayList<>();
        for (Object o : side) if (o instanceof net.minecraft.world.item.ItemStack s && !s.isEmpty()) out.add(s.getItem());
        return out;
    }

    private static List<FluidUseRule.Part> usesOf(List<?> side, java.util.Set<net.minecraft.world.item.Item> kept, net.neoforged.neoforge.fluids.FluidStack placeholder) {
        List<FluidUseRule.Part> out = new ArrayList<>();
        for (Object value : side) {
            if (value instanceof net.neoforged.neoforge.fluids.FluidStack fluid) {
                out.add(fluid.getFluid() == placeholder.getFluid() ? FluidUseRule.Part.SAME_FLUID : FluidUseRule.Part.OTHER_FLUID);
            } else if (value instanceof net.minecraft.world.item.ItemStack item && !item.isEmpty() && (kept.contains(item.getItem())
                    || item.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM) != null)) {
                out.add(FluidUseRule.Part.CONTAINER);
            } else {
                out.add(FluidUseRule.Part.OTHER);
            }
        }
        return out;
    }

    /** The book JEI 4 looked up for an enchantment. */
    public static net.minecraft.world.item.ItemStack enchantedBook(legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData data) {
        return Stacks1122.toModern(Helpers.INGREDIENTS.getIngredientHelper(data).getCheatItemStack(data));
    }

    /** Whether a plugin hid the category while the game runs. */
    public static boolean categoryHidden(String uid) {
        return Helpers.HIDDEN_CATEGORIES.contains(uid);
    }

    /** A category of the viewer's own as a legacy plugin sees it. */
    protected static IRecipeCategory<?> otherCategory(String uid, String title, String modId, int width, int height) {
        return new Helpers.OtherCategory(uid, title, modId, width, height);
    }

    public static <V> legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<V> focusOf(V legacy, boolean output) {
        return new Helpers.Focus<>(legacy, output ? legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode.OUTPUT : legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode.INPUT);
    }

    public final List<Catalyst> catalysts() {
        return registry.catalysts;
    }

    public final List<Info> info() {
        return registry.info;
    }

    /**
     * What the game's viewer is given for one of JEI's own categories: what the plugins added there and, for crafting, the mod's recipes of a class of its
     * own ({@link #leftOutCrafting}). JEI 4 listed every recipe of the crafting registry a handler takes.
     */
    public final List<Object> addedRecipes(String uid) {
        List<Object> out = recipesOf(uid);
        if (!VanillaRecipeCategoryUid.CRAFTING.equals(uid)) return out;
        var manager = VanillaPages.manager();
        if (manager == null) return out;
        var known = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        known.addAll(out);
        for (Object o : leftOutCrafting(org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122.crafting(manager), manager)) if (known.add(o)) out.add(o);
        return out;
    }

    /**
     * The wrappers of the crafting recipes the game's viewer leaves out: a recipe that decides for itself in code is a special recipe of the game, and the
     * viewer lists none of those. A recipe a data pack took away is not in the game at all and stays out.
     */
    final List<Object> leftOutCrafting(Iterable<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> recipes,
            net.minecraft.world.item.crafting.RecipeManager manager) {
        List<Object> out = new ArrayList<>();
        for (var recipe : recipes) {
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.GameRecipes1122.isGame(recipe)) continue;
            boolean special = false, listed = false;
            for (var id : org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122.idsOf(recipe)) {
                var holder = manager.byKey(id).orElse(null);
                if (holder == null) continue;
                if (holder.value().isSpecial()) special = true;
                else listed = true;
            }
            if (!special || listed) continue;
            IRecipeWrapper wrapper = registry.wrapper(recipe, VanillaRecipeCategoryUid.CRAFTING);
            if (wrapper != null) out.add(wrapper);
        }
        return out;
    }

    /** What the plugins added to a category of the viewer itself, as wrappers: the same ones each time. */
    public final List<Object> recipesOf(String uid) {
        List<Object> out = new ArrayList<>();
        for (Object o : registry.recipes.getOrDefault(uid, List.of())) {
            IRecipeWrapper w = o == null ? null : registry.wrapper(o, uid);
            if (w != null) out.add(w);
            else if (o != null && FAILED.add(o.getClass())) LOG.warn("1.12.2 JEI recipe {} of {} has no wrapper; dropped", o.getClass().getName(), uid);
        }
        return out;
    }

    static List<net.minecraft.world.item.ItemStack> modernStacks(List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> in) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        if (in != null) for (var s : in) if (s != null && !s.isEmpty()) out.add(Stacks1122.toModern(s));
        return out;
    }

    /**
     * The plain stack of a fluid that exists only with a tag (a blockless fluid whose colour is asked of the stack: Thermal's potion fluid takes it
     * from the potion in the tag). Its tagless stack is a placeholder with the mod's fallback colour (flat pink in the ingredient list); the
     * tagged stacks of its recipes stay reachable from the recipes, buckets and tanks.
     */
    public static List<net.neoforged.neoforge.fluids.FluidStack> untaggedStackDependentFluids() {
        List<net.neoforged.neoforge.fluids.FluidStack> out = new ArrayList<>();
        for (var legacy : FluidBridge1122.fluidTypes().values()) {
            try {
                if (legacy.getBlock() != null) continue;
                if (!org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122.overrides(legacy, "getColor", legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class)) continue;
                var modern = FluidBridge1122.modernOf(legacy);
                if (modern != null) out.add(new net.neoforged.neoforge.fluids.FluidStack(modern, 1000));
            } catch (RuntimeException | LinkageError e) {
                // a fluid that cannot be asked stays listed
            }
        }
        return out;
    }

    /**
     * The modern stacks a hidden 1.12 stack stands for. JEI 1.12 hid exactly that subtype, or every subtype for the wildcard metadata; a subtype
     * that has no modern item of its own (never listed, so never shown) hides nothing, where converting it would hide the item's base variant
     * (a mod hiding its unused metadata 4 hid the first variant the players need).
     */
    public static List<net.minecraft.world.item.ItemStack> hiddenStacks(legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) {
        var item = s.getItem();
        int meta = s.mcc$rawDamage();
        var variants = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item);
        if (!variants.isEmpty() && meta == 32767) {
            List<net.minecraft.world.item.ItemStack> all = new ArrayList<>();
            for (var m : new java.util.LinkedHashSet<>(variants.values())) all.add(new net.minecraft.world.item.ItemStack(m));
            return all;
        }
        if (!variants.isEmpty() && !variants.containsKey(meta) && item.getHasSubtypes() && !item.isDamageable()) return List.of();
        var modern = Stacks1122.toModern(s);
        // JEI 4 hid by item and subtype, whatever the stack's tag (or by a plugin's interpreter); a plain stack hides all of its item's stacks
        if (!variants.isEmpty() && !Helpers.SUBTYPES.interprets(item)) modern = new net.minecraft.world.item.ItemStack(modern.getItem());
        return List.of(modern);
    }

    /** What the plugins took out of the ingredient list, as the viewer's stacks; {@code own}: the mods' own ingredients. */
    protected static void blacklisted(List<net.minecraft.world.item.ItemStack> items, List<net.neoforged.neoforge.fluids.FluidStack> fluids, List<Object> own) {
        for (Object o : Helpers.BLACKLIST.values()) {
            if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) items.addAll(hiddenStacks(s));
            else if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) fluids.add(FluidBridge1122.toModern(f));
            else if (o instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData data) items.add(enchantedBook(data));
            else own.add(o);
        }
    }

    /** The viewer runs: the plugins get JEI 4's runtime. */
    protected final void started() {
        Helpers.HIDDEN_CATEGORIES.clear();
        Jei1122Recipes.changed();
        var filter = new legacyconnector.v1_12_2.mezz.jei.ingredients.IngredientFilter();
        Helpers.OVERLAY = new legacyconnector.v1_12_2.mezz.jei.gui.overlay.IngredientListOverlay(filter);
        Helpers.RUNTIME = new legacyconnector.v1_12_2.mezz.jei.runtime.JeiRuntime(Helpers.RECIPES, Helpers.OVERLAY, Helpers.BOOKMARKS, Helpers.RECIPES_GUI, filter);
        legacyconnector.v1_12_2.mezz.jei.Internal.setIngredientFilter(filter);
        legacyconnector.v1_12_2.mezz.jei.Internal.setRuntime(Helpers.RUNTIME);
        if (legacyconnector.v1_12_2.mezz.jei.JustEnoughItems.getProxy() instanceof legacyconnector.v1_12_2.mezz.jei.startup.ProxyCommonClient proxy) proxy.mcc$starter().mcc$started();
        for (IModPlugin p : plugins) guard(p, "onRecipeRegistryAvailable", () -> p.onRecipeRegistryAvailable(Helpers.RUNTIME.getRecipeRegistry()));
        for (IModPlugin p : plugins) guard(p, "onRuntimeAvailable", () -> p.onRuntimeAvailable(Helpers.RUNTIME));
    }

    // ------------------------------------------------------------------ what the legacy plugins register

    /** A {@code handleRecipes} call as the handler JEI 4 made of it. */
    @SuppressWarnings("unchecked")
    record Handler(Class<?> recipeClass, IRecipeWrapperFactory<?> factory, String uid) implements legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<Object> {
        @Override public Class<Object> getRecipeClass() { return (Class<Object>) recipeClass; }
        @Override public String getRecipeCategoryUid() { return uid; }
        @Override public IRecipeWrapper getRecipeWrapper(Object recipe) { return ((IRecipeWrapperFactory<Object>) factory).getRecipeWrapper(recipe); }
        @Override public boolean isRecipeValid(Object recipe) { return true; }
    }

    /** A recipe object in a category; two equal objects are two recipes. */
    record RecipeKey(String uid, Object recipe) {
        @Override public boolean equals(Object o) { return o instanceof RecipeKey k && k.recipe == recipe && k.uid.equals(uid); }
        @Override public int hashCode() { return System.identityHashCode(recipe) * 31 + uid.hashCode(); }
    }

    public record Catalyst(Object ingredient, List<String> uids) {}

    public record ClickArea(Class<?> guiClass, int x, int y, int w, int h, String[] uids) {}

    public record Info(List<?> ingredients, String[] keys) {}

    record Ghost(Class<?> guiClass, legacyconnector.v1_12_2.mezz.jei.api.gui.IGhostIngredientHandler<?> handler) {}

    static final class Registry implements legacyconnector.v1_12_2.mezz.jei.api.IModRegistry {
        final Map<String, List<Object>> recipes = new LinkedHashMap<>();
        final List<Handler> handlers = new ArrayList<>();
        final List<Catalyst> catalysts = new ArrayList<>();
        final List<ClickArea> clickAreas = new ArrayList<>();
        final List<Info> info = new ArrayList<>();
        final List<legacyconnector.v1_12_2.mezz.jei.api.gui.IAdvancedGuiHandler<?>> guiHandlers = new ArrayList<>();
        final List<legacyconnector.v1_12_2.mezz.jei.api.gui.IGlobalGuiHandler> globalHandlers = new ArrayList<>();
        final List<Map.Entry<Class<?>, legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiScreenHandler<?>>> screenHandlers = new ArrayList<>();
        /** Categories registered from register() (JEI 3 style) instead of registerCategories. */
        final List<IRecipeCategory<?>> extraCategories = new ArrayList<>();
        /** JEI 3 recipe handlers and the recipe objects waiting for them. */
        final List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<?>> jei3Handlers = new ArrayList<>();
        final List<Object> pendingRecipes = new ArrayList<>();
        final List<Jei1122Transfer.Entry> transfers = new ArrayList<>();
        final List<Ghost> ghosts = new ArrayList<>();
        final List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeRegistryPlugin> registryPlugins = new ArrayList<>();
        /** The wrapper made for each recipe object: a plugin that asks for it again gets the same one, which it can then hide. */
        final Map<RecipeKey, IRecipeWrapper> wrapperOf = new java.util.concurrent.ConcurrentHashMap<>();
        /** The recipe object behind a wrapper of {@link #wrapperOf}. */
        final Map<IRecipeWrapper, Object> recipeOf = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
        /** The machines by category and by id, with JEI 4's own; null until asked for. */
        private volatile Map<String, List<Object>> machines;
        private volatile Map<Object, java.util.Set<String>> machineIds;
        private List<Handler> ownHandlers;

        void clear() {
            wrapperOf.clear();
            recipeOf.clear();
            machines = null;
            machineIds = null;
            extraCategories.clear();
            jei3Handlers.clear();
            pendingRecipes.clear();
            transfers.clear();
            ghosts.clear();
            registryPlugins.clear();
            recipes.clear();
            handlers.clear();
            catalysts.clear();
            clickAreas.clear();
            info.clear();
            guiHandlers.clear();
            globalHandlers.clear();
            screenHandlers.clear();
        }

        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.IJeiHelpers getJeiHelpers() {
            return Helpers.INSTANCE;
        }

        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRegistry getIngredientRegistry() {
            return Helpers.INGREDIENTS;
        }

        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.IItemRegistry getItemRegistry() {
            return OldItems.INSTANCE;
        }

        @Override
        public void addRecipes(java.util.Collection<?> list, String uid) {
            if (list != null && uid != null) recipes.computeIfAbsent(uid, k -> new ArrayList<>()).addAll(list);
        }

        @Override
        public <T> void handleRecipes(Class<T> recipeClass, IRecipeWrapperFactory<T> factory, String uid) {
            if (recipeClass != null && factory != null && uid != null) handlers.add(new Handler(recipeClass, factory, uid));
        }

        @Override
        public void addRecipeClickArea(Class<? extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer> guiClass, int x, int y, int w, int h, String... uids) {
            if (guiClass != null && uids != null) clickAreas.add(new ClickArea(guiClass, x, y, w, h, uids));
        }

        @Override
        public void addRecipeCatalyst(Object ingredient, String... uids) {
            if (ingredient == null || uids == null) return;
            catalysts.add(new Catalyst(ingredient, List.of(uids)));
            machines = null;
            machineIds = null;
        }

        private void sortMachines() {
            Map<String, List<Object>> byUid = new java.util.HashMap<>();
            Map<Object, java.util.Set<String>> byId = new java.util.HashMap<>();
            for (String uid : VanillaPages.ALL) for (Object o : VanillaPages.machines(uid)) machine(byUid, byId, uid, o);
            for (Catalyst c : List.copyOf(catalysts)) for (String uid : c.uids()) machine(byUid, byId, uid, c.ingredient());
            machineIds = byId;
            machines = byUid;
        }

        private static void machine(Map<String, List<Object>> byUid, Map<Object, java.util.Set<String>> byId, String uid, Object o) {
            Object id = RecipeIndex.id(o, false);
            if (id == null) return; // the item of a mod that is not there
            byUid.computeIfAbsent(uid, k -> new ArrayList<>()).add(o);
            byId.computeIfAbsent(id, k -> new java.util.LinkedHashSet<>()).add(uid);
        }

        /** The machines of a category, JEI 4's own first. */
        List<Object> catalystsOf(String uid) {
            var known = machines;
            if (known == null) {
                sortMachines();
                known = machines;
            }
            return known.getOrDefault(uid, List.of());
        }

        /** The categories whose machine has the id ({@link RecipeIndex#id}). */
        java.util.Set<String> categoriesOfCatalyst(Object id) {
            var known = machineIds;
            if (known == null) {
                sortMachines();
                known = machineIds;
            }
            return known.getOrDefault(id, java.util.Set.of());
        }

        @Override
        public <T> void addIngredientInfo(T ingredient, IIngredientType<T> type, String... keys) {
            info.add(new Info(List.of(ingredient), keys));
        }

        @Override
        public <T> void addIngredientInfo(List<T> ingredients, IIngredientType<T> type, String... keys) {
            info.add(new Info(List.copyOf(ingredients), keys));
        }

        @Override
        public <T> void addIngredientInfo(T ingredient, Class<? extends T> cls, String... keys) {
            info.add(new Info(List.of(ingredient), keys));
        }

        @Override
        public <T> void addIngredientInfo(List<T> ingredients, Class<? extends T> cls, String... keys) {
            info.add(new Info(List.copyOf(ingredients), keys));
        }

        @Override
        public void addAdvancedGuiHandlers(legacyconnector.v1_12_2.mezz.jei.api.gui.IAdvancedGuiHandler<?>... list) {
            if (list != null) for (var h : list) if (h != null) guiHandlers.add(h);
        }

        @Override
        public void addGlobalGuiHandlers(legacyconnector.v1_12_2.mezz.jei.api.gui.IGlobalGuiHandler... list) {
            if (list != null) for (var h : list) if (h != null) globalHandlers.add(h);
        }

        @Override
        public <T extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen> void addGuiScreenHandler(Class<T> guiClass,
                legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiScreenHandler<T> handler) {
            if (guiClass != null && handler != null) screenHandlers.add(Map.entry(guiClass, handler));
        }

        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferRegistry getRecipeTransferRegistry() {
            return Jei1122Transfer.registry(transfers);
        }

        @Override
        public void addRecipeCategories(IRecipeCategory<?>... categories) {
            if (categories != null) for (var c : categories) if (c != null) extraCategories.add(c);
        }

        @Override
        public void addRecipeHandlers(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<?>... handlers) {
            if (handlers == null) return;
            for (var h : handlers) {
                if (h == null) continue;
                if (jei3Handlers.stream().anyMatch(o -> o.getRecipeClass() == h.getRecipeClass())) {
                    legacyconnector.v1_12_2.mezz.jei.util.Log.get().error("A Recipe Handler has already been registered for this recipe class: {}", h.getRecipeClass().getName());
                } else {
                    jei3Handlers.add(h);
                }
            }
        }

        @Override
        public void addRecipes(java.util.Collection<?> list) {
            if (list != null) pendingRecipes.addAll(list);
        }

        @Override
        public void addRecipeRegistryPlugin(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeRegistryPlugin plugin) {
            if (plugin != null) registryPlugins.add(plugin);
        }

        @Override
        public void addGhostIngredientHandler(Class<? extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen> guiClass, legacyconnector.v1_12_2.mezz.jei.api.gui.IGhostIngredientHandler<?> handler) {
            if (handler != null && guiClass != null) ghosts.add(new Ghost(guiClass, handler));
        }

        /** JEI 4's handlers of the crafting recipes. */
        private List<Handler> ownHandlers() {
            if (ownHandlers == null) {
                String uid = VanillaRecipeCategoryUid.CRAFTING;
                var helpers = Helpers.INSTANCE;
                ownHandlers = List.of(
                        new Handler(legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe.class, (legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe r)
                                -> new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting.ShapedOreRecipeWrapper(helpers, r), uid),
                        new Handler(legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes.class, (legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes r)
                                -> new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting.ShapedRecipesWrapper(helpers, r), uid),
                        new Handler(legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe.class, (legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe r)
                                -> new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting.ShapelessRecipeWrapper((legacyconnector.v1_12_2.mezz.jei.api.IJeiHelpers) helpers, r), uid),
                        new Handler(legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes.class, (legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes r)
                                -> new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting.ShapelessRecipeWrapper((legacyconnector.v1_12_2.mezz.jei.api.IJeiHelpers) helpers,
                                        (legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe) r), uid));
            }
            return ownHandlers;
        }

        /** Every handler for recipes of the class, in the order JEI 4 asked them: for just that class before those of a parent, {@code handleRecipes} before JEI 3's. */
        @SuppressWarnings("rawtypes")
        List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler> handlersOf(Class<?> recipeClass) {
            return handlersOf(recipeClass, null);
        }

        @SuppressWarnings("rawtypes")
        private List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler> handlersOf(Class<?> recipeClass, String uid) {
            List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler> sorted = new ArrayList<>(), out = new ArrayList<>();
            if (uid == null || uid.equals(VanillaRecipeCategoryUid.CRAFTING)) sorted.addAll(ownHandlers());
            for (var h : handlers) if (uid == null || h.uid.equals(uid)) sorted.add(h);
            for (var h : sorted) if (h.getRecipeClass() == recipeClass) out.add(h);
            for (var h : jei3Handlers) if (h.getRecipeClass() == recipeClass) out.add(h);
            for (var h : sorted) if (h.getRecipeClass() != recipeClass && h.getRecipeClass().isAssignableFrom(recipeClass)) out.add(h);
            for (var h : jei3Handlers) if (h.getRecipeClass() != recipeClass && h.getRecipeClass().isAssignableFrom(recipeClass)) out.add(h);
            return out;
        }

        /** The handler for recipes of the class in a category, or in any when the uid is null; null when there is none. */
        @SuppressWarnings("rawtypes")
        legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler handlerOf(Class<?> recipeClass, String uid) {
            var all = handlersOf(recipeClass, uid);
            return all.isEmpty() ? null : all.get(0);
        }

        /** The wrapper of a recipe object in a category, made once; null when no handler takes it or it is broken. A wrapper without a handler is its own. */
        @SuppressWarnings("unchecked")
        IRecipeWrapper wrapper(Object recipe, String uid) {
            var key = new RecipeKey(uid, recipe);
            IRecipeWrapper known = wrapperOf.get(key);
            if (known != null) return known;
            if (recipe instanceof IRecipeWrapper w && recipeOf.containsKey(w)) return w; // made here before
            var handler = handlerOf(recipe.getClass(), uid);
            if (handler == null) return recipe instanceof IRecipeWrapper w ? w : null;
            try {
                if (!handler.isRecipeValid(recipe)) return null;
                IRecipeWrapper made = handler.getRecipeWrapper(recipe);
                if (made != null) keep(uid, recipe, made);
                return made;
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(handler instanceof Handler h ? h.factory.getClass() : handler.getClass())) {
                    LOG.warn("1.12.2 JEI recipe {} of {} failed in its handler", recipe.getClass().getName(), uid, e);
                }
                return null;
            }
        }

        void keep(String uid, Object recipe, IRecipeWrapper wrapper) {
            wrapperOf.put(new RecipeKey(uid, recipe), wrapper);
            recipeOf.put(wrapper, recipe);
        }

        /** Runs once the plugins have registered: recipe objects added without a category go through the handlers. */
        void resolvePending() {
            for (Object o : pendingRecipes) {
                if (o == null) continue;
                try {
                    @SuppressWarnings("unchecked")
                    legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<Object> handler = handlerOf(o.getClass(), null);
                    if (handler == null) {
                        if (FAILED.add(o.getClass())) LOG.warn("1.12.2 JEI recipe {} has no handler; dropped", o.getClass().getName());
                        continue;
                    }
                    String uid = handler.getRecipeCategoryUid(o);
                    IRecipeWrapper w = uid == null ? null : wrapper(o, uid);
                    if (w != null) recipes.computeIfAbsent(uid, k -> new ArrayList<>()).add(w);
                } catch (RuntimeException | LinkageError ex) {
                    if (FAILED.add(o.getClass())) LOG.warn("1.12.2 JEI recipe {} failed in its handler: {}", o.getClass().getName(), ex.toString());
                }
            }
            pendingRecipes.clear();
        }
    }

    // ------------------------------------------------------------------ categories

    /** One shown legacy recipe: its wrapper and its category. */
    public record Recipe(IRecipeWrapper wrapper, Page category) {}

    /** A legacy category: its recipes laid out and drawn by its own code. */
    public static class Page {
        final IRecipeCategory<IRecipeWrapper> legacy;
        public final String uid;
        public final List<Recipe> recipes = new ArrayList<>();
        /** Wrappers hidden while the game runs (removing one is hiding it, as in JEI 4): adding one of them again shows it again. */
        final java.util.Set<IRecipeWrapper> hidden = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        /** The slots a category put into a layout itself ({@link Group#extras}), by recipe: drawn and asked for tooltips here. */
        final Map<IRecipeWrapper, List<Layout>> ownSlots = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        final IDrawable background;
        final Component title;
        private volatile RecipeIndex index;

        /** The recipes by what they take and make; made when it is first asked for. */
        final RecipeIndex index() {
            var known = index;
            if (known == null || known.size() != recipes.size()) index = known = RecipeIndex.of(recipes);
            return known;
        }

        /** One more recipe while the game runs. */
        final void add(Recipe recipe) {
            var known = index;
            boolean current = known != null && known.size() == recipes.size();
            recipes.add(recipe);
            if (current) known.add(recipe);
        }

        final boolean anyShown() {
            for (Recipe r : recipes) if (!hidden.contains(r.wrapper())) return true;
            return false;
        }

        protected Page(IRecipeCategory<IRecipeWrapper> legacy, String uid) {
            this.legacy = legacy;
            this.uid = uid;
            this.background = legacy.getBackground();
            String t = legacy.getTitle();
            this.title = PrivateUseColors.component(t == null ? uid : t);
        }

        /** The mod's own category. */
        public final IRecipeCategory<IRecipeWrapper> legacy() {
            return legacy;
        }

        /** The recipes no plugin has hidden. */
        public final List<Recipe> shown() {
            List<Recipe> out = new ArrayList<>();
            for (Recipe r : List.copyOf(recipes)) if (!hidden.contains(r.wrapper())) out.add(r);
            return out;
        }

        public Component getTitle() {
            return title;
        }

        public int getWidth() {
            return background == null ? 160 : Math.max(1, background.getWidth());
        }

        public int getHeight() {
            return background == null ? 60 : Math.max(1, background.getHeight());
        }

        /** The category's own icon, or null. */
        public IDrawable ownIcon() {
            try {
                return legacy.getIcon();
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }

        /** The legacy layout of a recipe: the category's own code run on its wrapper. */
        Layout layoutOf(Recipe recipe) {
            return layoutOf(recipe, null);
        }

        public Layout layoutOf(Recipe recipe, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
            return layOut(recipe, focus, new Layout(legacy), 0, 0);
        }

        /**
         * Recipes whose category read the layout's screen position while laying them out ({@code RecipeLayout.getPosX}), with the position
         * they were laid out at: drawn somewhere else, they are laid out again there ({@link #draw}).
         */
        /**
         * The page made last for a recipe. JEI 4 placed a page before each drawing, and a recipe may keep its page and ask for the place only then
         * (GregTech's structure preview, which was drawn at the corner of the screen).
         */
        private final Map<IRecipeWrapper, java.lang.ref.WeakReference<Layout>> latest = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

        final Map<IRecipeWrapper, int[]> positioned = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

        /** Runs the category's own code on the wrapper into {@code layout}, placed at ({@code x}, {@code y}) on the screen. */
        Layout layOut(Recipe recipe, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus, Layout layout, int x, int y) {
            Ingredients ingredients = new Ingredients();
            layout.setPosition(x, y);
            layout.focus = focus;
            latest.put(recipe.wrapper(), new java.lang.ref.WeakReference<>(layout));
            layout.mcc$recipeWrapper(recipe.wrapper());
            layout.ingredients = ingredients;
            try {
                recipe.wrapper().getIngredients(ingredients);
                legacy.setRecipe(layout, recipe.wrapper(), ingredients); // a crafting recipe that places itself is asked by the crafting category
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(legacy.getClass())) LOG.warn("1.12.2 JEI category {} failed to lay out a recipe", uid, e);
            }
            if (layout.mcc$positionRead()) positioned.put(recipe.wrapper(), new int[] {x, y});
            if (!layout.items.group.extras.isEmpty() || !layout.fluids.extras.isEmpty()) ownSlots.put(recipe.wrapper(), List.of(layout));
            return layout;
        }

        /** JEI 4 drew the background at the recipe's origin, then the category's extras and the wrapper's info, as legacy GUI drawing. */
        public final void draw(Recipe recipe, GuiGraphics graphics, double mouseX, double mouseY) {
            var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            RenderContext.beginGui(graphics);
            try {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                if (background != null) background.draw(mc); // JEI 4 asked the one-argument method, which a mod may override
                int[] at = positioned.get(recipe.wrapper());
                var m = graphics.pose().last().pose();
                int px = Math.round(m.m30()), py = Math.round(m.m31());
                if (Math.abs(m.m00() - 1) > 0.001F) org.kylebeep.legacyconnector.compat.nei.PageWindow.begin(m.m30(), m.m31(), m.m00());
                if (at != null) {
                    // JEI 4 placed the layout before the category laid it out; here the recipe's place is known when it is drawn
                    if (px != at[0] || py != at[1]) layOut(recipe, null, new Layout(legacy), px, py);
                }
                var kept = latest.get(recipe.wrapper());
                Layout page = kept == null ? null : kept.get();
                if (page != null) page.setPosition(px, py);
                legacy.drawExtras(mc);
                legacy.drawAnimations(mc);
                recipe.wrapper().drawAnimations(mc, getWidth(), getHeight());
                recipe.wrapper().drawInfo(mc, getWidth(), getHeight());
                recipe.wrapper().drawInfo(mc, getWidth(), getHeight(), (int) mouseX, (int) mouseY);
                for (Layout layout : ownSlots.getOrDefault(recipe.wrapper(), List.of())) layout.drawExtras(mc, (int) mouseX, (int) mouseY);
            } catch (RuntimeException | LinkageError e) {
                RenderContext.failed();
                if (FAILED.add(recipe.wrapper().getClass())) LOG.warn("1.12.2 JEI category {} failed to draw a recipe", uid, e);
            } finally {
                org.kylebeep.legacyconnector.compat.nei.PageWindow.end();
                RenderContext.end();
            }
        }

        public final List<Component> tooltip(Recipe recipe, double mouseX, double mouseY) {
            List<Component> out = new ArrayList<>();
            try {
                var own = legacy.getTooltipStrings((int) mouseX, (int) mouseY);
                if (own != null) out.addAll(PrivateUseColors.components(own));
                var wrapper = recipe.wrapper().getTooltipStrings((int) mouseX, (int) mouseY);
                if (wrapper != null) out.addAll(PrivateUseColors.components(wrapper));
                for (Layout layout : ownSlots.getOrDefault(recipe.wrapper(), List.of())) {
                    out.addAll(PrivateUseColors.components(layout.extrasTooltip((int) mouseX, (int) mouseY)));
                }
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(recipe.wrapper().getClass())) LOG.debug("1.12.2 JEI tooltip of {} failed: {}", uid, e.toString());
            }
            return out;
        }

        /** JEI 4 told a recipe's wrapper of a mouse click in the recipe (its {@code handleClick}, with the recipe-relative position and button). */
        public final boolean click(Recipe recipe, double mouseX, double mouseY, int button) {
            legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc;
            try {
                mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            } catch (RuntimeException | LinkageError e) {
                mc = null; // no game client (tests): the wrapper still hears the click
            }
            try {
                return recipe.wrapper().handleClick(mc, (int) mouseX, (int) mouseY, button);
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(recipe.wrapper().getClass())) LOG.debug("1.12.2 JEI click in {} failed: {}", uid, e.toString());
                return false;
            }
        }
    }

    // ------------------------------------------------------------------ ingredients and slots

    static final class Ingredients implements legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients {
        final Map<Class<?>, List<List<?>>> inputs = new LinkedHashMap<>();
        final Map<Class<?>, List<List<?>>> outputs = new LinkedHashMap<>();

        private static Class<?> key(Class<?> c) {
            if (c != null && legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class.isAssignableFrom(c)) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
            if (c != null && legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class.isAssignableFrom(c)) return legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class;
            return c;
        }

        private static List<List<?>> lists(List<? extends List<?>> in) {
            List<List<?>> out = new ArrayList<>();
            if (in != null) for (List<?> l : in) out.add(l == null ? new ArrayList<>() : flat(l));
            return out;
        }

        /** JEI 4 expanded every list of a slot, lists and ingredients inside it included (LucraftCore puts a slot's list into another list). */
        private static List<?> flat(Iterable<?> l) {
            List<Object> out = new ArrayList<>();
            for (Object o : l) {
                if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient i) for (var s : i.getMatchingStacks()) add(out, s);
                else if (o instanceof Iterable<?> nested) out.addAll(flat(nested));
                else add(out, o);
            }
            return out;
        }

        /** A stack of the wildcard damage is every subtype the item lists, as JEI 4 showed it; one that lists none stays as it is. */
        private static void add(List<Object> out, Object o) {
            if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()
                    && s.getItemDamage() == legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                var subtypes = Helpers.INSTANCE.STACK_HELPER.getSubtypes(s);
                if (!subtypes.isEmpty()) {
                    out.addAll(subtypes);
                    return;
                }
            }
            out.add(o);
        }

        private static List<List<?>> singles(List<?> in) {
            List<List<?>> out = new ArrayList<>();
            if (in != null) for (Object o : in) out.add(o == null ? new ArrayList<>() : one(o));
            return out;
        }

        private static List<?> one(Object o) {
            List<Object> out = new ArrayList<>();
            add(out, o);
            return out;
        }

        @Override public <T> void setInput(IIngredientType<T> t, T v) { setInput(t.getIngredientClass(), v); }
        @Override public <T> void setInputs(IIngredientType<T> t, List<T> v) { setInputs(t.getIngredientClass(), v); }
        @Override public <T> void setInputLists(IIngredientType<T> t, List<List<T>> v) { setInputLists(t.getIngredientClass(), v); }
        @Override public <T> void setOutput(IIngredientType<T> t, T v) { setOutput(t.getIngredientClass(), v); }
        @Override public <T> void setOutputs(IIngredientType<T> t, List<T> v) { setOutputs(t.getIngredientClass(), v); }
        @Override public <T> void setOutputLists(IIngredientType<T> t, List<List<T>> v) { setOutputLists(t.getIngredientClass(), v); }
        @Override public <T> List<List<T>> getInputs(IIngredientType<T> t) { return getInputs(t.getIngredientClass()); }
        @Override public <T> List<List<T>> getOutputs(IIngredientType<T> t) { return getOutputs(t.getIngredientClass()); }

        @Override
        public void setInputIngredients(List<legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient> list) {
            List<List<?>> out = new ArrayList<>();
            if (list != null) for (var i : list) out.add(i == null ? new ArrayList<>() : new ArrayList<>(Helpers.INSTANCE.STACK_HELPER.toItemStackList(i)));
            inputs.put(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, out);
        }

        @Override public <T> void setInput(Class<? extends T> c, T v) { inputs.put(key(c), singles(java.util.Collections.singletonList(v))); }
        @Override public <T> void setInputs(Class<? extends T> c, List<T> v) { inputs.put(key(c), singles(v)); }
        @Override public <T> void setInputLists(Class<? extends T> c, List<List<T>> v) { inputs.put(key(c), lists(v)); }
        @Override public <T> void setOutput(Class<? extends T> c, T v) {
            // An explicit nullable output still has one slot and one value. Legacy categories
            // read that value by index and pass it to the GUI group, which clears null slots.
            outputs.put(key(c), lists(List.of(java.util.Collections.singletonList(v))));
        }
        @Override public <T> void setOutputs(Class<? extends T> c, List<T> v) { outputs.put(key(c), singles(v)); }
        @Override public <T> void setOutputLists(Class<? extends T> c, List<List<T>> v) { outputs.put(key(c), lists(v)); }

        @SuppressWarnings("unchecked")
        @Override
        public <T> List<List<T>> getInputs(Class<? extends T> c) {
            return (List<List<T>>) (List<?>) inputs.getOrDefault(key(c), new ArrayList<>());
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T> List<List<T>> getOutputs(Class<? extends T> c) {
            return (List<List<T>>) (List<?>) outputs.getOrDefault(key(c), new ArrayList<>());
        }
    }

    /** One slot of a legacy layout. */
    static final class Slot<T> extends legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T> {
        final boolean input;
        final int x, y, w, h;
        /** Where the ingredient sits inside the frame (an item one pixel in). */
        int insetX, insetY;
        int capacity;
        boolean showCapacity;
        /** What the category gave to draw this slot with, or null for the renderer of the type. */
        legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<T> renderer;
        IDrawable overlay;
        IDrawable background;
        final List<T> stacks = new ArrayList<>();

        Slot(int index, boolean input, int x, int y, int w, int h) {
            super(index, input, x, y, w, h);
            this.input = input;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        @Override public List<T> getAllIngredients() { return stacks; }
        @Override public T getDisplayedIngredient() { return stacks.isEmpty() ? null : stacks.get(0); }
        @Override public boolean isInput() { return input; }
        @Override public void setBackground(IDrawable background) { this.background = background; }

        @Override
        public void set(List<T> ingredients, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<T> focus) {
            stacks.clear();
            if (ingredients != null) for (T t : ingredients) if (t != null) stacks.add(t);
        }
    }

    /** The slots of one ingredient type, as JEI 4's GuiIngredientGroup kept them. */
    static class Group<T> implements legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredientGroup<T> {
        final Class<?> kind;
        final java.util.TreeMap<Integer, Slot<T>> slots = new java.util.TreeMap<>();
        /** Slots of a category's own class it put into {@link #getGuiIngredients} (a scrolling list): they draw themselves. */
        final java.util.TreeMap<Integer, legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T>> extras = new java.util.TreeMap<>();
        final List<legacyconnector.v1_12_2.mezz.jei.api.gui.ITooltipCallback<T>> tooltips = new ArrayList<>();

        Group(Class<?> kind) {
            this.kind = kind;
        }

        /** JEI 4 set the recipe's inputs into the input slots and its outputs into the output slots, both in slot order. */
        @SuppressWarnings("unchecked")
        @Override
        public void set(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) {
            if (!(ingredients instanceof Ingredients ing)) return;
            List<List<?>> in = ing.inputs.getOrDefault(kind, List.of());
            List<List<?>> out = ing.outputs.getOrDefault(kind, List.of());
            int i = 0, o = 0;
            for (var e : getGuiIngredients().entrySet()) {
                if (e.getValue().isInput()) {
                    if (i < in.size()) set(e.getKey(), (List<T>) in.get(i));
                    i++;
                } else {
                    if (o < out.size()) set(e.getKey(), (List<T>) out.get(o));
                    o++;
                }
            }
        }

        @Override
        public void set(int slot, List<T> list) {
            var s = of(slot);
            if (s != null) s.set(list, null);
        }

        @Override
        public void set(int slot, T one) {
            set(slot, one == null ? List.of() : java.util.Collections.singletonList(one));
        }

        @Override
        public void setBackground(int slot, IDrawable background) {
            var s = of(slot);
            if (s != null) s.setBackground(background);
        }

        @Override
        public void addTooltipCallback(legacyconnector.v1_12_2.mezz.jei.api.gui.ITooltipCallback<T> callback) {
            if (callback != null) tooltips.add(callback);
        }

        legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T> of(int slot) {
            Slot<T> s = slots.get(slot);
            return s != null ? s : extras.get(slot);
        }

        /** The slots as JEI 4's own map of them: a category may also put slots into it or take them out. */
        @Override
        public Map<Integer, legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T>> getGuiIngredients() {
            return new java.util.AbstractMap<>() {
                @Override
                public java.util.Set<Entry<Integer, legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T>>> entrySet() {
                    var all = new java.util.TreeMap<Integer, legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T>>(extras);
                    all.putAll(slots);
                    return java.util.Collections.unmodifiableSet(all.entrySet());
                }

                @Override
                public legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T> get(Object key) {
                    return key instanceof Integer i ? of(i) : null;
                }

                @Override
                public legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T> put(Integer key, legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T> value) {
                    var before = remove(key);
                    if (value instanceof Slot<T> s) slots.put(key, s);
                    else extras.put(key, value);
                    return before;
                }

                @Override
                public legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<T> remove(Object key) {
                    var before = get(key);
                    slots.remove(key);
                    extras.remove(key);
                    return before;
                }
            };
        }

        /** Item slots: an 18-pixel frame at (x, y), the item one pixel in. */
        @Override
        public void init(int slot, boolean input, int x, int y) {
            var s = new Slot<T>(slot, input, x, y, 18, 18);
            s.insetX = 1;
            s.insetY = 1;
            slots.put(slot, s);
        }

        @Override
        public void init(int slot, boolean input, legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<T> renderer, int x, int y, int width, int height, int insetX, int insetY) {
            var s = new Slot<T>(slot, input, x, y, width, height);
            s.insetX = insetX;
            s.insetY = insetY;
            s.renderer = renderer;
            if (renderer instanceof legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer f) {
                // JEI 4's own fluid renderer: the modern JEI draws the fluid at its capacity
                s.capacity = Math.max(1, f.mcc$capacity());
                s.showCapacity = f.mcc$showCapacity();
                s.overlay = f.mcc$overlay();
            }
            slots.put(slot, s);
        }

        @Override
        public void setOverrideDisplayFocus(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<T> focus) {
        }
    }

    /** The item list as JEI 2 and 3 handed it to plugins, over the ingredient registry of JEI 4. */
    static final class OldItems implements legacyconnector.v1_12_2.mezz.jei.api.IItemRegistry {
        static final OldItems INSTANCE = new OldItems();

        @Override
        public com.google.common.collect.ImmutableList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getItemList() {
            return com.google.common.collect.ImmutableList.copyOf(Helpers.INGREDIENTS.getAllIngredients(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class));
        }

        @Override
        public com.google.common.collect.ImmutableList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getFuels() {
            return com.google.common.collect.ImmutableList.copyOf(Helpers.INGREDIENTS.getFuels());
        }

        @Override
        public com.google.common.collect.ImmutableList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getPotionIngredients() {
            return com.google.common.collect.ImmutableList.copyOf(Helpers.INGREDIENTS.getPotionIngredients());
        }

        @Override
        public String getModNameForItem(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
            var name = item == null ? null : item.getRegistryName();
            if (name == null) return "";
            var mod = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList().get(name.getNamespace());
            return mod != null ? mod.getName() : name.getNamespace().equals("minecraft") ? "Minecraft" : name.getNamespace();
        }

        @Override
        public com.google.common.collect.ImmutableList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getItemListForModId(String modId) {
            var out = com.google.common.collect.ImmutableList.<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>builder();
            for (var stack : getItemList()) {
                var name = stack.getItem().getRegistryName();
                if (name != null && name.getNamespace().equalsIgnoreCase(modId)) out.add(stack);
            }
            return out.build();
        }
    }

    /** The item slots: JEI's own class, which categories cast to, over the bridge's slots. */
    static final class ItemGroup extends legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiItemStackGroup {
        final Group<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> group = new Group<>(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class);
        final java.util.TreeMap<Integer, Slot<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>> slots = group.slots;
        final List<legacyconnector.v1_12_2.mezz.jei.api.gui.ITooltipCallback<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>> tooltips = group.tooltips;

        ItemGroup() {
            super(null, 0);
        }

        @Override public void set(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) { group.set(ingredients); }
        @Override public void set(int slot, List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list) { group.set(slot, list); }
        @Override public void set(int slot, legacyconnector.v1_12_2.net.minecraft.item.ItemStack one) { group.set(slot, one); }
        @Override public void setBackground(int slot, IDrawable background) { group.setBackground(slot, background); }
        @Override public void addTooltipCallback(legacyconnector.v1_12_2.mezz.jei.api.gui.ITooltipCallback<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> callback) { group.addTooltipCallback(callback); }
        @Override public Map<Integer, legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiIngredient<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>> getGuiIngredients() { return group.getGuiIngredients(); }
        @Override public void init(int slot, boolean input, int x, int y) { group.init(slot, input, x, y); }

        @Override
        public void init(int slot, boolean input, legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> renderer, int x, int y,
                int width, int height, int insetX, int insetY) {
            group.init(slot, input, renderer, x, y, width, height, insetX, insetY);
        }

        @Override public void setOverrideDisplayFocus(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> focus) { group.setOverrideDisplayFocus(focus); }
    }

    static final class FluidGroup extends Group<legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack> implements legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiFluidStackGroup {
        FluidGroup() {
            super(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class);
        }

        @Override
        public void init(int slot, boolean input, int x, int y) {
            init(slot, input, x, y, 16, 16, 1000, false, null);
        }

        @Override
        public void init(int slot, boolean input, int x, int y, int width, int height, int capacityMb, boolean showCapacity, IDrawable overlay) {
            var s = new Slot<legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack>(slot, input, x, y, width, height);
            s.capacity = Math.max(1, capacityMb);
            s.showCapacity = showCapacity;
            s.overlay = overlay;
            slots.put(slot, s);
        }
    }

    public static class Layout extends legacyconnector.v1_12_2.mezz.jei.gui.recipes.RecipeLayout {
        final ItemGroup items = new ItemGroup();
        final FluidGroup fluids = new FluidGroup();
        final IRecipeCategory<?> category;
        final Map<Class<?>, Group<?>> others = new LinkedHashMap<>();
        boolean shapeless;

        protected Layout(IRecipeCategory<?> category) {
            this.category = category;
        }

        @Override public IRecipeCategory<?> getRecipeCategory() { return category; }

        @Override public legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiItemStackGroup getItemStacks() { return items; }
        @Override public legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiFluidStackGroup getFluidStacks() { return fluids; }

        @SuppressWarnings("unchecked")
        @Override
        public <T> legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredientGroup<T> getIngredientsGroup(IIngredientType<T> type) {
            return getIngredientsGroup((Class<T>) type.getIngredientClass());
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T> legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredientGroup<T> getIngredientsGroup(Class<T> cls) {
            if (cls != null && legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class.isAssignableFrom(cls)) return (legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredientGroup<T>) fluids;
            if (cls != null && OWN_TYPES.contains(cls)) return (legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredientGroup<T>) others.computeIfAbsent(cls, Group::new);
            return (legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredientGroup<T>) items;
        }

        legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus;
        /** What the wrapper declared: JEI 4 found recipes by it, not by the slot flags a category passes to init (Thermal's pyrolysis tank says "input" for its creosote output). */
        Ingredients ingredients;

        /** Whether the slot is an input: the declared flag, unless the wrapper lists the slot's content only as an output (or only as an input). */
        boolean isInput(Slot<?> s) {
            if (ingredients == null) return s.input;
            Object first = null;
            for (Object o : s.stacks) if (o != null) { first = o; break; }
            if (first == null) return s.input;
            Class<?> key = Ingredients.key(first.getClass());
            boolean in = listed(ingredients.inputs.get(key), first);
            boolean out = listed(ingredients.outputs.get(key), first);
            return in != out ? in : s.input;
        }

        private static boolean listed(List<List<?>> lists, Object o) {
            if (lists == null) return false;
            for (List<?> l : lists) {
                for (Object x : l) {
                    if (x == null) continue;
                    if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f && x instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack g) {
                        if (f.isFluidEqual(g)) return true;
                    } else if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack a && x instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack b) {
                        if (a.isItemEqual(b)) return true;
                    }
                }
            }
            return false;
        }

        @Override public legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> getFocus() { return focus; }
        @Override public void setRecipeTransferButton(int posX, int posY) {}
        @Override public void setShapeless() { shapeless = true; }

        /** An input that is an ore also takes its deepslate variant (legacy code sees the same item), so a lookup of that finds the recipe. */
        private static void addDeepslate(List<? super net.minecraft.world.item.ItemStack> stacks) {
            for (Object o : List.copyOf(stacks)) {
                if (!(o instanceof net.minecraft.world.item.ItemStack stack)) continue;
                var twin = org.kylebeep.legacyconnector.v1_12_2.bridge.TwinOres1122.deepslateForm(stack.getItem());
                if (twin != null && stacks.stream().noneMatch(s -> s instanceof net.minecraft.world.item.ItemStack other && other.is(twin))) {
                    stacks.add(new net.minecraft.world.item.ItemStack(twin.builtInRegistryHolder(), stack.getCount(), stack.getComponentsPatch()));
                }
            }
        }

        /** The slots of the category's own class, with JEI 4's highlight on the one under the mouse. */
        void drawExtras(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int mouseX, int mouseY) {
            drawExtras(items.group, mc, mouseX, mouseY);
            drawExtras(fluids, mc, mouseX, mouseY);
        }

        private static <T> void drawExtras(Group<T> group, legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int mouseX, int mouseY) {
            for (var slot : group.extras.values()) slot.draw(mc, 0, 0);
            for (var slot : group.extras.values()) {
                if (!slot.isMouseOver(0, 0, mouseX, mouseY)) continue;
                slot.drawHighlight(mc, HIGHLIGHT, 0, 0);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableDepth();
                break;
            }
        }

        /** JEI 4's colour over the slot under the mouse. */
        private static final java.awt.Color HIGHLIGHT = new java.awt.Color(0x7FFFFFFF, true);

        List<String> extrasTooltip(int mouseX, int mouseY) {
            List<String> out = new ArrayList<>(extrasTooltip(items.group, mouseX, mouseY));
            out.addAll(extrasTooltip(fluids, mouseX, mouseY));
            return out;
        }

        private static <T> List<String> extrasTooltip(Group<T> group, int mouseX, int mouseY) {
            for (var slot : group.extras.values()) {
                if (slot.isMouseOver(0, 0, mouseX, mouseY)) return slot.mcc$tooltip(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), group.tooltips);
            }
            return List.of();
        }

        /** What the slots of the category's own class hold, so that a lookup finds the recipe (no viewer knows the slots themselves). */
        public List<Hidden> hidden() {
            List<Hidden> out = new ArrayList<>();
            for (var slot : items.group.extras.values()) {
                List<net.minecraft.world.item.ItemStack> stacks = new ArrayList<>();
                for (var s : slot.getAllIngredients()) if (s != null && !s.isEmpty()) stacks.add(Stacks1122.toModern(s));
                out.add(new Hidden(slot.isInput(), stacks, null));
            }
            for (var slot : fluids.extras.values()) {
                List<net.neoforged.neoforge.fluids.FluidStack> stacks = new ArrayList<>();
                for (var f : slot.getAllIngredients()) if (f != null) stacks.add(FluidBridge1122.toModern(f));
                out.add(new Hidden(slot.isInput(), null, stacks));
            }
            return out;
        }

        public boolean shapeless() {
            return shapeless;
        }

        /** The legacy slots with the viewer's stacks: items, fluids, then the mods' own ingredient types. */
        public List<Placed> placed() {
            List<Placed> out = new ArrayList<>();
            for (var e : items.slots.entrySet()) {
                var s = e.getValue();
                List<Object> stacks = new ArrayList<>();
                List<net.minecraft.world.item.ItemStack> modern = new ArrayList<>();
                // a slot of an ingredient type of the mod's own (Mekanism's gases) holds objects of that type: left out, not bridged
                for (Object o : s.stacks) if (o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack st && !st.isEmpty()) modern.add(Stacks1122.toModern(st));
                if (s.input) addDeepslate(modern);
                stacks.addAll(modern);
                // an item sat one pixel inside its frame
                out.add(new Placed(Kind.ITEM, null, e.getKey(), isInput(s), s.x + s.insetX, s.y + s.insetY, s, stacks, items.tooltips));
            }
            for (var e : fluids.slots.entrySet()) {
                var s = e.getValue();
                List<Object> stacks = new ArrayList<>();
                for (Object o : s.stacks) {
                    var m = o instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack st ? FluidBridge1122.toModern(st) : null;
                    if (m != null && !m.isEmpty()) stacks.add(m);
                }
                out.add(new Placed(Kind.FLUID, null, e.getKey(), isInput(s), s.x + s.insetX, s.y + s.insetY, s, stacks, fluids.tooltips));
            }
            for (var group : others.entrySet()) {
                if (!OWN_TYPES.contains(group.getKey())) continue;
                for (var e : group.getValue().slots.entrySet()) {
                    var s = e.getValue();
                    List<Object> stacks = new ArrayList<>();
                    for (Object o : s.stacks) if (o != null) stacks.add(o);
                    out.add(new Placed(Kind.OWN, group.getKey(), e.getKey(), s.input, s.x + s.insetX, s.y + s.insetY, s, stacks, group.getValue().tooltips));
                }
            }
            return out;
        }

        /**
         * Slots whose lists have the same length (more than one entry) are index-parallel when a wrapper folds several recipes into one (Thermal's
         * potion fills: bottle i + fluid i -> potion i): a lookup of one of them must show the matching entry of the others.
         */
        public static java.util.Collection<List<Placed>> linked(List<Placed> slots) {
            Map<Integer, List<Placed>> bySize = new LinkedHashMap<>();
            for (Placed p : slots) {
                if (p.kind != Kind.OWN && p.stacks.size() > 1 && p.stacks.size() == p.slot.stacks.size()) bySize.computeIfAbsent(p.stacks.size(), k -> new ArrayList<>()).add(p);
            }
            bySize.values().removeIf(l -> l.stream().noneMatch(p -> p.slot.input) || l.stream().allMatch(p -> p.slot.input));
            return bySize.values();
        }
    }

    public enum Kind { ITEM, FLUID, OWN }

    /** What a slot no viewer knows holds: item or fluid stacks. */
    public record Hidden(boolean input, List<net.minecraft.world.item.ItemStack> items, List<net.neoforged.neoforge.fluids.FluidStack> fluids) {}

    /** A slot of a layout for a viewer: where its ingredient sits, and the viewer's stacks ({@code cls}: the class of a mod's own type). */
    public static final class Placed {
        public final Kind kind;
        public final Class<?> cls;
        public final boolean input;
        public final int x, y;
        public final List<Object> stacks;
        final int index;
        final Slot<?> slot;
        private final List<?> tooltips;

        Placed(Kind kind, Class<?> cls, int index, boolean input, int x, int y, Slot<?> slot, List<Object> stacks, List<?> tooltips) {
            this.kind = kind;
            this.cls = cls;
            this.index = index;
            this.input = input;
            this.x = x;
            this.y = y;
            this.slot = slot;
            this.stacks = stacks;
            this.tooltips = tooltips;
        }

        /** The slot's number in its group, as the category gave it. */
        public int index() {
            return index;
        }

        /** The size of the ingredient: an own type and a fluid fill their slot up to its inset. */
        public int width() {
            return kind != Kind.ITEM ? Math.max(1, slot.w - 2 * slot.insetX) : slot.w;
        }

        public int height() {
            return kind != Kind.ITEM ? Math.max(1, slot.h - 2 * slot.insetY) : slot.h;
        }

        /** The mod's type as this slot draws and describes it: a category may give a slot a renderer of its own (a tank instead of an icon). */
        public OwnType drawnAs(OwnType type) {
            return slot.renderer == null ? type : new OwnType(type.cls(), type.helper(), slot.renderer, type.all());
        }

        /** Whether an item or fluid slot has a renderer of the mod's own (a chance written over the item); the viewer draws JEI's own two itself. */
        public boolean drawsItself() {
            return kind != Kind.OWN && slot.renderer != null
                    && slot.renderer.getClass() != legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.item.ItemStackRenderer.class
                    && slot.renderer.getClass() != legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer.class;
        }

        /** Draws one of the viewer's stacks with the slot's own renderer. */
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void draw(GuiGraphics graphics, Object shown, int x, int y) {
            Object legacy = shown == null ? null : legacyIngredient(shown);
            if (legacy == null) return;
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            drawOwn((legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer) slot.renderer, graphics, legacy);
            graphics.pose().popPose();
        }

        /** What the slot's own renderer says about one of the viewer's stacks. */
        @SuppressWarnings({"unchecked", "rawtypes"})
        List<Component> described(Object shown, boolean advanced) {
            Object legacy = shown == null ? null : legacyIngredient(shown);
            return legacy == null ? List.of() : tooltipOfOwn((legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer) slot.renderer, legacy, advanced);
        }

        /** At least 1: a slot given a renderer of the mod's own has no capacity, and the modern JEI refuses a fluid slot without one. */
        public int capacity() {
            return Math.max(1, slot.capacity);
        }

        public boolean showsCapacity() {
            return slot.showCapacity;
        }

        public IDrawable overlay() {
            return slot.overlay;
        }

        public IDrawable background() {
            return slot.background;
        }

        public boolean hasTooltips() {
            return !tooltips.isEmpty();
        }

        /** The lines the category adds to the tooltip of the stack shown now (one of the viewer's). */
        @SuppressWarnings({"unchecked", "rawtypes"})
        public List<Component> tooltip(Object shown) {
            Object legacy = shown == null ? null : legacyIngredient(shown);
            if (legacy == null) return List.of();
            List<String> lines = new ArrayList<>();
            for (Object cb : tooltips) {
                try {
                    ((legacyconnector.v1_12_2.mezz.jei.api.gui.ITooltipCallback) cb).onTooltip(index, slot.input, legacy, lines);
                } catch (RuntimeException | LinkageError ex) {
                    if (FAILED.add(cb.getClass())) LOG.debug("1.12.2 JEI tooltip callback {} failed: {}", cb.getClass().getName(), ex.toString());
                }
            }
            return PrivateUseColors.components(lines);
        }
    }

    /** A legacy drawable as legacy GUI drawing, where a viewer draws (icons, slot backgrounds and overlays). */
    public static void draw(IDrawable legacy, GuiGraphics graphics, int x, int y) {
        RenderContext.beginGui(graphics);
        try {
            legacy.draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), x, y);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (FAILED.add(legacy.getClass())) LOG.debug("1.12.2 JEI drawable {} failed: {}", legacy.getClass().getName(), e.toString());
        } finally {
            RenderContext.end();
        }
    }

    // ------------------------------------------------------------------ JEI 4's helpers

    /** A part of a texture (JEI 4's DrawableResource): padding around it, masks cutting it while it animates. */
    record TextureDrawable(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation texture, int u, int v, int width, int height,
                           int padTop, int padBottom, int padLeft, int padRight, int texWidth, int texHeight) implements IDrawableStatic {
        @Override
        public int getWidth() {
            return width + padLeft + padRight;
        }

        @Override
        public int getHeight() {
            return height + padTop + padBottom;
        }

        @Override
        public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y) {
            draw(mc, x, y, 0, 0, 0, 0);
        }

        @Override
        public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y, int maskTop, int maskBottom, int maskLeft, int maskRight) {
            int w = width - maskLeft - maskRight;
            int h = height - maskTop - maskBottom;
            if (w <= 0 || h <= 0) return;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableBlend();
            mc.getTextureManager().bindTexture(texture);
            legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(x + padLeft + maskLeft, y + padTop + maskTop, u + maskLeft, v + maskTop, w, h, texWidth, texHeight);
        }
    }

    record BlankDrawable(int width, int height) implements IDrawableStatic {
        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
        @Override public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y) {}
        @Override public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y, int mt, int mb, int ml, int mr) {}
    }

    /** JEI's slot frame. */
    record SlotDrawable() implements IDrawableStatic {
        @Override public int getWidth() { return 18; }
        @Override public int getHeight() { return 18; }

        @Override
        public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y) {
            var g = RenderContext.gui();
            if (g != null) g.blitSprite(ResourceLocation.withDefaultNamespace("container/slot"), x, y, 18, 18);
        }

        @Override
        public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y, int mt, int mb, int ml, int mr) {
            draw(mc, x, y);
        }
    }

    /** An item drawn as an icon. */
    record ItemDrawable(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) implements IDrawable {
        @Override public int getWidth() { return 16; }
        @Override public int getHeight() { return 16; }

        @Override
        public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y) {
            var g = RenderContext.gui();
            if (g != null && stack != null && !stack.isEmpty()) g.renderItem(Stacks1122.toModern(stack), x, y);
        }
    }

    /** JEI 4's TickTimer: from 0 to the maximum once per cycle (or back down), on the game's clock. */
    record TickTimer(int ticksPerCycle, int maxValue, boolean countDown) implements ITickTimer {
        @Override
        public int getValue() {
            long ticks = net.minecraft.Util.getMillis() / 50L;
            int cycle = Math.max(1, ticksPerCycle);
            int value = (int) ((ticks % cycle) * (long) (maxValue + 1) / cycle);
            value = Math.min(value, maxValue);
            return countDown ? maxValue - value : value;
        }

        @Override
        public int getMaxValue() {
            return maxValue;
        }
    }

    /** JEI 4's DrawableAnimated: the static drawable masked by the timer from the start direction. */
    record AnimatedDrawable(IDrawableStatic drawable, ITickTimer timer, IDrawableAnimated.StartDirection direction) implements IDrawableAnimated {
        @Override public int getWidth() { return drawable.getWidth(); }
        @Override public int getHeight() { return drawable.getHeight(); }

        @Override
        public void draw(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, int x, int y) {
            int value = timer.getValue();
            int top = 0, bottom = 0, left = 0, right = 0;
            switch (direction) {
                case TOP -> bottom = value;
                case BOTTOM -> top = value;
                case LEFT -> right = value;
                case RIGHT -> left = value;
            }
            drawable.draw(mc, x, y, top, bottom, left, right);
        }
    }

    static IDrawableAnimated animated(IDrawableStatic drawable, int ticksPerCycle, IDrawableAnimated.StartDirection direction, boolean inverted) {
        if (inverted) {
            direction = switch (direction) {
                case TOP -> IDrawableAnimated.StartDirection.BOTTOM;
                case BOTTOM -> IDrawableAnimated.StartDirection.TOP;
                case LEFT -> IDrawableAnimated.StartDirection.RIGHT;
                case RIGHT -> IDrawableAnimated.StartDirection.LEFT;
            };
        }
        boolean vertical = direction == IDrawableAnimated.StartDirection.TOP || direction == IDrawableAnimated.StartDirection.BOTTOM;
        int max = vertical ? drawable.getHeight() : drawable.getWidth();
        return new AnimatedDrawable(drawable, new TickTimer(ticksPerCycle, max, !inverted), direction);
    }

    static final class Helpers implements legacyconnector.v1_12_2.mezz.jei.api.IJeiHelpers, legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper,
            legacyconnector.v1_12_2.mezz.jei.api.recipe.IStackHelper, legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientBlacklist {
        static final Helpers INSTANCE = new Helpers();
        /** What the plugins took out of the list, by JEI 4's unique id. */
        static final Map<String, Object> BLACKLIST = new java.util.concurrent.ConcurrentHashMap<>();
        /** Made once for each start of the viewer, as in JEI 4. */
        static volatile List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> fuels, potionIngredients;
        /** Ingredient types of a mod's own (helper, renderer, all ingredients): the viewer shows those of {@link #OWN_TYPES}. */
        static final Map<Class<?>, Object[]> MOD_INGREDIENTS = new java.util.concurrent.ConcurrentHashMap<>();

        static final Subtypes SUBTYPES = new Subtypes();

        static {
            legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper().mcc$subtypes(SUBTYPES);
        }

        static final legacyconnector.v1_12_2.mezz.jei.ingredients.IngredientRegistry INGREDIENTS = new legacyconnector.v1_12_2.mezz.jei.ingredients.IngredientRegistry() {
            @Override
            public <V> java.util.Collection<V> getAllIngredients(IIngredientType<V> type) {
                return getAllIngredients(type == null ? null : (Class<V>) type.getIngredientClass());
            }

            @SuppressWarnings("unchecked")
            @Override
            public <V> java.util.Collection<V> getAllIngredients(Class<V> cls) {
                List<Object> out = new ArrayList<>();
                if (cls == null) return (java.util.Collection<V>) out;
                if (legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class.isAssignableFrom(cls)) {
                    for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
                        if (item == net.minecraft.world.item.Items.AIR) continue;
                        out.add(Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item)));
                    }
                } else if (legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class.isAssignableFrom(cls)) {
                    for (var fluid : net.minecraft.core.registries.BuiltInRegistries.FLUID) {
                        if (fluid == net.minecraft.world.level.material.Fluids.EMPTY || !fluid.isSource(fluid.defaultFluidState())) continue;
                        var legacy = FluidBridge1122.fromModern(new net.neoforged.neoforge.fluids.FluidStack(fluid, 1000));
                        if (legacy != null) out.add(legacy);
                    }
                } else if (legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData.class.isAssignableFrom(cls)) {
                    for (var enchantment : legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY) {
                        for (int level = enchantment.getMinLevel(); level <= enchantment.getMaxLevel(); level++) {
                            out.add(new legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData(enchantment, level));
                        }
                    }
                } else if (MOD_INGREDIENTS.get(cls) != null && MOD_INGREDIENTS.get(cls)[2] instanceof java.util.Collection<?> all) {
                    out.addAll(all);
                }
                return (java.util.Collection<V>) out;
            }

            @Override
            public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getFuels() {
                var known = fuels;
                if (known == null) fuels = known = allFuels();
                return new ArrayList<>(known);
            }

            private static List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> allFuels() {
                List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> out = new ArrayList<>();
                for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
                    var stack = new net.minecraft.world.item.ItemStack(item);
                    if (!stack.isEmpty() && stack.getBurnTime(null) > 0) out.add(Stacks1122.fromModern(stack));
                }
                return out;
            }

            @Override
            public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getPotionIngredients() {
                var known = potionIngredients;
                if (known == null) {
                    known = new ArrayList<>();
                    for (var stack : getAllIngredients(legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes.ITEM)) {
                        try {
                            if (legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper.isReagent(stack)) known.add(stack);
                        } catch (RuntimeException | LinkageError e) {
                            LOG.debug("1.12.2 JEI could not ask whether {} brews: {}", stack, e.toString());
                        }
                    }
                    potionIngredients = known;
                }
                return new ArrayList<>(known);
            }

            @Override
            public <V> void addIngredientsAtRuntime(Class<V> cls, List<V> list) {
                var v = viewer;
                if (cls == null || list == null) return;
                for (V ingredient : list) INSTANCE.removeIngredientFromBlacklist(ingredient);
                if (v != null) v.listed(cls, list, true);
            }

            @Override
            public <V> void removeIngredientsAtRuntime(Class<V> cls, List<V> list) {
                var v = viewer;
                if (cls == null || list == null) return;
                for (V ingredient : list) INSTANCE.addIngredientToBlacklist(ingredient);
                if (v != null) v.listed(cls, list, false);
            }

            @Override
            public <V> boolean isIngredientVisible(V ingredient, legacyconnector.v1_12_2.mezz.jei.ingredients.IngredientFilter ingredientFilter) {
                return Jei1122Overlay.shown(ingredient);
            }

            @Override
            public boolean isFuel(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
                return stack != null && !stack.isEmpty() && Stacks1122.toModern(stack).getBurnTime(null) > 0;
            }
        };

        /** JEI 4's runtime and ingredient list for the JEI that runs now; null before the first has started. */
        static volatile legacyconnector.v1_12_2.mezz.jei.runtime.JeiRuntime RUNTIME;
        static volatile legacyconnector.v1_12_2.mezz.jei.gui.overlay.IngredientListOverlay OVERLAY;

        static final legacyconnector.v1_12_2.mezz.jei.recipes.RecipeRegistry RECIPES = new Jei1122Recipes();

        static final legacyconnector.v1_12_2.mezz.jei.gui.recipes.RecipesGui RECIPES_GUI = new legacyconnector.v1_12_2.mezz.jei.gui.recipes.RecipesGui() {
            @Override
            public <V> void show(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<V> focus) {
                var checked = legacyconnector.v1_12_2.mezz.jei.gui.Focus.check(focus);
                if (viewer != null) viewer.show(checked);
            }

            @Override
            public void showCategories(List<String> uids) {
                legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.checkNotEmpty(uids, "recipeCategoryUids");
                if (viewer != null) viewer.showCategories(uids);
            }

            @Override
            public Object getIngredientUnderMouse() {
                return viewer == null ? null : viewer.recipeUnderMouse();
            }
        };

        static final Bookmarks BOOKMARKS = new Bookmarks();

        /** JEI 4's bookmark list; mods cast it to the part of JEI's screen it is. */
        static final class Bookmarks implements legacyconnector.v1_12_2.mezz.jei.api.IBookmarkOverlay, legacyconnector.v1_12_2.mezz.jei.input.IShowsRecipeFocuses {
            @Override
            public Object getIngredientUnderMouse() {
                return viewer == null ? null : viewer.bookmarkUnderMouse();
            }

            @Override
            public legacyconnector.v1_12_2.mezz.jei.input.IClickedIngredient<?> getIngredientUnderMouse(int mouseX, int mouseY) {
                return Jei1122Overlay.bookmarkUnderMouse(mouseX, mouseY);
            }

            @Override
            public boolean canSetFocusWithMouse() {
                return true;
            }
        }

        /** A category of the viewer's own as a legacy plugin sees it in a lookup's answer: its uid and title. The viewer lays it out. */
        record OtherCategory(String uid, String title, String modId, int width, int height) implements IRecipeCategory<IRecipeWrapper> {
            @Override public String getUid() { return uid; }
            @Override public String getTitle() { return title; }
            @Override public String getModName() { return legacyconnector.v1_12_2.mezz.jei.startup.ForgeModIdHelper.getInstance().getModNameForModId(modId); }
            @Override public IDrawable getBackground() { return new BlankDrawable(width, height); }
        }

        static final java.util.Set<String> HIDDEN_CATEGORIES = java.util.concurrent.ConcurrentHashMap.newKeySet();

        /** JEI 4 refused a category that is not there. */
        static void checkKnown(String uid) {
            legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.checkNotNull(uid, "recipeCategoryUid");
            legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.assertMainThread();
            var bridge = current;
            if (bridge == null || !bridge.knows(uid)) throw new IllegalArgumentException("Unknown recipe category: " + uid);
        }

        /** The category of a legacy uid, a mod's or one of JEI 4's own (without its recipes, see {@link VanillaPages#loaded}). */
        static Page categoryOf(String uid) {
            var bridge = current;
            if (bridge == null || uid == null) return null;
            for (Page c : bridge.categories) if (c.uid.equals(uid)) return c;
            return bridge.vanilla.page(uid);
        }

        record Focus<V>(V value, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode mode) implements legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<V> {
            @Override public V getValue() { return value; }
            @Override public Mode getMode() { return mode; }
        }

        /** Plugins cast the stack helper to JEI's StackHelper class; it is the one {@code Internal.getStackHelper()} hands out. */
        private final legacyconnector.v1_12_2.mezz.jei.startup.StackHelper STACK_HELPER = legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper();

        // IJeiHelpers
        @Override public legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper getGuiHelper() { return this; }
        @Override public legacyconnector.v1_12_2.mezz.jei.api.recipe.IStackHelper getStackHelper() { return STACK_HELPER; }
        @Override public legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientBlacklist getIngredientBlacklist() { return this; }
        @Override public legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper getRecipeTransferHandlerHelper() { return Jei1122Transfer.HELPER; }
        @Override public legacyconnector.v1_12_2.mezz.jei.api.recipe.IVanillaRecipeFactory getVanillaRecipeFactory() { return VanillaRecipes.FACTORY; }

        @Override public legacyconnector.v1_12_2.mezz.jei.api.ISubtypeRegistry getSubtypeRegistry() { return SUBTYPES; }

        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.IItemBlacklist getItemBlacklist() {
            return new legacyconnector.v1_12_2.mezz.jei.api.IItemBlacklist() {
                @Override public void addItemToBlacklist(legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) { addIngredientToBlacklist(s); }
                @Override public void removeItemFromBlacklist(legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) { removeIngredientFromBlacklist(s); }
                @Override public boolean isItemBlacklisted(legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) { return isIngredientBlacklisted(s); }
            };
        }

        // IGuiHelper
        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableBuilder drawableBuilder(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation rl, int u, int v, int w, int h) {
            return new Builder(rl, u, v, w, h);
        }

        @Override
        public IDrawableStatic createDrawable(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation rl, int u, int v, int w, int h) {
            return new TextureDrawable(rl, u, v, w, h, 0, 0, 0, 0, 256, 256);
        }

        @Override
        public IDrawableStatic createDrawable(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation rl, int u, int v, int w, int h, int pt, int pb, int pl, int pr) {
            return new TextureDrawable(rl, u, v, w, h, pt, pb, pl, pr, 256, 256);
        }

        @Override
        public IDrawableStatic createDrawable(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation rl, int u, int v, int w, int h, int textureWidth, int textureHeight) {
            return new TextureDrawable(rl, u, v, w, h, 0, 0, 0, 0, textureWidth, textureHeight);
        }

        @Override
        public IDrawableAnimated createAnimatedDrawable(IDrawableStatic drawable, int ticksPerCycle, IDrawableAnimated.StartDirection direction, boolean inverted) {
            return animated(drawable, ticksPerCycle, direction, inverted);
        }

        @Override public IDrawableStatic getSlotDrawable() { return new SlotDrawable(); }
        @Override public IDrawableStatic createBlankDrawable(int w, int h) { return new BlankDrawable(w, h); }

        @Override
        public <V> IDrawable createDrawableIngredient(V ingredient) {
            return ingredient instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s ? new ItemDrawable(s) : new BlankDrawable(16, 16);
        }

        @Override
        public legacyconnector.v1_12_2.mezz.jei.api.gui.ICraftingGridHelper createCraftingGridHelper(int firstInput, int output) {
            return new legacyconnector.v1_12_2.mezz.jei.api.gui.ICraftingGridHelper() {
                @Override
                public int mcc$outputSlot() {
                    return output;
                }

                @Override
                public void setInputs(legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiItemStackGroup group, List<List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>> input) {
                    int size = input == null ? 0 : input.size();
                    int side = size > 4 ? 3 : size > 1 ? 2 : 1;
                    setInputs(group, input, side, side);
                }

                @Override
                public void setInputs(legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiItemStackGroup group, List<List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>> input, int width, int height) {
                    if (input == null) return;
                    for (int i = 0; i < input.size(); i++) group.set(firstInput + craftingIndex(i, width, height), input.get(i));
                }
            };
        }

        /** JEI 4's placement of a recipe smaller than 3x3 in the grid. */
        static int craftingIndex(int i, int width, int height) {
            if (width == 1) return height == 3 || height == 2 ? i * 3 + 1 : 4;
            if (height == 1) return i + 3;
            if (width == 2) {
                int index = i;
                if (i > 1) {
                    index++;
                    if (i > 3) index++;
                }
                return index;
            }
            return height == 2 ? i + 3 : i;
        }

        @Override
        public ITickTimer createTickTimer(int ticksPerCycle, int maxValue, boolean countDown) {
            return new TickTimer(ticksPerCycle, maxValue, countDown);
        }

        // IStackHelper: JEI 4's StackHelper
        @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack containsAnyStack(Iterable<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> lhs, Iterable<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> rhs) { return STACK_HELPER.containsAnyStack(lhs, rhs); }
        @Override public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getSubtypes(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) { return STACK_HELPER.getSubtypes(stack); }
        @Override public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getAllSubtypes(Iterable<?> stacks) { return STACK_HELPER.getAllSubtypes(stacks); }
        @Override public List<List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>> expandRecipeItemStackInputs(List<?> inputs) { return STACK_HELPER.expandRecipeItemStackInputs(inputs); }
        @Override public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> toItemStackList(Object o) { return STACK_HELPER.toItemStackList(o); }
        @Override public boolean isEquivalent(legacyconnector.v1_12_2.net.minecraft.item.ItemStack a, legacyconnector.v1_12_2.net.minecraft.item.ItemStack b) { return STACK_HELPER.isEquivalent(a, b); }
        @Override public String getUniqueIdentifierForStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) { return STACK_HELPER.getUniqueIdentifierForStack(stack); }

        // IIngredientBlacklist
        @Override
        public <V> void addIngredientToBlacklist(V ingredient) {
            String id = blacklistId(ingredient, false);
            if (id != null) BLACKLIST.put(id, ingredient);
        }

        @Override
        public <V> void removeIngredientFromBlacklist(V ingredient) {
            String id = blacklistId(ingredient, false);
            if (id != null) BLACKLIST.remove(id);
        }

        /** Whether this ingredient, or every subtype of it, was taken out. */
        @Override
        public <V> boolean isIngredientBlacklisted(V ingredient) {
            if (BLACKLIST.isEmpty()) return false;
            String id = blacklistId(ingredient, false);
            if (id == null) return false;
            if (BLACKLIST.containsKey(id)) return true;
            String all = blacklistId(ingredient, true);
            return all != null && BLACKLIST.containsKey(all);
        }

        /** Null for what is no ingredient here: an item another mod no longer has is the empty stack, which JEI 4 refused with an exception. */
        private static <V> String blacklistId(V ingredient, boolean wildcard) {
            legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.checkNotNull(ingredient, "ingredient");
            if (!INGREDIENTS.isValidIngredient(ingredient)) return null;
            var helper = INGREDIENTS.getIngredientHelper(ingredient);
            return wildcard ? helper.getWildcardId(ingredient) : helper.getUniqueId(ingredient);
        }
    }

    /** JEI 4's DrawableBuilder. */
    static final class Builder implements legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableBuilder {
        private final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation texture;
        private int u, v, w, h, texW = 256, texH = 256, pt, pb, pl, pr;

        Builder(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation texture, int u, int v, int w, int h) {
            this.texture = texture;
            this.u = u;
            this.v = v;
            this.w = w;
            this.h = h;
        }

        @Override public Builder setTextureSize(int width, int height) { texW = width; texH = height; return this; }
        @Override public Builder addPadding(int top, int bottom, int left, int right) { pt = top; pb = bottom; pl = left; pr = right; return this; }

        @Override
        public Builder trim(int top, int bottom, int left, int right) {
            u += left;
            v += top;
            w -= left + right;
            h -= top + bottom;
            return this;
        }

        @Override
        public IDrawableStatic build() {
            return new TextureDrawable(texture, u, v, w, h, pt, pb, pl, pr, texW, texH);
        }

        @Override
        public IDrawableAnimated buildAnimated(int ticksPerCycle, IDrawableAnimated.StartDirection direction, boolean inverted) {
            return animated(build(), ticksPerCycle, direction, inverted);
        }

        @Override
        public IDrawableAnimated buildAnimated(ITickTimer timer, IDrawableAnimated.StartDirection direction) {
            return new AnimatedDrawable(build(), timer, direction);
        }
    }
}
