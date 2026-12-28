package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** GL lit every vertex by its own normal: a round model of flat triangles is shaded evenly, not triangle by triangle. */
class CornerNormals1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final float[] X = {1, 0, 0}, Y = {0, 1, 0}, Z = {0, 0, 1};

    private static List<float[]> written(int mode, int shadeModel, boolean kept, float[]... normals) {
        return written(mode, () -> RenderContext.setShadeModel(shadeModel), kept, normals);
    }

    /** The normals written for a draw of one primitive whose vertices have these normals; {@code kept}: from a display list called a second time. */
    private static List<float[]> written(int mode, Runnable before, boolean kept, float[]... normals) {
        List<float[]> out = new ArrayList<>();
        VertexConsumer recorder = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("setNormal")) {
                        int first = args.length - 3; // with or without the pose
                        out.add(new float[] {(Float) args[first], (Float) args[first + 1], (Float) args[first + 2]});
                    }
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
        RenderContext.beginWorld(new PoseStack(), type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.bindTexture(Identifier.withDefaultNamespace("textures/block/stone.png"));
            RenderContext.setLighting(true);
            before.run();
            LegacyVertices v = new LegacyVertices();
            v.begin(mode);
            double[][] at = {{0, 0, -3}, {1, 0, -3}, {1, 1, -3}, {0, 1, -3}};
            for (int i = 0; i < normals.length; i++) {
                v.normal(normals[i][0], normals[i][1], normals[i][2]);
                v.vertex(at[i][0], at[i][1], at[i][2]);
            }
            if (kept) {
                LegacyVertices.Snapshot list = v.take();
                LegacyVertices.emit(list);
                out.clear();
                LegacyVertices.emit(list);
            } else {
                v.end();
            }
        } finally {
            RenderContext.end();
        }
        return out;
    }

    private static void assertNormals(List<float[]> written, float[]... expected) {
        assertEquals(expected.length, written.size());
        for (int i = 0; i < expected.length; i++) assertArrayEquals(expected[i], written.get(i), 0.01F, "corner " + i);
    }

    @Test
    void eachCornerIsLitByItsOwnNormal() {
        for (boolean kept : new boolean[] {false, true}) {
            assertNormals(written(LegacyVertices.GL_TRIANGLES, 0x1D01, kept, X, Y, Z), X, Y, Z, Z); // a triangle is a quad with its last corner twice
            assertNormals(written(LegacyVertices.GL_QUADS, 0x1D01, kept, X, Y, Z, X), X, Y, Z, X);
        }
    }

    @Test
    void flatShadingTakesTheLastVertex() {
        for (boolean kept : new boolean[] {false, true}) {
            assertNormals(written(LegacyVertices.GL_TRIANGLES, 0x1D00, kept, X, Y, Z), Z, Z, Z, Z);
            assertNormals(written(LegacyVertices.GL_QUADS, 0x1D00, kept, X, X, X, Y), Y, Y, Y, Y);
        }
    }

    /** The original game had GL flat when it called a mod's renderer (RenderHelper.enableStandardItemLighting), and again after each such call. */
    @Test
    void lightIsOnlyBlendedForWhoAsks() {
        for (boolean kept : new boolean[] {false, true}) {
            assertNormals(written(LegacyVertices.GL_TRIANGLES, () -> {}, kept, X, Y, Z), Z, Z, Z, Z);
            assertNormals(written(LegacyVertices.GL_TRIANGLES, () -> {
                RenderContext.setShadeModel(0x1D01);
                RenderContext.standardLights(false);
            }, kept, X, Y, Z), Z, Z, Z, Z);
        }
        written(LegacyVertices.GL_TRIANGLES, 0x1D01, false, X, Y, Z); // the next renderer starts flat again
        assertNormals(written(LegacyVertices.GL_TRIANGLES, () -> {}, false, X, Y, Z), Z, Z, Z, Z);
    }

    @Test
    void pushedAttributesBringTheShadeModelBack() {
        assertNormals(written(LegacyVertices.GL_TRIANGLES, () -> {
            RenderContext.setShadeModel(0x1D01);
            RenderContext.pushAttrib(0x40); // GL_LIGHTING_BIT
            RenderContext.setShadeModel(0x1D00);
            RenderContext.popAttrib();
        }, false, X, Y, Z), X, Y, Z, Z);
        assertNormals(written(LegacyVertices.GL_TRIANGLES, () -> {
            RenderContext.pushAttrib(0x40);
            RenderContext.setShadeModel(0x1D01);
            RenderContext.popAttrib();
        }, false, X, Y, Z), Z, Z, Z, Z);
    }

    /** The vertex that gives the light under flat shading: the last of a strip's or fan's triangle, the first of a polygon, the last of a strip's quad. */
    @Test
    void flatShadingTakesTheProvokingVertexOfEachKind() {
        float[][] polygon = {X, Y, Z, Y};
        for (float[] n : written(LegacyVertices.GL_POLYGON, 0x1D00, false, polygon)) assertArrayEquals(X, n, 0.01F);
        assertNormals(written(LegacyVertices.GL_TRIANGLE_STRIP, 0x1D00, false, X, Y, Z, X), Z, Z, Z, Z, X, X, X, X);
        assertNormals(written(LegacyVertices.GL_TRIANGLE_FAN, 0x1D00, false, X, Y, Z, X), Z, Z, Z, Z, X, X, X, X);
        for (float[] n : written(LegacyVertices.GL_QUAD_STRIP, 0x1D00, false, X, X, X, Y)) assertArrayEquals(Y, n, 0.01F);
    }

    @Test
    void oneNormalLightsTheWholeDraw() {
        assertNormals(written(LegacyVertices.GL_QUADS, 0x1D01, false, Y, Y, Y, Y), Y, Y, Y, Y);
    }
}
