package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A display list called under a texture matrix (The Betweenlands' rift, a picture turned and sized on a sky dome, #316) may be drawn from a copy while the matrix stays. */
class ListUnderTextureMatrixTest {
    private static final int GL_TEXTURE = 5890, GL_MODELVIEW = 5888;
    private Object renderThread;

    private static java.lang.reflect.Field renderThreadField() throws Exception {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    @BeforeEach
    void drawInAWorld() throws Exception {
        renderThread = renderThreadField().get(null);
        renderThreadField().set(null, Thread.currentThread());
        RenderContext.beginWorld(new PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
        RenderContext.matrixMode(GL_TEXTURE);
        RenderContext.push();
        RenderContext.matrixMode(GL_MODELVIEW);
    }

    @AfterEach
    void done() throws Exception {
        try {
            RenderContext.matrixMode(GL_TEXTURE);
            RenderContext.pop();
            RenderContext.matrixMode(GL_MODELVIEW);
            renderThreadField().set(null, renderThread); // the end of a frame sets real GL state on that thread, and there is no context
            RenderContext.end();
        } finally {
            renderThreadField().set(null, renderThread);
        }
    }

    private static void moveTexture(float x) {
        RenderContext.matrixMode(GL_TEXTURE);
        RenderContext.translate(x, 0, 0);
        RenderContext.matrixMode(GL_MODELVIEW);
    }

    @Test
    void theStateOfACopyHoldsTheMatrix() {
        assertNull(RenderContext.textureMatrixOfCorners());
        RenderContext.BakeState plain = RenderContext.bakeState();
        assertNotNull(plain);
        moveTexture(0.5F);
        assertNull(RenderContext.bakeState(), "a list's ordinary copies know no matrix");
        RenderContext.BakeState moved = RenderContext.bakeState(true);
        assertNotNull(moved);
        assertEquals(new Matrix4f().translation(0.5F, 0, 0), moved.textureMatrix());
        assertNotEquals(plain, moved);
        assertEquals(moved, RenderContext.bakeState(true));
        assertEquals(moved.textureMatrix(), RenderContext.without(moved, true, true).textureMatrix());
        moveTexture(0.25F);
        assertEquals(new Matrix4f().translation(0.5F, 0, 0), moved.textureMatrix(), "moves of the caller do not reach the copy's");
        assertNotEquals(moved, RenderContext.bakeState(true));
    }

    @Test
    void aListThatLeavesAnotherTextureMatrixIsNotKept() {
        RenderContext.BakeState before = RenderContext.bakeState(true);
        RenderContext.BakeRun run = RenderContext.beginBake(type -> null, null);
        moveTexture(0.5F);
        assertFalse(RenderContext.bakeStateIs(before, false, false));
        RenderContext.endBake(run, before);
        assertNull(RenderContext.textureMatrixOfCorners(), "it ran only to be recorded");

        moveTexture(0.5F);
        before = RenderContext.bakeState(true);
        run = RenderContext.beginBake(type -> null, null);
        RenderContext.matrixMode(GL_TEXTURE);
        RenderContext.push();
        RenderContext.loadIdentity();
        RenderContext.matrixMode(GL_MODELVIEW);
        assertFalse(RenderContext.bakeStateIs(before, false, false));
        RenderContext.endBake(run, before);
        assertEquals(new Matrix4f().translation(0.5F, 0, 0), RenderContext.textureMatrixOfCorners());
    }

    @Test
    void aListThatMovesItBackIsKept() {
        moveTexture(0.7F);
        RenderContext.BakeState before = RenderContext.bakeState(true);
        RenderContext.BakeRun run = RenderContext.beginBake(type -> null, null);
        moveTexture(0.1F);
        moveTexture(0.2F);
        moveTexture(-0.3F);
        assertTrue(RenderContext.bakeStateIs(before, false, false), RenderContext.bakeStateDiff(before));
        RenderContext.endBake(run, before);
        assertEquals(before, RenderContext.bakeState(true));
    }

    private static final int FRAMES = KeptDraw.SteadyMatrices.FRAMES;

    private static Matrix4f at(float x) {
        return new Matrix4f().translation(x, 0, 0);
    }

    @Test
    void onlyAMatrixThatStaysIsWorthACopy() {
        KeptDraw.SteadyMatrices dome = new KeptDraw.SteadyMatrices(), glint = new KeptDraw.SteadyMatrices();
        for (int frame = 0; frame < 3 * FRAMES; frame++) {
            for (int call = 0; call < 3; call++) assertEquals(frame >= FRAMES, dome.held(at(0.5F), frame), "frame " + frame);
            assertFalse(glint.held(at(frame * 0.01F), frame), "frame " + frame);
        }
    }

    @Test
    void movingOnesDoNotPushOutTheOneThatStays() {
        KeptDraw.SteadyMatrices list = new KeptDraw.SteadyMatrices();
        for (int frame = 0; frame < 2 * FRAMES; frame++) {
            assertEquals(frame >= FRAMES, list.held(at(-1), frame), "frame " + frame);
            for (int i = 0; i < 3; i++) assertFalse(list.held(at(1 + i + frame * 0.01F / 7), frame));
        }
    }

    @Test
    void oneThatWasGoneForAWhileIsNew() {
        KeptDraw.SteadyMatrices list = new KeptDraw.SteadyMatrices();
        for (int frame = 0; frame <= FRAMES; frame++) list.held(at(1), frame);
        assertTrue(list.held(at(1), 2 * FRAMES));
        assertFalse(list.held(at(1), 3 * FRAMES + 1));
        assertFalse(list.held(at(1), 4 * FRAMES));
        assertTrue(list.held(at(1), 4 * FRAMES + 1));
    }

    @Test
    void theMatrixIsRememberedAsItWas() {
        KeptDraw.SteadyMatrices list = new KeptDraw.SteadyMatrices();
        Matrix4f used = at(1);
        list.held(used, 0);
        used.translate(1, 0, 0);
        assertFalse(list.held(used, FRAMES));
        assertTrue(list.held(at(1), FRAMES));
    }
}
