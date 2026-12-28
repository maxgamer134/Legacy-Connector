package org.kylebeep.legacyconnector.v1_18_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySearchRegistry;
import org.junit.jupiter.api.Test;

/** 1.16-1.18.2 mutable search trees ({@link ReloadableIdSearchTree1182}, {@link SearchTrees1182}) on the 1.21.1 search tree interface. */
class SearchTrees1182Test {
    @Test
    void addedValuesAreFoundAfterARefresh() {
        ReloadableIdSearchTree1182<String> tree = new ReloadableIdSearchTree1182<>(s -> Stream.of(Identifier.parse(s)));
        SearchTrees1182.add(tree, "mod:copper_gear");
        SearchTrees1182.add(tree, "other:tin_plate");
        assertEquals(List.of(), tree.search("gear"), "nothing before the refresh, as 1.18.2");
        LegacySearchRegistry.refresh(tree);
        assertEquals(List.of("mod:copper_gear"), tree.search("gear"));
        assertEquals(List.of("other:tin_plate"), tree.search("other:tin"));
    }

    /** The tree of names (1.13 to 1.18.2): text alone, or a namespace with what the path or the text has. */
    @Test
    void aTreeWithTextsFindsValuesByThem() {
        ReloadableSearchTree1182<String> tree = new ReloadableSearchTree1182<>(s -> Stream.of("Shiny " + s.substring(s.indexOf(':') + 1), "a Line"),
                s -> Stream.of(Identifier.parse(s)));
        tree.add("mod:gear");
        tree.add("mod:plate");
        tree.add("other:gear");
        tree.refresh();
        assertEquals(List.of("mod:gear", "other:gear"), tree.search("shiny gear"));
        assertEquals(List.of("mod:gear", "mod:plate"), tree.search("mod:line"));
        assertEquals(List.of("mod:plate"), tree.search("mod:plate"));
        SearchTrees1182.clear(tree);
        tree.refresh();
        assertEquals(List.of(), tree.search("mod:plate"));
    }

    /** 1.16's fields, as a mod's subclass reads them: the add order is the result order, and {@code ns:path} intersects the two arrays. */
    @Test
    void aSubclassSeesTheSuffixArraysAndTheAddOrder() {
        class Sub extends ReloadableIdSearchTree1182<String> {
            Sub() {
                super(s -> Stream.of(Identifier.parse(s)));
            }

            int order(String s) {
                return this.orderT.getInt(s);
            }

            List<String> paths(String q) {
                return this.pathTree.search(q);
            }
        }
        Sub tree = new Sub();
        tree.add("b:gear_two");
        tree.add("a:gear_one");
        tree.add("b:plate");
        tree.refresh();
        assertEquals(0, tree.order("b:gear_two"));
        assertEquals(1, tree.order("a:gear_one"));
        assertEquals(List.of("b:gear_two", "a:gear_one"), tree.search("gear"));
        assertEquals(List.of("b:gear_two", "a:gear_one"), tree.paths("gear"));
        assertEquals(List.of("b:gear_two"), tree.search("b:gear"));
        tree.refresh();
        assertEquals(List.of("b:gear_two", "a:gear_one"), tree.search("gear"), "a second refresh indexes nothing twice");
    }

    /** A mod's own tree (a 1.18.2 MutableSearchTree implementation) keeps its add and refresh. */
    public static final class ModTree implements SearchTree<String> {
        final List<String> added = new ArrayList<>();
        int refreshed;

        public void add(Object value) {
            added.add((String) value);
        }

        public void refresh() {
            refreshed++;
        }

        @Override
        public List<String> search(String query) {
            return added;
        }
    }

    @Test
    void aModsTreeKeepsItsOwnAddAndRefresh() {
        ModTree tree = new ModTree();
        SearchTrees1182.add(tree, "x");
        LegacySearchRegistry.refresh(tree);
        assertEquals(List.of("x"), tree.added);
        assertEquals(1, tree.refreshed);
        // a tree of the game takes nothing and has nothing to refresh
        SearchTree<String> game = SearchTree.empty();
        SearchTrees1182.add(game, "y");
        LegacySearchRegistry.refresh(game);
        assertEquals(List.of(), game.search("y"));
    }
}
