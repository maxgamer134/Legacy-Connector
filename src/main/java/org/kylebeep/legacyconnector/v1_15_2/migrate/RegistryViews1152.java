package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.Iterators;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.14 and 1.15's {@code MappedRegistry.storage}, the registry's {@code BiMap} of id to value (split into several maps from 1.16 on). A mod reads it for the
 * registry's values and entries: this is a live, read-only view of the registry.
 */
public final class RegistryViews1152 {
    private RegistryViews1152() {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static BiMap storage(MappedRegistry registry) {
        return new Storage<>((Registry<Object>) registry);
    }

    static <T> BiMap<ResourceLocation, T> view(Registry<T> registry) {
        return new Storage<>(registry);
    }

    private static final class Storage<T> extends AbstractMap<ResourceLocation, T> implements BiMap<ResourceLocation, T> {
        private final Registry<T> registry;

        Storage(Registry<T> registry) {
            this.registry = registry;
        }

        @Override
        public Set<Map.Entry<ResourceLocation, T>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Map.Entry<ResourceLocation, T>> iterator() {
                    return Iterators.transform(Iterators.unmodifiableIterator(registry.entrySet().iterator()), e -> Map.entry(e.getKey().location(), e.getValue()));
                }

                @Override
                public int size() {
                    return registry.size();
                }
            };
        }

        /** The values are a set here (a value has one id). */
        @Override
        public Set<T> values() {
            return new AbstractSet<>() {
                @Override
                public Iterator<T> iterator() {
                    return Iterators.unmodifiableIterator(registry.iterator());
                }

                @Override
                public int size() {
                    return registry.size();
                }

                @Override
                @SuppressWarnings("unchecked")
                public boolean contains(Object value) {
                    return value != null && registry.getResourceKey((T) value).isPresent();
                }
            };
        }

        /** Not a defaulted registry's {@code get}, which answers the default for an unknown id. */
        @Override
        public T get(Object key) {
            return key instanceof ResourceLocation id ? registry.getOptional(id).orElse(null) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return key instanceof ResourceLocation id && org.kylebeep.legacyconnector.core.host.HostRegistries.has(registry, id);
        }

        @Override
        public T forcePut(ResourceLocation key, T value) {
            throw new UnsupportedOperationException("Register through the registry");
        }

        @Override
        public BiMap<T, ResourceLocation> inverse() {
            return HashBiMap.create(this).inverse();
        }
    }
}
