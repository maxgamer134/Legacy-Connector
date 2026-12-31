package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Lights legacy code puts somewhere itself while it draws a slot icon in the world: the mod's own under a flattened matrix (the values of
 * {@link GlNormalsTest}, measured with fixed-function GL), and the GUI lights, both also where the level's lights are the Nether's.
 */
class PlacedLights1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vector3f L0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), L1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
    private static final float[][] FACES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final float[] OWN = {1.00F, 1.00F, 0.42F, 0.96F, 1.00F, 0.64F}, OWN_RESCALED = {0.40F, 0.40F, 0.40F, 0.40F, 0.40F, 0.40F},
            LEVEL_RESCALED = {0.68F, 0.68F, 0.74F, 0.74F, 0.74F, 0.74F};
    private static final int ALL_BITS = 0xFFFFF, LIGHTING_BIT = 0x40;

    private Vector3f before0, before1;

    @BeforeEach
    void levelLights() {
        before0 = RenderSystem.shaderLightDirections[0];
        before1 = RenderSystem.shaderLightDirections[1];
        light(L0, L1);
    }

    @AfterEach
    void restore() {
        light(before0, before1);
    }

    /** The game's quads are lit on the render thread only; the mod's geometry would build a shader there, a GL call that ends a process without a window. */
    private static VertexConsumer lit(VertexConsumer buffer) {
        try {
            var f = RenderSystem.class.getDeclaredField("renderThread");
            f.setAccessible(true);
            Object before = f.get(null);
            f.set(null, Thread.currentThread());
            try {
                return RenderContext.legacyLit(buffer);
            } finally {
                f.set(null, before);
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void light(Vector3f a, Vector3f b) {
        RenderSystem.shaderLightDirections[0] = a;
        RenderSystem.shaderLightDirections[1] = b;
    }

    private static VertexConsumer recorder(Vector3f normal) {
        return (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("setNormal")) {
                        if (args.length == 4) ((PoseStack.Pose) args[0]).transformNormal((Float) args[1], (Float) args[2], (Float) args[3], normal);
                        else normal.set((Float) args[0], (Float) args[1], (Float) args[2]);
                    }
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
    }

    private static void quad(Vector3f n) {
        LegacyVertices v = new LegacyVertices();
        v.begin(LegacyVertices.GL_QUADS);
        double[][] at = {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}};
        for (double[] c : at) {
            v.normal(n.x, n.y, n.z);
            v.vertex(c[0], c[1], c[2]);
        }
        v.end();
    }

    /** What the shader makes of each face of an icon drawn under the mod's own lights, by the game's quads or by the mod's geometry. */
    private static float[] icon(boolean geometry, boolean rescale, int saved) throws Exception {
        float[] seen = new float[6];
        for (int i = 0; i < 6; i++) {
            Vector3f n = new Vector3f(FACES[i][0], FACES[i][1], FACES[i][2]), out = new Vector3f();
            PoseStack p = new PoseStack();
            VertexConsumer recorder = recorder(out);
            RenderContext.beginWorld(p, type -> recorder, 0, OverlayTexture.NO_OVERLAY);
            try {
                RenderContext.bindTexture(ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
                p.mulPose(Axis.YP.rotationDegrees(180));
                p.scale(0.0625F, -0.0625F, 1.0E-5F);
                p.scale(0.5F, 0.5F, 1);
                if (saved != 0) RenderContext.pushAttrib(saved);
                p.pushPose();
                p.scale(2.6F, 2.6F, 1);
                p.mulPose(Axis.YP.rotationDegrees(171.6F));
                p.mulPose(Axis.XP.rotationDegrees(84.9F));
                RenderContext.standardLights(false);
                p.popPose();
                if (saved != 0) RenderContext.popAttrib();
                RenderContext.setRescaleNormal(rescale);
                p.scale(16, -16, 16);
                p.mulPose(Axis.XP.rotationDegrees(30));
                p.mulPose(Axis.YP.rotationDegrees(225));
                p.scale(0.625F, 0.625F, 0.625F);
                RenderContext.guiItemInWorld(() -> {
                    if (geometry) quad(n);
                    else {
                        Vector3f turned = p.last().normal().transform(n, new Vector3f());
                        lit(recorder).setNormal(turned.x, turned.y, turned.z);
                    }
                });
            } finally {
                RenderContext.end();
            }
            seen[i] = shader(out);
        }
        return seen;
    }

    private static float shader(Vector3f n) {
        return SlotLight.brightness(RenderSystem.shaderLightDirections[0], RenderSystem.shaderLightDirections[1], n.x, n.y, n.z);
    }

    private static void check(float[] expected, float[] seen, String what) {
        for (int i = 0; i < 6; i++) assertEquals(expected[i], seen[i], 0.01F, what + ", face " + i);
    }

    @Test
    void theGamesQuadsTakeTheModsOwnLights() throws Exception {
        check(OWN, icon(false, false, 0), "plain");
        check(OWN_RESCALED, icon(false, true, 0), "rescaled");
    }

    /** An item with a renderer of its own draws its own geometry there. */
    @Test
    void theModsGeometryTakesThemToo() throws Exception {
        check(OWN, icon(true, false, 0), "plain");
        check(OWN_RESCALED, icon(true, true, 0), "rescaled");
    }

    /** GL_LIGHTING_BIT holds where the lights stand: after glPopAttrib they are the level's again. */
    @Test
    void savedAttributesBringTheLevelsLightsBack() throws Exception {
        check(LEVEL_RESCALED, icon(false, true, ALL_BITS), "all");
        check(LEVEL_RESCALED, icon(false, true, LIGHTING_BIT), "lighting");
    }

    /**
     * One buffer, and the matrix changed between two of its faces (the boxes of a model): each face is lit under the matrix it is drawn at. Twice the size
     * halves GL's normal and what the lights add to the 0.4 every face has: 0.564 becomes 0.482.
     */
    @Test
    void theMatrixMayChangeBetweenTwoDraws() throws Exception {
        Vector3f out = new Vector3f(), right = new Vector3f(0, 0, 1);
        PoseStack p = new PoseStack();
        VertexConsumer recorder = recorder(out);
        RenderContext.beginWorld(p, type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.bindTexture(ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
            p.scale(0.03125F, 0.03125F, -9.765625E-4F);
            p.mulPose(Axis.ZP.rotationDegrees(180));
            RenderContext.standardLights(true);
            p.scale(10.0F, 10.0F, 10.0F);
            p.scale(1.0F, 1.0F, -1.0F);
            p.mulPose(Axis.XP.rotationDegrees(210));
            p.mulPose(Axis.YP.rotationDegrees(45));
            VertexConsumer quads = lit(recorder);
            Vector3f n = p.last().normal().transform(right, new Vector3f());
            quads.setNormal(n.x, n.y, n.z);
            assertEquals(0.564F, shader(out), 0.01F, "first");
            p.pushPose();
            p.scale(2.0F, 2.0F, 2.0F);
            n = p.last().normal().transform(right, new Vector3f());
            quads.setNormal(n.x, n.y, n.z);
            assertEquals(0.482F, shader(out), 0.01F, "twice the size");
            p.popPose();
            n = p.last().normal().transform(right, new Vector3f());
            quads.setNormal(n.x, n.y, n.z);
            assertEquals(0.564F, shader(out), 0.01F, "back");
        } finally {
            RenderContext.end();
        }
    }

    /**
     * Today's Nether has two lights opposite each other (Lighting.setupNetherLevel); the old games had only RenderHelper's two, set by
     * enableGUIStandardItemLighting alike in every dimension: an icon under them looks the same there.
     */
    @Test
    void theGuiLightsInTheNether() throws Exception {
        light(L0, new Vector3f(L0).negate());
        Vector3f[] faces = {new Vector3f(0, 1, 0), new Vector3f(-1, 0, 0), new Vector3f(0, 0, 1)};
        float[] expected = {1.0F, 1.0F, 0.564F};
        for (int i = 0; i < 3; i++) {
            Vector3f out = new Vector3f();
            PoseStack p = new PoseStack();
            VertexConsumer recorder = recorder(out);
            RenderContext.beginWorld(p, type -> recorder, 0, OverlayTexture.NO_OVERLAY);
            try {
                RenderContext.bindTexture(ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
                p.scale(0.03125F, 0.03125F, -9.765625E-4F);
                p.mulPose(Axis.ZP.rotationDegrees(180));
                RenderContext.standardLights(true);
                p.translate(8.0F, 8.0F, 8.0F);
                p.scale(10.0F, 10.0F, 10.0F);
                p.scale(1.0F, 1.0F, -1.0F);
                p.mulPose(Axis.XP.rotationDegrees(210));
                p.mulPose(Axis.YP.rotationDegrees(45));
                quad(faces[i]);
            } finally {
                RenderContext.end();
            }
            assertEquals(expected[i], shader(out), 0.01F, "face " + i);
        }
    }
}
