package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A buffer source that batches must be flushed between a legacy renderer's blended and solid types, and only then. */
class DrawOrderTest {
    private static RenderType solid, picture, blended, next;

    @BeforeAll
    static void types() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        solid = RenderType.solid();
        picture = RenderType.cutout();
        blended = RenderType.translucent();
        next = RenderType.cutout();
    }

    private static List<String> flushes(Object... typeAndBlend) {
        List<String> out = new ArrayList<>();
        MultiBufferSource.BufferSource source = MultiBufferSource.immediate(new ByteBufferBuilder(256));
        DrawOrder order = new DrawOrder();
        for (int i = 0; i < typeAndBlend.length; i += 2) {
            RenderType type = (RenderType) typeAndBlend[i];
            int at = i / 2;
            assertSame(type, order.next(type, (Boolean) typeAndBlend[i + 1], source, source, held -> {
                assertSame(source, held);
                out.add("before " + at);
            }));
        }
        order.end();
        return out;
    }

    @Test
    void aSolidPictureOverABlendedBackgroundIsDrawnAfterIt() {
        assertEquals(List.of("before 1"), flushes(blended, true, picture, false));
    }

    @Test
    void whatFollowsKeepsItsPlaceToo() {
        assertEquals(List.of("before 1", "before 2", "before 3"), flushes(blended, true, picture, false, blended, true, solid, false));
    }

    @Test
    void theSameTypeAgainIsNotFlushed() {
        assertEquals(List.of("before 1"), flushes(blended, true, picture, false, picture, false));
    }

    @Test
    void solidThenBlendedIsBatchedAsBefore() {
        assertEquals(List.of(), flushes(solid, false, picture, false, blended, true, RenderType.lightning(), true));
    }

    /** A performance mod's source: it holds every type until it is asked to draw, and then draws the types not marked as sorted first. */
    private static final class Sorting extends MultiBufferSource.BufferSource {
        final java.util.Set<RenderType> held = new java.util.LinkedHashSet<>();
        final List<RenderType> drawn = new ArrayList<>();

        Sorting() {
            super(new ByteBufferBuilder(256), new java.util.LinkedHashMap<>());
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer getBuffer(RenderType type) {
            held.add(type);
            return null;
        }

        @Override
        public void endLastBatch() {
            for (RenderType type : held) if (!type.sortOnUpload()) drawn.add(type);
            for (RenderType type : held) if (type.sortOnUpload()) drawn.add(type);
            held.clear();
        }
    }

    private static final net.minecraft.resources.ResourceLocation SKIN = net.minecraft.resources.ResourceLocation.withDefaultNamespace("skin"),
            SUIT = net.minecraft.resources.ResourceLocation.withDefaultNamespace("suit"), LIGHTS = net.minecraft.resources.ResourceLocation.withDefaultNamespace("lights");

    private static List<RenderType> drawn(RenderType before, boolean blend, RenderType... types) {
        Sorting source = new Sorting();
        source.getBuffer(before); // the game's own renderer, before the old one
        DrawOrder order = new DrawOrder();
        for (RenderType type : types) source.getBuffer(order.next(type, blend, source, source, MultiBufferSource.BufferSource::endLastBatch));
        order.end();
        source.getBuffer(next); // and after it: an item in the hand
        source.endLastBatch();
        return source.drawn;
    }

    /** The see-through suit is not sorted and the skin is: the suit came first, and no skin was drawn behind its depth. */
    @Test
    void aSeeThroughSuitIsDrawnAfterTheSkinUnderIt() {
        RenderType skin = RenderType.entityTranslucent(SKIN), suit = LegacyRenderTypes.armorTranslucent(SUIT), lights = LegacyRenderTypes.armorTranslucent(LIGHTS);
        org.junit.jupiter.api.Assertions.assertTrue(skin.sortOnUpload() && !suit.sortOnUpload());
        assertEquals(List.of(skin, suit, lights, suit, next), drawn(skin, true, suit, lights, suit));
    }

    /** A light is sorted, the item the game draws next is not: the item came first and the light lay over it. */
    @Test
    void whatTheGameDrawsNextComesAfterALight() {
        RenderType skin = RenderType.entityTranslucent(SKIN), light = RenderType.entityTranslucentEmissive(LIGHTS);
        org.junit.jupiter.api.Assertions.assertTrue(light.sortOnUpload() && !next.sortOnUpload());
        assertEquals(List.of(skin, light, next), drawn(skin, true, light));
    }

    /** The same within one renderer: a light, then an item it has the game draw, then the light's type again. */
    @Test
    void anItemTheRendererHasTheGameDrawComesAfterItsLight() {
        RenderType light = RenderType.entityTranslucentEmissive(LIGHTS);
        Sorting source = new Sorting();
        DrawOrder order = new DrawOrder();
        java.util.function.Consumer<RenderType> old = type -> source.getBuffer(order.next(type, true, source, source, MultiBufferSource.BufferSource::endLastBatch));
        old.accept(light);
        order.gameDraws();
        source.getBuffer(next);
        old.accept(light);
        order.gameDraws();
        source.getBuffer(next);
        order.end();
        source.endLastBatch();
        assertEquals(List.of(light, next, light, next), source.drawn);
    }

    /** What does not blend looks the same in any order, and stays in one batch. */
    @Test
    void solidPiecesAreStillCollected() {
        RenderType skin = RenderType.entityTranslucent(SKIN), plates = RenderType.armorCutoutNoCull(SUIT), legs = RenderType.armorCutoutNoCull(LIGHTS);
        assertEquals(List.of(plates, legs, next, skin), drawn(skin, false, plates, legs, plates));
    }
}
