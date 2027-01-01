package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A normal that an item renderer writes into the Tessellator's raw buffer after it switched the slot lights on in the item's own space (#293). */
class RawNormal1710Test {
    /** What Thermal Dynamics writes for a cover: (0, -64, -1), down in the item. */
    private static final int DOWN = -16384;
    /** What RenderHelper's two lights, turned for a slot, add up to for a normal straight down: the sum of their y parts. */
    private static final float UNDER = 1.5619F;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static PoseStack slotPose() {
        PoseStack pose = new PoseStack();
        pose.scale(16.0F, -16.0F, 16.0F);
        pose.scale(0.625F, 0.625F, 0.625F);
        pose.mulPose(Axis.XP.rotationDegrees(30));
        pose.mulPose(Axis.YP.rotationDegrees(-45));
        return pose;
    }

    /** The normals the slot's shader gets for a quad drawn with setNormal(0, 1, 0) whose vertices then get {@code raw} (0: left alone). */
    private static List<Vector3f> drawn(boolean slot, boolean ownLights, int raw) throws Exception {
        return drawn(slot, ownLights, () -> quad(raw));
    }

    private static void quad(int raw) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setNormal(0.0F, 1.0F, 0.0F);
        t.addVertexWithUV(0, 0, 0, 0, 0);
        t.addVertexWithUV(1, 0, 0, 1, 0);
        t.addVertexWithUV(1, 1, 0, 1, 1);
        t.addVertexWithUV(0, 1, 0, 0, 1);
        if (raw != 0) {
            int[] buffer = Tessellator.mcc$get$rawBuffer(t);
            for (int i = 0; i < 4; i++) buffer[i * 8 + 6] = raw;
        }
        t.draw();
    }

    private static List<Vector3f> drawn(boolean slot, boolean ownLights, Runnable quad) throws Exception {
        List<Vector3f> out = new ArrayList<>();
        PoseStack pose = slotPose();
        VertexConsumer recorder = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("setNormal")) {
                        int f = args.length - 3;
                        Vector3f n = new Vector3f((Float) args[f], (Float) args[f + 1], (Float) args[f + 2]);
                        if (f == 1) n = ((PoseStack.Pose) args[0]).transformNormal(n.x, n.y, n.z, new Vector3f());
                        out.add(n);
                    }
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
        var current = SlotLight.class.getDeclaredField("slot");
        current.setAccessible(true);
        Object had = current.get(null);
        current.set(null, slot ? SlotLight.BLOCK : null);
        RenderContext.beginItem(pose, type -> recorder, 0xF000F0, OverlayTexture.NO_OVERLAY);
        Object before = slot ? RenderContext.beginSlotItem(true) : null;
        try {
            RenderContext.bindTexture(ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
            if (ownLights) RenderHelper.enableGUIStandardItemLighting();
            quad.run();
        } finally {
            if (slot) RenderContext.endSlotItem(before);
            RenderContext.endItem();
            current.set(null, had);
        }
        assertEquals(4, out.size());
        return out;
    }

    /** light.glsl with the lights of a slot for blocks. */
    private static float brightness(Vector3f n) {
        var turn = new org.joml.Matrix4f().scaling(1.0F, -1.0F, 1.0F).rotateYXZ(1.0821041F, 3.2375858F, 0.0F)
                .rotateYXZ((float) (-Math.PI / 8), (float) (Math.PI * 3.0 / 4.0), 0.0F);
        return SlotLight.brightness(turn.transformDirection(new Vector3f(0.2F, 1.0F, -0.7F).normalize()),
                turn.transformDirection(new Vector3f(-0.2F, 1.0F, 0.7F).normalize()), n.x, n.y, n.z);
    }

    @Test
    void theWrittenNormalIsLitByTheItemsOwnLights() throws Exception {
        for (Vector3f n : drawn(true, true, DOWN)) assertEquals(0.8705F, brightness(n), 0.005F);
    }

    /** GL lights by the normal's length: the mod's (0, -64, -1) is half as long as a full one, which takes the full light. */
    @Test
    void theWrittenLengthCounts() throws Exception {
        for (Vector3f n : drawn(true, true, (0xFF & -127) << 8)) assertEquals(1.0F, brightness(n), 0.005F);
        for (Vector3f n : drawn(true, true, (0xFF & -32) << 8)) assertEquals(0.4F + 0.6F * 32 / 127 * UNDER, brightness(n), 0.005F);
        for (Vector3f n : drawn(true, true, 0x1000000)) assertEquals(0.4F, brightness(n), 0.005F); // three bytes of zero
    }

    /** A display list draws it from its compiled quads after the first time. */
    @Test
    void aKeptDrawIsLitAlikeEveryTime() throws Exception {
        List<double[]> corners = new ArrayList<>();
        double[][] at = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (double[] p : at) corners.add(new double[] {p[0], p[1], 0, p[0], p[1], 0xFFFFFFFFL, 0, 0, 0, LegacyVertices.rawNormal(DOWN)});
        var kept = new LegacyVertices.Snapshot(LegacyVertices.GL_QUADS, corners, 0.0F, 1.0F, 0.0F, true);
        for (int call = 0; call < 3; call++) {
            for (Vector3f n : drawn(true, true, () -> LegacyVertices.emit(kept))) assertEquals(0.8705F, brightness(n), 0.005F, "call " + call);
        }
    }

    /** With GL_NORMALIZE every normal has a length of one. */
    @Test
    void normalizeMakesItFull() throws Exception {
        RenderContext.setNormalizeNormals(true);
        try {
            for (Vector3f n : drawn(true, true, DOWN)) assertEquals(1.0F, brightness(n), 0.005F);
        } finally {
            RenderContext.setNormalizeNormals(false);
        }
    }

    /** GL left the other side of the item in the ambient light: it is the written normal that counts, not a full light for all of them. */
    @Test
    void aNormalWrittenTheOtherWayStaysDark() throws Exception {
        for (Vector3f n : drawn(true, true, 64 << 8)) assertEquals(0.4F, brightness(n), 0.03F);
        for (Vector3f n : drawn(true, true, 0)) assertEquals(0.4F, brightness(n), 0.03F);
    }

    /** In the world the lights the item sets are followed too, where the level's shader has its two lights. */
    @Test
    void inTheWorldItsOwnLightsCountToo() throws Exception {
        Vector3f l0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), l1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
        var lights = com.mojang.blaze3d.systems.RenderSystem.shaderLightDirections;
        Vector3f had0 = lights[0], had1 = lights[1];
        lights[0] = new Vector3f(l0);
        lights[1] = new Vector3f(l1);
        try {
            for (Vector3f n : drawn(false, true, () -> {
                RenderContext.setRescaleNormal(true); // as the game had it around a held or dropped item
                quad(DOWN);
            })) assertEquals(0.8705F, SlotLight.brightness(l0, l1, n.x, n.y, n.z), 0.005F);
        } finally {
            lights[0] = had0;
            lights[1] = had1;
        }
    }

    /** With the slot's own lights, and where the item's own are not followed, such an item keeps the light of a block's top face. */
    @Test
    void withoutOwnLightsItIsLitAsATopFace() throws Exception {
        for (Vector3f n : drawn(true, false, DOWN)) assertEquals(1.0F, brightness(n), 0.03F);
        Vector3f up = slotPose().last().transformNormal(0.0F, 1.0F, 0.0F, new Vector3f());
        for (Vector3f n : drawn(false, true, DOWN)) assertTrue(n.normalize(new Vector3f()).distance(up.normalize(new Vector3f())) < 0.02F, n + " for " + up);
    }
}
