package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Read-only entries kept at the front of a list the layer does not own (a list a mod swapped in for one of the game's, and casts to its own
 * class, so it cannot be wrapped). They are inserted with {@code addAll(0, ...)}: a list that turns {@code add} into events (a "recipe added"
 * event) does not see them as additions. When the entries change they are taken out and the new ones put in. While they stay the same,
 * {@link #sync} costs one identity check; {@link #contains} is an identity-set lookup.
 */
public final class SwappedListViews {
    private List<?> current = List.of();
    private Set<Object> members = Collections.emptySet();

    /** Puts {@code views} at the front of {@code list}, replacing the ones put there before. A list that refuses the edit keeps what it holds. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void sync(List list, List<?> views) {
        if (views == current) return;
        try {
            if (!members.isEmpty()) {
                Set<Object> old = members;
                list.removeIf(old::contains);
            }
            Set<Object> set = Collections.newSetFromMap(new IdentityHashMap<>());
            set.addAll(views);
            list.addAll(0, views);
            members = set;
        } catch (RuntimeException e) {
            members = Collections.emptySet();
        }
        current = views;
    }

    /**
     * Takes over a list a mod filled itself: the {@code views} in it are what {@link #sync} would have put in for {@code source}. Answers whether it holds
     * any.
     */
    public boolean adopt(List<?> list, List<?> views, List<?> source) {
        Set<Object> known = Collections.newSetFromMap(new IdentityHashMap<>());
        known.addAll(views);
        Set<Object> held = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object o : list) if (known.contains(o)) held.add(o);
        if (held.isEmpty()) return false;
        members = held;
        current = source;
        return true;
    }

    /** True for one of the entries {@link #sync} put in (by identity). */
    public boolean contains(Object o) {
        return !members.isEmpty() && members.contains(o);
    }

    public boolean isEmpty() {
        return members.isEmpty();
    }
}
