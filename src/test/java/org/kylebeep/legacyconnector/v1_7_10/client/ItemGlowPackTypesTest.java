package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The light of an item in the world keeps its look under a shader pack: it goes to the pack's program for glowing eyes, by the shader of its type
 * (the beacon beam program cut a faint glow into dots, the hand program shaded it away).
 */
class ItemGlowPackTypesTest {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("testmod", "textures/items/blade.png");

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
    void lightOfMobsAndBlockEntitiesIsDrawnAsGlowingEyesWhereItCan() {
        org.junit.jupiter.api.Assertions.assertTrue(RenderContext.eyesProgram(false, false), "a mob's, in its own turn");
        org.junit.jupiter.api.Assertions.assertTrue(RenderContext.eyesProgram(true, true), "a block entity's, once it has waited");
        assertFalse(RenderContext.eyesProgram(false, true), "at once among block entities the eyes shader is the lit block program");
    }

    /** 15728880 is what a mod hands the lightmap for a glowing part: 240 for the block light, 240 for the sky's. */
    @Test
    void aBlendedPartHeldAtFullLightShines() {
        org.junit.jupiter.api.Assertions.assertTrue(RenderContext.shines(true, false, true, 15728880));
        org.junit.jupiter.api.Assertions.assertTrue(RenderContext.shines(true, false, false, -1), "the lightmap switched off");
        assertFalse(RenderContext.shines(true, true, true, 15728880), "shaded by GL lighting: a surface");
        assertFalse(RenderContext.shines(true, false, true, 15728640), "full sky light alone is the day's");
        assertFalse(RenderContext.shines(true, false, true, -1), "the light of its place");
        assertFalse(RenderContext.shines(false, false, true, 15728880), "nothing blended");
    }

    @Test
    void itIsBlendedByItsAlphaAndKeepsItsPlaceBeforeTheBody() {
        RenderType worn = LegacyRenderTypes.shining(TEXTURE, true), part = LegacyRenderTypes.shining(TEXTURE, false);
        org.junit.jupiter.api.Assertions.assertTrue(worn.toString().contains("translucent_transparency"), worn.toString());
        org.junit.jupiter.api.Assertions.assertTrue(worn.toString().contains("view_offset_z_layering"), worn.toString());
        assertFalse(part.toString().contains("view_offset_z_layering"), part.toString());
        assertSame(worn, LegacyRenderTypes.shining(TEXTURE, true));
        assertFalse(worn.sortOnUpload(), "drawn in the model's order");
    }

    @Test
    void onlyLightOfTheLevelItselfWaits() {
        org.joml.Matrix4f world = new org.joml.Matrix4f().perspective(1.2F, 1.7F, 0.05F, 1000), picture = new org.joml.Matrix4f().ortho(0, 64, 64, 0, -1, 1);
        org.joml.Matrix4f second = new org.joml.Matrix4f().perspective(1, 1, 0.05F, 500);
        LateItemGlow.newFrame();
        try {
            assertFalse(LateItemGlow.waits(world), "no level is drawn");
            LateItemGlow.start(world);
            org.junit.jupiter.api.Assertions.assertTrue(LateItemGlow.waits(new org.joml.Matrix4f(world)));
            assertFalse(LateItemGlow.waits(picture), "a picture a mod draws in the middle of the level");
            LateItemGlow.start(second);
            assertFalse(LateItemGlow.waits(world), "a second camera's level has its own projection");
            org.junit.jupiter.api.Assertions.assertTrue(LateItemGlow.waits(second));
            LateItemGlow.end();
            org.junit.jupiter.api.Assertions.assertTrue(LateItemGlow.waits(world), "the outer level goes on");
            LateItemGlow.end();
            assertFalse(LateItemGlow.waits(world), "after the level light is drawn at once");
        } finally {
            LateItemGlow.newFrame();
        }
    }

    @Test
    void additiveSkyStaysAdditiveUnderAPack() {
        assertSame(LegacyRenderTypes.skyTexturedAdditive(TEXTURE, false), RenderContext.packSky(TEXTURE, true, true, true, false), "GL_ONE, GL_ONE");
        assertSame(LegacyRenderTypes.skyTexturedAdditive(TEXTURE, true), RenderContext.packSky(TEXTURE, true, true, true, true), "GL_SRC_ALPHA, GL_ONE");
        assertSame(LegacyRenderTypes.skyUntexturedAdditive(true), RenderContext.packSky(TEXTURE, false, true, true, true));
        assertSame(LegacyRenderTypes.skyTextured(TEXTURE, true), RenderContext.packSky(TEXTURE, true, true, false, false));
        assertSame(LegacyRenderTypes.skyTextured(TEXTURE, false), RenderContext.packSky(TEXTURE, true, false, true, false), "blending off: no blending whatever the function");
        assertSame(LegacyRenderTypes.skyUntextured(), RenderContext.packSky(TEXTURE, false, true, false, false));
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
