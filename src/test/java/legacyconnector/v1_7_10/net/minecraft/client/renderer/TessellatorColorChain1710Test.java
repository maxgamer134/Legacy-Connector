package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 1.7.10: setColorOpaque_F and setColorRGBA_F go through setColorRGBA; draw returns 32 bytes a vertex. */
class TessellatorColorChain1710Test {
    private static final class Seen extends Tessellator {
        int[] got;

        @Override
        public void setColorRGBA(int r, int g, int b, int a) {
            got = new int[] {r, g, b, a};
        }
    }

    @Test
    void theFloatSettersReachAnOverriddenSetColorRgba() {
        Seen t = new Seen();
        t.setColorOpaque_F(1.0F, 0.5F, 0.0F);
        assertArrayEquals(new int[] {255, 127, 0, 255}, t.got);
        t.setColorRGBA_F(0.0F, 1.0F, 0.0F, 0.5F);
        assertArrayEquals(new int[] {0, 255, 0, 127}, t.got);
    }

    @Test
    void drawAnswersTheBytesDrawn() {
        Tessellator t = new Tessellator.mcc$Recorder();
        t.startDrawingQuads();
        for (int i = 0; i < 4; i++) t.addVertex(i, 0, 0);
        assertEquals(128, t.draw());
    }
}
