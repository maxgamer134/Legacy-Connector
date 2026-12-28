package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The light of an item in the world keeps its look under a shader pack: it goes to the pack's program for glowing eyes, by the shader of its type
 * (the beacon beam program cut a faint glow into dots, the hand program shaded it away).
 */
class ItemGlowPackTypesTest {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("testmod", "textures/items/blade.png");

    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void itemLightIsDrawnAsGlowingEyes() {
        RenderType type = LegacyRenderTypes.itemGlow(TEXTURE, true, true);
        assertSame(DefaultVertexFormat.NEW_ENTITY, type.format());
        String state = type.toString();
        org.junit.jupiter.api.Assertions.assertTrue(state.contains("legacyconnector_item_glow"), state);
        assertNotSame(type.format(), LegacyRenderTypes.glow(TEXTURE, true, true).format(), "the beacon beam type other light has");
        assertFalse(type.sortOnUpload(), "drawn in the order given");
    }

    @Test
    void theTwoAdditiveFunctionsAndTheDepthTestAreKeptApart() {
        RenderType weighted = LegacyRenderTypes.itemGlow(TEXTURE, true, true);
        assertNotSame(weighted, LegacyRenderTypes.itemGlow(TEXTURE, false, true));
        assertNotSame(weighted, LegacyRenderTypes.itemGlow(TEXTURE, true, false));
        assertSame(weighted, LegacyRenderTypes.itemGlow(TEXTURE, true, true), "one type per state, or nothing is drawn together");
    }

    @Test
    void lightWaitsForTheDeferredPassesByItsProjection() {
        org.joml.Matrix4f world = new org.joml.Matrix4f().perspective(1.2F, 1.7F, 0.05F, 1000), hand = new org.joml.Matrix4f(world).scale(1, 1, 0.125F);
        org.joml.Matrix4f view = new org.joml.Matrix4f();
        var sorting = com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN;
        RenderType type = LegacyRenderTypes.itemGlow(TEXTURE, true, true);
        LateItemGlow.start();
        try {
            var buffer = LateItemGlow.collect(world, view, sorting, type);
            assertSame(buffer, LateItemGlow.collect(new org.joml.Matrix4f(world), new org.joml.Matrix4f(view), sorting, type), "one batch per state");
            assertNotSame(buffer, LateItemGlow.collect(hand, view, sorting, type));
            org.junit.jupiter.api.Assertions.assertEquals(1, LateItemGlow.take(world).size(), "the world's light before the water");
            org.junit.jupiter.api.Assertions.assertEquals(1, LateItemGlow.waiting(), "the hand's after it");
            org.junit.jupiter.api.Assertions.assertEquals(1, LateItemGlow.take(null).size());
        } finally {
            LateItemGlow.newFrame();
        }
        org.junit.jupiter.api.Assertions.assertEquals(0, LateItemGlow.waiting());
    }

    @Test
    void aLevelInTheMiddleOfAnotherKeepsTheOuterLight() {
        org.joml.Matrix4f outer = new org.joml.Matrix4f().perspective(1.2F, 1.7F, 0.05F, 1000), inner = new org.joml.Matrix4f().perspective(1, 1, 0.05F, 500);
        org.joml.Matrix4f view = new org.joml.Matrix4f();
        var sorting = com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN;
        RenderType type = LegacyRenderTypes.itemGlow(TEXTURE, true, true);
        LateItemGlow.newFrame();
        try {
            LateItemGlow.start();
            var before = LateItemGlow.collect(outer, view, sorting, type);
            LateItemGlow.start(); // a second camera's level
            org.junit.jupiter.api.Assertions.assertEquals(0, LateItemGlow.waiting(), "the inner level does not draw the outer one's light");
            LateItemGlow.collect(inner, view, sorting, type);
            org.junit.jupiter.api.Assertions.assertEquals(1, LateItemGlow.end().size());
            assertSame(before, LateItemGlow.collect(outer, view, sorting, type), "the outer level collects on where it was");
            org.junit.jupiter.api.Assertions.assertEquals(1, LateItemGlow.end().size());
            LateItemGlow.start();
            LateItemGlow.collect(outer, view, sorting, type);
            LateItemGlow.start(); // broke off: neither level ended
            LateItemGlow.newFrame();
            org.junit.jupiter.api.Assertions.assertEquals(0, LateItemGlow.waiting(), "nothing is left for the next frame");
            LateItemGlow.start();
            org.junit.jupiter.api.Assertions.assertEquals(0, LateItemGlow.end().size());
        } finally {
            LateItemGlow.newFrame();
        }
    }

    @Test
    void onlyTheItemsOwnGeometryCounts() {
        assertFalse(RenderContext.drawingItem());
        RenderContext.beginItem(new com.mojang.blaze3d.vertex.PoseStack(), type -> null, 0, 0);
        try {
            org.junit.jupiter.api.Assertions.assertTrue(RenderContext.drawingItem(), "an item held by a drawn player, dropped or framed");
        } finally {
            RenderContext.endItem();
        }
        assertFalse(RenderContext.drawingItem(), "what is drawn after it keeps its own programs");
    }

    @Test
    void withoutIrisNoBlockEntityPhaseRuns() {
        assertFalse(org.kylebeep.legacyconnector.compat.IrisState.blockEntityPhase());
    }
}
