package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;

/**
 * Forge 36's {@code ReverseTagWrapper}: the names of the tags an object is in, read from a tag collection the caller supplies and kept until that
 * collection changes (tags reload).
 */
public class ReverseTagWrapper1165<T> {
    private final T target;
    private final Supplier<? extends TagCollection1171<T>> collection;
    private Object seen;
    private Set<Identifier> names = Collections.emptySet();

    public ReverseTagWrapper1165(T target, Supplier<? extends TagCollection1171<T>> collection) {
        this.target = target;
        this.collection = collection;
    }

    /** The older form, with a generation counter: the collection's identity serves the same purpose. */
    public ReverseTagWrapper1165(T target, Supplier<Integer> generation, Supplier<? extends TagCollection1171<T>> collection) {
        this(target, collection);
    }

    /** Forge 31's form of it. */
    public ReverseTagWrapper1165(T target, java.util.function.IntSupplier generation, Supplier<? extends TagCollection1171<T>> collection) {
        this(target, collection);
    }

    public synchronized Set<Identifier> getTagNames() {
        TagCollection1171<T> current = collection.get();
        if (current == null) return Collections.emptySet();
        if (current != seen) {
            names = Collections.unmodifiableSet(new LinkedHashSet<>(current.getMatchingTags(target)));
            seen = current;
        }
        return names;
    }
}
