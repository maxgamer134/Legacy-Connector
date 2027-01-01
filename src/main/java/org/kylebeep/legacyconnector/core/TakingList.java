package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** A list made for a mod that says what the mod takes out of it, by whichever way (an iterator's {@code remove} comes as {@code remove(int)}). */
public class TakingList<E> extends ArrayList<E> {
    private final transient Consumer<? super E> taken;
    private final transient Consumer<? super E> added;

    public TakingList(List<E> content, Consumer<? super E> taken, Consumer<? super E> added) {
        super(content);
        this.taken = taken;
        this.added = added;
    }

    @Override
    public boolean add(E e) {
        added.accept(e);
        return super.add(e);
    }

    @Override
    public E remove(int index) {
        E gone = super.remove(index);
        taken.accept(gone);
        return gone;
    }

    @Override
    public boolean remove(Object o) {
        int i = indexOf(o);
        if (i < 0) return false;
        remove(i);
        return true;
    }

    @Override public E removeFirst() { return remove(checked(0)); }
    @Override public E removeLast() { return remove(checked(size() - 1)); }

    private int checked(int index) {
        if (isEmpty()) throw new java.util.NoSuchElementException();
        return index;
    }

    @Override public void clear() { removeRange(0, size()); }

    /** {@code subList(a, b).clear()} comes here too. */
    @Override
    protected void removeRange(int from, int to) {
        List<E> gone = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) gone.add(get(i));
        super.removeRange(from, to);
        gone.forEach(taken);
    }

    @Override
    public boolean removeIf(Predicate<? super E> filter) {
        List<E> before = new ArrayList<>(this);
        return super.removeIf(filter) && lost(before);
    }

    @Override
    public boolean removeAll(Collection<?> c) {
        List<E> before = new ArrayList<>(this);
        return super.removeAll(c) && lost(before);
    }

    @Override
    public boolean retainAll(Collection<?> c) {
        List<E> before = new ArrayList<>(this);
        return super.retainAll(c) && lost(before);
    }

    private boolean lost(List<E> before) {
        Set<Object> left = Collections.newSetFromMap(new IdentityHashMap<>());
        left.addAll(this);
        for (E e : before) if (!left.contains(e)) taken.accept(e);
        return true;
    }
}
