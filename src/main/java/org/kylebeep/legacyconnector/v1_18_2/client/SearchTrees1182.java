package org.kylebeep.legacyconnector.v1_18_2.client;

import java.lang.reflect.Method;
import net.minecraft.client.searchtree.SearchTree;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * {@code MutableSearchTree} of Minecraft 1.16 to 1.18.2 (mc-classes.tsv renames it {@code SearchTree}, the interface 1.19 kept): {@code add} is gone from
 * the interface ({@code forward/1.18.2/mc-calls.tsv}). Its {@code refresh} goes to {@code LegacySearchRegistry.refresh}, which refreshes the trees that
 * still have one.
 */
public final class SearchTrees1182 {
    private SearchTrees1182() {}

    /** {@code tree.clear()}: as {@link #add}. */
    public static void clear(SearchTree<?> tree) {
        if (tree instanceof ReloadableIdSearchTree1182<?> own) {
            own.clear();
            return;
        }
        if (tree == null) return;
        Method clear;
        try {
            clear = Declared.publicMethod(tree.getClass(), "clear");
        } catch (NoSuchMethodException e) {
            return; // a tree of the game
        }
        clear.trySetAccessible();
        try {
            clear.invoke(tree);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("search tree clear failed: " + tree.getClass().getName(), e);
        }
    }

    /**
     * {@code tree.add(value)}: a tree that still takes values (the layer's {@link ReloadableIdSearchTree1182}, a mod's own tree) gets it; the game's trees
     * are built from their sources since 1.19 and take none, as their contents come from the creative tabs and recipe book.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void add(SearchTree tree, Object value) {
        if (tree instanceof ReloadableIdSearchTree1182 own) {
            own.add(value);
            return;
        }
        if (tree == null) return;
        Method add;
        try {
            add = Declared.publicMethod(tree.getClass(), "add", Object.class);
        } catch (NoSuchMethodException e) {
            return; // a tree of the game
        }
        add.trySetAccessible(); // a mod's tree class need not be public
        try {
            add.invoke(tree, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("search tree add failed: " + tree.getClass().getName(), e);
        }
    }
}
