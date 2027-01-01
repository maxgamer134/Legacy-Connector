package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The Gui helpers of both old games draw outside a screen too: they were plain quads on the current matrix. */
class FlatShapesInWorld1122Test {
    private static final class Old extends legacyconnector.v1_12_2.net.minecraft.client.gui.Gui {
        void gradient() {
            drawGradientRect(1, 2, 3, 4, 0xFFFF0000, 0xFF0000FF);
        }
    }

    private static final class Older extends legacyconnector.v1_7_10.net.minecraft.client.gui.Gui {
        void gradient() {
            drawGradientRect(1, 2, 3, 4, 0xFFFF0000, 0xFF0000FF);
        }
    }

    private static int quads(Runnable draw) {
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            draw.run();
            return capture.size();
        } finally {
            RenderContext.endCapture();
        }
    }

    @Test
    void rectanglesAndGradients() {
        assertEquals(1, quads(() -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(60, 60, 100, 100, 0xFFFF00FF)));
        assertEquals(1, quads(() -> new Old().gradient()));
        assertEquals(1, quads(() -> new Older().gradient()));
    }

    @Test
    void partsOfATexture() {
        assertEquals(1, quads(() -> new Old().drawTexturedModalRect(0, 0, 16, 16, 32, 32)));
        assertEquals(1, quads(() -> new Old().drawTexturedModalRect(0.5F, 0.5F, 16, 16, 32, 32)));
        assertEquals(1, quads(() -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawScaledCustomSizeModalRect(0, 0, 0, 0, 8, 8, 16, 16, 64, 64)));
    }
}
