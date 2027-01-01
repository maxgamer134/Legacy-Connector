package org.kylebeep.legacyconnector.core;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * A map of the old game that held the game's own entries from the start. They are put in when the map is first used, through whatever reaches it: mods read
 * the field that holds it by reflection, past the getter. {@code seed} is asked before every use and does its work once (its own puts come back here).
 */
public final class SeededMap<K, V> extends HashMap<K, V> {
    private final transient Runnable seed;

    public SeededMap(Runnable seed) {
        this.seed = seed;
    }

    @Override
    public int size() {
        seed.run();
        return super.size();
    }

    @Override
    public boolean isEmpty() {
        return size() == 0;
    }

    @Override
    public V get(Object key) {
        seed.run();
        return super.get(key);
    }

    @Override
    public V getOrDefault(Object key, V other) {
        seed.run();
        return super.getOrDefault(key, other);
    }

    @Override
    public boolean containsKey(Object key) {
        seed.run();
        return super.containsKey(key);
    }

    @Override
    public boolean containsValue(Object value) {
        seed.run();
        return super.containsValue(value);
    }

    @Override
    public V put(K key, V value) {
        seed.run();
        return super.put(key, value);
    }

    @Override
    public void putAll(Map<? extends K, ? extends V> more) {
        seed.run();
        super.putAll(more);
    }

    @Override
    public V putIfAbsent(K key, V value) {
        seed.run();
        return super.putIfAbsent(key, value);
    }

    @Override
    public V remove(Object key) {
        seed.run();
        return super.remove(key);
    }

    @Override
    public boolean remove(Object key, Object value) {
        seed.run();
        return super.remove(key, value);
    }

    @Override
    public void clear() {
        seed.run(); // or the entries would come back
        super.clear();
    }

    @Override
    public Set<K> keySet() {
        seed.run();
        return super.keySet();
    }

    @Override
    public Collection<V> values() {
        seed.run();
        return super.values();
    }

    @Override
    public Set<Map.Entry<K, V>> entrySet() {
        seed.run();
        return super.entrySet();
    }

    @Override
    public void forEach(BiConsumer<? super K, ? super V> action) {
        seed.run();
        super.forEach(action);
    }

    @Override
    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> change) {
        seed.run();
        super.replaceAll(change);
    }

    @Override
    public V replace(K key, V value) {
        seed.run();
        return super.replace(key, value);
    }

    @Override
    public boolean replace(K key, V was, V now) {
        seed.run();
        return super.replace(key, was, now);
    }

    @Override
    public V computeIfAbsent(K key, Function<? super K, ? extends V> make) {
        seed.run();
        return super.computeIfAbsent(key, make);
    }

    @Override
    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> change) {
        seed.run();
        return super.computeIfPresent(key, change);
    }

    @Override
    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> change) {
        seed.run();
        return super.compute(key, change);
    }

    @Override
    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> change) {
        seed.run();
        return super.merge(key, value, change);
    }

    @Override
    public Object clone() {
        seed.run();
        return super.clone();
    }
}
