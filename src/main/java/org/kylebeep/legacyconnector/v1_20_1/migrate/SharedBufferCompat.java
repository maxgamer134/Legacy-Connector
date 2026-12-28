package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * {@code MultiBufferSource.BufferSource.getBuffer(RenderType)} of a legacy mod. In 1.20.1 every render type that has no fixed buffer shared ONE
 * {@code BufferBuilder}: asking for a second type ended the first batch and re-began the same object, so a mod that fetched two consumers up front
 * ({@code a = source.getBuffer(X); b = source.getBuffer(Y);}) could keep writing to both (everything landed in the last requested type). 1.21.1 gives each
 * request its own builder and ends the previous one, so the first consumer then fails with "Not building!" (Yazz's Dungeons The Sequel, Twisted Warden
 * vomit, #363). The consumers of those shared types are therefore one forwarding object per buffer source that always writes to the builder of the type
 * requested last, the 1.20.1 behaviour. Fixed-buffer types (their own builders in both versions) are returned as they are.
 */
public final class SharedBufferCompat {
    private static final Map<MultiBufferSource.BufferSource, Shared> SHARED = new WeakHashMap<>();

    private SharedBufferCompat() {}

    public static VertexConsumer getBuffer(MultiBufferSource.BufferSource source, RenderType type) {
        VertexConsumer real = source.getBuffer(type);
        if (FixedBuffersView.ofSource(source).containsKey(type)) {
            return real;
        }
        Shared shared;
        synchronized (SHARED) {
            shared = SHARED.computeIfAbsent(source, s -> new Shared());
        }
        shared.target = real;
        return shared;
    }

    /** Whether {@code c} is the consumer a buffer source hands out for its shared render types (it writes straight to a 1.21.1 builder). */
    public static boolean isShared(VertexConsumer c) {
        return c instanceof Shared;
    }

    /** The one consumer all shared render types of a buffer source hand out; writes go to the builder of the last requested type. */
    private static final class Shared implements VertexConsumer {
        volatile VertexConsumer target;

        // each call answers this consumer, as 1.20.1's shared BufferBuilder answered itself: a chain such as vertex(..).endVertex() keeps reaching
        // the object a default colour was set on (VertexCompat.defaultColor)
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            target.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            target.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            target.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            target.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            target.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            target.setNormal(x, y, z);
            return this;
        }
    }
}
