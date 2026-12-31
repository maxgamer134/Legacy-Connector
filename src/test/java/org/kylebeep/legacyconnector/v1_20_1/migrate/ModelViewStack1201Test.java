package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Constructor;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The legacy {@code RenderSystem.getModelViewStack()} mirror moves the 1.21.1 model-view stack once per transform, whichever overload the mod calls. */
class ModelViewStack1201Test {
    private static PoseStack mirror(Matrix4fStack target) throws Exception {
        Class<?> c = Class.forName("org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat$ModelViewStack");
        Constructor<?> k = c.getDeclaredConstructor(Matrix4fStack.class);
        k.setAccessible(true);
        return (PoseStack) k.newInstance(target);
    }

    private static Vector3f origin(Matrix4fStack m) {
        return m.transformPosition(new Vector3f());
    }

    private static void settle(PoseStack stack) throws Exception {
        var m = stack.getClass().getDeclaredMethod("settle");
        m.setAccessible(true);
        m.invoke(stack);
    }

    /** {@code getModelViewStack().last().pose().translate(..)}: 1.20.1 had one matrix, which the next apply took. */
    @Test
    void whatIsDoneToTheMatrixItselfCounts() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        target.translation(5, 0, 0); // the game's own part, which the mod's stack does not know
        PoseStack ps = mirror(target);
        ps.pushPose();
        ps.last().pose().translate(1, 0, 0);
        ps.translate(0.0F, 2.0F, 0.0F);
        assertEquals(new Vector3f(6, 2, 0), origin(target));
        ps.last().pose().translate(0, 0, 3);
        ps.pushPose();
        assertEquals(new Vector3f(6, 2, 3), origin(target));
        ps.last().pose().scale(2);
        ps.popPose();
        assertEquals(new Vector3f(6, 2, 3), origin(target));
        ps.popPose();
        assertEquals(new Vector3f(5, 0, 0), origin(target));
    }

    @Test
    void theLastEditIsTakenBeforeTheMatrixIs() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        PoseStack ps = mirror(target);
        ps.last().pose().translate(4, 5, 6);
        settle(ps);
        assertEquals(new Vector3f(4, 5, 6), origin(target));
        settle(ps);
        assertEquals(new Vector3f(4, 5, 6), origin(target), "once");
    }

    /** A matrix multiplied in is in the target already when the next apply asks for what the mod changed itself. */
    @Test
    void aMultipliedMatrixIsInItOnce() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        PoseStack ps = mirror(target);
        ps.last().pose().translate(1, 0, 0);
        ClientCompat.mulPoseMatrix(ps, new org.joml.Matrix4f().translate(0, 5, 0).scale(2));
        assertEquals(new Vector3f(1, 5, 0), origin(target));
        settle(ps);
        assertEquals(new Vector3f(1, 5, 0), origin(target), "once");
        assertEquals(new Vector3f(3, 5, 0), target.transformPosition(new Vector3f(1, 0, 0)));
        assertEquals(new Vector3f(3, 5, 0), ps.last().pose().transformPosition(new Vector3f(1, 0, 0)));
    }

    @Test
    void aDoubleTranslationMovesTheModelViewOnce() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        PoseStack ps = mirror(target);
        ps.pushPose();
        ps.translate(220.0D, 90.0D, 0.0D);
        assertEquals(new Vector3f(220, 90, 0), origin(target));
        assertEquals(new Vector3f(220, 90, 0), ps.last().pose().transformPosition(new Vector3f()));
        ps.translate(1.0F, 2.0F, 3.0F);
        assertEquals(new Vector3f(221, 92, 3), origin(target));
        ps.popPose();
        assertEquals(new Vector3f(), origin(target));
    }
}
