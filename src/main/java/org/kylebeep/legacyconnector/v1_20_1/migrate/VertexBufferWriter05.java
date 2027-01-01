package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Sodium 0.5's {@code VertexBufferWriter} for 1.20.1 mods: a vertex consumer that takes whole vertices at once. Sodium 0.8 has an interface of that name with
 * other methods. A mod's consumer that implements the old one is none of Sodium's here, and none of today's consumers is one of these, so both sides use the
 * ordinary calls of {@link VertexConsumer}. {@code push} is left out: nothing hands such a consumer whole vertices.
 */
public interface VertexBufferWriter05 {
    /** The writer behind {@code consumer}, which has to be one. */
    static VertexBufferWriter05 of(VertexConsumer consumer) {
        if (consumer instanceof VertexBufferWriter05 writer) return writer;
        throw new IllegalArgumentException("The vertex consumer " + consumer.getClass().getName() + " takes no whole vertices");
    }

    /** The writer behind {@code consumer}, or null: then a mod writes corner by corner. */
    static VertexBufferWriter05 tryOf(VertexConsumer consumer) {
        return consumer instanceof VertexBufferWriter05 writer && writer.canUseIntrinsics() ? writer : null;
    }

    default boolean canUseIntrinsics() {
        return true;
    }
}
