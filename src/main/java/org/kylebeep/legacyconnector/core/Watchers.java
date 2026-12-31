package org.kylebeep.legacyconnector.core;

import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The old tracker entry's set of players that see an entity, over the modern tracker's set of their connections: read at each call, and taking a player
 * out or putting one in changes that set only, as writing the field did (no packet goes out).
 */
public final class Watchers {
    private Watchers() {}

    /**
     * @param watching the modern set of the moment (empty when the entity is not tracked)
     * @param view the legacy player of a connection, or null
     * @param connection the connection of a legacy player, or null for anything else
     */
    public static <C, E> Set<E> of(Supplier<Set<C>> watching, Function<? super C, ? extends E> view, Function<Object, ? extends C> connection) {
        return new AbstractSet<>() {
            @Override
            public int size() {
                return watching.get().size();
            }

            @Override
            public boolean contains(Object o) {
                C c = connection.apply(o);
                return c != null && watching.get().contains(c);
            }

            @Override
            public boolean add(E e) {
                C c = connection.apply(e);
                return c != null && watching.get().add(c);
            }

            @Override
            public boolean remove(Object o) {
                C c = connection.apply(o);
                return c != null && watching.get().remove(c);
            }

            /** Over the players of the moment the walk began. */
            @Override
            public Iterator<E> iterator() {
                var all = new ArrayList<>(watching.get());
                var views = new ArrayList<E>(all.size());
                var from = new ArrayList<C>(all.size());
                for (C c : all) {
                    E e = view.apply(c);
                    if (e == null) continue;
                    views.add(e);
                    from.add(c);
                }
                return new Iterator<>() {
                    private int next;
                    private boolean removable;

                    @Override
                    public boolean hasNext() {
                        return next < views.size();
                    }

                    @Override
                    public E next() {
                        if (!hasNext()) throw new NoSuchElementException();
                        removable = true;
                        return views.get(next++);
                    }

                    @Override
                    public void remove() {
                        if (!removable) throw new IllegalStateException();
                        removable = false;
                        watching.get().remove(from.get(next - 1));
                    }
                };
            }
        };
    }
}
