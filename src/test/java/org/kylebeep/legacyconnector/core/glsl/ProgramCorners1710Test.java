package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** A mod's own GLSL program gets the coordinates, colours and normals of a draw whether GL_TEXTURE_2D and GL_LIGHTING are on or not, as in GL. */
class ProgramCorners1710Test {
    private static final String COORDINATES = "void main() { gl_TexCoord[0] = gl_MultiTexCoord0; gl_FrontColor = gl_Color; gl_Position = ftransform(); }\n";
    private static final String NORMAL = "void main() { gl_FrontColor = vec4(gl_Normal, 1.0); gl_Position = ftransform(); }\n";
    private static final String PLAIN = "void main() { gl_FrontColor = gl_Color; gl_Position = ftransform(); }\n";
    private static final String FRAGMENT = "void main() { gl_FragColor = gl_Color; }\n";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int program(String vertex) {
        int program = LegacyPrograms.createProgram();
        int[] kinds = {LegacyPrograms.VERTEX_SHADER, LegacyPrograms.FRAGMENT_SHADER};
        String[] sources = {vertex, FRAGMENT};
        for (int i = 0; i < 2; i++) {
            int shader = LegacyPrograms.createShader(kinds[i]);
            LegacyPrograms.shaderSource(shader, sources[i]);
            LegacyPrograms.compileShader(shader);
            LegacyPrograms.attach(program, shader);
        }
        LegacyPrograms.link(program);
        return program;
    }

    /** What the corners of {@code draw} are written with: calls of {@code what} with their arguments; the program is bound without a render thread. */
    private static List<String> written(String vertex, String what, Runnable draw) throws ReflectiveOperationException {
        List<String> out = new ArrayList<>();
        VertexConsumer recorder = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    if (method.isDefault() && !method.getName().equals("setColor")) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
                    if (method.getName().equals(what)) out.add(java.util.Arrays.toString(args));
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
        var current = LegacyPrograms.class.getDeclaredField("current");
        current.setAccessible(true);
        int id = vertex == null ? 0 : program(vertex);
        current.set(null, vertex == null ? null : LegacyPrograms.program(id));
        RenderContext.beginWorld(new PoseStack(), type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.setTexture2d(false);
            draw.run();
        } finally {
            RenderContext.end();
            current.set(null, null);
            if (vertex != null) LegacyPrograms.deleteProgram(id);
        }
        return out;
    }

    private static void tessellated() {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setNormal(1, 0, 0);
        t.addVertexWithUV(0, 0, 0, 0.25, 0.5);
        t.addVertexWithUV(1, 0, 0, 0.75, 0.5);
        t.addVertexWithUV(1, 1, 0, 0.75, 1);
        t.addVertexWithUV(0, 1, 0, 0.25, 1);
        t.draw();
    }

    private static void immediate() {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.25F, 0.5F);
        GL11.glVertex2f(0, 0);
        GL11.glTexCoord2f(0.75F, 0.5F);
        GL11.glVertex2f(1, 0);
        GL11.glTexCoord2f(0.75F, 1);
        GL11.glVertex2f(1, 1);
        GL11.glTexCoord2f(0.25F, 1);
        GL11.glVertex2f(0, 1);
        GL11.glEnd();
    }

    private static final List<String> COORDS = List.of("[0.25, 0.5]", "[0.75, 0.5]", "[0.75, 1.0]", "[0.25, 1.0]");

    @Test
    void aProgramReadsTheCoordinatesOfAnUntexturedDraw() throws ReflectiveOperationException {
        assertEquals(COORDS, written(COORDINATES, "setUv", ProgramCorners1710Test::tessellated));
        assertEquals(COORDS, written(COORDINATES, "setUv", ProgramCorners1710Test::immediate));
    }

    @Test
    void aLitDrawWithoutAProgramTakesAWhiteTexture() throws ReflectiveOperationException {
        assertEquals(COORDS, written(null, "setUv", () -> {
            RenderContext.setLighting(true);
            tessellated();
        }));
    }

    @Test
    void otherDrawsStayUntextured() throws ReflectiveOperationException {
        assertEquals(List.of(), written(null, "setUv", () -> {
            RenderContext.setLighting(false); // a lit one is drawn with a white texture
            tessellated();
        }));
        // a program does its own lighting: GL_LIGHTING, on here, changes nothing of its draw
        assertEquals(List.of(), written(PLAIN, "setUv", ProgramCorners1710Test::tessellated), "nothing in it reads coordinates");
    }

    @Test
    void theSwitchIsOffAgainAfterTheDraw() throws ReflectiveOperationException {
        boolean[] on = {true};
        written(COORDINATES, "setUv", () -> {
            tessellated();
            on[0] = RenderContext.texture2dEnabled();
        });
        assertEquals(false, on[0]);
    }

    @Test
    void aProgramGetsTheNormalAndColourAsGiven() throws ReflectiveOperationException {
        for (boolean lit : new boolean[] {false, true}) {
            Runnable draw = () -> {
                RenderContext.setLighting(lit);
                RenderContext.color(1, 0, 0, 1);
                tessellated();
            };
            assertEquals(List.of("[1.0, 0.0, 0.0]", "[1.0, 0.0, 0.0]", "[1.0, 0.0, 0.0]", "[1.0, 0.0, 0.0]"), written(NORMAL, "setNormal", draw), "lighting " + lit);
            assertEquals(java.util.Collections.nCopies(4, "[-65536]"), written(NORMAL, "setColor", draw), "lighting " + lit);
        }
    }
}
