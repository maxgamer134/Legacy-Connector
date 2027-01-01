package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The normals of a pose a whole matrix is put into (glLoadMatrix, glMultMatrix). GL kept no matrix for them: it took the inverse transpose of the
 * model-view at each draw. A pose holds one of its own, which has to follow every change of the matrix.
 */
public final class NormalMatrices {
    private NormalMatrices() {}

    /** {@code matrix} in place of the current one. */
    public static void load(PoseStack stack, Matrix4f matrix) {
        stack.setIdentity();
        stack.mulPose(matrix); // the inverse transpose
        Matrix3f normal = stack.last().normal();
        if (normal.isFinite()) even(normal);
        else normal.identity(); // flattened: no inverse
    }

    /** {@code matrix} multiplied onto the current one. The normals go on from those the pose has: the game's own way would work them out from the pose. */
    public static void multiply(PoseStack stack, Matrix4f matrix) {
        Matrix3f before = new Matrix3f(stack.last().normal());
        stack.mulPose(matrix);
        Matrix3f turned = new Matrix3f(matrix).invert().transpose();
        stack.last().normal().set(turned.isFinite() ? before.mul(even(turned)) : before);
    }

    /** Without the size of the matrix, as after PoseStack.scale: one size on all sides leaves the normals as long as they are. */
    private static Matrix3f even(Matrix3f normal) {
        float size = (float) Math.cbrt(Math.abs(normal.determinant()));
        return size > 0 && Float.isFinite(size) ? normal.scale(1 / size) : normal;
    }
}
