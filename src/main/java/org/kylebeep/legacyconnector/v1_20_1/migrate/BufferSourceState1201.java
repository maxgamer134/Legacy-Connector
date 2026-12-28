package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.lang.reflect.Field;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * The batch state of 1.20.1's {@code MultiBufferSource.BufferSource} as a subclass reads it (an exporter that overrides {@code endBatch(type)} to keep the
 * vertices instead of drawing them): {@code builder} (the shared builder), {@code lastState} (the render type of the batch open on it) and
 * {@code startedBuffers} (the builders begun since their last draw). 1.21.1 keeps the same state differently: one shared byte buffer, the
 * {@code lastSharedType}, and {@code startedBuilders}, the started 1.21.1 builder per render type, each writing into the fixed buffer of its type or
 * the shared one.
 */
public final class BufferSourceState1201 {
    private BufferSourceState1201() {}

    private static Field startedBuilders;
    private static Field lastSharedType;
    private static Field fixedBuffers;

    /** One 1.20.1 shared builder per buffer source: a subclass compares the builder it ends with {@code this.builder} by identity. */
    private static final Map<MultiBufferSource.BufferSource, CompatBufferBuilder> SHARED = new WeakHashMap<>();

    private static Field field(String name) throws NoSuchFieldException {
        Field f = MultiBufferSource.BufferSource.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @SuppressWarnings("unchecked")
    static Map<RenderType, BufferBuilder> started(MultiBufferSource.BufferSource source) {
        try {
            if (startedBuilders == null) startedBuilders = field("startedBuilders");
            return (Map<RenderType, BufferBuilder>) startedBuilders.get(source);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Map.of();
        }
    }

    static RenderType lastShared(MultiBufferSource.BufferSource source) {
        try {
            if (lastSharedType == null) lastSharedType = field("lastSharedType");
            return (RenderType) lastSharedType.get(source);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    static Map<RenderType, ByteBufferBuilder> fixed(MultiBufferSource.BufferSource source) {
        try {
            if (fixedBuffers == null) fixedBuffers = field("fixedBuffers");
            return (Map<RenderType, ByteBufferBuilder>) fixedBuffers.get(source);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Map.of();
        }
    }

    /** {@code BufferSource.builder}: the shared builder, the same object on every read (it writes into 1.21.1's shared byte buffer). */
    public static CompatBufferBuilder sharedBuilder(MultiBufferSource.BufferSource source) {
        synchronized (SHARED) {
            return SHARED.computeIfAbsent(source, s -> CompatBufferBuilder.over(s.sharedBuffer));
        }
    }

    /** {@code BufferSource.lastState}: the render type of the batch open on the shared builder. */
    public static Optional<RenderType> lastState(MultiBufferSource.BufferSource source) {
        return Optional.ofNullable(lastShared(source));
    }

    /**
     * A write of {@code BufferSource.lastState} (a subclass that ended the shared batch itself clears it): 1.21.1's {@code lastSharedType}, the type of
     * the open shared batch, null for none.
     */
    public static void setLastState(MultiBufferSource.BufferSource source, Optional<?> state) {
        try {
            if (lastSharedType == null) lastSharedType = field("lastSharedType");
            Object type = state == null ? null : state.orElse(null);
            lastSharedType.set(source, type instanceof RenderType rt ? rt : null);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // no such field: nothing to clear
        }
    }

    /** {@code BufferSource.startedBuffers}: the 1.20.1 builders whose batch is open, over 1.21.1's started builders. */
    public static java.util.Set<Object> startedBuffers(MultiBufferSource.BufferSource source) {
        return new Started(source);
    }

    /** The render type whose started batch writes into {@code memory}: the fixed buffer's type, or the open shared batch's. */
    static RenderType typeWriting(MultiBufferSource.BufferSource source, ByteBufferBuilder memory) {
        if (memory == null) return null;
        Map<RenderType, BufferBuilder> started = started(source);
        if (memory == source.sharedBuffer) {
            RenderType last = lastShared(source);
            return last != null && started.containsKey(last) ? last : null;
        }
        for (Map.Entry<RenderType, ByteBufferBuilder> e : fixed(source).entrySet()) {
            if (e.getValue() == memory && started.containsKey(e.getKey())) return e.getKey();
        }
        return null;
    }

    /**
     * 1.20.1's set held a builder from its {@code begin} until the batch was drawn; {@code remove} answered whether it was open. Here a builder is in the
     * set while 1.21.1 has a started builder writing into its memory; removing it takes that started builder out of the source and hands it to the 1.20.1
     * builder, whose {@code end()} then answers the batch's mesh, as 1.20.1's did.
     */
    static final class Started extends AbstractSet<Object> {
        private final MultiBufferSource.BufferSource source;

        Started(MultiBufferSource.BufferSource source) {
            this.source = source;
        }

        @Override
        public boolean contains(Object o) {
            return o instanceof CompatBufferBuilder c && typeWriting(source, c.memory()) != null;
        }

        @Override
        public boolean remove(Object o) {
            if (!(o instanceof CompatBufferBuilder c)) return false;
            RenderType type = typeWriting(source, c.memory());
            if (type == null) return false;
            BufferBuilder started = started(source).remove(type);
            if (started == null) return false;
            if (type == lastShared(source)) {
                try {
                    lastSharedType.set(source, null);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // the shared batch is taken either way; 1.21.1 starts a new one on the next getBuffer
                }
            }
            c.adopt(started);
            return true;
        }

        @Override
        public Iterator<Object> iterator() {
            java.util.List<Object> open = new java.util.ArrayList<>();
            Map<RenderType, ByteBufferBuilder> fixed = fixed(source);
            for (RenderType type : started(source).keySet()) {
                ByteBufferBuilder memory = fixed.get(type);
                open.add(memory != null ? CompatBufferBuilder.over(memory) : sharedBuilder(source));
            }
            return java.util.Collections.unmodifiableList(open).iterator();
        }

        @Override
        public int size() {
            return started(source).size();
        }
    }
}
