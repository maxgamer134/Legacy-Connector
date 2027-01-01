package org.kylebeep.legacyconnector.core;

import java.util.AbstractMap;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/** A {@link HashMap} by type alone: every call goes to another map (see {@link ArrayListView}). */
public class HashMapView<K, V> extends HashMap<K, V> {
    private final transient AbstractMap<K, V> on;

    public HashMapView(AbstractMap<K, V> on) {
        super(0);
        this.on = on;
    }

    @Override public int size() { return on.size(); }
    @Override public boolean isEmpty() { return on.isEmpty(); }
    @Override public boolean containsKey(Object key) { return on.containsKey(key); }
    @Override public boolean containsValue(Object value) { return on.containsValue(value); }
    @Override public V get(Object key) { return on.get(key); }
    @Override public V getOrDefault(Object key, V other) { return on.getOrDefault(key, other); }
    @Override public V put(K key, V value) { return on.put(key, value); }
    @Override public V putIfAbsent(K key, V value) { return on.putIfAbsent(key, value); }
    @Override public void putAll(Map<? extends K, ? extends V> m) { on.putAll(m); }
    @Override public V remove(Object key) { return on.remove(key); }
    @Override public boolean remove(Object key, Object value) { return on.remove(key, value); }
    @Override public V replace(K key, V value) { return on.replace(key, value); }
    @Override public boolean replace(K key, V was, V value) { return on.replace(key, was, value); }
    @Override public void replaceAll(BiFunction<? super K, ? super V, ? extends V> f) { on.replaceAll(f); }
    @Override public void clear() { on.clear(); }
    @Override public Set<K> keySet() { return on.keySet(); }
    @Override public Collection<V> values() { return on.values(); }
    @Override public Set<Map.Entry<K, V>> entrySet() { return on.entrySet(); }
    @Override public void forEach(BiConsumer<? super K, ? super V> c) { on.forEach(c); }
    @Override public V computeIfAbsent(K key, Function<? super K, ? extends V> f) { return on.computeIfAbsent(key, f); }
    @Override public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> f) { return on.computeIfPresent(key, f); }
    @Override public V compute(K key, BiFunction<? super K, ? super V, ? extends V> f) { return on.compute(key, f); }
    @Override public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> f) { return on.merge(key, value, f); }
    @Override public boolean equals(Object o) { return o == this || on.equals(o); }
    @Override public int hashCode() { return on.hashCode(); }
    @Override public String toString() { return on.toString(); }

    /** What a mod copies is a map of its own. */
    @Override
    public Object clone() {
        return new HashMap<>(on);
    }
}
