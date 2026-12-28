package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;

/**
 * {@code RenderBuffers.fixedBuffers} of 1.20.1, a {@code SortedMap<RenderType, BufferBuilder>} mods put their own render types into
 * ({@code renderBuffers().fixedBuffers.put(type, new BufferBuilder(type.bufferSize()))}, Alex's Mobs, Quark, Create...). In 1.21.1 the map is a private
 * local of the constructor that ends up in the buffer source; this view puts the builder's memory there, which is what the old map did, and answers each
 * entry as a 1.20.1 builder over the game's memory: a mod makes a buffer source of its own from the entries, with its own render types as the keys.
 */
public final class FixedBuffersView extends AbstractMap<Object, Object> implements SortedMap<Object, Object> {
    private static Field fixedBuffers;
    private final Map<RenderType, ByteBufferBuilder> target;

    private FixedBuffersView(Map<RenderType, ByteBufferBuilder> target) {
        this.target = target;
    }

    /** The read of {@code RenderBuffers.fixedBuffers}. */
    @SuppressWarnings("unchecked")
    public static SortedMap<Object, Object> of(RenderBuffers buffers) {
        return ofSource(buffers.bufferSource());
    }

    /** The read of {@code MultiBufferSource.BufferSource.fixedBuffers} (the same map, held by the buffer source itself). */
    @SuppressWarnings("unchecked")
    public static SortedMap<Object, Object> ofSource(MultiBufferSource.BufferSource source) {
        try {
            if (fixedBuffers == null) {
                Field f = MultiBufferSource.BufferSource.class.getDeclaredField("fixedBuffers");
                f.setAccessible(true);
                fixedBuffers = f;
            }
            return new FixedBuffersView((Map<RenderType, ByteBufferBuilder>) fixedBuffers.get(source));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new FixedBuffersView(new java.util.HashMap<>());
        }
    }

    /**
     * The map a legacy injection into {@code RenderBuffers.put(map, type)} gets (mixin-targets.tsv M row, flag adapt): 1.20.1's map held
     * {@code BufferBuilder}s, 1.21.1's holds their memory. A legacy builder put in goes in as its memory, reads answer nothing a legacy caller could misuse.
     */
    @SuppressWarnings("unchecked")
    public static it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<Object, Object> legacyMap(it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<?, ?> map) {
        return new LegacyBufferMap((it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<Object, Object>) map);
    }

    /** {@link #legacyMap}: a view writing through to the 1.21.1 map. */
    static final class LegacyBufferMap extends it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<Object, Object> {
        private final it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<Object, Object> target;

        LegacyBufferMap(it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<Object, Object> target) {
            this.target = target;
        }

        private static Object memory(Object builder) {
            return builder instanceof CompatBufferBuilder c ? c.memory() : builder;
        }

        @Override
        public Object put(Object type, Object builder) {
            return target.put(type, memory(builder));
        }

        @Override
        public Object putIfAbsent(Object type, Object builder) {
            return target.putIfAbsent(type, memory(builder));
        }

        @Override
        public boolean containsKey(Object type) {
            return target.containsKey(type);
        }

        @Override
        public Object get(Object type) {
            return target.get(type);
        }

        @Override
        public Object remove(Object type) {
            return target.remove(type);
        }

        @Override
        public int size() {
            return target.size();
        }

        @Override
        public boolean isEmpty() {
            return target.isEmpty();
        }
    }

    @Override
    public Object put(Object type, Object builder) {
        ByteBufferBuilder memory = builder instanceof CompatBufferBuilder c ? c.memory() : null;
        if (!(type instanceof RenderType rt) || memory == null) return null;
        synchronized (target) {
            target.put(rt, memory);
        }
        return null;
    }

    private static CompatBufferBuilder builder(ByteBufferBuilder memory) {
        return memory == null ? null : CompatBufferBuilder.over(memory);
    }

    @Override
    public Object get(Object type) {
        return builder(target.get(type));
    }

    @Override
    public Object remove(Object type) {
        synchronized (target) {
            return builder(target.remove(type));
        }
    }

    @Override
    public boolean containsKey(Object type) {
        return target.containsKey(type);
    }

    @Override
    public Set<Entry<Object, Object>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public int size() {
                return target.size();
            }

            @Override
            public Iterator<Entry<Object, Object>> iterator() {
                Iterator<RenderType> types = target.keySet().iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return types.hasNext();
                    }

                    @Override
                    public Entry<Object, Object> next() {
                        RenderType type = types.next();
                        return new SimpleImmutableEntry<>(type, builder(target.get(type)));
                    }

                    @Override
                    public void remove() {
                        types.remove();
                    }
                };
            }
        };
    }

    @Override
    public Comparator<? super Object> comparator() {
        return null;
    }

    @Override
    public SortedMap<Object, Object> subMap(Object from, Object to) {
        throw new UnsupportedOperationException();
    }

    @Override
    public SortedMap<Object, Object> headMap(Object to) {
        throw new UnsupportedOperationException();
    }

    @Override
    public SortedMap<Object, Object> tailMap(Object from) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Object firstKey() {
        return target.keySet().iterator().next();
    }

    @Override
    public Object lastKey() {
        Object last = null;
        for (RenderType type : target.keySet()) last = type;
        if (last == null) throw new java.util.NoSuchElementException();
        return last;
    }
}
