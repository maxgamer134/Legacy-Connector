package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

/** What the game's own buffer source has begun and not drawn yet ({@code BufferSourceSuccessorMixin} answers from its fields). */
public interface PendingBatches {
    boolean legacyconnector$anyStarted();

    RenderType legacyconnector$sharedType();

    boolean legacyconnector$onlySharedStarted();

    /**
     * Whether {@code source} certainly has nothing to draw, so ending its batches does nothing. Only answered for the game's own class: a subclass
     * (a shader pack's or a batching mod's source) keeps its builders in a way of its own, and counts as holding something.
     */
    static boolean nothingStarted(MultiBufferSource.BufferSource source) {
        return source.getClass() == MultiBufferSource.BufferSource.class && source instanceof PendingBatches p && !p.legacyconnector$anyStarted();
    }

    /** Whether the shared buffer holds a batch and none of the buffers of a type of their own does. */
    static boolean onlySharedStarted(MultiBufferSource.BufferSource source) {
        return source instanceof PendingBatches p && p.legacyconnector$onlySharedStarted();
    }

    /** The type in the shared buffer now, or null (none, or not known). */
    static RenderType sharedType(MultiBufferSource.BufferSource source) {
        return source instanceof PendingBatches p ? p.legacyconnector$sharedType() : null;
    }
}
