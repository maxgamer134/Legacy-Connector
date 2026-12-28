package org.kylebeep.legacyconnector.v1_18_2.client;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.searchtree.IntersectionIterator;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.client.searchtree.SuffixArray;
import net.minecraft.resources.Identifier;

/**
 * {@code ReloadableIdSearchTree} of Minecraft 1.16 to 1.18.2 (mc-classes.tsv renames it to this class for those jars; 1.19 made search trees immutable):
 * a search tree that values are added to and that answers searches by id ({@code namespace:path} parts) after a refresh. Kept as 1.16 built it, on
 * 1.21.1's {@link SuffixArray} and {@link IntersectionIterator}: the protected {@code namespaceTree}, {@code pathTree} and {@code orderT} that a mod's
 * subclass reads or fills (Pixelmon's) are the state the search uses, and a search finds what the last refresh saw. Its members are public: mods' access
 * transformers widened the whole class ({@code public net.minecraft.client.util.SearchTreeReloadable *}, Pixelmon 9 reads {@code orderT} from outside).
 */
public class ReloadableIdSearchTree1182<T> implements SearchTree<T> {
    public SuffixArray<T> namespaceTree = new SuffixArray<>();
    public SuffixArray<T> pathTree = new SuffixArray<>();
    public final Function<T, Stream<Identifier>> idGetter;
    public final List<T> contents = new ArrayList<>();
    public final Object2IntMap<T> orderT = new Object2IntOpenHashMap<>();

    public ReloadableIdSearchTree1182(Function<T, Stream<Identifier>> idGetter) {
        this.idGetter = idGetter;
    }

    /** {@code refresh()}: both suffix arrays are built anew from the values added so far, so the search answers those. */
    public synchronized void refresh() {
        this.namespaceTree = new SuffixArray<>();
        this.pathTree = new SuffixArray<>();
        for (T value : this.contents) this.index(value);
        this.namespaceTree.generate();
        this.pathTree.generate();
    }

    /** {@code add(value)}: the value is found once the tree is refreshed; the add order is the order of the results. */
    public synchronized void add(T value) {
        this.orderT.put(value, this.orderT.size());
        this.contents.add(value);
        this.index(value);
    }

    /** {@code clear()}: what was added and its order are forgotten; a refresh is due before the next search, as it was. */
    public synchronized void clear() {
        this.contents.clear();
        this.orderT.clear();
    }

    protected void index(T value) {
        this.idGetter.apply(value).forEach(id -> {
            this.namespaceTree.add(value, id.getNamespace().toLowerCase(Locale.ROOT));
            this.pathTree.add(value, id.getPath().toLowerCase(Locale.ROOT));
        });
    }

    public int comparePosition(T a, T b) {
        return Integer.compare(this.orderT.getInt(a), this.orderT.getInt(b));
    }

    /** As 1.16: a query without a colon searches the paths; {@code ns:path} the values found under both, in the order they were added. */
    @Override
    public List<T> search(String query) {
        int colon = query.indexOf(':');
        if (colon == -1) return this.pathTree.search(query);
        List<T> inNamespace = this.namespaceTree.search(query.substring(0, colon).trim());
        List<T> inPath = this.pathTree.search(query.substring(colon + 1).trim());
        return ImmutableList.copyOf(new IntersectionIterator<>(inNamespace.iterator(), inPath.iterator(), this::comparePosition));
    }
}
