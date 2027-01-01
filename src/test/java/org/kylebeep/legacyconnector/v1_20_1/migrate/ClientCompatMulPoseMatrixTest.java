package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** PoseStack.mulPoseMatrix of translated 1.20.1 code: a mod that reads pose.normal() itself keeps normals of the length it had. */
class ClientCompatMulPoseMatrixTest {
    @Test
    void aScalingMatrixKeepsTheNormalsLength() {
        PoseStack pose = new PoseStack();
        ClientCompat.mulPoseMatrix(pose, new Matrix4f().scaling(30.0F, 30.0F, -30.0F));
        Vector3f raw = pose.last().normal().transform(new Vector3f(0.0F, 0.0F, 1.0F));
        assertEquals(1.0F, raw.length(), 1.0E-4F, "normal length");
        assertEquals(-1.0F, raw.z(), 1.0E-4F, "the direction stays 1.21.1's, which its inventory lights expect");
        assertEquals(30.0F, pose.last().pose().m00(), 1.0E-4F);
    }

    @Test
    void unequalSizesKeepTheNormalsLengthToo() {
        PoseStack pose = new PoseStack();
        ClientCompat.mulPoseMatrix(pose, new Matrix4f().rotationZ((float) Math.PI / 2.0F).scale(16.0F, 16.0F, 0.1F));
        Vector3f raw = pose.last().normal().transform(new Vector3f(0.0F, 1.0F, 0.0F));
        assertEquals(1.0F, raw.length(), 1.0E-4F);
        assertEquals(-1.0F, raw.x(), 1.0E-4F, "turned with the matrix");
        assertEquals(1.0F, pose.last().normal().transform(new Vector3f(0.0F, 0.6F, 0.8F)).length(), 1.0E-4F, "a slanted one");
    }

    @Test
    void aFlatteningMatrixLeavesTheNormalsAlone() {
        PoseStack pose = new PoseStack();
        ClientCompat.mulPoseMatrix(pose, new Matrix4f().scaling(1.0F, 1.0F, 0.0F));
        assertEquals(new org.joml.Matrix3f(), pose.last().normal());
        assertEquals(0.0F, pose.last().pose().m22());
    }

    @Test
    void anEarlierNormalScaleIsKept() {
        PoseStack pose = new PoseStack();
        pose.last().normal().scale(0.5F);
        ClientCompat.mulPoseMatrix(pose, new Matrix4f().scaling(16.0F));
        assertEquals(0.5F, pose.last().normal().transform(new Vector3f(0.0F, 1.0F, 0.0F)).length(), 1.0E-4F);
    }
}
