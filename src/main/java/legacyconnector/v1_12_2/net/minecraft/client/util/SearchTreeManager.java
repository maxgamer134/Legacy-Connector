package legacyconnector.v1_12_2.net.minecraft.client.util;

import java.util.HashMap;
import java.util.Map;

/** 1.12's holder of the creative-tab and recipe-book search trees; {@code Minecraft.populateSearchTreeManager} fills it. */
public class SearchTreeManager implements legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener {
    public static final Key<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> ITEMS = new Key<>();
    public static final Key<legacyconnector.v1_12_2.net.minecraft.client.gui.recipebook.RecipeList> RECIPES = new Key<>();

    private final Map<Key<?>, SearchTree<?>> trees = new HashMap<>();

    /** Names change with the language and the resource packs. */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager) {
        for (SearchTree<?> tree : trees.values()) tree.recalculate();
    }

    /** The tree registered for the key, or null. */
    @SuppressWarnings("unchecked")
    public <T> ISearchTree<T> get(Key<T> key) {
        return (ISearchTree<T>) trees.get(key);
    }

    public <T> void register(Key<T> key, SearchTree<T> tree) {
        trees.put(key, tree);
    }

    public static class Key<T> {
    }
}
