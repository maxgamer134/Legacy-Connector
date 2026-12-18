package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Constructor;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The legacy {@code RenderSystem.getModelViewStack()} mirror moves the 1.21.1 model-view stack once per transform, whichever overload the mod calls. */
class ModelViewStack1201Test {
    private static PoseStack mirror(Matrix4fStack target) throws Exception {
        Class<?> c = Class.forName("org.kylepitcock.legacyconnector.v1_20_1.migrate.ClientCompat$ModelViewStack");
        Constructor<?> k = c.getDeclaredConstructor(Matrix4fStack.class);
        k.setAccessible(true);
        return (PoseStack) k.newInstance(target);
    }

    private static Vector3f origin(Matrix4fStack m) {
        return m.transformPosition(new Vector3f());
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
