package org.kylebeep.legacyconnector.core;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/** An {@link ArrayList} by type alone: every call goes to another list. For a field that held an ArrayList in the old game, which mods cast what they read to. */
public class ArrayListView<E> extends ArrayList<E> {
    private final transient AbstractList<E> on;

    public ArrayListView(AbstractList<E> on) {
        super(0);
        this.on = on;
    }

    @Override public E get(int i) { return on.get(i); }
    @Override public int size() { return on.size(); }
    @Override public boolean isEmpty() { return on.isEmpty(); }
    @Override public E set(int i, E v) { return on.set(i, v); }
    @Override public boolean add(E v) { return on.add(v); }
    @Override public void add(int i, E v) { on.add(i, v); }
    @Override public E remove(int i) { return on.remove(i); }
    @Override public boolean remove(Object o) { return on.remove(o); }
    @Override public void clear() { on.clear(); }
    @Override public boolean contains(Object o) { return on.contains(o); }
    @Override public boolean containsAll(Collection<?> c) { return on.containsAll(c); }
    @Override public int indexOf(Object o) { return on.indexOf(o); }
    @Override public int lastIndexOf(Object o) { return on.lastIndexOf(o); }
    @Override public Iterator<E> iterator() { return on.iterator(); }
    @Override public ListIterator<E> listIterator() { return on.listIterator(); }
    @Override public ListIterator<E> listIterator(int i) { return on.listIterator(i); }
    @Override public List<E> subList(int a, int b) { return on.subList(a, b); }
    @Override public Object[] toArray() { return on.toArray(); }
    @Override public <T> T[] toArray(T[] a) { return on.toArray(a); }
    @Override public <T> T[] toArray(IntFunction<T[]> f) { return on.toArray(f); }
    @Override public Stream<E> stream() { return on.stream(); }
    @Override public Stream<E> parallelStream() { return on.parallelStream(); }
    @Override public Spliterator<E> spliterator() { return on.spliterator(); }
    @Override public void forEach(Consumer<? super E> c) { on.forEach(c); }
    @Override public boolean addAll(Collection<? extends E> c) { return on.addAll(c); }
    @Override public boolean addAll(int i, Collection<? extends E> c) { return on.addAll(i, c); }
    @Override public boolean removeAll(Collection<?> c) { return on.removeAll(c); }
    @Override public boolean retainAll(Collection<?> c) { return on.retainAll(c); }
    @Override public boolean removeIf(Predicate<? super E> p) { return on.removeIf(p); }
    @Override public void replaceAll(UnaryOperator<E> f) { on.replaceAll(f); }
    @Override public void sort(Comparator<? super E> c) { on.sort(c); }
    @Override public E getFirst() { return on.getFirst(); }
    @Override public E getLast() { return on.getLast(); }
    @Override public void addFirst(E v) { on.addFirst(v); }
    @Override public void addLast(E v) { on.addLast(v); }
    @Override public E removeFirst() { return on.removeFirst(); }
    @Override public E removeLast() { return on.removeLast(); }
    @Override public boolean equals(Object o) { return o == this || on.equals(o); }
    @Override public int hashCode() { return on.hashCode(); }
    @Override public String toString() { return on.toString(); }

    /** What a mod copies is a list of its own. */
    @Override
    public Object clone() {
        return new ArrayList<>(on);
    }
}
