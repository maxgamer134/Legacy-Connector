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
 * A tile entity renderer draws a slot icon flat on a block's face: z scaled by -1/1024, then the GUI lights. GL, with neither GL_NORMALIZE nor
 * GL_RESCALE_NORMAL, lit the faces by the inverse transpose of that matrix at whatever length it gave: two faces full, the third 0.564.
 */
class WorldGuiLights1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The level's two lights, which the shader has while the world is drawn. */
    private static final Vector3f L0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), L1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
    private Vector3f before0, before1;

    @BeforeEach
    void levelLights() {
        before0 = RenderSystem.shaderLightDirections[0];
        before1 = RenderSystem.shaderLightDirections[1];
        RenderSystem.shaderLightDirections[0] = new Vector3f(L0);
        RenderSystem.shaderLightDirections[1] = new Vector3f(L1);
    }

    @AfterEach
    void restore() {
        RenderSystem.shaderLightDirections[0] = before0;
        RenderSystem.shaderLightDirections[1] = before1;
    }

    private static final Vector3f TOP = new Vector3f(0, 1, 0), WEST = new Vector3f(-1, 0, 0), SOUTH = new Vector3f(0, 0, 1),
            EAST = new Vector3f(1, 0, 0), NORTH = new Vector3f(0, 0, -1);

    /** The last normal written; one given with a pose is turned as the game turns it. */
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

    /** What the level's shader makes of a normal. */
    private static float shader(Vector3f n) {
        return SlotLight.brightness(L0, L1, n.x, n.y, n.z);
    }

    /** A tile entity renderer's transform onto a block's face, up to the lights. */
    private static void face(PoseStack pose) {
        pose.scale(0.03125F, 0.03125F, -9.765625E-4F);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
    }

    /** 1.7.10 RenderItem's block transform. */
    private static void legacyBlock(PoseStack pose) {
        pose.translate(8.0F, 8.0F, 8.0F);
        pose.scale(10.0F, 10.0F, 10.0F);
        pose.scale(1.0F, 1.0F, -1.0F);
        pose.mulPose(Axis.XP.rotationDegrees(210));
        pose.mulPose(Axis.YP.rotationDegrees(45));
    }

    /** A quad of the mod's own geometry. */
    private static float emitted(boolean gui, Vector3f n) {
        return emitted(gui, 0, n);
    }

    /** The same after the renderer's lights were set between glPushAttrib({@code saved}) and glPopAttrib; 0: without the two. */
    private static float emitted(boolean gui, int saved, Vector3f n) {
        Vector3f out = new Vector3f();
        PoseStack pose = new PoseStack();
        VertexConsumer recorder = recorder(out);
        RenderContext.beginWorld(pose, type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.bindTexture(ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
            face(pose);
            if (saved != 0) RenderContext.pushAttrib(saved);
            RenderContext.standardLights(gui);
            if (saved != 0) RenderContext.popAttrib();
            legacyBlock(pose);
            LegacyVertices v = new LegacyVertices();
            v.begin(LegacyVertices.GL_QUADS);
            double[][] at = {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}};
            for (double[] c : at) {
                v.normal(n.x, n.y, n.z);
                v.vertex(c[0], c[1], c[2]);
            }
            v.end();
        } finally {
            RenderContext.end();
        }
        return shader(out);
    }

    /** A normal as the game's own quads and boxes bring it: already turned, at the game's own length (baked normals) or at length one. */
    private static float modelQuad(Vector3f n, boolean unit, boolean rescale) {
        Vector3f out = new Vector3f();
        PoseStack pose = new PoseStack();
        VertexConsumer recorder = recorder(out);
        RenderContext.beginWorld(pose, type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.bindTexture(ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
            face(pose);
            RenderContext.standardLights(true);
            RenderContext.setRescaleNormal(rescale);
            pose.translate(8.0F, 8.0F, 8.5F);
            pose.scale(16.0F, -16.0F, 16.0F);
            pose.mulPose(Axis.XP.rotationDegrees(30));
            pose.mulPose(Axis.YP.rotationDegrees(225));
            pose.scale(0.625F, 0.625F, 0.625F);
            VertexConsumer quads = RenderContext.modelBuffer();
            Vector3f turned = pose.last().normal().transform(n, new Vector3f());
            if (unit) turned.normalize();
            quads.setNormal(turned.x, turned.y, turned.z);
        } finally {
            RenderContext.end();
        }
        return shader(out);
    }

    @Test
    void legacyGeometryTakesTheGuiLightsAsGlDid() {
        assertEquals(1.0F, emitted(true, TOP), 0.01F, "top");
        assertEquals(1.0F, emitted(true, WEST), 0.01F, "left");
        assertEquals(0.564F, emitted(true, SOUTH), 0.01F, "right");
    }

    @Test
    void theGamesItemQuadsTakeThemToo() {
        for (boolean unit : new boolean[] {false, true}) {
            assertEquals(1.0F, modelQuad(TOP, unit, false), 0.01F, "top");
            assertEquals(1.0F, modelQuad(EAST, unit, false), 0.01F, "left");
            assertEquals(0.564F, modelQuad(NORTH, unit, false), 0.01F, "right");
        }
    }

    /** 1.12.2's renderItemModelIntoGUI had GL_RESCALE_NORMAL on. */
    @Test
    void rescaledNormals() {
        assertEquals(0.462F, modelQuad(TOP, false, true), 0.01F, "top");
        assertEquals(0.418F, modelQuad(EAST, false, true), 0.01F, "left");
        assertEquals(0.403F, modelQuad(NORTH, false, true), 0.01F, "right");
    }

    /** The standard lights in the world are the level's: entities and tile entities that switch them on are lit as before. */
    @Test
    void standardLightsInTheWorldChangeNothing() {
        PoseStack expected = new PoseStack();
        face(expected);
        legacyBlock(expected);
        for (Vector3f n : new Vector3f[] {TOP, WEST, SOUTH}) {
            assertEquals(shader(expected.last().transformNormal(n.x, n.y, n.z, new Vector3f())), emitted(false, n), 0.01F, n.toString());
        }
    }

    private static final int LIGHTING_BIT = 0x40, TRANSFORM_BIT = 0x1000, ENABLE_BIT = 0x2000, ALL_BITS = 0xFFFFF;

    /** Where the lights stand is GL_LIGHTING_BIT state: a renderer that saves it draws the rest under the level's lights again. */
    @Test
    void savedAttributesBringTheLevelsLightsBack() {
        for (Vector3f n : new Vector3f[] {TOP, WEST, SOUTH}) {
            assertEquals(emitted(false, n), emitted(true, ALL_BITS, n), 0.01F, "all, " + n);
            assertEquals(emitted(false, n), emitted(true, LIGHTING_BIT, n), 0.01F, "lighting, " + n);
            assertEquals(emitted(true, n), emitted(true, ENABLE_BIT, n), 0.01F, "the enables alone, " + n);
        }
    }

    @Test
    void savedAttributesBringTheNormalSwitchesBack() {
        RenderContext.beginWorld(new PoseStack(), type -> recorder(new Vector3f()), 0, OverlayTexture.NO_OVERLAY);
        try {
            for (int saved : new int[] {ENABLE_BIT, TRANSFORM_BIT, LIGHTING_BIT}) {
                RenderContext.setRescaleNormal(false);
                RenderContext.setNormalizeNormals(false);
                RenderContext.pushAttrib(saved);
                RenderContext.setRescaleNormal(true);
                RenderContext.setNormalizeNormals(true);
                assertEquals(true, legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glIsEnabled(2977), "asked while on");
                RenderContext.popAttrib();
                assertEquals(saved == LIGHTING_BIT, RenderContext.rescaleNormal(), "GL_RESCALE_NORMAL after " + saved);
                assertEquals(saved == LIGHTING_BIT, legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glIsEnabled(2977), "GL_NORMALIZE after " + saved);
            }
        } finally {
            RenderContext.end();
        }
    }
}
