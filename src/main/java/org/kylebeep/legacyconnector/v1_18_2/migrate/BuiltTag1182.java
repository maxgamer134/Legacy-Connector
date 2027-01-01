package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.AbstractCollection;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * A built tag that is both what 1.18.2 kept, a {@code Tag}, and what 1.21.1 keeps, a collection of its values. The game's tag loader makes its tags of this
 * kind while old mods are hosted ({@code TagLoaderLegacyBuilderMixin}), and a tag a mod makes itself is one: a hook of {@code TagLoader.build} reads the map it
 * knows, and what it changes there is what the game goes on with. Two tags with the same values are two tags, as in 1.18.2: mods keep tags as keys.
 */
public final class BuiltTag1182<T> extends AbstractCollection<T> implements Tag1171<T> {
    private final List<T> values;

    private BuiltTag1182(List<T> values) {
        this.values = values;
    }

    /** The tag of these values; the same object for a collection that is one already. */
    @SuppressWarnings("unchecked")
    public static <T> BuiltTag1182<T> of(Collection<? extends T> values) {
        return values instanceof BuiltTag1182<?> tag ? (BuiltTag1182<T>) tag : copyOf(values);
    }

    /** 1.18.2's {@code new Tag(values)}: always a tag of its own. */
    public static <T> BuiltTag1182<T> copyOf(Collection<? extends T> values) {
        return new BuiltTag1182<>(List.copyOf(values));
    }

    @Override
    public List<T> getValues() {
        return values;
    }

    @Override
    public boolean contains(Object value) {
        return value != null && values.contains(value);
    }

    @Override
    public Iterator<T> iterator() {
        return values.iterator();
    }

    @Override
    public int size() {
        return values.size();
    }

    @Override
    public Object[] toArray() {
        return values.toArray();
    }

    @Override
    public <A> A[] toArray(A[] a) {
        return values.toArray(a);
    }
}
