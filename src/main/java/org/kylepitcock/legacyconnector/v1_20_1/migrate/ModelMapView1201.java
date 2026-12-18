package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

/**
 * A model bakery map keyed by {@link ModelResourceLocation} as 1.20.1 code reads it: keyed by {@link ResourceLocation}. In 1.20.1 a model location was a
 * ResourceLocation; in 1.21.1 it is an unrelated record, so a mixin's {@code @Shadow topLevelModels} that put a model under the legacy location left a key of the
 * wrong class in the map, and baking died with a ClassCastException. Keys go through {@link ModelLocationCompat}: in as the record, out as the legacy location. The
 * view writes through to the real map.
 */
public final class ModelMapView1201<V> extends AbstractMap<ResourceLocation, V> {
    private final Map<ModelResourceLocation, V> backing;

    private ModelMapView1201(Map<ModelResourceLocation, V> backing) {
        this.backing = backing;
    }

    /** The view of a real map ({@code Map<ModelResourceLocation, V>}, passed as a raw map: the generic types are erased in the callers). */
    @SuppressWarnings("unchecked")
    public static Map<ResourceLocation, Object> of(Map<?, ?> real) {
        if (real == null) return null;
        return new ModelMapView1201<>((Map<ModelResourceLocation, Object>) real);
    }

    @Override public int size() { return backing.size(); }
    @Override public boolean containsKey(Object key) { ModelResourceLocation m = ModelLocationCompat.modern(key); return m != null && backing.containsKey(m); }
    @Override public V get(Object key) { ModelResourceLocation m = ModelLocationCompat.modern(key); return m == null ? null : backing.get(m); }
    @Override public V put(ResourceLocation key, V value) { return backing.put(ModelLocationCompat.modern(key), value); }
    @Override public V remove(Object key) { ModelResourceLocation m = ModelLocationCompat.modern(key); return m == null ? null : backing.remove(m); }
    @Override public void clear() { backing.clear(); }

    @Override
    public Set<Entry<ResourceLocation, V>> entrySet() {
        return new AbstractSet<>() {
            @Override public int size() { return backing.size(); }
            @Override public Iterator<Entry<ResourceLocation, V>> iterator() {
                Iterator<Entry<ModelResourceLocation, V>> it = backing.entrySet().iterator();
                return new Iterator<>() {
                    @Override public boolean hasNext() { return it.hasNext(); }
                    @Override public Entry<ResourceLocation, V> next() {
                        Entry<ModelResourceLocation, V> e = it.next();
                        ResourceLocation key = ModelLocationCompat.legacy(e.getKey());
                        return new Entry<>() {
                            @Override public ResourceLocation getKey() { return key; }
                            @Override public V getValue() { return e.getValue(); }
                            @Override public V setValue(V v) { return e.setValue(v); }
                        };
                    }
                    @Override public void remove() { it.remove(); }
                };
            }
        };
    }
}
