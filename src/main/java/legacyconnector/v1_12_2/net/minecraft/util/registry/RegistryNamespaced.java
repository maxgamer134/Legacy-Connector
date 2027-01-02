package legacyconnector.v1_12_2.net.minecraft.util.registry;

import java.util.IdentityHashMap;
import java.util.Map;

/** A registry that also numbers its entries: the lowest free id, or the id given to {@link #register}. */
public class RegistryNamespaced<K, V> extends RegistrySimple<K, V> implements legacyconnector.v1_12_2.net.minecraft.util.IObjectIntIterable<V> {
    protected final legacyconnector.v1_12_2.net.minecraft.util.IntIdentityHashBiMap<V> underlyingIntegerMap = new legacyconnector.v1_12_2.net.minecraft.util.IntIdentityHashBiMap<>(256);
    protected final Map<V, K> inverseObjectRegistry = new IdentityHashMap<>();
    /** Every id below this one is in use (ids are never given back). */
    private int mcc$nextId;

    @Override
    protected Map<K, V> createUnderlyingMap() {
        return com.google.common.collect.HashBiMap.create();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static RegistryNamespaced mcc$synthDefault(String key) {
        return RegistryNamespacedDefaultedByKey.mcc$synthDefault(key);
    }

    /** Registers the object under the key with that numeric id; a negative one asks for the lowest free id, as in Forge's registries (ForgeRegistry.add). */
    public synchronized void register(int id, K key, V value) {
        if (id < 0) id = mcc$freeId();
        underlyingIntegerMap.put(value, id);
        mcc$put(key, value);
        inverseObjectRegistry.put(value, key);
    }

    /** One value under two keys threw nowhere before the map became a BiMap: the newest key wins instead of failing. */
    private void mcc$put(K key, V value) {
        if (registryObjects instanceof com.google.common.collect.BiMap<K, V> bi) bi.forcePut(key, value);
        else registryObjects.put(key, value);
    }

    @Override
    public synchronized void putObject(K key, V value) {
        if (!registryObjects.containsKey(key)) {
            register(mcc$freeId(), key, value);
            return;
        }
        // the new value takes the number of the one it replaces
        int id = underlyingIntegerMap.getId(registryObjects.get(key));
        if (id >= 0 && value != null) underlyingIntegerMap.put(value, id);
        mcc$put(key, value);
        inverseObjectRegistry.put(value, key);
    }

    private int mcc$freeId() {
        while (underlyingIntegerMap.get(mcc$nextId) != null) mcc$nextId++;
        return mcc$nextId;
    }

    public synchronized K getNameForObject(V value) {
        return inverseObjectRegistry.get(value);
    }

    public synchronized int getIDForObject(V value) {
        return underlyingIntegerMap.getId(value);
    }

    /** In the order of the numbers. */
    @Override
    public java.util.Iterator<V> iterator() {
        return underlyingIntegerMap.iterator();
    }

    public synchronized V getObjectById(int id) {
        return underlyingIntegerMap.get(id);
    }
}
