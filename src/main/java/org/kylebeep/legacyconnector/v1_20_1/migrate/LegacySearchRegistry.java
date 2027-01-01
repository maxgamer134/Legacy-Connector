package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Stand-in for 1.20.1's client {@code SearchRegistry} (removed in 1.21: the creative and recipe-book search trees moved to the connection's
 * {@link SessionSearchTrees}). The loader renames {@code SearchRegistry}, its {@code Key} and {@code TreeBuilderSupplier} to these classes
 * ({@code mc-classes.tsv}; {@code RefreshableSearchTree} becomes {@link SearchTree}) and sends {@code Minecraft.getSearchTree/populateSearchTree} here
 * ({@code mc-calls.tsv}).
 * <ul>
 *   <li>{@link #CREATIVE_NAMES} / {@link #CREATIVE_TAGS} / {@link #RECIPE_COLLECTIONS}: the trees of the current connection (empty without one); populating
 *       the two creative keys rebuilds the connection's trees, the recipe tree is kept up to date by the game.</li>
 *   <li>Keys a mod makes itself: the mod's tree builder runs over the list last populated (empty before), as 1.20.1 did; the tree is rebuilt on
 *       every {@code populate}. One registry for the whole client ({@link #INSTANCE}).</li>
 * </ul>
 */
public class LegacySearchRegistry {
    public static final Key<ItemStack> CREATIVE_NAMES = new Key<>(SessionSearchTrees.CREATIVE_NAMES);
    public static final Key<ItemStack> CREATIVE_TAGS = new Key<>(SessionSearchTrees.CREATIVE_TAGS);
    public static final Key<net.minecraft.client.gui.screens.recipebook.RecipeCollection> RECIPE_COLLECTIONS = new Key<>(null);

    /** The registry of the client (1.20.1's {@code Minecraft.searchRegistry}). */
    public static final LegacySearchRegistry INSTANCE = new LegacySearchRegistry();

    private final Map<Key<?>, Entry<?>> trees = new ConcurrentHashMap<>();

    public LegacySearchRegistry() {}

    /** 1.20.1's {@code SearchRegistry.Key}: an identity token, optionally standing for one of the connection's vanilla trees. */
    public static class Key<T> {
        final SessionSearchTrees.Key vanilla;

        public Key() {
            this(null);
        }

        Key(SessionSearchTrees.Key vanilla) {
            this.vanilla = vanilla;
        }
    }

    /** 1.20.1's {@code SearchRegistry.TreeBuilderSupplier}: builds a tree over a list of values. */
    @FunctionalInterface
    public interface TreeBuilderSupplier<T> extends Function<List<T>, SearchTree<T>> {}

    private static final class Entry<T> {
        final TreeBuilderSupplier<T> builder;
        volatile SearchTree<T> tree;

        Entry(TreeBuilderSupplier<T> builder) {
            this.builder = builder;
            this.tree = builder.apply(List.of());
        }
    }

    public <T> void register(Key<T> key, TreeBuilderSupplier<T> builder) {
        if (key == null || builder == null || key == RECIPE_COLLECTIONS || key.vanilla != null) return; // the game builds its own trees
        trees.put(key, new Entry<>(builder));
    }

    /** The trees registered as such, up to 1.18.2; one takes the place of the game's own for its key. */
    private final Map<Key<?>, SearchTree<?>> given = new ConcurrentHashMap<>();

    /** 1.16 to 1.18.2's {@code register(key, tree)}: the mod fills and refreshes the tree itself; a resource reload refreshes it too. */
    public <T> void register(Key<T> key, SearchTree<T> tree) {
        given.put(key, tree);
    }

    @SuppressWarnings("unchecked")
    public <T> void populate(Key<T> key, List<T> values) {
        if (key == null) return;
        if (key.vanilla != null) {
            SessionSearchTrees session = session();
            if (session == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (key == CREATIVE_TAGS) session.updateCreativeTags((List<ItemStack>) values);
            else if (key == CREATIVE_NAMES && mc.level != null) session.updateCreativeTooltips(mc.level.registryAccess(), (List<ItemStack>) values);
            return;
        }
        Entry<T> e = (Entry<T>) trees.get(key);
        if (e != null) e.tree = e.builder.apply(values == null ? List.of() : List.copyOf(values));
    }

    @SuppressWarnings("unchecked")
    public <T> SearchTree<T> getTree(Key<T> key) {
        if (key == null) return SearchTree.empty();
        SearchTree<T> own = (SearchTree<T>) given.get(key);
        if (own != null) return own;
        if (key == RECIPE_COLLECTIONS) return (SearchTree<T>) recipes;
        if (key.vanilla != null) return (SearchTree<T>) creativeTree(key == CREATIVE_TAGS);
        Entry<T> e = (Entry<T>) trees.get(key);
        return e == null ? SearchTree.empty() : e.tree;
    }

    private final RecipeTree recipes = new RecipeTree();

    /**
     * The recipe book's tree as 1.13 to 1.18.2 gave it out: a mod that added recipes on the client cleared it, put the book's collections in again and
     * refreshed it. Keep those entries in the stand-in, separate from the modern book's own index. Until a legacy caller clears the tree, the
     * game's entries also participate in the search.
     */
    static final class RecipeTree extends org.kylebeep.legacyconnector.v1_18_2.client.ReloadableSearchTree1182<RecipeCollection> {
        private boolean cleared;

        RecipeTree() {
            super(collection -> results(collection).flatMap(LegacySearchRegistry::tooltipLines),
                    collection -> results(collection).flatMap(stack -> stack.getItemHolder().unwrapKey().map(key -> key.location()).stream()));
        }

        private static Stream<ItemStack> results(RecipeCollection collection) {
            return collection.getRecipes().stream().map(recipe -> recipe.value().getResultItem(collection.registryAccess()));
        }

        @Override
        public synchronized void clear() {
            super.clear();
            cleared = true;
        }

        @Override
        public synchronized void refresh() {
            super.refresh();
            Minecraft mc = Minecraft.getInstance();
            ClientPacketListener connection = mc == null ? null : mc.getConnection();
            if (connection != null && mc.player != null) connection.searchTrees().updateRecipes(mc.player.getRecipeBook(), connection.registryAccess());
        }

        @Override
        public synchronized List<RecipeCollection> search(String query) {
            var added = super.search(query);
            SessionSearchTrees session = session();
            if (cleared || session == null) return added;
            var own = session.recipes().search(query);
            if (added.isEmpty()) return own;
            var merged = new java.util.LinkedHashSet<>(own);
            merged.addAll(added);
            return List.copyOf(merged);
        }
    }

    /** The lines of the stack's tooltip without their colours, as the old creative and recipe trees used them. */
    private static Stream<String> tooltipLines(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return Stream.of(stack.getHoverName().getString());
        net.minecraft.world.item.Item.TooltipContext context = mc.level == null ? net.minecraft.world.item.Item.TooltipContext.EMPTY
                : net.minecraft.world.item.Item.TooltipContext.of(mc.level);
        return stack.getTooltipLines(context, null, net.minecraft.world.item.TooltipFlag.NORMAL).stream()
                .map(line -> net.minecraft.ChatFormatting.stripFormatting(line.getString()).trim()).filter(line -> !line.isEmpty());
    }

    private volatile CreativeTree names;
    private volatile CreativeTree tags;

    private synchronized CreativeTree creativeTree(boolean byTag) {
        if (byTag) return tags == null ? tags = new CreativeTree(true) : tags;
        return names == null ? names = new CreativeTree(false) : names;
    }

    /**
     * A creative search tree as 1.13 to 1.18.2 gave it out: the one of names a {@code ReloadableSearchTree}, the one of tags a {@code ReloadableIdSearchTree}
     * (mods cast it to that and add stacks to it; Pixelmon 9 adds its poke balls and cards; one class stands for both here). A search answers the
     * connection's own tree first, then the stacks mods added (found once refreshed, in the names by a line of their tooltip). The added
     * stacks reach the creative screen's own search through {@link #addSearchEntries}: search-only entries of the tab that lists their item, from the
     * next build of the tabs on (joining a world, a change of the operator permission or feature flags).
     */
    static final class CreativeTree extends org.kylebeep.legacyconnector.v1_18_2.client.ReloadableSearchTree1182<ItemStack> {
        private final boolean byTag;

        CreativeTree(boolean byTag) {
            super(stack -> byTag ? idWords(stack) : tooltipLines(stack), stack -> stack.getItemHolder().unwrapKey().map(k -> k.location()).stream());
            this.byTag = byTag;
        }

        /** The tree of tags searched the paths of ids for a query without a colon. */
        private static java.util.stream.Stream<String> idWords(ItemStack stack) {
            return stack.getItemHolder().unwrapKey().map(k -> k.location().getPath()).stream();
        }

        @Override
        public List<ItemStack> search(String query) {
            SessionSearchTrees session = session();
            List<ItemStack> own = session == null ? List.of() : (byTag ? session.creativeTagSearch() : session.creativeNameSearch()).search(query);
            List<ItemStack> added = super.search(query);
            if (added.isEmpty()) return own;
            List<ItemStack> all = new java.util.ArrayList<>(own);
            all.addAll(added);
            return all;
        }
    }

    /**
     * {@code BuildCreativeModeTabContentsEvent}: the stacks mods added to the creative stand-in trees become search-only entries of each tab that lists
     * their item (NeoForge's way to add to the creative search), so the creative screen finds them as 1.16 to 1.18's did. A stack whose item no tab
     * lists has no tab to go with and is searched only through the stand-in.
     */
    public static void addSearchEntries(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) {
        List<ItemStack> added = INSTANCE.addedStacks();
        if (added.isEmpty()) return;
        java.util.Set<net.minecraft.world.item.Item> listed = new java.util.HashSet<>();
        for (ItemStack stack : event.getParentEntries()) listed.add(stack.getItem());
        for (ItemStack stack : added) {
            if (stack.isEmpty() || !listed.contains(stack.getItem())) continue;
            ItemStack one = stack.copyWithCount(1);
            if (event.getSearchEntries().contains(one)) continue;
            event.accept(one, net.minecraft.world.item.CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY);
        }
    }

    /** The stacks mods added to the creative search trees (client scenarios compare them with the creative search). */
    public static List<ItemStack> creativeStacks() {
        return INSTANCE.addedStacks();
    }

    /** The stacks mods added to the two creative stand-in trees, in the order added. */
    List<ItemStack> addedStacks() {
        List<ItemStack> out = new java.util.ArrayList<>();
        for (SearchTree<?> any : new SearchTree<?>[] {names, tags, given.get(CREATIVE_NAMES), given.get(CREATIVE_TAGS)}) {
            if (!(any instanceof org.kylebeep.legacyconnector.v1_18_2.client.ReloadableIdSearchTree1182<?>)) continue;
            @SuppressWarnings("unchecked")
            var tree = (org.kylebeep.legacyconnector.v1_18_2.client.ReloadableIdSearchTree1182<ItemStack>) any;
            synchronized (tree) {
                out.addAll(tree.contents);
            }
        }
        return out;
    }

    /**
     * The resource reload of the registry (the language may have changed): registered trees are refreshed, as up to 1.18.2; those of 1.20.1's builders are
     * built again by the next populate.
     */
    public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {
        for (SearchTree<?> tree : given.values()) refresh(tree);
    }

    /** The client's registry reloads with its resources. */
    public static void registerListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) INSTANCE::onResourceManagerReload);
    }

    private static SessionSearchTrees session() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc == null ? null : mc.getConnection();
        return connection == null ? null : connection.searchTrees();
    }

    // ---- Minecraft's members (mc-calls.tsv) ---------------------------------------------------------------------------------

    /** 1.19.2's {@code minecraft.getSearchTreeManager()}: the registry of search trees (1.19.3 kept it private). */
    public static LegacySearchRegistry searchTreeManager(Minecraft minecraft) {
        return INSTANCE;
    }

    /** {@code minecraft.getSearchTree(key)}. */
    public static <T> SearchTree<T> getSearchTree(Minecraft minecraft, Key<T> key) {
        return INSTANCE.getTree(key);
    }

    /** {@code minecraft.populateSearchTree(key, values)}. */
    public static <T> void populateSearchTree(Minecraft minecraft, Key<T> key, List<T> values) {
        INSTANCE.populate(key, values);
    }

    /**
     * {@code tree.refresh()} of 1.20.1's {@code RefreshableSearchTree} (and 1.16-1.18.2's {@code MutableSearchTree}): 1.21.1's trees are built in one go,
     * nothing to refresh; a tree that still has a {@code refresh()} of its own (a mod's tree, the layer's 1.18.2 {@code ReloadableIdSearchTree}) runs it.
     */
    public static void refresh(SearchTree<?> tree) {
        if (tree == null) return;
        java.lang.reflect.Method refresh;
        try {
            refresh = Declared.publicMethod(tree.getClass(), "refresh");
        } catch (NoSuchMethodException e) {
            return;
        }
        refresh.trySetAccessible(); // a mod's tree class need not be public
        try {
            refresh.invoke(tree);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("search tree refresh failed: " + tree.getClass().getName(), e);
        }
    }
}
