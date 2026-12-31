package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** GL lit a model drawn in plain colours (GL_TEXTURE_2D off) by its normals: without them every side has the same flat colour (#787). */
class UntexturedLight1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final int GREY = 0xFF4C4C4C;

    private final List<Boolean> lit = new ArrayList<>();
    private final List<float[]> normals = new ArrayList<>();
    private final List<Integer> colours = new ArrayList<>();

    private void draw(boolean lighting, boolean normal, boolean blend, boolean kept) {
        lit.clear();
        VertexConsumer recorder = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("setNormal")) {
                        int first = args.length - 3; // with or without the pose
                        normals.add(new float[] {(Float) args[first], (Float) args[first + 1], (Float) args[first + 2]});
                    }
                    if (method.getName().equals("setColor") && args.length == 1) colours.add((Integer) args[0]);
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
        RenderContext.beginWorld(new PoseStack(), type -> {
            lit.add(type.format().contains(VertexFormatElement.NORMAL) && type.format().contains(VertexFormatElement.UV2));
            return recorder;
        }, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.setTexture2d(false);
            RenderContext.setLighting(lighting);
            RenderContext.setBlend(blend);
            Tessellator t = new Tessellator();
            t.startDrawingQuads();
            // as a mod that writes the fields does
            t.hasColor = true;
            t.color = GREY;
            if (normal) {
                t.hasNormals = true;
                t.normal = 0x8100; // straight down
            }
            for (int[] at : new int[][] {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}) t.addVertex(at[0], at[1], at[2]);
            var made = t.mcc$take();
            LegacyVertices.emit(made);
            if (kept) {
                normals.clear();
                colours.clear();
                LegacyVertices.emit(made);
            }
        } finally {
            RenderContext.setBlend(false);
            RenderContext.setTexture2d(true);
            RenderContext.end();
        }
    }

    @Test
    void aSideIsLitByItsNormalAndKeepsItsColour() {
        for (boolean blend : new boolean[] {false, true}) {
            for (boolean kept : new boolean[] {false, true}) {
                normals.clear();
                colours.clear();
                draw(true, true, blend, kept);
                assertEquals(false, lit.contains(false), "blend " + blend);
                assertEquals(4, normals.size());
                for (float[] n : normals) assertArrayEquals(new float[] {0, -1, 0}, n, 0.01F);
                assertEquals(List.of(GREY, GREY, GREY, GREY), colours);
            }
        }
    }

    @Test
    void withoutLightOrNormalItIsAPlainColour() {
        draw(false, true, false, false);
        assertEquals(List.of(false), lit);
        draw(true, false, false, false);
        assertEquals(List.of(false), lit);
        assertEquals(0, normals.size());
    }
}
