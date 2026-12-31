package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * A block's icon flattened onto a face in the world (Storage Drawers 2.7.0 for 1.8.9; 3.7.10 for 1.10.2, 4.2.10 and 5.3.8 the same). The brightness of each
 * face was measured with fixed-function GL itself (Mesa, compatibility profile), given the matrices, lights and switches read from the mod and the old games.
 */
class GlNormalsTest {
    private static final float[][] FACES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private static void check(float[] measured, PoseStack.Pose pose, SlotLight.Lights lights, boolean rescale) {
        assertTrue(GlNormals.stretched(pose));
        GlNormals gl = GlNormals.of(pose, lights, rescale, false);
        for (int i = 0; i < 6; i++) {
            float[] f = FACES[i];
            Vector3f n = pose.normal().transform(new Vector3f(f[0], f[1], f[2]));
            assertEquals(measured[i], gl.brightness(n.x, n.y, n.z), 0.008F, "face " + i + " by the normal as long as the matrix makes it");
            n.normalize();
            assertEquals(measured[i], gl.brightness(n.x, n.y, n.z), 0.008F, "face " + i + " by the normal of length one");
            assertEquals(measured[i], gl.ofModel(f[0], f[1], f[2]), 0.008F, "face " + i + " by the model's own normal");
        }
    }

    @Test
    void anIconLitByTheGame() {
        PoseStack p = new PoseStack();
        p.mulPose(Axis.ZP.rotationDegrees(180));
        p.mulPose(Axis.YP.rotationDegrees(180));
        p.scale(0.0625F, 0.0625F, -1.0E-5F);
        p.scale(0.5F, 0.5F, 1);
        p.scale(1, 1, -1);
        p.scale(20, 20, 20);
        p.mulPose(Axis.XP.rotationDegrees(210));
        p.mulPose(Axis.YP.rotationDegrees(-135));
        check(new float[] {0.68F, 0.68F, 0.74F, 0.74F, 0.74F, 0.74F}, p.last(), SlotLight.WORLD, true);
    }

    @Test
    void anIconUnderTheModsOwnLights() {
        PoseStack p = new PoseStack();
        p.mulPose(Axis.YP.rotationDegrees(180));
        p.scale(0.0625F, -0.0625F, 1.0E-5F);
        p.scale(0.5F, 0.5F, 1);
        p.pushPose();
        p.scale(2.6F, 2.6F, 1);
        p.mulPose(Axis.YP.rotationDegrees(171.6F));
        p.mulPose(Axis.XP.rotationDegrees(84.9F));
        SlotLight.Lights own = SlotLight.Lights.under(p.last().pose());
        p.popPose();
        p.scale(16, -16, 16);
        p.mulPose(Axis.XP.rotationDegrees(30));
        p.mulPose(Axis.YP.rotationDegrees(225));
        p.scale(0.625F, 0.625F, 0.625F);
        check(new float[] {1.00F, 1.00F, 0.42F, 0.96F, 1.00F, 0.64F}, p.last(), own, false);
        check(new float[] {0.40F, 0.40F, 0.40F, 0.40F, 0.40F, 0.40F}, p.last(), own, true);
        check(new float[] {0.68F, 0.68F, 0.74F, 0.74F, 0.74F, 0.74F}, p.last(), SlotLight.WORLD, true);
    }

    /**
     * 1.7.10 (Thermal Expansion 4.1.5's Cache, CoFHCore's renderItemOnBlockSide): GL_RESCALE_NORMAL is off, the lights are the slot's, set under the flattened
     * matrix. The values are worked out apart from this code, from the matrices read in the mods and in ForgeHooksClient.renderInventoryItem. Order: the three
     * faces turned away and the three seen (top, front left, front right) in turns.
     */
    @Test
    void aBlocksIconOf1710() {
        check1710(1 / 128F, new float[] {0.40F, 1.00F, 1.00F, 1.00F, 1.00F, 1.00F}, new float[] {0.40F, 0.642F, 0.475F, 0.47F, 0.47F, 0.41F});
        check1710(1 / 32F, new float[] {0.40F, 1.00F, 1.00F, 1.00F, 1.00F, 0.564F}, new float[] {0.40F, 0.462F, 0.419F, 0.418F, 0.418F, 0.403F});
    }

    private static void check1710(float scale, float[] plain, float[] rescaled) {
        PoseStack p = new PoseStack();
        p.scale(scale, scale, -1 / 1024F);
        p.mulPose(Axis.ZP.rotationDegrees(180));
        SlotLight.Lights own = SlotLight.Lights.underGui(p.last().pose());
        p.scale(10, 10, 10);
        p.scale(1, 1, -1);
        p.mulPose(Axis.XP.rotationDegrees(210));
        p.mulPose(Axis.YP.rotationDegrees(-45));
        check(plain, p.last(), own, false);
        check(rescaled, p.last(), own, true);
    }

    /** In the Nether today's two lights stand opposite each other, the old ones did not: every old brightness still has a normal that takes it. */
    @Test
    void theNethersLightsGiveTheOldBrightnessToo() {
        Vector3f up = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), down = new Vector3f(-0.2F, -1.0F, 0.7F).normalize();
        Vector3f[] shader = com.mojang.blaze3d.systems.RenderSystem.shaderLightDirections;
        Vector3f before0 = shader[0], before1 = shader[1];
        shader[0] = up;
        shader[1] = down;
        try {
            SlotLight light = SlotLight.inWorld();
            assertNotNull(light);
            for (float asked : new float[] {0.40F, 0.42F, 0.64F, 0.68F, 0.74F, 1.00F}) {
                Vector3f got = new Vector3f();
                light.put(new Normals(got), asked);
                assertEquals(asked, SlotLight.brightness(up, down, got.x, got.y, got.z), 0.002F);
            }
        } finally {
            shader[0] = before0;
            shader[1] = before1;
        }
    }

    private record Normals(Vector3f got) implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { got.set(x, y, z); return this; }
    }

    @Test
    void aMatrixScaledAlikeIsLeftAlone() {
        PoseStack p = new PoseStack();
        p.translate(3, 4, 5);
        p.scale(16, -16, 16);
        p.mulPose(Axis.XP.rotationDegrees(30));
        p.mulPose(Axis.YP.rotationDegrees(225));
        assertFalse(GlNormals.stretched(p.last()));
    }
}
