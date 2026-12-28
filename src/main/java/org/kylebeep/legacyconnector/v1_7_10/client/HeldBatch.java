package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Whether the geometry batched last may stay batched over a {@code glDepthMask}. Legacy GL drew at once, so a change of the mask draws what is batched
 * first. That is not needed for a batch whose render type sets the mask itself: it draws the same later. A lightning bolt of glow layers
 * ({@code glDepthMask(false)} before each layer, {@code glDepthMask(true)} after each segment) was a draw call and an upload per layer; the layers of
 * one type are one batch this way.
 *
 * <p>Such a type leaves the mask on after its draw, as all types of the layer do. A held batch is drawn after the change it was held over, so it puts
 * back the mask it finds instead. One per thread state; the choice only, the drawing is {@link RenderContext}'s.
 */
final class HeldBatch {
    /** The type given out last when it carries its masks and more geometry of it can be added to it without a change of the look; else null. */
    private RenderType carrier;
    private boolean held, found;

    /** Geometry was asked for: {@code type} is what it goes into. A batch held until now is drawn, or is open for more. */
    void given(RenderType type, boolean carries) {
        carrier = carries ? type : null;
        held = false;
    }

    /** Before a change of the depth mask: true when what is batched can wait. {@code shared}: the type batched, {@code only}: nothing else is. */
    boolean hold(RenderType shared, boolean only) {
        return held = only && shared != null && shared == carrier;
    }

    /** Whether a batch waits past a change of the mask. */
    boolean held() {
        return held;
    }

    /** A type that carries the masks is about to set them; {@code mask}: the depth mask in force. */
    void drawing(boolean mask) {
        found = mask;
    }

    /** The depth mask to leave after the draw of a type that carries the masks. */
    boolean maskAfter() {
        boolean mask = !held || found;
        held = false;
        return mask;
    }

    /**
     * Whether two batches of a type can be one. Drawn in the order they were added they always can; a type that sorts its quads by distance mixes
     * those of both, which only looks the same when the order does not matter: light added, without depth writes.
     */
    static boolean mergeable(boolean sorted, boolean depthWrite, int src, int dst, boolean constantIsZero) {
        return !sorted || !depthWrite && adds(RenderContext.blendRgb(src), RenderContext.blendRgb(dst), constantIsZero)
                && adds(RenderContext.blendAlpha(src), RenderContext.blendAlpha(dst), constantIsZero);
    }

    /** source * a factor without the target + target * 1. */
    private static boolean adds(int src, int dst, boolean constantIsZero) {
        boolean one = dst == 1 || constantIsZero && (dst == 32770 || dst == 32772); // GL_ONE_MINUS_CONSTANT_COLOR, GL_ONE_MINUS_CONSTANT_ALPHA
        return one && (src < 772 || src > 776); // GL_DST_ALPHA to GL_SRC_ALPHA_SATURATE read the target
    }
}
