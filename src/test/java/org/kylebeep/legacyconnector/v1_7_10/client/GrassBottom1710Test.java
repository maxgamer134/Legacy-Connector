package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The biome tint of the grass block reaches its top, not the dirt under it. */
class GrassBottom1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theBottomIsNotTinted() {
        var renderer = new RenderBlocks();
        renderer.setRenderAllFaces(true);
        renderer.setOverrideBlockTexture(new IIcon() {
            public int getIconWidth() { return 16; }
            public int getIconHeight() { return 16; }
            public float getMinU() { return 0; }
            public float getMaxU() { return 1; }
            public float getInterpolatedU(double u) { return (float) u / 16; }
            public float getMinV() { return 0; }
            public float getMaxV() { return 1; }
            public float getInterpolatedV(double v) { return (float) v / 16; }
            public String getIconName() { return "test:plain"; }
        });
        Tessellator t = Tessellator.mcc$get$instance();
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            t.startDrawingQuads();
            renderer.renderStandardBlockWithColorMultiplier(Blocks.grass, 0, 0, 0, 0.5F, 1.0F, 0.25F);
            t.draw();
        } finally {
            t.mcc$reset();
            RenderContext.endCapture();
        }
        assertEquals(false, capture.ownColor(0, 0), "the bottom carries no tint");
        assertEquals(true, capture.ownColor(1, 0), "the top does");
    }
}
