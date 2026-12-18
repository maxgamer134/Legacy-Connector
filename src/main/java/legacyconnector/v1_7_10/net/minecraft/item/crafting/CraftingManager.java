package legacyconnector.v1_7_10.net.minecraft.item.crafting;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.RecipeBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.VanillaRecipes1710;

/**
 * The legacy crafting registry. Its list holds the recipes legacy mods registered (vanilla recipes live in the modern
 * recipe manager); anything added to it - including {@code getRecipeList().add(...)} - becomes a modern recipe.
 */
public class CraftingManager {
    private static final CraftingManager instance = new CraftingManager();
    @SuppressWarnings("rawtypes")
    private List recipes = new RecipeList();
    /** Recipes already handed to the bridge (a list a mod swapped in cannot do that itself). */
    private final java.util.Set<Object> bridged = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private boolean listSwapChecked;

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
        java.util.Map<?, ?> hooked = org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodSitesServer.shapedKeys(i, params);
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
        for (Object o : recipes) {
            if (isSwappedView(o)) continue; // vanilla's recipes are looked up in the modern manager below
            IRecipe r = (IRecipe) o;
            RecipeBridge.Replacement replaced = RecipeBridge.replacementOf(r);
            if (replaced != null) {
                ItemStack out = mcc$craftReplacement(replaced, inv, world);
                if (out != null) return out;
            } else if (r.matches(inv, world)) {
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
        recipes.add(recipe);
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
        if (!listSwapChecked) {
            listSwapChecked = true;
            for (ClassLoader loader : new ClassLoader[] {Thread.currentThread().getContextClassLoader(), CraftingManager.class.getClassLoader()}) {
                if (loader == null) continue;
                try {
                    Class<?> cls = Class.forName("Reika.DragonAPI.Instantiable.Data.Collections.EventRecipeList", true, loader);
                    List swapped = (List) cls.getDeclaredConstructor().newInstance();
                    swapped.addAll(recipes);
                    recipes = swapped;
                    break;
                } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                    // not installed
                }
            }
        }
        if (recipes instanceof RecipeList list) {
            List<IRecipe> vanilla = VanillaRecipes1710.views();
            if (!vanilla.isEmpty()) {
                // one list object, refreshed when either side changed: mods keep the list they got and compare it by identity
                if (withVanilla == null) withVanilla = new WithVanilla(list);
                withVanilla.sync(vanilla);
                return withVanilla;
            }
        } else {
            syncSwappedViews();
        }
        return recipes;
    }

    private WithVanilla withVanilla;

    /**
     * A list a mod swapped in (see {@link #getRecipeList}: the mod casts the answer to its own class, so it is handed out as it is) holds the vanilla
     * views as well, first, as 1.7.10's list did: mods that look a grid up by walking the list (crafting tables that list every result a grid
     * can make) otherwise found no vanilla recipe at all. They are replaced when the views change (a world loads) and left out of matching,
     * bridging and the bridge's snapshot, as the views of the unswapped list are.
     */
    private final org.kylepitcock.legacyconnector.v1_7_10.bridge.SwappedListViews swappedViews = new org.kylepitcock.legacyconnector.v1_7_10.bridge.SwappedListViews();

    private void syncSwappedViews() {
        swappedViews.sync(recipes, VanillaRecipes1710.views());
    }

    /** True for a vanilla view put into a swapped list: not a mod's recipe. */
    private boolean isSwappedView(Object o) {
        return swappedViews.contains(o);
    }

    /**
     * The list as 1.7.10 showed it once a server runs: vanilla's recipes first (read-only views, see {@link VanillaRecipes1710}), then what
     * legacy mods registered. Additions go to the mods' list (and so to the recipe bridge); a vanilla entry cannot be removed or replaced.
     * It is an {@code ArrayList}, as 1.7.10's was: mods cast it (Enchiridion's recipe pages: {@code (ArrayList) getRecipeList()}; a
     * ClassCastException there closed the book as it opened). Its elements are a copy of both sides, refreshed by {@link #sync} whenever
     * {@code getRecipeList()} is called and either side changed; every change made through it is applied to the mods' list as well.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class WithVanilla extends ArrayList<Object> {
        private final RecipeList backing;
        private List<IRecipe> vanilla = List.of();
        private int backingMods = -1;
        private int vanillaSize;

        WithVanilla(RecipeList backing) {
            this.backing = backing;
        }

        void sync(List<IRecipe> current) {
            if (current == vanilla && backingMods == backing.mcc$mods() && size() == current.size() + backing.size()) return;
            vanilla = current;
            vanillaSize = current.size();
            super.clear();
            super.addAll(current);
            super.addAll(backing);
            backingMods = backing.mcc$mods();
        }

        private void synced() {
            backingMods = backing.mcc$mods();
        }

        private boolean isVanilla(int index) {
            return index >= 0 && index < vanillaSize;
        }

        @Override
        public boolean add(Object o) {
            backing.add(o);
            super.add(o);
            synced();
            return true;
        }

        @Override
        public void add(int index, Object o) {
            int at = Math.max(vanillaSize, index);
            backing.add(at - vanillaSize, o);
            super.add(Math.min(at, size()), o);
            synced();
        }

        @Override
        public boolean addAll(Collection c) {
            for (Object o : c) add(o);
            return !c.isEmpty();
        }

        @Override
        public boolean addAll(int index, Collection c) {
            int at = Math.max(vanillaSize, index);
            for (Object o : c) add(at++, o);
            return !c.isEmpty();
        }

        @Override
        public Object remove(int index) {
            if (isVanilla(index)) return get(index);
            Object o = super.remove(index);
            backing.remove(index - vanillaSize);
            synced();
            return o;
        }

        @Override
        public boolean remove(Object o) {
            int i = indexOf(o);
            while (isVanilla(i)) {
                int next = subList(i + 1, size()).indexOf(o);
                i = next < 0 ? -1 : i + 1 + next;
            }
            if (i < 0) return false;
            remove(i);
            return true;
        }

        @Override
        public Object set(int index, Object o) {
            if (isVanilla(index)) return get(index);
            backing.set(index - vanillaSize, o);
            Object old = super.set(index, o);
            synced();
            return old;
        }

        @Override
        public boolean removeIf(java.util.function.Predicate filter) {
            boolean changed = false;
            for (int i = size() - 1; i >= vanillaSize; i--) {
                if (filter.test(get(i))) {
                    remove(i);
                    changed = true;
                }
            }
            return changed;
        }

        @Override
        public boolean removeAll(Collection c) {
            return removeIf(c::contains);
        }

        @Override
        public boolean retainAll(Collection c) {
            return removeIf(o -> !c.contains(o));
        }

        @Override
        public void clear() {
            for (int i = size() - 1; i >= vanillaSize; i--) remove(i);
        }

        @Override
        protected void removeRange(int from, int to) {
            for (int i = to - 1; i >= Math.max(from, vanillaSize); i--) remove(i);
        }

        @Override
        public void replaceAll(java.util.function.UnaryOperator op) {
            for (int i = vanillaSize; i < size(); i++) set(i, op.apply(get(i)));
        }

        /** remove() of a vanilla entry keeps it; the cursor then moves on instead of returning the same entry again. */
        @Override
        public java.util.Iterator<Object> iterator() {
            return new java.util.Iterator<>() {
                private int cursor;
                private int last = -1;
                private int expected = modCount;

                @Override
                public boolean hasNext() {
                    return cursor < size();
                }

                @Override
                public Object next() {
                    if (modCount != expected) throw new java.util.ConcurrentModificationException();
                    if (cursor >= size()) throw new java.util.NoSuchElementException();
                    last = cursor;
                    return get(cursor++);
                }

                @Override
                public void remove() {
                    if (last < 0) throw new IllegalStateException();
                    if (modCount != expected) throw new java.util.ConcurrentModificationException();
                    int before = size();
                    WithVanilla.this.remove(last);
                    if (size() < before) cursor = last;
                    last = -1;
                    expected = modCount;
                }
            };
        }

        @Override
        public void sort(java.util.Comparator c) {
            // the order of 1.7.10's list was the order of registration; sorting it only reorders the copy
            super.sort(c);
        }
    }

    /** A copy of the list (the recipe bridge compares it with what it translated); throws if it is being edited. */
    @SuppressWarnings("unchecked")
    public List<Object> mcc$snapshot() {
        ArrayList<Object> copy = new ArrayList<Object>(recipes);
        if (!swappedViews.isEmpty()) copy.removeIf(this::isSwappedView);
        return copy;
    }

    /** Recipes added straight to a list a mod swapped in are translated once loading is over. */
    public synchronized void mcc$syncSwappedList() {
        if (recipes instanceof RecipeList) return;
        for (Object o : new ArrayList<>(recipes)) if (o instanceof IRecipe r && !isSwappedView(o)) bridge(r);
    }

    /** Lists a recipe the bridge already translated (GameRegistry paths), without translating it again. */
    public void mcc$track(IRecipe recipe) {
        // A mod may have swapped the list for its own (DragonAPI's EventRecipeList): then the recipe is only listed.
        synchronized (bridged) {
            bridged.add(recipe);
        }
        if (recipes instanceof RecipeList list) list.addUntracked(recipe);
        else recipes.add(recipe);
    }

    /** Forwards additions to the recipe bridge (mods often append to the list directly). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class RecipeList extends ArrayList {
        void addUntracked(Object o) {
            super.add(o);
        }

        /** ArrayList's structural modification count (a view built from this list is stale once it moved). */
        int mcc$mods() {
            return modCount;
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
