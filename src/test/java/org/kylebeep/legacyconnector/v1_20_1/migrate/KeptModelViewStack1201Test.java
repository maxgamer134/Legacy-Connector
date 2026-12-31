package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A model-view stack a mod keeps while the game goes on moving its own: up to 1.20.1 they were one. */
class KeptModelViewStack1201Test {
    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    private Object otherRenderThread;
    private PoseStack kept;

    @BeforeEach
    void aModAsksForTheStack() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.GameForTests.boot();
        otherRenderThread = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        RenderSystem.getModelViewStack().pushMatrix().identity();
        kept = ClientCompat.getModelViewStack();
    }

    @AfterEach
    void back() throws ReflectiveOperationException {
        RenderSystem.getModelViewStack().popMatrix();
        ClientCompat.getModelViewStack();
        renderThread().set(null, otherRenderThread);
    }

    private static Matrix4f real() {
        return new Matrix4f(RenderSystem.getModelViewStack());
    }

    @Test
    void itShowsWhereTheGameIsNow() {
        RenderSystem.getModelViewStack().translate(0, 0, -11000);
        assertEquals(new Matrix4f().translation(0, 0, -11000), kept.last().pose());
        RenderSystem.getModelViewStack().pushMatrix().scale(2);
        assertEquals(new Matrix4f().translation(0, 0, -11000).scale(2), kept.last().pose());
        RenderSystem.getModelViewStack().popMatrix();
        assertEquals(new Matrix4f().translation(0, 0, -11000), kept.last().pose());
    }

    @Test
    void anEditAfterTheGamesMoveCounts() {
        RenderSystem.getModelViewStack().translate(0, 0, -11000);
        kept.last().pose().translate(5, 0, 0);
        ClientCompat.settleModelView();
        assertEquals(new Matrix4f().translation(5, 0, -11000), real());
        assertEquals(real(), kept.last().pose());
        ClientCompat.settleModelView();
        assertEquals(new Matrix4f().translation(5, 0, -11000), real(), "once");
    }

    /** A matrix taken before the game's move shows it from the game's next apply on. */
    @Test
    void aKeptMatrixFollowsWhenTheGameAppliesItsOwn() {
        Matrix4f matrix = kept.last().pose();
        RenderSystem.getModelViewStack().translate(1, 2, 3);
        ClientCompat.settleModelView();
        assertEquals(new Matrix4f().translation(1, 2, 3), matrix);
        assertSame(matrix, kept.last().pose());
    }

    @Test
    void aMatrixMultipliedInAfterAnEditKeepsBoth() {
        kept.last().pose().translate(1, 0, 0);
        ClientCompat.mulPoseMatrix(kept, new Matrix4f().translation(0, 2, 0));
        assertEquals(new Matrix4f().translation(1, 2, 0), real());
        assertEquals(real(), kept.last().pose());
        kept.last().pose().translate(0, 0, 3);
        ClientCompat.settleModelView();
        assertEquals(new Matrix4f().translation(1, 2, 3), real());
    }
}
