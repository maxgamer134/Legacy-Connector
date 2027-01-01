package legacyconnector.v1_12_2.net.minecraft.client.util;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * 1.12's search tree: things found by their names, and by their ids too once the search text has a colon. What was {@link #add added} is found after
 * {@link #recalculate}. The modern game keeps its own trees for the creative search and the recipe book, those of {@link SearchTreeManager} are
 * made for mods that search with them.
 */
public class SearchTree<T> implements ISearchTree<T> {
    protected SuffixArray<T> byName = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.words();
    protected SuffixArray<T> byId = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.words();
    private final Function<T, Iterable<String>> nameFunc;
    private final Function<T, Iterable<ResourceLocation>> idFunc;
    private final List<T> contents = new ArrayList<>();
    private Object2IntMap<T> numericContents = new Object2IntOpenHashMap<>();

    public SearchTree(Function<T, Iterable<String>> names, Function<T, Iterable<ResourceLocation>> ids) {
        nameFunc = names;
        idFunc = ids;
    }

    /** A tree that finds nothing (not a 1.12 constructor). */
    public SearchTree() {
        this(t -> List.of(), t -> List.of());
    }

    public void recalculate() {
        byName = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.words();
        byId = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.words();
        for (T element : contents) index(element);
        byName.generate();
        byId.generate();
    }

    public void add(T element) {
        numericContents.put(element, contents.size());
        contents.add(element);
        index(element);
    }

    private void index(T element) {
        for (ResourceLocation id : idFunc.apply(element)) byId.add(element, id.toString().toLowerCase(Locale.ROOT));
        for (String name : nameFunc.apply(element)) byName.add(element, name.toLowerCase(Locale.ROOT));
    }

    @Override
    public List<T> search(String searchText) {
        List<T> named = byName.search(searchText);
        if (searchText.indexOf(':') < 0) return named;
        List<T> identified = byId.search(searchText);
        return identified.isEmpty() ? named : merge(named, identified);
    }

    /** Both lists in the order things were added, one that is in both once. */
    private List<T> merge(List<T> left, List<T> right) {
        List<T> out = new ArrayList<>();
        int l = 0, r = 0;
        while (l < left.size() || r < right.size()) {
            int c = l == left.size() ? 1 : r == right.size() ? -1 : left.get(l) == right.get(r) ? 0
                    : Integer.compare(numericContents.getInt(left.get(l)), numericContents.getInt(right.get(r)));
            out.add(c <= 0 ? left.get(l) : right.get(r));
            if (c <= 0) l++;
            if (c >= 0) r++;
        }
        return out;
    }
}
