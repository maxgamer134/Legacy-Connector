package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The length 1.20.1 gave a normal under a scale with unequal factors, which a mod's own {@code normal(Matrix3f, ...)} relies on. */
class ClientCompatScaleNormalTest {
    private static float length(float x, float y, float z, Vector3f normal) {
        PoseStack stack = new PoseStack();
        ClientCompat.scale(stack, x, y, z);
        return stack.last().normal().transform(normal, new Vector3f()).length();
    }

    @Test
    void unequalFactorsKeepTheOldLength() {
        // 1.20.1: cbrt(3 * 3 * 1) / 3 along y
        assertEquals((float) Math.cbrt(9.0) / 3.0F, length(3.0F, 3.0F, 1.0F, new Vector3f(0.0F, 1.0F, 0.0F)), 1.0E-5F);
        assertEquals((float) Math.cbrt(9.0), length(3.0F, 3.0F, 1.0F, new Vector3f(0.0F, 0.0F, 1.0F)), 1.0E-5F);
    }

    @Test
    void equalSizesStayUnit() {
        assertEquals(1.0F, length(3.0F, 3.0F, 3.0F, new Vector3f(0.0F, 1.0F, 0.0F)), 1.0E-5F);
        assertEquals(1.0F, length(3.0F, -3.0F, 3.0F, new Vector3f(0.0F, 1.0F, 0.0F)), 1.0E-5F);
    }

    @Test
    void aFlatScaleKeepsTheMatrixAsItWas() {
        PoseStack stack = new PoseStack();
        ClientCompat.scale(stack, 1.0F, 1.0F, 0.0F);
        PoseStack plain = new PoseStack();
        plain.scale(1.0F, 1.0F, 0.0F);
        assertEquals(plain.last().normal(), stack.last().normal());
    }
}
