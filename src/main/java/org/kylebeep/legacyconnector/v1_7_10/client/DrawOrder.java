package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.compat.IrisState;

/**
 * The drawing order of one legacy renderer call in the world. Legacy code drew at once, so a solid quad drawn after a blended one covered it (a
 * screen's picture over its blended background). The game's own buffer source keeps that order, because asking for another render type draws the one
 * before. A performance mod that batches does not: it draws every blended type after all solid ones, and the background covered the picture.
 *
 * <p>From the first solid type after a blended one on, the renderer's types are kept in order. A buffer source that can be flushed draws what it holds
 * first, as the game's own does at each change of type. Iris's cannot be flushed during the level; there the later types become
 * layers of the blended class, chained in one of its groups. A renderer that never draws solid after blended is batched as before.
 */
final class DrawOrder {
    /** Layers past this one share its types: a renderer that alternates without end does not make types without end. */
    private static final int LAST_LAYER = 15;

    private record Layer(RenderType base, int layer) {}

    private static final Map<Layer, RenderType> LAYERS = new ConcurrentHashMap<>();

    private boolean blended, mixed;
    private int layer;
    private RenderType asked, given;
    /** The Iris buffer source whose group this renderer started. */
    private Object group;

    /**
     * The type to draw with now that the renderer asks for {@code type}; {@code blend}: GL_BLEND is on. {@code buffers}: what the renderer draws
     * into, {@code source}: what batches it.
     */
    RenderType next(RenderType type, boolean blend, MultiBufferSource buffers, MultiBufferSource.BufferSource source, Consumer<MultiBufferSource.BufferSource> flush) {
        if (type == asked) return given;
        boolean start = !mixed && blended && !blend;
        RenderType before = given;
        mixed |= start;
        blended |= blend;
        asked = type;
        given = type;
        if (!mixed || source == null) return type;
        if (!IrisState.batches(source)) {
            flush.accept(source);
            return type;
        }
        if (start && IrisState.startGroup(source)) {
            group = source;
            buffers.getBuffer(before); // the group knows only what was asked for since it started; the blended type comes first in it
        }
        layer = Math.min(layer + 1, LAST_LAYER);
        return given = LAYERS.computeIfAbsent(new Layer(type, layer), DrawOrder::layered);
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
