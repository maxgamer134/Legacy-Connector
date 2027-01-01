package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.kylebeep.legacyconnector.compat.IrisState;

/**
 * The drawing order of one legacy renderer call in the world. Legacy code drew at once, so a solid quad drawn after a blended one covered it (a
 * screen's picture over its blended background). The game's own buffer source keeps that order, because asking for another render type draws the one
 * before. A performance mod that batches does not: it draws every blended type after all solid ones, and the background covered the picture.
 *
 * <p>From the first solid type after a blended one on, the renderer's types are kept in order. A buffer source that can be flushed draws what it holds
 * first, as the game's own does at each change of type. Iris's cannot be flushed during the level; there the later types become
 * layers of the blended class, chained in one of its groups. A renderer that never draws solid after blended is batched as before.
 *
 * <p>Blended types among themselves: Iris draws each type once for the whole level, in an order that fits the groups. A worn suit of see-through pieces
 * asks piece by piece for its texture, its overlay, its texture again; no order of the two fits that, and the overlay was drawn first, under the suit.
 * So in a group each change of blended type goes one layer on ({@link Chain}): a later layer never comes before an earlier one, whatever was asked.
 */
final class DrawOrder {
    /** Layers past this one share its types: a renderer that alternates without end does not make types without end. */
    private static final int LAST_LAYER = 15;

    private record Layer(RenderType base, int layer) {}

    private static final Map<Layer, RenderType> LAYERS = new ConcurrentHashMap<>();

    /** How far the types asked for in one of Iris's groups have come. */
    private static final class Chain {
        private long group;
        private int layer;
        private RenderType last;

        int next(RenderType type) {
            if (last != null && last != type) layer = Math.min(layer + 1, LAST_LAYER);
            last = type;
            return layer;
        }
    }

    /** The chain of the group that is open: a group is one entity, which several renderers draw (each worn piece is one). Render thread only. */
    private static final Chain GROUP = new Chain();

    private final Chain own = new Chain();
    private boolean blended, mixed;
    private RenderType asked, given;
    /** The Iris buffer source whose group this renderer started. */
    private Object group;

    /**
     * The type to draw with now that the renderer asks for {@code type}; {@code blend}: GL_BLEND is on. {@code buffers}: what the renderer draws
     * into, {@code source}: what batches it.
     */
    RenderType next(RenderType type, boolean blend, MultiBufferSource buffers, MultiBufferSource.BufferSource source, Consumer<MultiBufferSource.BufferSource> flush) {
        if (type == asked) return given;
        boolean start = !mixed && blended && !blend, second = blended && blend;
        RenderType before = given, askedBefore = asked;
        mixed |= start;
        blended |= blend;
        asked = type;
        given = type;
        if (!mixed && !blend || source == null) return type;
        if (!IrisState.batches(source)) {
            if (mixed) flush.accept(source);
            return type;
        }
        boolean first = false;
        if ((start || second) && IrisState.startGroup(source)) {
            group = source;
            first = true;
            buffers.getBuffer(before); // the group knows only what was asked for since it started; the blended type comes first in it
        }
        Chain chain = chain();
        if (!mixed && (chain == own || IrisState.solidClass(type))) return type; // not in a group, or drawn before all blended types anyway
        if (first || start && chain.last == null) chain.next(askedBefore);
        int layer = chain.next(type);
        return given = layer == 0 ? type : LAYERS.computeIfAbsent(new Layer(type, layer), DrawOrder::layered);
    }

    private Chain chain() {
        long open = IrisState.group();
        if (open == 0) return own;
        if (GROUP.group != open) {
            GROUP.group = open;
            GROUP.layer = 0;
            GROUP.last = null;
        }
        return GROUP;
    }

    /** The renderer is done. */
    void end() {
        Object started = group;
        group = null;
        if (started != null) IrisState.endGroup(started);
    }

    private static RenderType layered(Layer key) {
        RenderType base = key.base();
        RenderType made = new RenderType(base + "/legacy_layer_" + key.layer(), base.format(), base.mode(), base.bufferSize(), base.affectsCrumbling(),
                base.sortOnUpload(), base::setupRenderState, base::clearRenderState) {};
        IrisState.copyBatchingClass(base, made);
        IrisState.liftToBlended(made);
        return made;
    }
}
