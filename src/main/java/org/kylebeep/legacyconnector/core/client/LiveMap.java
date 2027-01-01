package org.kylebeep.legacyconnector.core.client;

import java.util.AbstractMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A map of the old sound engine as legacy code holds on to it: read once by reflection and asked every tick (Mekanism keeps {@code invPlayingSounds} in a
 * static field), so it always answers from what plays now. Taking an entry out reaches the store, adding one is ignored: the modern engine has its own list.
 */
public final class LiveMap<K, V> extends AbstractMap<K, V> {
    private final Supplier<Map<K, V>> now;
    private final Function<Object, V> one;
    private final java.util.function.Consumer<Object> take;

    /** {@code now}: a new copy of all entries; {@code one}: the value of one key without making that copy, null when the key is not in it. */
    public LiveMap(Supplier<Map<K, V>> now, Function<Object, V> one, java.util.function.Consumer<Object> take) {
        this.now = now;
        this.one = one;
        this.take = take;
    }

    @Override
    public Set<Entry<K, V>> entrySet() {
        Set<Entry<K, V>> entries = now.get().entrySet();
        return new java.util.AbstractSet<>() {
            @Override
            public java.util.Iterator<Entry<K, V>> iterator() {
                java.util.Iterator<Entry<K, V>> walk = entries.iterator();
                return new java.util.Iterator<>() {
                    private Entry<K, V> last;

                    @Override
                    public boolean hasNext() {
                        return walk.hasNext();
                    }

                    @Override
                    public Entry<K, V> next() {
                        return last = walk.next();
                    }

                    @Override
                    public void remove() {
                        K key = last.getKey();
                        walk.remove();
                        take.accept(key);
                    }
                };
            }

            @Override
            public int size() {
                return entries.size();
            }
        };
    }

    @Override
    public V get(Object key) {
        return one.apply(key);
    }

    @Override
    public boolean containsKey(Object key) {
        return one.apply(key) != null;
    }

    @Override
    public V put(K key, V value) {
        return one.apply(key);
    }

    @Override
    public V remove(Object key) {
        V value = one.apply(key);
        if (value != null) take.accept(key);
        return value;
    }
}
