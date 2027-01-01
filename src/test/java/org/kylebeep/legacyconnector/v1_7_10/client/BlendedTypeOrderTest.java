package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.IrisState;

/**
 * A suit of see-through pieces, each its texture and then its overlay, under a shader pack: Iris draws every type once for the level, in an order that
 * fits the order within each entity. There has to be one, or the overlay may come before the suit it lies on.
 */
class BlendedTypeOrderTest {
    private static RenderType suit, overlay, other;

    @BeforeAll
    static void types() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        suit = RenderType.translucent();
        overlay = RenderType.lightning();
        other = RenderType.glint();
    }

    /** Iris's source and its bookkeeping: an edge from each type to the next one asked for in the same group. */
    private static final class Batching extends MultiBufferSource.BufferSource implements net.irisshaders.batchedentityrendering.impl.Groupable {
        final Map<RenderType, Set<RenderType>> after = new LinkedHashMap<>();
        final List<RenderType> drawn = new ArrayList<>();
        private boolean open;
        private RenderType current;

        Batching() {
            super(new ByteBufferBuilder(256), new java.util.LinkedHashMap<>());
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            after.computeIfAbsent(type, t -> new LinkedHashSet<>());
            if (open && current != null && current != type) after.get(current).add(type);
            current = type;
            return null;
        }

        @Override
        public void startGroup() {
            if (!maybeStartGroup()) throw new IllegalStateException("Already in a group");
        }

        @Override
        public boolean maybeStartGroup() {
            if (open) return false;
            open = true;
            current = null;
            IrisState.groupStarted(); // what IrisGroupMixin tells
            return true;
        }

        @Override
        public void endGroup() {
            open = false;
            current = null;
            IrisState.groupEnded();
        }

        /** One renderer's call: these types, all blended. */
        void renderer(RenderType... types) {
            renderer(true, types);
        }

        void renderer(boolean blend, RenderType... types) {
            DrawOrder order = new DrawOrder();
            for (RenderType type : types) {
                RenderType given = order.next(type, blend, this, this, held -> fail("Iris's source cannot be flushed"));
                getBuffer(given);
                drawn.add(given);
            }
            order.end();
        }

        /** An order of all types that fits every group; fails when there is none. */
        List<RenderType> order() {
            List<RenderType> out = new ArrayList<>();
            for (RenderType type : after.keySet()) visit(type, out, new LinkedHashSet<>());
            java.util.Collections.reverse(out);
            return out;
        }

        private void visit(RenderType type, List<RenderType> out, Set<RenderType> path) {
            if (out.contains(type)) return;
            assertTrue(path.add(type), () -> "no order fits: " + path);
            for (RenderType next : after.get(type)) visit(next, out, path);
            path.remove(type);
            out.add(type);
        }
    }

    @AfterEach
    void closed() {
        IrisState.groupEnded();
    }

    private static void wearer(Batching iris, RenderType... pieces) {
        iris.startGroup();
        for (int i = 0; i < pieces.length; i += 2) iris.renderer(pieces[i], pieces[i + 1]);
        iris.endGroup();
    }

    @Test
    void everyPiecesOverlayComesAfterThePiece() {
        Batching iris = new Batching();
        wearer(iris, suit, overlay, suit, overlay, suit, overlay, suit, overlay);
        List<RenderType> order = iris.order();
        for (int i = 1; i < iris.drawn.size(); i++)
            assertTrue(order.indexOf(iris.drawn.get(i - 1)) < order.indexOf(iris.drawn.get(i)), "draw " + i + " of " + iris.drawn);
    }

    @Test
    void wearersWhoseTypesComeInOtherOrdersFitTogether() {
        Batching iris = new Batching();
        wearer(iris, suit, overlay, suit, overlay);
        wearer(iris, overlay, suit, other, suit);
        iris.order();
    }

    @Test
    void theSameSuitOnManyWearersTakesTheSameTypes() {
        Batching iris = new Batching();
        wearer(iris, suit, overlay, suit, overlay);
        int types = iris.after.size();
        wearer(iris, suit, overlay, suit, overlay);
        assertEquals(types, iris.after.size());
    }

    @Test
    void oneTypeInAllPiecesStaysOneType() {
        Batching iris = new Batching();
        iris.startGroup();
        for (int i = 0; i < 4; i++) iris.renderer(suit);
        iris.endGroup();
        assertEquals(Set.of(suit), iris.after.keySet());
    }

    /** The own arm is drawn in no entity's group: two types one after the other open one, which ends with the renderer. */
    @Test
    void outsideAnyEntityTheOverlayFollowsToo() {
        Batching iris = new Batching();
        iris.renderer(suit, overlay, suit);
        List<RenderType> order = iris.order();
        assertSame(suit, iris.drawn.get(0));
        assertNotSame(suit, iris.drawn.get(2));
        assertTrue(order.indexOf(iris.drawn.get(0)) < order.indexOf(iris.drawn.get(1)) && order.indexOf(iris.drawn.get(1)) < order.indexOf(iris.drawn.get(2)));
        assertEquals(0, IrisState.group());
        assertTrue(iris.maybeStartGroup(), "the group was left open");
    }

    @Test
    void aRendererThatNeverStopsChangingMakesNoTypesWithoutEnd() {
        Batching iris = new Batching();
        iris.startGroup();
        for (int i = 0; i < 100; i++) iris.renderer(suit, overlay);
        iris.endGroup();
        assertTrue(iris.after.size() <= 18, iris.after.size() + " types");
    }

    /** A type Iris draws with its solid ones. */
    private static final class Solid extends RenderType implements net.irisshaders.batchedentityrendering.impl.BlendingStateHolder {
        Solid(String name) {
            super(name, com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 256, false, false,
                    () -> {}, () -> {});
        }

        @Override
        public net.irisshaders.batchedentityrendering.impl.TransparencyType getTransparencyType() {
            return net.irisshaders.batchedentityrendering.impl.TransparencyType.OPAQUE;
        }

        @Override
        public void setTransparencyType(net.irisshaders.batchedentityrendering.impl.TransparencyType type) {
            throw new AssertionError("the mod's own type was changed");
        }
    }

    /** An overlay without a see-through pixel is drawn with the solid types, in the very plane of the piece: it has to come after it all the same. */
    @Test
    void aSolidOverlayComesAfterItsSolidPiece() {
        for (boolean blend : new boolean[] {true, false}) {
            Batching iris = new Batching();
            RenderType piece = new Solid("piece"), cover = new Solid("cover");
            iris.startGroup();
            for (int i = 0; i < 4; i++) iris.renderer(blend, piece, cover);
            iris.endGroup();
            List<RenderType> order = iris.order();
            assertSame(piece, iris.drawn.get(0));
            for (int i = 1; i < iris.drawn.size(); i++)
                assertTrue(order.indexOf(iris.drawn.get(i - 1)) < order.indexOf(iris.drawn.get(i)), "blend " + blend + ", draw " + i + " of " + iris.drawn);
        }
    }

    @Test
    void aSolidPieceAloneAndOneOutsideAnyEntityStayAsTheyAre() {
        Batching iris = new Batching();
        RenderType piece = new Solid("piece"), cover = new Solid("cover");
        iris.startGroup();
        for (int i = 0; i < 4; i++) iris.renderer(false, piece);
        iris.endGroup();
        iris.renderer(false, piece, cover, piece);
        assertEquals(Set.of(piece, cover), iris.after.keySet());
    }

    /** The leggings show the body as well, in the plane of the chestplate's: they cover its see-through overlay. */
    @Test
    void aSolidPieceAfterASeeThroughOverlayIsDrawnAfterIt() {
        for (boolean blend : new boolean[] {true, false}) {
            Batching iris = new Batching();
            RenderType piece = new Solid("piece"), cover = new Solid("leggings");
            iris.startGroup();
            iris.renderer(true, piece, overlay);
            iris.renderer(blend, piece);
            iris.renderer(blend, cover);
            iris.endGroup();
            assertSame(piece, iris.drawn.get(0), "before the overlay it stays solid");
            for (int i : new int[] {2, 3}) assertTrue(!IrisState.solidClass(iris.drawn.get(i)), "drawn with the solid types, before the overlay: " + iris.drawn);
            inOrder(iris);
            Batching next = new Batching();
            next.startGroup();
            next.renderer(blend, piece);
            next.endGroup();
            assertSame(piece, next.drawn.get(0), "another entity begins anew");
        }
    }

    /** A see-through piece and an overlay without a see-through pixel, GL_BLEND on for both: on a wearer and on the own arm. */
    @Test
    void aSolidOverlayOnASeeThroughPieceIsDrawnAfterIt() {
        for (boolean entity : new boolean[] {true, false}) {
            Batching iris = new Batching();
            if (entity) iris.startGroup();
            iris.renderer(true, suit, new Solid("cover"));
            if (entity) iris.endGroup();
            assertTrue(!IrisState.solidClass(iris.drawn.get(1)), "drawn with the solid types, before the piece: " + iris.drawn);
            inOrder(iris);
        }
    }

    private static void inOrder(Batching iris) {
        List<RenderType> order = iris.order();
        for (int i = 1; i < iris.drawn.size(); i++)
            assertTrue(order.indexOf(iris.drawn.get(i - 1)) < order.indexOf(iris.drawn.get(i)), "draw " + i + " of " + iris.drawn);
    }
}
