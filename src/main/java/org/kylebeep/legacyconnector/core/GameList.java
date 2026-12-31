package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Set;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * The one list object a legacy field of the game hands out ({@code World.playerEntities}, {@code loadedEntityList}, the server's players): an
 * {@link ArrayList}, which mods cast it to, that is nothing by itself. Every method asks the source for the game's list of the moment, so a mod that keeps
 * the reference sees it grow and shrink. The source answers a new list when something changed and leaves the old one alone: a walk goes over the list it
 * began on. What a mod writes stays in the list of the moment and lapses with the next one; the game is not told.
 */
public final class GameList<E> extends ArrayList<E> {
    private transient volatile Supplier<? extends List<E>> source;
    private final transient LongSupplier tick;
    /** What a mod took out by hand this tick (see {@link #takeRemoved}). */
    private transient Set<Object> taken;
    private transient long takenAt;

    public GameList(Supplier<? extends List<E>> source, LongSupplier tick) {
        this.source = source;
        this.tick = tick;
    }

    private List<E> now() {
        return source.get();
    }

    /**
     * The list of a tick built once more within it. The game took a removed entity out of its list on its own next tick only and put a new one at the end,
     * so a mod's loop by index that removes or spawns on its way met each entity once: what the last list held keeps its place, what is new follows.
     */
    public static <E> List<E> again(List<E> last, List<E> now) {
        Set<Object> known = Collections.newSetFromMap(new IdentityHashMap<>());
        known.addAll(last);
        List<E> out = new ArrayList<>(last);
        for (E e : now) if (known.add(e)) out.add(e);
        return out;
    }

    /** A copy of the list without this one entity (the list itself may be under a walk). */
    public static <E> List<E> without(List<E> list, Object gone) {
        List<E> out = new ArrayList<>(list);
        out.removeIf(e -> e == gone);
        return out;
    }

    /** Whether the mod took this out of the list in this tick; answers so once. */
    public synchronized boolean takeRemoved(Object o) {
        return taken != null && takenAt == tick.getAsLong() && taken.remove(o);
    }

    /** The world is gone: a kept reference holds nothing of it any more. */
    public void letGo() {
        source = ArrayList::new;
        forget();
    }

    private synchronized void forget() {
        taken = null;
    }

    private synchronized void putBack(Object o) {
        if (taken != null) taken.remove(o);
    }

    private synchronized void note(Object o) {
        long at = tick.getAsLong();
        if (taken == null || takenAt != at) {
            taken = Collections.newSetFromMap(new IdentityHashMap<>());
            takenAt = at;
        }
        taken.add(o);
    }

    /** A world holds each of these once: one that is there already (the game added it when the mod told the chunk) is not listed a second time. */
    @Override
    public boolean add(E e) {
        List<E> list = now();
        for (int i = 0; i < list.size(); i++) if (list.get(i) == e) return true;
        list.add(e);
        putBack(e);
        return true;
    }

    @Override public void add(int index, E e) { now().add(index, e); }
    @Override public boolean addAll(Collection<? extends E> c) {
        Object[] all = c.toArray();
        for (Object o : all) {
            @SuppressWarnings("unchecked") E e = (E) o;
            add(e);
        }
        return all.length > 0;
    }
    @Override public boolean addAll(int index, Collection<? extends E> c) { return now().addAll(index, c); }
    @Override public void addFirst(E e) { add(0, e); }
    @Override public void addLast(E e) { add(e); }
    @Override public E set(int index, E e) { return now().set(index, e); }

    @Override
    public boolean remove(Object o) {
        List<E> list = now();
        int i = list.indexOf(o);
        if (i < 0) return false;
        note(list.remove(i));
        return true;
    }

    @Override
    public E remove(int index) {
        E gone = now().remove(index);
        note(gone);
        return gone;
    }

    @Override public E removeFirst() { return remove(0); }
    @Override public E removeLast() { return remove(size() - 1); }
    @Override public boolean removeAll(Collection<?> c) { return now().removeAll(c); }
    @Override public boolean retainAll(Collection<?> c) { return now().retainAll(c); }
    @Override public boolean removeIf(Predicate<? super E> filter) { return now().removeIf(filter); }
    @Override public void replaceAll(UnaryOperator<E> op) { now().replaceAll(op); }
    @Override public void sort(Comparator<? super E> c) { now().sort(c); }
    @Override public void clear() { now().clear(); }

    @Override public int size() { return now().size(); }
    @Override public boolean isEmpty() { return now().isEmpty(); }
    @Override public E get(int index) { return now().get(index); }
    @Override public E getFirst() { return now().getFirst(); }
    @Override public E getLast() { return now().getLast(); }
    @Override public int indexOf(Object o) { return now().indexOf(o); }
    @Override public int lastIndexOf(Object o) { return now().lastIndexOf(o); }
    @Override public boolean contains(Object o) { return now().contains(o); }
    @Override public boolean containsAll(Collection<?> c) { return now().containsAll(c); }
    @Override public Object[] toArray() { return now().toArray(); }
    @Override public <T> T[] toArray(T[] a) { return now().toArray(a); }
    @Override public Iterator<E> iterator() { return now().iterator(); }
    @Override public ListIterator<E> listIterator() { return now().listIterator(); }
    @Override public ListIterator<E> listIterator(int index) { return now().listIterator(index); }
    @Override public List<E> subList(int from, int to) { return now().subList(from, to); }
    @Override public void forEach(Consumer<? super E> action) { now().forEach(action); }
    @Override public Spliterator<E> spliterator() { return now().spliterator(); }
    @Override public boolean equals(Object o) { return o == this || now().equals(o); }
    @Override public int hashCode() { return now().hashCode(); }
    /** A copy is a plain list of its own. */
    @Override public Object clone() { return new ArrayList<>(now()); }
}
