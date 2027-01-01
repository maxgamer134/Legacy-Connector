package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import java.util.AbstractMap;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * The private maps of Forge's {@code ForgeRegistry}, as a mod reads them by reflection ({@code $get$} rows, {@link FieldAccessRows1201}): Forge had no
 * public way to take an entry out again, so a mod that registers entries while the game runs removes them from {@code names}, {@code ids} and
 * {@code keys} itself. The game's registry holds one entry where Forge had a line in each of the three; it goes when the last of them is removed, and
 * until then the other maps and {@code getID} still answer, as they did.
 */
public final class RegistryFields1201 {
    private static final int NAMES = 1, IDS = 2, KEYS = 4, ALL = 7;
    /** What was removed from some of an entry's maps, by registry and name. */
    private static final Map<ResourceKey<?>, Map<ResourceLocation, Integer>> REMOVED = new ConcurrentHashMap<>();

    private RegistryFields1201() {}

    /** Name to entry. */
    public static BiMap<ResourceLocation, Object> names(ForgeRegistry<?> registry) {
        return names(source(registry));
    }

    static BiMap<ResourceLocation, Object> names(Source source) {
        return new Part<>(source, NAMES) {
            @Override
            ResourceLocation name(Object key) {
                return key instanceof ResourceLocation id ? id : null;
            }

            @Override
            ResourceLocation key(ResourceLocation name, Object value) {
                return name;
            }
        };
    }

    /** Numeric id to entry. */
    public static BiMap<Integer, Object> ids(ForgeRegistry<?> registry) {
        return ids(source(registry));
    }

    static BiMap<Integer, Object> ids(Source source) {
        return new Part<>(source, IDS) {
            @Override
            ResourceLocation name(Object key) {
                return key instanceof Integer id ? source.name(id) : null;
            }

            @Override
            Integer key(ResourceLocation name, Object value) {
                return source.id(value);
            }
        };
    }

    /** Registry key to entry. */
    public static BiMap<ResourceKey<?>, Object> keys(ForgeRegistry<?> registry) {
        return keys(source(registry));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static BiMap<ResourceKey<?>, Object> keys(Source source) {
        return new Part<>(source, KEYS) {
            @Override
            ResourceLocation name(Object key) {
                return key instanceof ResourceKey<?> k && k.registry().equals(source.registry().location()) ? k.location() : null;
            }

            @Override
            ResourceKey<?> key(ResourceLocation name, Object value) {
                return ResourceKey.create((ResourceKey) source.registry(), name);
            }
        };
    }

    /** Forge's record of which mod registered an entry: nothing here keeps one, so it is empty. */
    public static BiMap<Object, Object> owners(ForgeRegistry<?> registry) {
        return HashBiMap.create();
    }

    /** The entries that lost their name to another mod's, by that name. */
    public static Multimap<ResourceLocation, Object> overrides(ForgeRegistry<?> registry) {
        Multimap<ResourceLocation, Object> out = LinkedHashMultimap.create();
        RegistryOverrides1201.replaced(registry.getRegistryKey()).forEach((value, key) -> out.put(key.location(), value));
        return out;
    }

    /** The numbers in use. A number is free again when its entry is gone, so clearing one here has nothing else to do. */
    public static BitSet availabilityMap(ForgeRegistry<?> registry) {
        BitSet out = new BitSet();
        for (int id : ids(registry).keySet()) if (id >= 0) out.set(id);
        return out;
    }

    /** Whether one of the game's own registries stood for this one (Forge's wrapper). */
    public static boolean hasWrapper(ForgeRegistry<?> registry) {
        return registry.getRegistryKey().location().getNamespace().equals("minecraft");
    }

    /** What the views ask of a registry. */
    interface Source {
        ResourceKey<?> registry();

        /** The entry of that very name, or null. */
        Object value(ResourceLocation name);

        ResourceLocation name(int id);

        int id(Object value);

        Map<ResourceLocation, Object> entries();

        /** Takes the entry out of the game's registry. */
        void drop(ResourceLocation name);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Source source(ForgeRegistry registry) {
        return new Source() {
            @Override
            public ResourceKey<?> registry() {
                return registry.getRegistryKey();
            }

            @Override
            public Object value(ResourceLocation name) {
                return registry.containsKey(name) ? registry.getRaw(name) : null;
            }

            @Override
            public ResourceLocation name(int id) {
                Object value = registry.getRaw(id);
                // an unknown number answers the default entry
                return value == null || registry.getID(value) != id ? null : registry.getKey(value);
            }

            @Override
            public int id(Object value) {
                return registry.getID(value);
            }

            @Override
            public Map<ResourceLocation, Object> entries() {
                Map<ResourceLocation, Object> out = new LinkedHashMap<>();
                for (Object e : registry.getEntries()) {
                    Map.Entry<ResourceKey<?>, Object> entry = (Map.Entry<ResourceKey<?>, Object>) e;
                    out.put(entry.getKey().location(), entry.getValue());
                }
                return out;
            }

            @Override
            public void drop(ResourceLocation name) {
                if (!(BuiltInRegistries.REGISTRY.get(registry().location()) instanceof MappedRegistry game)) {
                    throw new UnsupportedOperationException("Legacy Connector: " + registry().location() + " is read from the world's data; " + name + " cannot be taken out of it");
                }
                RegistryOverrides1201.remove(game, name);
            }
        };
    }

    /** One of the three maps, read from the registry on every question. */
    abstract static class Part<K> extends AbstractMap<K, Object> implements BiMap<K, Object> {
        final Source source;
        private final int part;

        Part(Source source, int part) {
            this.source = source;
            this.part = part;
        }

        /** The name of the entry a key of this map stands for, or null. */
        abstract ResourceLocation name(Object key);

        abstract K key(ResourceLocation name, Object value);

        private boolean gone(ResourceLocation name) {
            Map<ResourceLocation, Integer> removed = REMOVED.get(source.registry());
            return removed != null && (removed.getOrDefault(name, 0) & part) != 0;
        }

        @Override
        public Object get(Object key) {
            ResourceLocation name = name(key);
            return name == null || gone(name) ? null : source.value(name);
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Object remove(Object key) {
            ResourceLocation name = name(key);
            Object value = name == null || gone(name) ? null : source.value(name);
            if (value == null) return null;
            Map<ResourceLocation, Integer> removed = REMOVED.computeIfAbsent(source.registry(), r -> new ConcurrentHashMap<>());
            if (removed.merge(name, part, (a, b) -> a | b) == ALL) {
                removed.remove(name);
                source.drop(name);
            }
            return value;
        }

        /** The entries as they are now. */
        @Override
        public Set<Entry<K, Object>> entrySet() {
            Set<Entry<K, Object>> out = new LinkedHashSet<>();
            source.entries().forEach((name, value) -> {
                if (!gone(name)) out.add(Map.entry(key(name, value), value));
            });
            return java.util.Collections.unmodifiableSet(out);
        }

        @Override
        public Set<Object> values() {
            Set<Object> out = new LinkedHashSet<>();
            for (Entry<K, Object> e : entrySet()) out.add(e.getValue());
            return java.util.Collections.unmodifiableSet(out);
        }

        @Override
        public Object put(K key, Object value) {
            throw new UnsupportedOperationException("Legacy Connector: register the entry instead of writing it into a map of the registry");
        }

        @Override
        public Object forcePut(K key, Object value) {
            return put(key, value);
        }

        @Override
        public void putAll(Map<? extends K, ? extends Object> map) {
            map.forEach(this::put);
        }

        @Override
        public BiMap<Object, K> inverse() {
            return new Inverse<>(this);
        }
    }

    private static final class Inverse<K> extends AbstractMap<Object, K> implements BiMap<Object, K> {
        private final Part<K> of;

        Inverse(Part<K> of) {
            this.of = of;
        }

        @Override
        public K get(Object value) {
            for (Entry<K, Object> e : of.entrySet()) if (e.getValue() == value) return e.getKey();
            return null;
        }

        @Override
        public boolean containsKey(Object value) {
            return get(value) != null;
        }

        @Override
        public K remove(Object value) {
            K key = get(value);
            if (key != null) of.remove(key);
            return key;
        }

        @Override
        public Set<Entry<Object, K>> entrySet() {
            Set<Entry<Object, K>> out = new LinkedHashSet<>();
            for (Entry<K, Object> e : of.entrySet()) out.add(Map.entry(e.getValue(), e.getKey()));
            return java.util.Collections.unmodifiableSet(out);
        }

        @Override
        public Set<K> values() {
            return of.keySet();
        }

        @Override
        public K put(Object value, K key) {
            of.put(key, value);
            return null;
        }

        @Override
        public K forcePut(Object value, K key) {
            return put(value, key);
        }

        @Override
        public void putAll(Map<? extends Object, ? extends K> map) {
            map.forEach(this::put);
        }

        @Override
        public BiMap<K, Object> inverse() {
            return of;
        }
    }
}
