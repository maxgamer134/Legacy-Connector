package legacyconnector.v1_7_10.net.minecraft.item.crafting;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOreForms1710.Form;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710;

/**
 * The legacy crafting registry. Its list holds the recipes legacy mods registered (vanilla recipes live in the modern
 * recipe manager); anything added to it - including {@code getRecipeList().add(...)} - becomes a modern recipe.
 */
public class CraftingManager {
    private static final CraftingManager instance = new CraftingManager();
    /** What {@link #getRecipeList} answers, vanilla's recipes included: mods read this field by reflection too. Filled when it is first read. */
    @SuppressWarnings("rawtypes")
    private List recipes;
    /** The recipes legacy mods registered. */
    private final RecipeList registered = new RecipeList();
    private final WithVanilla withVanilla = new WithVanilla(registered);
    /** The same list for the mods of older releases, whose Forge made ore recipes of fewer of vanilla's: each release gets one object. */
    private final java.util.Map<Form, WithVanilla> older = new java.util.EnumMap<>(Form.class);
    /** Recipes already handed to the bridge (a list a mod swapped in cannot do that itself). */
    private final java.util.Set<Object> bridged = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private boolean listSwapChecked;
    /** The list a mod put into the field, once it was looked at (see {@link #own}). */
    private volatile Object adopted;

    {
        recipes = withVanilla;
    }

    public static CraftingManager getInstance() {
        return instance;
    }

    public ShapedRecipes addRecipe(ItemStack output, Object... params) {
        StringBuilder pattern = new StringBuilder();
        int i = 0;
        int width = 0;
        int height = 0;
        if (params[i] instanceof String[] rows) {
            i++;
            for (String row : rows) {
                height++;
                width = row.length();
                pattern.append(row);
            }
        } else {
            while (params[i] instanceof String row) {
                i++;
                height++;
                width = row.length();
                pattern.append(row);
            }
        }
        java.util.Map<Character, ItemStack> key = new java.util.HashMap<>();
        java.util.Map<?, ?> hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesServer.shapedKeys(i, params);
        if (hooked != null) {
            // a coremod took over reading the key (DragonAPI: registry names "modid:name[:meta]" as ingredients)
            for (var e : hooked.entrySet()) {
                Object v = e.getValue() instanceof java.util.List<?> l && !l.isEmpty() ? l.get(0) : e.getValue();
                if (e.getKey() instanceof Character c) key.put(c, v instanceof ItemStack st ? st : null);
            }
        } else {
            for (; i + 1 < params.length; i += 2) {
                Object v = params[i + 1];
                // as 1.7.10: anything else (an ore dictionary name too) leaves the slot empty
                ItemStack s = v instanceof Item it ? new ItemStack(it) : v instanceof Block b ? new ItemStack(b, 1, 32767) : v instanceof ItemStack st ? st : null;
                key.put((Character) params[i], s);
            }
        }
        ItemStack[] items = new ItemStack[width * height];
        for (int k = 0; k < items.length; k++) {
            ItemStack s = key.get(pattern.charAt(k));
            items[k] = s == null ? null : s.copy();
        }
        ShapedRecipes recipe = new ShapedRecipes(width, height, items, output);
        register(recipe);
        return recipe;
    }

    public void addShapelessRecipe(ItemStack output, Object... params) {
        List<ItemStack> items = new ArrayList<>();
        for (Object o : params) {
            if (o instanceof ItemStack s) items.add(s.copy());
            else if (o instanceof Item it) items.add(new ItemStack(it));
            else if (o instanceof Block b) items.add(new ItemStack(b));
        }
        register(new ShapelessRecipes(output, items));
    }

    public ItemStack findMatchingRecipe(InventoryCrafting inv, World world) {
        Object[] edited = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.crafting(inv, world); // coremod place at its head
        if (edited != null) return (ItemStack) edited[0];
        for (Object o : own()) {
            if (isSwappedView(o)) continue; // vanilla's recipes are looked up in the modern manager below
            IRecipe r = (IRecipe) o;
            RecipeBridge.Replacement replaced = RecipeBridge.replacementOf(r);
            if (replaced != null) {
                ItemStack out = mcc$craftReplacement(replaced, inv, world);
                if (out != null) return out;
            } else if (r.matches(inv, world)) {
                if (org.kylebeep.legacyconnector.core.recipe.SameGridRecipes.isBehind(RecipeBridge.idOf(r))) {
                    // the game's own recipe for this grid goes first (vanilla's stood in front of the mods' in 1.7.10's list)
                    ItemStack first = mcc$findModern(inv, world);
                    if (first != null) return first;
                }
                return r.getCraftingResult(inv);
            }
        }
        return mcc$findModern(inv, world);
    }

    /**
     * The vanilla recipes (and tool repair) that 1.7.10's list held live in the modern recipe manager: a grid no legacy recipe
     * matches is looked up there, so crafting tables built on {@code ContainerWorkbench} craft everything a vanilla table does.
     */
    private static ItemStack mcc$findModern(InventoryCrafting inv, World world) {
        net.minecraft.world.level.Level level = world == null ? mcc$anyLevel() : world.mcc$liveLevel();
        if (level == null || inv == null) return null;
        var input = inv.mcc$craftingInput();
        if (input == null || MODERN_LOOKUP.get()) return null;
        MODERN_LOOKUP.set(Boolean.TRUE);
        try {
            var found = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level);
            if (found.isPresent() && !mcc$answers(found.get().id())) {
                found = level.getRecipeManager().getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level).stream()
                        .filter(r -> mcc$answers(r.id())).findFirst();
            }
            if (found.isEmpty()) return null;
            net.minecraft.world.item.ItemStack result = found.get().value().assemble(input, level.registryAccess());
            return result.isEmpty() ? null : ItemStack.mcc$wrap(result);
        } catch (RuntimeException e) {
            return null;
        } finally {
            MODERN_LOOKUP.set(Boolean.FALSE);
        }
    }

    /**
     * Whether a recipe of the game may answer for the old list. Not one a mod took out of the list, which was the end of it in 1.7.10: the game keeps
     * its copy until the data packs are loaded again. And not the copy of one in the list that has an empty row or column at its edge: the present
     * game cuts that off, so the copy takes grids the mod's recipe, which was asked before, refuses for their place.
     */
    private static boolean mcc$answers(net.minecraft.resources.ResourceLocation id) {
        if (VanillaRecipes1710.isRemoved(id)) return false;
        if (!RecipeBridge.isBridged(id)) return true;
        Object source = RecipeBridge.sourceOf(id);
        for (Object o : getInstance().own()) {
            if (o == source || id.equals(RecipeBridge.idOf(o))) return RecipeBridge.replacementOf(o) != null || !mcc$emptyEdge(o);
        }
        return false;
    }

    private static boolean mcc$emptyEdge(Object recipe) {
        if (recipe instanceof ShapedRecipes s) return mcc$emptyEdge(s.recipeItems, s.recipeWidth, s.recipeHeight);
        if (recipe instanceof legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe s) return mcc$emptyEdge(s.getInput(), s.mcc$width(), s.mcc$height());
        return false;
    }

    private static boolean mcc$emptyEdge(Object[] cells, int width, int height) {
        if (width <= 0 || height <= 0 || cells.length < width * height) return false;
        boolean top = true, bottom = true, left = true, right = true;
        for (int x = 0; x < width; x++) {
            top &= cells[x] == null;
            bottom &= cells[x + (height - 1) * width] == null;
        }
        for (int y = 0; y < height; y++) {
            left &= cells[y * width] == null;
            right &= cells[y * width + width - 1] == null;
        }
        return top || bottom || left || right;
    }

    /**
     * The level to look recipes up in for a caller that passed no world (RedPower's project table builds its crafting grid from a tile entity
     * the client's container holds without a world; vanilla 1.7.10 recipes never read the world).
     */
    private static net.minecraft.world.level.Level mcc$anyLevel() {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            var level = ClientAccess.level();
            if (level != null) return level;
        }
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.overworld();
    }

    /** Isolated so the dedicated server never loads (or verifies against) client classes. */
    private static final class ClientAccess {
        static net.minecraft.world.level.Level level() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }
    }

    /** A legacy recipe a data pack or KubeJS changed crafts as the changed recipe (and not at all once removed). */
    private static ItemStack mcc$craftReplacement(RecipeBridge.Replacement replaced, InventoryCrafting inv, World world) {
        if (!(replaced.recipe() instanceof net.minecraft.world.item.crafting.CraftingRecipe recipe) || inv == null) return null;
        net.minecraft.world.level.Level level = world == null ? null : world.mcc$liveLevel();
        if (level == null) return null;
        var input = inv.mcc$craftingInput();
        try {
            if (input == null || !recipe.matches(input, level)) return null;
            net.minecraft.world.item.ItemStack result = recipe.assemble(input, level.registryAccess());
            return result.isEmpty() ? null : ItemStack.mcc$wrap(result);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Set while the modern recipe manager is searched: a bridged legacy recipe that asks this manager again is not looped back. */
    private static final ThreadLocal<Boolean> MODERN_LOOKUP = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void register(IRecipe recipe) {
        bridge(recipe);
        own().add(recipe);
    }

    private void bridge(IRecipe recipe) {
        synchronized (bridged) {
            if (!bridged.add(recipe)) return;
        }
        RecipeBridge.addLegacyRecipe(recipe);
    }

    /**
     * DragonAPI's coremod makes the vanilla list its own EventRecipeList (a patch of CraftingManager's constructor
     * that cannot run on this class), and casts what getRecipeList() returns. If that class is installed, serve one.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public synchronized List getRecipeList() {
        if (!listSwapChecked && recipes == withVanilla) {
            listSwapChecked = true;
            for (ClassLoader loader : new ClassLoader[] {Thread.currentThread().getContextClassLoader(), CraftingManager.class.getClassLoader()}) {
                if (loader == null) continue;
                try {
                    Class<?> cls = Class.forName("Reika.DragonAPI.Instantiable.Data.Collections.EventRecipeList", true, loader);
                    List swapped = (List) Declared.constructor(cls).newInstance();
                    swapped.addAll(registered);
                    adopted = swapped;
                    recipes = swapped;
                    break;
                } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                    // not installed
                }
            }
        }
        if (recipes instanceof OfTheTime) own();
        // one list object, refreshed when either side changed: mods keep the list they got and compare it by identity
        if (recipes instanceof WithVanilla) {
            WithVanilla list = asked();
            list.sync(VanillaRecipes1710.views(list.form));
            return list;
        } else {
            own();
            syncSwappedViews();
        }
        return recipes;
    }

    /** The list for the mod that asks. */
    private WithVanilla asked() {
        Form form = Form.asked();
        return form == withVanilla.form ? withVanilla : older.computeIfAbsent(form, f -> new WithVanilla(withVanilla, f));
    }

    /** Whether it is this manager's own list, as some mod gets it. */
    public synchronized boolean mcc$isGames(Object list) {
        if (list == null) return false;
        if (list == recipes) return true;
        for (WithVanilla l : older.values()) if (l == list) return true;
        for (OfTheTime l : ofTheTime.values()) if (l == list) return true;
        return false;
    }

    /** The list the mods' recipes are in: {@link #registered}, or the one a mod put into the field (vanilla's views are in it as well, see {@link #isSwappedView}). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private List<Object> own() {
        List now = recipes;
        if (now instanceof OfTheTime) recipes = now = withVanilla; // a mod wrote back the list it was given
        if (now instanceof WithVanilla || now == null) return registered;
        if (now != adopted) adopt(now);
        return now;
    }

    /**
     * A mod wrote its own list into the field. One copied from the old list holds vanilla's views where the mod wants them; those it left out are
     * removed, as they were in 1.7.10, but not those the mod never saw ({@link OfTheTime}). Any other is given them ({@link #syncSwappedViews}).
     */
    private synchronized void adopt(List<?> list) {
        if (list == adopted) return;
        adopted = list;
        java.util.Set<Object> unseen = unseen(list);
        var views = new org.kylebeep.legacyconnector.v1_7_10.bridge.SwappedListViews();
        // the release whose list it was copied from, else the one of the mod that asks
        WithVanilla from = asked();
        int most = from.viewsIn(list);
        List<WithVanilla> all = new ArrayList<>(older.values());
        all.add(withVanilla);
        for (WithVanilla l : all) {
            int held = l == from ? 0 : l.viewsIn(list);
            if (held > most) {
                most = held;
                from = l;
            }
        }
        swappedForm = from.form;
        List<Object> shown = from.views();
        if (views.adopt(list, shown, from.vanilla)) for (Object view : shown) if (!views.contains(view) && !unseen.contains(view)) VanillaRecipes1710.remove(view);
        swappedViews = views;
    }

    /** Puts the recipes back that were hidden from the mod that copied the list, and answers all that are hidden from some mod: none of them was taken out. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private java.util.Set<Object> unseen(List list) {
        java.util.Set<Object> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (ofTheTime.isEmpty()) return out;
        for (OfTheTime l : ofTheTime.values()) l.hidden(out);
        try {
            for (java.util.ListIterator it = list.listIterator(); it.hasNext();) if (it.next() instanceof NoRecipe n && n.hidden != null) it.set(n.hidden);
        } catch (RuntimeException e) {
            // a list that cannot be changed keeps the empty places
        }
        return out;
    }

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(() -> getInstance().mcc$releaseRecipeViews());
    }

    private synchronized void mcc$releaseRecipeViews() {
        withVanilla.dropped.clear();
        withVanilla.release();
        older.values().forEach(WithVanilla::release);
    }

    private final java.util.Map<String, OfTheTime> ofTheTime = new java.util.HashMap<>();

    /**
     * {@link #getRecipeList} for the mods of a release that lacked some of what the game has now: where {@code hiding}, a recipe with a thing the
     * release lacked shows as one that makes nothing. The same list object for every mod of the {@code release}.
     *
     * @param results whether every recipe of that release had a result: 1.3.2 and older knew only shaped and shapeless ones
     */
    @SuppressWarnings("rawtypes")
    public synchronized List mcc$recipeList(String release, boolean results, java.util.function.BooleanSupplier hiding, java.util.function.Predicate<ItemStack> lacks) {
        if (!(getRecipeList() instanceof WithVanilla all)) return recipes;
        return ofTheTime.computeIfAbsent(release + (results ? " results " : " ") + all.form, k -> new OfTheTime(all, results, hiding, lacks));
    }

    /**
     * A list a mod swapped in (see {@link #getRecipeList}: the mod casts the answer to its own class, so it is handed out as it is) holds the vanilla
     * views as well, first, as 1.7.10's list did: mods that look a grid up by walking the list (crafting tables that list every result a grid
     * can make) otherwise found no vanilla recipe at all. They are replaced when the views change (a world loads) and left out of matching,
     * bridging and the bridge's snapshot, as the views of the unswapped list are.
     */
    private org.kylebeep.legacyconnector.v1_7_10.bridge.SwappedListViews swappedViews = new org.kylebeep.legacyconnector.v1_7_10.bridge.SwappedListViews();

    /** The release whose form the views in a swapped list have. */
    private Form swappedForm = Form.V1_7_10;

    private void syncSwappedViews() {
        swappedViews.sync(recipes, VanillaRecipes1710.views(swappedForm));
    }

    /** True for a vanilla view put into a swapped list: not a mod's recipe. */
    private boolean isSwappedView(Object o) {
        return swappedViews.contains(o);
    }

    /**
     * The list as 1.7.10 showed it once a server runs: vanilla's recipes first (read-only views, see {@link VanillaRecipes1710}), then what
     * legacy mods registered. Additions go to the mods' list (and so to the recipe bridge). A vanilla entry a mod removes leaves the list (every
     * remover pattern: {@code remove(i--)} loops, iterators, {@code removeIf}): 1.7.10's list shrank, and a loop that removes by index and steps
     * back revisited the same entry forever when it stayed (TConstruct 1.6.4's recipe remover hung in preInit). The recipe leaves the game too
     * (VanillaRecipes1710.remove: the generated pack disables it). A vanilla entry cannot be replaced.
     * Every entry keeps its position, as 1.7.10's vanilla part never changed: mods remember a recipe by its index
     * ({@code getRecipeList().size() - 1} after adding it; a research book looked its pages up that way and showed the recipe before, #721). The
     * vanilla views do change when a world loads (its data packs, modern mods' recipes): they are put into the places views had before, those
     * without a place follow at the end, and a place without a view holds a recipe that makes nothing. What is added later comes after all of it.
     * It is an {@code ArrayList}, as 1.7.10's was: mods cast it (Enchiridion's recipe pages: {@code (ArrayList) getRecipeList()}; a
     * ClassCastException there closed the book as it opened). Its elements are a copy of both sides; every change made through it is applied to the
     * mods' list as well, and every read first takes over what was registered another way ({@code GameRegistry}, the ore recipes): 1.7.10 had one list, and
     * mods keep the one they got. As there, a walk that registers a recipe ends in a ConcurrentModificationException.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class WithVanilla extends org.kylebeep.legacyconnector.core.LiveArrayList<Object> {
        private final RecipeList backing;
        final Form form;
        private List<IRecipe> vanilla = List.of();
        private int backingMods = -1;
        /** Nobody has read the list yet (in this world): vanilla's views are made when somebody does. */
        private volatile boolean unread = true;
        /** For each entry whether it is a mod's recipe (the n-th of them is the n-th of {@link #backing}); the others are views. */
        private final ArrayList<Boolean> ofMods = new ArrayList<>();
        /** Views in front of the mods' recipes: as many as the first sync had, less those removed since; -1 before it. */
        private int vanillaSize = -1;
        /** The vanilla recipes mods removed, one set for the lists of all releases: left out of every later refresh. */
        private final java.util.Set<net.minecraft.resources.ResourceLocation> dropped;
        /** How many of them have left this list. */
        private int droppedSeen;

        WithVanilla(RecipeList backing) {
            this.backing = backing;
            this.form = Form.V1_7_10;
            this.dropped = java.util.concurrent.ConcurrentHashMap.newKeySet();
        }

        /** The same list as mods of an older release find it. */
        WithVanilla(WithVanilla now, Form form) {
            this.backing = now.backing;
            this.form = form;
            this.dropped = now.dropped;
        }

        /** A vanilla recipe a mod removed, here or from the list of another release: left out of every later refresh. */
        private boolean isDropped(Object view) {
            if (dropped.isEmpty()) return false;
            var id = VanillaRecipes1710.idOf(view);
            return id != null && dropped.contains(id);
        }

        /** The world is left: its views go, the places stay. */
        void release() {
            if (unread) return;
            sync(List.of());
            unread = true;
        }

        /** How many of the views here the list holds. */
        int viewsIn(List<?> list) {
            java.util.Set<Object> views = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            views.addAll(views());
            int n = 0;
            for (Object o : list) if (views.contains(o)) n++;
            return n;
        }

        /** The views in the list now. */
        List<Object> views() {
            List<Object> out = new ArrayList<>();
            for (int i = 0; i < ofMods.size(); i++) if (!ofMods.get(i) && !(rawGet(i) instanceof NoRecipe)) out.add(rawGet(i));
            return out;
        }

        void sync(List<IRecipe> current) {
            unread = false;
            int left = dropped.size();
            if (current == vanilla && backingMods == backing.mcc$mods() && droppedSeen == left) return;
            if (droppedSeen != left) {
                for (int i = ofMods.size() - 1; i >= 0; i--) {
                    if (ofMods.get(i) || !isDropped(rawGet(i))) continue;
                    rawRemove(i);
                    ofMods.remove(i);
                    if (i < vanillaSize) vanillaSize--;
                }
                droppedSeen = left;
            }
            List<Object> views = new ArrayList<>();
            if (current != vanilla || vanillaSize < 0) {
                for (Object o : current) if (!isDropped(o)) views.add(o);
            } else {
                for (int i = 0; i < ofMods.size(); i++) if (!ofMods.get(i)) views.add(rawGet(i)); // in the order the mod may have given them
            }
            if (vanillaSize < 0) {
                vanillaSize = views.size();
                for (int i = 0; i < vanillaSize; i++) ofMods.add(false);
            }
            vanilla = current;
            List<Object> all = new ArrayList<>(views.size() + backing.size());
            List<Boolean> kinds = new ArrayList<>(views.size() + backing.size());
            int view = 0, mod = 0;
            for (boolean ofMod : ofMods) {
                if (ofMod && mod == backing.size()) continue;
                all.add(ofMod ? backing.get(mod++) : view < views.size() ? views.get(view++) : new NoRecipe());
                kinds.add(ofMod);
            }
            while (view < views.size()) {
                all.add(views.get(view++));
                kinds.add(false);
            }
            while (mod < backing.size()) {
                all.add(backing.get(mod++));
                kinds.add(true);
            }
            while (all.size() > vanillaSize && all.get(all.size() - 1) instanceof NoRecipe) { // nothing after it needs the place
                all.remove(all.size() - 1);
                kinds.remove(kinds.size() - 1);
            }
            ofMods.clear();
            ofMods.addAll(kinds);
            rawReplace(all);
            backingMods = backing.mcc$mods();
        }

        private void synced() {
            backingMods = backing.mcc$mods();
        }

        /** Entries set in place; the list's own count of changes leaves them out. */
        private int replaced;

        /** Another number after every change. */
        long changes() {
            fresh();
            return (long) replaced << 32 | modCount & 0xFFFFFFFFL;
        }

        boolean ofMod(int index) {
            return ofMods.get(index);
        }

        /** Takes over what was registered another way since (Applied Energistics of 1.6.4 stopped in postInit: its position was past the copy's end). */
        @Override
        protected void fresh() {
            if (unread) {
                List<IRecipe> views = VanillaRecipes1710.views(form); // not under the lock: it may wait for a class another thread is loading
                synchronized (this) {
                    if (unread) sync(views);
                }
            }
            if (VanillaRecipes1710.changed(form, vanilla)) sync(VanillaRecipes1710.views(form));
            else if (backingMods != backing.mcc$mods() || droppedSeen != dropped.size()) sync(vanilla);
        }

        /** {@link #fresh} for a change at an index: the entry the mod saw there last, wherever the refresh puts it. */
        private int fresh(int index) {
            if (!unread && backingMods == backing.mcc$mods() && droppedSeen == dropped.size()) return index;
            Object o = index >= 0 && index < rawSize() ? rawGet(index) : null;
            fresh();
            if (o == null || index < rawSize() && rawGet(index) == o) return index;
            for (int i = 0; i < rawSize(); i++) if (rawGet(i) == o) return i;
            return index;
        }

        /** The place in the mods' list of the entry at {@code index}: how many mods' recipes stand before it. */
        private int inBacking(int index) {
            if (index >= ofMods.size()) return backing.size();
            int n = 0;
            for (int i = 0; i < index; i++) if (ofMods.get(i)) n++;
            return n;
        }

        @Override
        public boolean add(Object o) {
            fresh();
            backing.add(o);
            rawAdd(rawSize(), o);
            ofMods.add(true);
            synced();
            return true;
        }

        @Override
        public void add(int index, Object o) {
            fresh();
            int at = Math.min(Math.max(vanillaSize, index), rawSize());
            backing.add(inBacking(at), o);
            rawAdd(at, o);
            ofMods.add(at, true);
            synced();
        }

        @Override
        public boolean addAll(int index, Collection c) {
            int at = Math.max(vanillaSize, index);
            for (Object o : c.toArray()) add(at++, o);
            return !c.isEmpty();
        }

        @Override
        public Object remove(int index) {
            index = fresh(index);
            Object o = rawRemove(index);
            int at = inBacking(index);
            if (ofMods.remove(index)) {
                backing.remove(at);
                synced();
            } else {
                if (index < vanillaSize) vanillaSize--;
                if (!(o instanceof NoRecipe)) {
                    var id = VanillaRecipes1710.remove(o);
                    if (id != null && dropped.add(id)) droppedSeen++;
                }
            }
            return o;
        }

        @Override
        public Object set(int index, Object o) {
            index = fresh(index);
            if (!ofMods.get(index)) return rawGet(index);
            backing.set(inBacking(index), o);
            Object old = rawSet(index, o);
            replaced++;
            synced();
            return old;
        }

        /** The mods' list takes the new order of its recipes too, so that later changes by position meet the right one. */
        @Override
        public void sort(java.util.Comparator c) {
            fresh();
            java.util.Set<Object> mods = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            mods.addAll(backing);
            rawSort(c);
            int n = 0;
            for (int i = 0; i < rawSize(); i++) {
                boolean ofMod = mods.contains(rawGet(i));
                ofMods.set(i, ofMod);
                if (ofMod) backing.set(n++, rawGet(i));
            }
            synced();
        }
    }

    /**
     * The list as a release without some of the game's things shows it (see {@link #mcc$recipeList}). An entry stands at the same position as in the
     * whole list, and every change goes to that one. A mod that takes an empty place out (each recipe without a result) took out nothing its game had: the
     * place goes here, the recipe stays. The mods wrote their recipes themselves: of those only one with a stack of such a thing is
     * hidden, not one whose ore name also has it.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class OfTheTime extends org.kylebeep.legacyconnector.core.LiveArrayList<Object> {
        private final WithVanilla all;
        private final boolean results;
        private final java.util.function.BooleanSupplier hiding;
        private final java.util.function.Predicate<ItemStack> lacks;
        /** What stands here for each entry of the whole list. */
        private java.util.Map<Object, Object> shown = new java.util.IdentityHashMap<>();
        /** Recipes mods added through this list: never hidden. */
        private final java.util.Set<Object> own = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        /** Where each entry stands in the whole list. */
        private final List<Integer> places = new ArrayList<>();
        /** The places of the whole list the entries are shown for: {@link #places}, but for those {@link #written}. */
        private List<Integer> shownFor = places;
        /** The hidden recipes whose empty place a mod took out, the game's by their id: a world makes new objects for them. */
        private final java.util.Set<Object> gone = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        private final java.util.Set<net.minecraft.resources.ResourceLocation> goneIds = new java.util.HashSet<>();
        /**
         * What a mod wrote on the empty place of a hidden recipe, by that recipe, the game's by their id. Here it stands on that place; the whole list has
         * it at its end, for the hidden recipe keeps its own there.
         */
        private final java.util.Map<Object, Object> written = new java.util.IdentityHashMap<>();
        private final java.util.Map<net.minecraft.resources.ResourceLocation, Object> writtenIds = new java.util.HashMap<>();
        private boolean hid;
        private boolean filled;
        private long seen;

        OfTheTime(WithVanilla all, boolean results, java.util.function.BooleanSupplier hiding, java.util.function.Predicate<ItemStack> lacks) {
            this.all = all;
            this.results = results;
            this.hiding = hiding;
            this.lacks = lacks;
        }

        @Override
        protected void fresh() {
            boolean hide = hiding.getAsBoolean();
            long now = all.changes();
            if (filled && now == seen && hide == hid) return;
            java.util.Map<Object, Object> known = hide == hid ? shown : java.util.Map.of(), next = new java.util.IdentityHashMap<>();
            List<Object> entries = new ArrayList<>(all.size());
            places.clear();
            java.util.Map<Integer, Integer> elsewhere = elsewhere();
            java.util.Set<Integer> moved = new java.util.HashSet<>(elsewhere.values());
            shownFor = elsewhere.isEmpty() ? places : new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                Object recipe = all.get(i);
                Integer at = elsewhere.get(i);
                if (at == null && (moved.contains(i) || isGone(recipe))) continue;
                if (shownFor != places) shownFor.add(i);
                if (at != null) {
                    recipe = all.get(at);
                    next.put(recipe, recipe);
                    entries.add(recipe);
                    places.add(at);
                    continue;
                }
                Object entry = recipe == null || !hide && !results || own.contains(recipe) ? recipe : known.get(recipe);
                if (entry == null && recipe != null) {
                    boolean ofGame = !all.ofMod(i);
                    entry = hide && lacking(recipe, ofGame) || results && ofGame && withoutResult(recipe) ? new NoRecipe(results, recipe) : recipe;
                }
                next.put(recipe, entry);
                entries.add(entry);
                places.add(i);
            }
            shown = hide || results ? next : new java.util.IdentityHashMap<>();
            rawReplace(entries);
            filled = true;
            hid = hide;
            seen = now;
        }

        /** {@link #fresh} for a change at an index: the entry the mod saw there last, wherever the refresh puts it. */
        private int fresh(int index) {
            Object o = index >= 0 && index < rawSize() ? rawGet(index) : null;
            fresh();
            if (o == null || index < rawSize() && rawGet(index) == o) return index;
            for (int i = 0; i < rawSize(); i++) if (rawGet(i) == o) return i;
            return index;
        }

        /** For the place of each hidden recipe a mod wrote on: where in the whole list stands what it wrote. */
        private java.util.Map<Integer, Integer> elsewhere() {
            if (written.isEmpty() && writtenIds.isEmpty()) return java.util.Map.of();
            java.util.Map<Object, java.util.ArrayDeque<Integer>> own = new java.util.IdentityHashMap<>();
            for (Object o : written.values()) own.put(o, new java.util.ArrayDeque<>());
            for (Object o : writtenIds.values()) own.put(o, new java.util.ArrayDeque<>());
            java.util.Map<Integer, Integer> out = new java.util.HashMap<>();
            for (int i = 0; i < all.size(); i++) {
                var places = own.get(all.get(i));
                if (places != null) places.add(i);
            }
            // from the end on: one recipe can be written on many places, and may have stood in the list before
            for (int i = all.size() - 1; i >= 0; i--) {
                Object o = onPlaceOf(all.get(i));
                Integer at = o == null ? null : own.get(o).pollLast();
                if (at != null) out.put(i, at);
            }
            return out;
        }

        /** What a mod wrote on the empty place of this recipe; null: nothing. */
        private Object onPlaceOf(Object recipe) {
            if (recipe == null) return null;
            Object o = written.get(recipe);
            if (o != null || writtenIds.isEmpty()) return o;
            var id = VanillaRecipes1710.idOf(recipe);
            return id == null ? null : writtenIds.get(id);
        }

        private void writeOnPlaceOf(Object hidden, Object o) {
            var id = VanillaRecipes1710.idOf(hidden);
            if (id != null) writtenIds.put(id, o);
            else written.put(hidden, o);
        }

        private void takeOut(Object hidden) {
            var id = VanillaRecipes1710.idOf(hidden);
            if (id != null) goneIds.add(id);
            else gone.add(hidden);
            shown.remove(hidden);
        }

        private boolean isGone(Object recipe) {
            if (gone.isEmpty() && goneIds.isEmpty() || recipe == null) return false;
            if (gone.contains(recipe)) return true;
            var id = goneIds.isEmpty() ? null : VanillaRecipes1710.idOf(recipe);
            return id != null && goneIds.contains(id);
        }

        /** Adds the recipes this list does not show. */
        void hidden(java.util.Set<Object> out) {
            for (Object entry : shown.values()) if (entry instanceof NoRecipe n && n.hidden != null) out.add(n.hidden);
            if (gone.isEmpty() && goneIds.isEmpty()) return;
            for (int i = 0; i < all.size(); i++) if (isGone(all.get(i))) out.add(all.get(i));
        }

        /** The place in the whole list for something new in front of the entry at {@code index}. */
        private int place(int index) {
            return index < shownFor.size() ? shownFor.get(index) : all.size();
        }

        private static boolean withoutResult(Object o) {
            try {
                return o instanceof IRecipe recipe && recipe.getRecipeOutput() == null;
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        private boolean lacking(Object o, boolean ofGame) {
            if (!(o instanceof IRecipe recipe)) return false;
            try {
                if (lacks.test(recipe.getRecipeOutput())) return true;
                Object[] cells = o instanceof ShapedRecipes s ? s.recipeItems : o instanceof ShapelessRecipes s ? s.recipeItems.toArray()
                        : o instanceof legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe s ? s.getInput()
                        : o instanceof legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe s ? s.getInput().toArray() : new Object[0];
                for (Object cell : cells) {
                    if (cell instanceof ItemStack stack && lacks.test(stack)) return true;
                    if (ofGame && cell instanceof List<?> any) for (Object e : any) if (e instanceof ItemStack stack && lacks.test(stack)) return true;
                }
            } catch (RuntimeException | LinkageError e) {
                return false; // a mod's own recipe that cannot say what it makes yet
            }
            return false;
        }

        private void written() {
            seen = all.changes();
        }

        @Override
        public boolean add(Object o) {
            fresh();
            all.add(o);
            own.add(o);
            shown.put(o, o); // the mod wrote it
            rawAdd(rawSize(), o);
            places.add(all.size() - 1);
            if (shownFor != places) shownFor.add(all.size() - 1);
            written();
            return true;
        }

        @Override
        public void add(int index, Object o) {
            fresh();
            all.add(place(index), o);
            own.add(o);
            shown.put(o, o);
            fresh();
        }

        @Override
        public boolean addAll(int index, Collection c) {
            fresh();
            List<Object> added = new ArrayList<>(c);
            boolean changed = all.addAll(place(index), added);
            own.addAll(added);
            for (Object o : added) shown.put(o, o);
            fresh();
            return changed;
        }

        @Override
        public Object remove(int index) {
            index = fresh(index);
            Object old = rawGet(index);
            if (old instanceof NoRecipe n && n.hidden != null) {
                takeOut(n.hidden);
                rawRemove(index);
                places.remove(index);
                if (shownFor != places) shownFor.remove(index);
                return old;
            }
            if (shownFor != places) {
                int at = places.get(index), on = shownFor.get(index);
                if (at != on) { // the recipe whose place it was stays hidden
                    Object hidden = all.get(on);
                    var id = VanillaRecipes1710.idOf(hidden);
                    if (id != null) writtenIds.remove(id);
                    else written.remove(hidden);
                }
                all.remove(at);
                own.remove(old);
                filled = false;
                fresh();
                return old;
            }
            all.remove((int) places.get(index));
            rawRemove(index);
            places.remove(index);
            for (int i = index; i < places.size(); i++) places.set(i, places.get(i) - 1);
            own.remove(old);
            written();
            return old;
        }

        @Override
        public Object set(int index, Object o) {
            index = fresh(index);
            Object old = rawGet(index);
            if (old == o) return old; // also an empty place put back (replaceAll)
            if (old instanceof NoRecipe n && n.hidden != null) {
                // the mod writes over nothing its game had: the recipe that is not shown stays where it is
                if (o instanceof NoRecipe) return old;
                if (shownFor == places) shownFor = new ArrayList<>(places);
                all.add(o);
                takeOut(n.hidden);
                writeOnPlaceOf(n.hidden, o);
                own.add(o);
                shown.put(o, o);
                places.set(index, all.size() - 1);
                rawSet(index, o);
                written();
                return old;
            }
            if (o instanceof NoRecipe n && n.hidden != null) return old; // one that is not shown has a place already
            int at = places.get(index);
            all.set(at, o);
            if (all.get(at) != o) return old; // the game's own stay
            if (shownFor.get(index) != at) writeOnPlaceOf(all.get(shownFor.get(index)), o);
            own.add(o);
            shown.put(o, o);
            rawSet(index, o);
            written();
            return old;
        }

        @Override
        public void sort(java.util.Comparator c) {
            fresh();
            java.util.Map<Object, Object> now = shown;
            written.clear(); // each takes the place its order gives it
            writtenIds.clear();
            all.sort(c == null ? null : (a, b) -> c.compare(now.getOrDefault(a, a), now.getOrDefault(b, b)));
            fresh();
        }
    }

    /** Holds the place of a vanilla recipe that is gone (see {@link WithVanilla}). Vanilla's own special recipes answered no output either. */
    private static final class NoRecipe implements IRecipe {
        private final boolean result;
        /** The recipe a release without it does not see here, null where there is none. */
        final Object hidden;

        NoRecipe() {
            this(false, null);
        }

        /** @param result whether it says it makes a stack of nothing, for mods whose game had no recipe without a result */
        NoRecipe(boolean result, Object hidden) {
            this.result = result;
            this.hidden = hidden;
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return false;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return null;
        }

        @Override
        public int getRecipeSize() {
            return 0;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return result ? new ItemStack((Item) null) : null;
        }
    }

    /** A copy of the list (the recipe bridge compares it with what it translated); throws if it is being edited. */
    @SuppressWarnings("unchecked")
    public List<Object> mcc$snapshot() {
        ArrayList<Object> copy = new ArrayList<Object>(own());
        if (!swappedViews.isEmpty()) copy.removeIf(this::isSwappedView);
        return copy;
    }

    /** Recipes added straight to a list a mod swapped in are translated once loading is over. */
    public synchronized void mcc$syncSwappedList() {
        List<Object> own = own();
        if (own == registered) return;
        for (Object o : new ArrayList<>(own)) if (o instanceof IRecipe r && !isSwappedView(o)) bridge(r);
    }

    /** Lists a recipe the bridge already translated (GameRegistry paths), without translating it again. */
    public void mcc$track(IRecipe recipe) {
        // A mod may have swapped the list for its own (DragonAPI's EventRecipeList): then the recipe is only listed.
        synchronized (bridged) {
            bridged.add(recipe);
        }
        List<Object> own = own();
        if (own == registered) registered.addUntracked(recipe);
        else own.add(recipe);
    }

    /** Forwards additions to the recipe bridge (mods often append to the list directly). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class RecipeList extends ArrayList {
        void addUntracked(Object o) {
            super.add(o);
        }

        /** Recipes written in the place of others, which ArrayList does not count. */
        private int writes;

        /** ArrayList's structural modification count and the writes (a view built from this list is stale once it moved). */
        int mcc$mods() {
            return modCount + writes;
        }

        /** What a mod writes in the place of another recipe is crafted like what it adds. */
        @Override
        public Object set(int index, Object o) {
            if (o instanceof IRecipe r) CraftingManager.instance.bridge(r);
            if (get(index) != o) writes++;
            return super.set(index, o);
        }

        @Override
        public boolean add(Object o) {
            if (o instanceof IRecipe r) CraftingManager.instance.bridge(r);
            return super.add(o);
        }

        @Override
        public void add(int index, Object o) {
            if (o instanceof IRecipe r) CraftingManager.instance.bridge(r);
            super.add(index, o);
        }

        @Override
        public boolean addAll(Collection c) {
            for (Object o : c) if (o instanceof IRecipe r) CraftingManager.instance.bridge(r);
            return super.addAll(c);
        }
    }
}
