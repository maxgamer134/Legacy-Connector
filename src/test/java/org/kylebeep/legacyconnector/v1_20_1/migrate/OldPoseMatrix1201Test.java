package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** 1.20.1's {@code mulPoseMatrix} multiplied the pose and left the length of the normals alone. */
class OldPoseMatrix1201Test {
    @Test
    void thePoseIsMultipliedAndTheNormalsTurnOnly() {
        Matrix4f turned = new Matrix4f().rotateY(1f).scale(2, 3, -1);
        PoseStack stack = new PoseStack();
        ClientCompat.mulPoseMatrix(stack, turned);
        assertEquals(turned, stack.last().pose());
        assertTrue(new Matrix3f().rotateY(1f).scale(1, 1, -1).equals(stack.last().normal(), 1.0E-5F), stack.last().normal().toString());
    }

    @Test
    void aModsOwnStackIsAsked() {
        int[] asked = new int[1];
        PoseStack own = new PoseStack() {
            @Override
            public void mulPose(Matrix4f m) {   // its mulPoseMatrix, renamed by the loader
                asked[0]++;
                ClientCompat.superMulPoseMatrix(this, m);
            }
        };
        ClientCompat.mulPoseMatrix(own, new Matrix4f().translate(1, 2, 3));
        assertEquals(1, asked[0]);
        assertEquals(2, own.last().pose().m31());
        assertTrue(own.last().normal().equals(new Matrix3f()));
    }
}
