package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BiConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The normal of a face stays upright on the face, whatever whole matrix a mod loads or multiplies, as GL worked it out from the model-view. */
class NormalMatricesTest {
    private static final float TURN = (float) Math.toRadians(50);

    /** Three corners of a slanted face through the pose; its normal through the pose must stand on it, on the same side, with length one. */
    private static void stands(PoseStack stack, Matrix4f whole) {
        Vector3f a = new Vector3f(1, 0, 0), b = new Vector3f(0, 2, 0), c = new Vector3f(0, 0, 3);
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
        Vector3f above = new Vector3f(a).add(n);
        for (Vector3f v : new Vector3f[] {a, b, c, above}) stack.last().pose().transformPosition(v);
        Vector3f turned = stack.last().transformNormal(n.x, n.y, n.z, new Vector3f());
        assertEquals(1, turned.length(), 1e-4, "length under " + whole);
        assertEquals(0, turned.dot(new Vector3f(b).sub(a).normalize()), 1e-4, "on the face under " + whole);
        assertEquals(0, turned.dot(new Vector3f(c).sub(a).normalize()), 1e-4, "on the face under " + whole);
        assertEquals(1, Math.signum(turned.dot(new Vector3f(above).sub(a))), "side under " + whole);
    }

    private static Matrix4f[] matrices() {
        return new Matrix4f[] {
            new Matrix4f().translation(3, 4, 5),
            new Matrix4f().rotationY((float) Math.PI),
            new Matrix4f().translation(1, 2, 3).rotateXYZ(TURN, 1, 2),
            new Matrix4f().rotationX(TURN).scale(0.1F),
            new Matrix4f().rotationX(TURN).scale(4),
            new Matrix4f().rotationZ(TURN).scale(1, 0.25F, 3),
            new Matrix4f().rotationZ(TURN).scale(-1, 1, 1),
            new Matrix4f().rotationZ(TURN).scale(-3, -3, -3),
            new Matrix4f().rotationY(TURN).scale(2, -0.5F, 1)};
    }

    private static void all(BiConsumer<PoseStack, Matrix4f> put) {
        for (Matrix4f m : matrices()) {
            // as a mod's buffer brings it: sixteen numbers, nothing known about them
            Matrix4f read = new Matrix4f().set(m.get(new float[16]));
            PoseStack stack = new PoseStack();
            stack.mulPose(new org.joml.Quaternionf().rotationXYZ(0.3F, 0.2F, 0.1F));
            put.accept(stack, read);
            stands(stack, m);
            // the mod goes on from there
            stack.mulPose(new org.joml.Quaternionf().rotationY(1));
            stack.scale(-1, -1, 1);
            stands(stack, m);
        }
    }

    @Test
    void aLoadedMatrixBringsItsNormals() {
        all(NormalMatrices::load);
    }

    @Test
    void aMultipliedMatrixTurnsTheNormals() {
        all(NormalMatrices::multiply);
    }

    @Test
    void popGivesBackTheNormalsBeforeTheLoad() {
        PoseStack stack = new PoseStack();
        stack.mulPose(new org.joml.Quaternionf().rotationX(TURN));
        Vector3f before = stack.last().transformNormal(0, 1, 0, new Vector3f());
        stack.pushPose();
        NormalMatrices.load(stack, new Matrix4f().rotationZ(2).scale(1, 5, 1));
        stack.popPose();
        assertEquals(0, before.distance(stack.last().transformNormal(0, 1, 0, new Vector3f())), 1e-6);
    }

    /** What a mod reads, turns away from and loads again: the normals from before, also where the matrix alone is used (captured geometry). */
    @Test
    void aMatrixReadAndLoadedAgainGivesTheNormalsBefore() {
        PoseStack stack = new PoseStack();
        stack.mulPose(new org.joml.Quaternionf().rotationXYZ(2, 1, 0.5F));
        stack.scale(-0.4F, -0.4F, 0.4F);
        Vector3f before = stack.last().normal().transform(new Vector3f(0.6F, 0, 0.8F));
        float[] read = stack.last().pose().get(new float[16]);
        stack.pushPose();
        stack.mulPose(new org.joml.Quaternionf().rotationY(2));
        NormalMatrices.load(stack, new Matrix4f().set(read));
        assertEquals(0, before.distance(stack.last().normal().transform(new Vector3f(0.6F, 0, 0.8F))), 1e-4);
        NormalMatrices.load(stack, new Matrix4f());
        assertEquals(0, new Vector3f(0.6F, 0, 0.8F).distance(stack.last().normal().transform(new Vector3f(0.6F, 0, 0.8F))), 1e-6);
    }

    /** A matrix that presses the drawing flat has no inverse: the normals stay numbers. */
    @Test
    void aFlatMatrixLeavesUsableNormals() {
        Matrix4f flat = new Matrix4f().scaling(1, 1, 0);
        PoseStack loaded = new PoseStack(), multiplied = new PoseStack();
        NormalMatrices.load(loaded, flat);
        NormalMatrices.multiply(multiplied, flat);
        for (PoseStack stack : new PoseStack[] {loaded, multiplied}) {
            assertEquals(0, new Vector3f(0, 0, 1).distance(stack.last().transformNormal(0, 0, 1, new Vector3f())), 1e-6);
        }
    }
}
