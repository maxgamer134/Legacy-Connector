package org.kylebeep.legacyconnector.compat.waila;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.mcp.mobius.waila.gui.helpers.UIHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The corners Waila 1.7.10's drawing helpers give, in the order of its bytecode: WAILAPlugins marks the sides of RedLogic's gates with them. */
class WailaUiHelper1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Recorder extends Tessellator {
        final List<String> calls = new ArrayList<>();

        @Override
        public void startDrawingQuads() {
            calls.add("quads");
        }

        @Override
        public void setColorRGBA(int r, int g, int b, int a) {
            calls.add("colour " + r + " " + g + " " + b + " " + a);
        }

        @Override
        public void setColorRGBA_F(float r, float g, float b, float a) {
            calls.add("colour " + Math.round(r * 255) + " " + Math.round(g * 255) + " " + Math.round(b * 255) + " " + Math.round(a * 255));
        }

        @Override
        public void addVertex(double x, double y, double z) {
            calls.add((int) x + " " + (int) y + " " + (int) z);
        }

        @Override
        public void addVertexWithUV(double x, double y, double z, double u, double v) {
            calls.add((int) x + " " + (int) y + " " + (int) z + " at " + u + " " + v);
        }

        @Override
        public int draw() {
            calls.add("draw");
            return 0;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> calls(Runnable drawing) throws Exception {
        var field = Tessellator.class.getDeclaredField("LOCAL");
        field.setAccessible(true);
        ThreadLocal<Tessellator> own = (ThreadLocal<Tessellator>) field.get(null);
        Tessellator before = own.get();
        Recorder recorder = new Recorder();
        own.set(recorder);
        try {
            drawing.run();
        } finally {
            if (before == null) own.remove();
            else own.set(before);
        }
        return recorder.calls;
    }

    @Test
    void aRectangleTakesItsCornersAsWailaDid() throws Exception {
        assertEquals(List.of("quads", "colour 7 8 9 10", "1 5 3", "1 2 6", "4 2 6", "4 5 3", "draw"),
                calls(() -> UIHelper.drawRectangle(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)));
        assertEquals(List.of("quads", "colour 7 8 9 10", "1 2 3", "1 2 6", "4 5 6", "4 5 3", "draw"),
                calls(() -> UIHelper.drawRectangleEW(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)), "rising along x");
    }

    @Test
    void aGradientAndAPieceOfATexture() throws Exception {
        assertEquals(List.of("quads", "colour 2 3 4 1", "30 20 5", "10 20 5", "colour 6 7 8 5", "10 40 5", "30 40 5", "draw"),
                calls(() -> UIHelper.drawGradientRect(10, 20, 30, 40, 5, 0x01020304, 0x05060708)));
        assertEquals(List.of("quads", "10 60 0 at 0.25 0.75", "40 60 0 at 0.5 0.75", "40 20 0 at 0.5 0.5", "10 20 0 at 0.25 0.5", "draw"),
                calls(() -> UIHelper.drawTexture(10, 20, 30, 40, 64, 128, 64, 64)));
    }
}
