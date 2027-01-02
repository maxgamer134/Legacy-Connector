package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.AbstractMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 1.20.1's {@code RecordItem.BY_NAME}, which a mod made writable with an access widener: Architectury's record item takes the entry its constructor made for a
 * sound that is not registered yet out again and puts it back when the sound is there. What the registered discs say is read anew each time; what a mod puts
 * is kept on top of it.
 */
final class DiscsBySound<K, V> extends AbstractMap<K, V> {
    private final Supplier<Map<K, V>> registered;
    private final Map<K, V> put = new LinkedHashMap<>();

    DiscsBySound(Supplier<Map<K, V>> registered) {
        this.registered = registered;
    }

    @Override
    public synchronized V put(K key, V value) {
        V before = get(key);
        put.put(key, value);
        return before;
    }

    @Override
    public synchronized V remove(Object key) {
        V before = get(key);
        put.remove(key);
        return before;
    }

    @Override
    public synchronized Set<Map.Entry<K, V>> entrySet() {
        Map<K, V> all = new LinkedHashMap<>(registered.get());
        all.putAll(put);
        return java.util.Collections.unmodifiableMap(all).entrySet();
    }
}
