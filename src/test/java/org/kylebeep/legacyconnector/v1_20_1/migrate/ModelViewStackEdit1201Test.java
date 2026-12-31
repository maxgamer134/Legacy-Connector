package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.junit.jupiter.api.Test;

/** A mod that writes the model view stack's top matrix itself ({@code getModelViewStack().last().pose().identity()}) moves the real one. */
class ModelViewStackEdit1201Test {
    private static PoseStack mirror(Matrix4fStack target) throws Exception {
        Class<?> c = Class.forName("org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat$ModelViewStack");
        Constructor<?> k = c.getDeclaredConstructor(Matrix4fStack.class);
        k.setAccessible(true);
        return (PoseStack) k.newInstance(target);
    }

    /** What ClientCompat.getModelViewStack and applyModelViewMatrix do around the singleton. */
    private static void call(PoseStack stack, String name) throws Exception {
        Method m = stack.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(stack);
    }

    @Test
    void anIdentityWrittenIntoTheTopReachesTheRealStack() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        target.translate(0.0F, 0.0F, -2000.0F);
        PoseStack stack = mirror(target);
        call(stack, "sync");
        stack.pushPose();
        call(stack, "sync");
        stack.last().pose().identity();
        call(stack, "flush");
        assertEquals(0.0F, target.m32(), "identity applied");
        stack.popPose();
        assertEquals(-2000.0F, target.m32(), "popped");
    }

    @Test
    void anEditOfALevelTheGameHasLeftIsForgotten() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        PoseStack stack = mirror(target);
        target.pushMatrix();
        target.translate(0.0F, 0.0F, -2000.0F);
        call(stack, "sync");
        stack.last().pose().translate(7.0F, 0.0F, 0.0F);
        target.popMatrix();
        call(stack, "flush");
        assertEquals(new Matrix4f(), new Matrix4f(target), "the level below stays");
        target.translate(0.0F, 0.0F, -2000.0F);
        call(stack, "flush");
        assertEquals(0.0F, target.m30(), "nor does it come back when the matrix looks the same again");
        assertEquals(-2000.0F, target.m32());
    }

    @Test
    void anUntouchedTopWritesNothingBack() throws Exception {
        Matrix4fStack target = new Matrix4fStack(4);
        PoseStack stack = mirror(target);
        call(stack, "sync");
        target.translate(5.0F, 0.0F, 0.0F);
        call(stack, "flush");
        assertEquals(5.0F, target.m30(), "the game's own move stays");
        call(stack, "sync");
        assertEquals(new Matrix4f().translation(5.0F, 0.0F, 0.0F).m30(), stack.last().pose().m30());
    }
}
