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
 * <p>A source that batches without Iris sorts the types it holds: those not marked as sorted first, whether they blend or not. A see-through suit (not sorted, its
 * boxes keep the order the old model drew them in) came before the player's skin (sorted) and hid it by its depth: a head one could look through. So
 * before each blended type such a source draws what it holds, and when the renderer is done its last blended type is drawn too: a light around a hand
 * (sorted) came after the item the game draws into the hand next. The game's own source does both at any change of type and needs no help.
 *
 * <p>Blended types among themselves: Iris draws each type once for the whole level, in an order that fits the groups. A worn suit of see-through pieces
 * asks piece by piece for its texture, its overlay, its texture again; no order of the two fits that, and the overlay was drawn first, under the suit.
 * So in a group each change of blended type goes one layer on ({@link Chain}): a later layer never comes before an earlier one, whatever was asked.
 * The solid types of a group are counted the same way, in a chain of their own: Iris draws them before all blended ones, and a solid overlay lies in the
 * very plane of the piece below it, so the one drawn last is seen. A solid type the group's renderers draw after a blended one (the leggings of a suit
 * after the see-through overlay of its chestplate) becomes a layer of the blended class too, whether GL_BLEND is on for it or not.
 */
final class DrawOrder {
    /** Layers past this one share its types: a renderer that alternates without end does not make types without end. */
    private static final int LAST_LAYER = 15;

    private record Layer(RenderType base, int layer, boolean solid) {}

    private static final Map<Layer, RenderType> LAYERS = new ConcurrentHashMap<>();

    /** How far the types asked for in one of Iris's groups have come. */
    private static final class Chain {
        private long group;
        private int layer;
        private RenderType last;
        /** A blended type was among them. */
        private boolean blended;

        int next(RenderType type) {
            if (last != null && last != type) layer = Math.min(layer + 1, LAST_LAYER);
            last = type;
            return layer;
        }
    }

    /** The chain of the group that is open: a group is one entity, which several renderers draw (each worn piece is one). Render thread only. */
    private static final Chain GROUP = new Chain(), SOLID = new Chain();

    private final Chain own = new Chain();
    private boolean blended, seeThrough, mixed;
    private RenderType asked, given;
    /** The Iris buffer source whose group this renderer started. */
    private Object group;
    /** Draws the blended type a sorting source still holds. */
    private Runnable owed;

    /**
     * The type to draw with now that the renderer asks for {@code type}; {@code blend}: GL_BLEND is on. {@code buffers}: what the renderer draws
     * into, {@code source}: what batches it.
     */
    RenderType next(RenderType type, boolean blend, MultiBufferSource buffers, MultiBufferSource.BufferSource source, Consumer<MultiBufferSource.BufferSource> flush) {
        if (type == asked) return given;
        boolean batched = source != null && IrisState.batches(source), solidType = batched && IrisState.solidClass(type);
        boolean start = !mixed && (solidType ? seeThrough || inBlendedGroup() : blended && !blend), second = blended && blend;
        RenderType before = given, askedBefore = asked;
        mixed |= start;
        blended |= blend;
        seeThrough |= blend && !solidType;
        asked = type;
        given = type;
        if (source == null || !mixed && !blend && IrisState.group() == 0) return type;
        if (!batched) {
            boolean sorts = blend && source.getClass() != MultiBufferSource.BufferSource.class;
            if (mixed || sorts) flush.accept(source);
            owed = sorts ? () -> flush.accept(source) : null;
            return type;
        }
        boolean first = false, solid = !mixed && solidType;
        if (!mixed && !blend && !solid) return type;
        if ((start || second) && IrisState.startGroup(source)) {
            group = source;
            first = true;
            buffers.getBuffer(before); // the group knows only what was asked for since it started; the blended type comes first in it
        }
        Chain chain = chain(solid ? SOLID : GROUP);
        if (!mixed && chain == own) return type; // not in a group
        if ((first || start && chain.last == null) && (!solid || IrisState.solidClass(askedBefore))) chain.next(askedBefore);
        int layer = chain.next(type);
        chain.blended |= !solid;
        return given = layer == 0 ? type : LAYERS.computeIfAbsent(new Layer(type, layer, solid), DrawOrder::layered);
    }

    private Chain chain(Chain ofGroup) {
        long open = IrisState.group();
        if (open == 0) return own;
        if (ofGroup.group != open) {
            ofGroup.group = open;
            ofGroup.layer = 0;
            ofGroup.last = null;
            ofGroup.blended = false;
        }
        return ofGroup;
    }

    /** Whether a renderer of the group that is open has drawn a blended type. */
    private static boolean inBlendedGroup() {
        long open = IrisState.group();
        return open != 0 && GROUP.group == open && GROUP.blended;
    }

    /** One of the game's own renderers draws next, for this one (an item, a text): what a sorting source still holds comes before that too. */
    void gameDraws() {
        Runnable last = owed;
        if (last == null) return;
        owed = null;
        asked = null; // the same type again starts a new batch, which is owed again
        last.run();
    }

    /** The renderer is done. */
    void end() {
        Runnable last = owed;
        owed = null;
        if (last != null) last.run();
        Object started = group;
        group = null;
        if (started != null) IrisState.endGroup(started);
    }

    private static RenderType layered(Layer key) {
        RenderType base = key.base();
        RenderType made = new RenderType(base + "/legacy_layer_" + key.layer(), base.format(), base.mode(), base.bufferSize(), base.affectsCrumbling(),
                base.sortOnUpload(), base::setupRenderState, base::clearRenderState) {};
        IrisState.copyBatchingClass(base, made);
        if (!key.solid()) IrisState.liftToBlended(made);
        return made;
    }
}
