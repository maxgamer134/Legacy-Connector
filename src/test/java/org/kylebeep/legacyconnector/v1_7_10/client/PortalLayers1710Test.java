package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The layers of an end portal's effect (glTexGen, a texture matrix per layer) go into one render type, their coordinates in the vertices (#308). */
class PortalLayers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final List<float[]> UVS = new ArrayList<>();

    private static final VertexConsumer SINK = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            UVS.add(new float[] {u, v});
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };

    private static void plane(int coord, int mode, int which, float a, float b, float c, float d) {
        GL11.glTexGeni(coord, GL11.GL_TEXTURE_GEN_MODE, mode);
        GL11.glTexGen(coord, which, FloatBuffer.wrap(new float[] {a, b, c, d}));
        RenderContext.mcc$texGenEnable(coord - GL11.GL_S, true);
    }

    private static double[] corner(double x, double z) {
        return new double[] {x, 0.75, z, 0, 0, 0xFFFFFFFFL, 0xF000F0};
    }

    @Test
    void layersShareOneTypeAndCarryTheirCoordinates() {
        List<RenderType> asked = new ArrayList<>();
        MultiBufferSource source = type -> {
            asked.add(type);
            return SINK;
        };
        RenderContext.beginWorld(new PoseStack(), source, 0, 0);
        try {
            // the top face of an end portal: s and t from x and z, q from the eye's y plane, the same at every corner
            plane(GL11.GL_S, GL11.GL_OBJECT_LINEAR, GL11.GL_OBJECT_PLANE, 1, 0, 0, 0);
            plane(GL11.GL_T, GL11.GL_OBJECT_LINEAR, GL11.GL_OBJECT_PLANE, 0, 0, 1, 0);
            plane(GL11.GL_R, GL11.GL_OBJECT_LINEAR, GL11.GL_OBJECT_PLANE, 0, 0, 0, 1);
            plane(GL11.GL_Q, GL11.GL_EYE_LINEAR, GL11.GL_EYE_PLANE, 0, 1, 0, 0);
            for (float scroll : new float[] {0.25F, 0.5F}) {
                GL11.glMatrixMode(GL11.GL_TEXTURE);
                GL11.glLoadIdentity();
                GL11.glTranslatef(0, scroll, 0);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                RenderContext.quad(new double[][] {corner(0, 0), corner(0, 3), corner(3, 3), corner(3, 0)}, 0, 1, 0);
            }
        } finally {
            RenderContext.end();
        }
        assertEquals(8, UVS.size(), "one quad per layer, not a grid");
        assertEquals(1, asked.stream().distinct().count());
        // (s, t, q) = (x, z + scroll * q, q) with q = y = 0.75: GL divides by q
        assertEquals(3 / 0.75F, UVS.get(2)[0], 1.0E-5F);
        assertEquals(3 / 0.75F + 0.25F, UVS.get(2)[1], 1.0E-5F);
        assertEquals(3 / 0.75F + 0.5F, UVS.get(6)[1], 1.0E-5F);
    }
}
