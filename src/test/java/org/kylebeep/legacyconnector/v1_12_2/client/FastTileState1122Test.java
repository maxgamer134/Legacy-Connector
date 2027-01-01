package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.FastTESR;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2 drew a FastTESR with GL lighting off and blending on; its quads have no normals, and fluids in them are see-through. */
class FastTileState1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    /** The calls as they are made: GL itself runs on the render thread only, which no test has. */
    private static Object trace(String method) throws Exception {
        var m = RenderTrace.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(null);
    }

    private static List<String> stop() throws Exception {
        List<String> calls = new ArrayList<>();
        for (Object op : (List<?>) trace("stop")) calls.add(((RenderTrace.Op) op).name() + Arrays.toString(((RenderTrace.Op) op).args()));
        return calls;
    }

    static class Tank extends TileEntity {}

    /** A tile that asks for the batch itself; its renderer says nothing of being fast. */
    static class Batched extends TileEntity {
        @Override
        public boolean hasFastRenderer() {
            return true;
        }
    }

    /** 1.12.2 asked the tile, not its renderer, and only while the batch was open: in a hand or an item it is drawn the plain way. */
    @Test
    void theTileAsksForTheBatch() throws Exception {
        var drawn = new ArrayList<String>();
        var tiles = TileEntityRendererDispatcher.instance;
        tiles.mcc$register(Batched.class, new legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<Batched>() {
            @Override
            public void render(Batched te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
                drawn.add("plain");
            }

            @Override
            public void renderTileEntityFast(Batched te, double x, double y, double z, float partialTicks, int destroyStage, float partial, BufferBuilder buffer) {
                drawn.add("fast");
            }
        });
        var engine = tiles.renderEngine;
        tiles.renderEngine = null;
        RenderContext.beginWorld(new PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            tiles.render(new Batched(), 0.0D, 0.0D, 0.0D, 0.0F, -1, 1.0F);
            tiles.preDrawBatch();
            tiles.render(new Batched(), 0.0D, 0.0D, 0.0D, 0.0F, -1, 1.0F);
            tiles.drawBatch(0);
            tiles.render(new Batched(), 0.0D, 0.0D, 0.0D, 0.0F, -1, 1.0F);
        } finally {
            RenderContext.end();
            tiles.renderEngine = engine;
        }
        org.junit.jupiter.api.Assertions.assertEquals(List.of("plain", "fast", "plain"), drawn);
    }

    @Test
    void unlitAndBlendedInsideTheFastCall() throws Exception {
        List<String> calls;
        boolean litAfter;
        var tiles = TileEntityRendererDispatcher.instance;
        tiles.mcc$register(Tank.class, new FastTESR<Tank>() {
            @Override
            public void renderTileEntityFast(Tank te, double x, double y, double z, float partialTicks, int destroyStage, float partial, BufferBuilder buffer) {
                RenderTrace.event("the fast call, lit", RenderContext.isLightingEnabled());
            }
        });
        var engine = tiles.renderEngine;
        tiles.renderEngine = null;
        RenderContext.beginWorld(new PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
        trace("start");
        try {
            tiles.render(new Tank(), 0.0D, 0.0D, 0.0D, 0.0F, -1, 1.0F);
        } finally {
            calls = stop();
            litAfter = RenderContext.isLightingEnabled();
            RenderContext.end();
            tiles.renderEngine = engine;
        }
        int at = calls.indexOf("the fast call, lit[false]");
        assertTrue(at >= 0, "asked with the lights off: " + calls);
        List<String> before = calls.subList(0, at);
        assertTrue(before.contains("GSM.enableBlend[]") && before.contains("GSM.blendFunc[770, 771]"), "blended: " + calls);
        assertTrue(litAfter, "the lights are on again for the next one");
    }
}
