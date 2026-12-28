package org.kylebeep.legacyconnector.v1_18_2.client;

import com.google.common.collect.Lists;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.searchtree.IntersectionIterator;
import net.minecraft.client.searchtree.MergingUniqueIterator;
import net.minecraft.client.searchtree.SuffixArray;
import net.minecraft.resources.Identifier;

/**
 * {@code ReloadableSearchTree} of Minecraft 1.13 to 1.18.2: the {@link ReloadableIdSearchTree1182} that also finds values by their text (the lines of an
 * item's tooltip). {@code Minecraft.getSearchTree} gave one out for the creative names and one for the recipe book, and mods cast to it.
 */
public class ReloadableSearchTree1182<T> extends ReloadableIdSearchTree1182<T> {
    public SuffixArray<T> tree = new SuffixArray<>();
    public final Function<T, Stream<String>> filler;

    public ReloadableSearchTree1182(Function<T, Stream<String>> filler, Function<T, Stream<Identifier>> idGetter) {
        super(idGetter);
        this.filler = filler;
    }

    @Override
    public synchronized void refresh() {
        this.tree = new SuffixArray<>();
        super.refresh();
        this.tree.generate();
    }

    @Override
    protected void index(T value) {
        super.index(value);
        this.filler.apply(value).forEach(line -> this.tree.add(value, line.toLowerCase(Locale.ROOT)));
    }

    /** Without a colon the text; {@code ns:rest} what lies in the namespace and has the rest in its path or its text. */
    @Override
    public List<T> search(String query) {
        int colon = query.indexOf(':');
        if (colon < 0) return this.tree.search(query);
        String rest = query.substring(colon + 1).trim();
        List<T> inNamespace = this.namespaceTree.search(query.substring(0, colon).trim());
        return Lists.newArrayList(new IntersectionIterator<>(inNamespace.iterator(),
                new MergingUniqueIterator<>(this.pathTree.search(rest).iterator(), this.tree.search(rest).iterator(), this::comparePosition), this::comparePosition));
    }
}
