package org.kylebeep.legacyconnector.core.degraded;

import java.util.concurrent.atomic.AtomicInteger;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;

/**
 * The render audit (ledger {@code render}): each legacy renderer class (entity, tile entity, item) is sampled on its first
 * {@link #SAMPLES} calls. For each sampled call the quads it emitted and the texture bound afterwards are recorded, so the report says
 * "renderer X was called 5 times and drew nothing" or "drew with the missing texture" without a play test. After the samples the cost per
 * call is one {@link ClassValue} read and an atomic read.
 */
public final class RenderAudit {
    public static final int SAMPLES = 5;

    private static final ClassValue<AtomicInteger> FRAMES = new ClassValue<>() {
        @Override
        protected AtomicInteger computeValue(Class<?> type) {
            return new AtomicInteger();
        }
    };

    private RenderAudit() {}

    /** True for the first {@link #SAMPLES} calls of this renderer class; the caller then measures its call and reports with {@link #sampled}. */
    public static boolean sampling(Class<?> renderer) {
        if (renderer == null || !LedgerSwitches.enabled(Degraded.Ledger.RENDER)) return false;
        AtomicInteger n = FRAMES.get(renderer);
        return n.get() < SAMPLES && n.incrementAndGet() <= SAMPLES;
    }

    /**
     * One sampled call: {@code kind} entity, tile entity or item; {@code quads} the quads and lines the call emitted; {@code draws} those and what it had
     * the game's own renderers draw (an item, a text), which bind their textures themselves; {@code texture} the bound texture.
     */
    public static void sampled(String kind, Class<?> renderer, long quads, long draws, Object texture) {
        try {
            String owner = DegradedOwners.of(renderer);
            String key = kind + " renderer " + renderer.getName();
            Ledgers.count(Category.RENDER_EMPTY, owner, key + " sampled calls", 1);
            if (draws <= 0) Ledgers.count(Category.RENDER_EMPTY, owner, key + " drew nothing", 1, () -> "emitted no quad or line in a sampled call");
            String tex = texture == null ? "none" : texture.toString();
            if (quads > 0 && (texture == null || tex.contains("missingno"))) {
                Ledgers.count(Category.RENDER_TEXTURE, owner, key + " drew with texture " + tex, 1, () -> "drew quads with the missing texture or none bound");
            }
        } catch (RuntimeException | LinkageError ignored) {
            // the audit never breaks rendering
        }
    }

    /** A baked model or an item/block model with no quads or a missing texture (called where the layer bakes or captures models). */
    public static void model(String owner, String what, String problem) {
        Ledgers.count(Category.MODEL_EMPTY, owner, what + ": " + problem, 1);
    }
}
