package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** GL gives a vertex the colour that is current at glVertex; a glColor after it, before glEnd, is for the vertices that follow. */
class VertexColor1710Test {
    private static final int YELLOW = 0x80FFFF00, BLACK = 0x40000000;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static void colour(int argb) {
        GL11.glColor4f((argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F, (argb >>> 24) / 255.0F);
    }

    private static void quad(float x) {
        GL11.glVertex2f(x, 0);
        GL11.glVertex2f(x, 1);
        GL11.glVertex2f(x + 1, 1);
        GL11.glVertex2f(x + 1, 0);
    }

    /** The colours (ARGB, one per corner) written for what the legacy code draws. */
    private static List<Integer> written(Runnable draw) {
        List<Integer> out = new ArrayList<>();
        VertexConsumer recorder = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("setColor")) {
                        if (args.length == 1) out.add((Integer) args[0]);
                        else if (args[0] instanceof Integer) out.add((Integer) args[3] << 24 | (Integer) args[0] << 16 | (Integer) args[1] << 8 | (Integer) args[2]);
                    }
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
        RenderContext.beginWorld(new PoseStack(), type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.setTexture2d(false);
            draw.run();
        } finally {
            RenderContext.end();
        }
        return out;
    }

    private static void assertCorners(List<Integer> written, int... quads) {
        assertEquals(quads.length * 4, written.size());
        for (int i = 0; i < written.size(); i++) {
            for (int shift = 0; shift < 32; shift += 8) {
                assertEquals(quads[i / 4] >>> shift & 255, written.get(i) >>> shift & 255, 1, "corner " + i + ": " + Integer.toHexString(written.get(i)));
            }
        }
    }

    @Test
    void aColourSetBeforeTheEndIsNotForTheVerticesBeforeIt() {
        assertCorners(written(() -> {
            colour(YELLOW);
            GL11.glBegin(GL11.GL_QUADS);
            quad(0);
            colour(BLACK);
            GL11.glEnd();
            GL11.glBegin(GL11.GL_QUADS);
            quad(1);
            GL11.glEnd();
        }), YELLOW, BLACK);
    }

    @Test
    void aColourInTheMiddleIsForTheVerticesAfterIt() {
        assertCorners(written(() -> {
            colour(YELLOW);
            GL11.glBegin(GL11.GL_QUADS);
            quad(0);
            colour(BLACK);
            quad(1);
            GL11.glEnd();
        }), YELLOW, BLACK);
    }

    @Test
    void aListTakesTheColourItIsCalledWithUpToItsOwn() {
        assertCorners(written(() -> {
            int list = GL11.glGenLists(1);
            colour(BLACK);
            GL11.glNewList(list, GL11.GL_COMPILE);
            GL11.glBegin(GL11.GL_QUADS);
            quad(0);
            colour(BLACK);
            GL11.glEnd();
            GL11.glEndList();
            colour(YELLOW);
            GL11.glCallList(list);
            colour(YELLOW);
            GL11.glCallList(list);
        }), YELLOW, YELLOW);
    }
}
