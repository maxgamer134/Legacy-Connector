package org.kylebeep.legacyconnector.core;

import java.util.AbstractList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A list whose content is kept elsewhere in another form: every read asks for it anew, every change is written back whole. For short lists of settings. */
public final class LiveList<E> extends AbstractList<E> {
    private final Supplier<List<E>> read;
    private final Consumer<List<E>> write;

    /** @param read a new list the caller may change */
    public LiveList(Supplier<List<E>> read, Consumer<List<E>> write) {
        this.read = read;
        this.write = write;
    }

    @Override
    public E get(int index) {
        return read.get().get(index);
    }

    @Override
    public int size() {
        return read.get().size();
    }

    @Override
    public E set(int index, E value) {
        List<E> all = read.get();
        E old = all.set(index, value);
        write.accept(all);
        return old;
    }

    @Override
    public void add(int index, E value) {
        List<E> all = read.get();
        all.add(index, value);
        write.accept(all);
        modCount++;
    }

    @Override
    public E remove(int index) {
        List<E> all = read.get();
        E old = all.remove(index);
        write.accept(all);
        modCount++;
        return old;
    }
}
