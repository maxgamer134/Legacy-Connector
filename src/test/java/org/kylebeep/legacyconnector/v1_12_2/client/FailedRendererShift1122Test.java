package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 renderer that throws after it moved the shared buffer to its block must not shift what is drawn after it. */
class FailedRendererShift1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void nothingStaysShifted() {
        Tessellator.getInstance().getBuffer().setTranslation(0, 0, 0);
    }

    public static class Broken extends TileEntity {}

    public static class Moved extends TileEntity {}

    private static double[] shift() {
        var buffer = Tessellator.getInstance().getBuffer();
        return new double[] {buffer.xOffset, buffer.yOffset, buffer.zOffset};
    }

    private static int calls;

    private static void draw(TileEntity tile, boolean fails) {
        var dispatcher = TileEntityRendererDispatcher.instance;
        dispatcher.renderers.put(tile.getClass(), new TileEntitySpecialRenderer<TileEntity>() {
            @Override
            public void render(TileEntity te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
                calls++;
                Tessellator.getInstance().getBuffer().setTranslation(x, y, z);
                if (fails) throw new IllegalStateException("the renderer");
            }
        });
        try {
            dispatcher.render(tile, -120, 64, 300, 0.0F);
        } finally {
            dispatcher.renderers.remove(tile.getClass());
        }
    }

    @Test
    void theShiftOfAFailedRendererIsTakenBack() {
        calls = 0;
        Tessellator.getInstance().getBuffer().setTranslation(1, 2, 3);
        draw(new Broken(), true);
        assertEquals(1, calls);
        assertArrayEquals(new double[] {1, 2, 3}, shift());
    }

    /** As in 1.12.2: what a renderer leaves behind on purpose stays. */
    @Test
    void theShiftOfOneThatEndsStays() {
        draw(new Moved(), false);
        assertArrayEquals(new double[] {-120, 64, 300}, shift());
    }
}
