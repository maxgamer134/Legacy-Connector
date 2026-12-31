package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2's RenderGlobal: its tick counter, waiting chunk builds, outline target, crack drawing state, boxes and unloading. */
class WorldRendererState1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    private static RenderGlobal renderGlobal() {
        return new RenderGlobal((Minecraft) null);
    }

    @Test
    void updatingTheCloudsCountsATick() {
        RenderGlobal global = renderGlobal();
        int before = global.cloudTickCounter;
        global.updateClouds();
        global.updateClouds();
        assertEquals(before + 2, global.cloudTickCounter);
    }

    /** 1.12: the game ticks its RenderGlobal once per client tick; mc.renderGlobal answers that count. */
    @Test
    void theGamesCloudCounterFollowsTheClientsTicks() throws Exception {
        var field = RenderGlobal.class.getDeclaredField("instance");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, renderGlobal());
        try (RunningGame game = new RunningGame()) {
            var level = Allocated.of(net.minecraft.client.renderer.LevelRenderer.class);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "levelRenderer", level);
            Minecraft client = Allocated.of(Minecraft.class);
            Allocated.set(level, net.minecraft.client.renderer.LevelRenderer.class, "ticks", 41);
            RenderGlobal held = Minecraft.mcc$get$renderGlobal(client);
            assertEquals(41, held.cloudTickCounter);
            Allocated.set(level, net.minecraft.client.renderer.LevelRenderer.class, "ticks", 57);
            RenderGlobal.mcc$countClouds(); // what the client tick runs
            assertEquals(57, held.cloudTickCounter, "a mod that kept the object sees the ticks go on");
            assertEquals(57, Minecraft.mcc$get$renderGlobal(client).cloudTickCounter);
        } finally {
            field.set(null, before);
        }
    }

    /** 1.12: no chunk waits here and none waits in the dispatcher. */
    @Test
    void aWaitingChunkIsAChunkUpdate() throws Exception {
        RenderGlobal global = renderGlobal();
        try (RunningGame game = new RunningGame()) {
            assertTrue(global.hasNoChunkUpdates());
            Object chunk = new Object();
            global.chunksToUpdate.add(chunk);
            assertFalse(global.hasNoChunkUpdates());
            global.chunksToUpdate.remove(chunk);
            global.renderDispatcher.mcc$queue().add(new ChunkCompileTaskGenerator(new RenderChunk(null, null, 0),
                    ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, 0.0));
            assertFalse(global.hasNoChunkUpdates());
        }
    }

    @Test
    void theOutlineTargetIsTheGamesOwn() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var level = Allocated.of(net.minecraft.client.renderer.LevelRenderer.class);
            var target = Allocated.of(com.mojang.blaze3d.pipeline.TextureTarget.class);
            Allocated.set(target, com.mojang.blaze3d.pipeline.RenderTarget.class, "viewWidth", 320);
            Allocated.set(target, com.mojang.blaze3d.pipeline.RenderTarget.class, "viewHeight", 240);
            Allocated.set(level, net.minecraft.client.renderer.LevelRenderer.class, "entityTarget", target);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "levelRenderer", level);
            var buffer = RenderGlobal.mcc$get$entityOutlineFramebuffer(null);
            assertSame(target, buffer.mcc$target());
            assertEquals(320, buffer.framebufferWidth);
            assertEquals(240, buffer.framebufferHeight);
        }
    }

    /**
     * 1.12: blend DST_COLOR/SRC_COLOR (alpha ONE/ZERO), white at half alpha, doPolygonOffset(-1, -10) and the offset on, alpha test
     * "greater than 0.1", and one matrix pushed.
     */
    @Test
    void cracksAreDrawnInTheOldState() {
        RenderGlobal global = renderGlobal();
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            GlStateManager.disableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.color(0.0F, 0.0F, 0.0F, 1.0F);
            GlStateManager.tryBlendFuncSeparate(770, 771, 771, 770); // not the values a state starts with
            assertTrue(pose.clear());
            global.preRenderDamagedBlocks();
            try {
                assertEquals(GlStateManager.DestFactor.SRC_COLOR.factor, GlStateManager.blendState.dstFactor);
                assertEquals(GlStateManager.SourceFactor.DST_COLOR.factor, GlStateManager.blendState.srcFactor);
                assertEquals(GlStateManager.SourceFactor.ONE.factor, GlStateManager.blendState.srcFactorAlpha);
                assertEquals(GlStateManager.DestFactor.ZERO.factor, GlStateManager.blendState.dstFactorAlpha);
                assertTrue(GlStateManager.blendState.blend.currentState);
                org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] {1.0F, 1.0F, 1.0F, 0.5F}, GlStateManager.mcc$color());
                assertEquals(-1.0F, GlStateManager.polygonOffsetState.factor);
                assertEquals(-10.0F, GlStateManager.polygonOffsetState.units);
                assertTrue(GlStateManager.polygonOffsetState.polygonOffsetFill.currentState);
                assertEquals(516, GlStateManager.alphaState.func);
                assertEquals(0.1F, GlStateManager.alphaState.ref);
                assertTrue(GlStateManager.alphaState.alphaTest.currentState);
                assertFalse(pose.clear(), "a matrix is pushed");
            } finally {
                global.postRenderDamagedBlocks();
            }
            assertTrue(pose.clear(), "exactly the one matrix is popped again");
        } finally {
            RenderContext.end();
        }
    }

    @Test
    void afterTheCracksTheOffsetIsOffAndDepthIsWritten() {
        RenderGlobal global = renderGlobal();
        RenderContext.beginWorld(new com.mojang.blaze3d.vertex.PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            global.preRenderDamagedBlocks();
            GlStateManager.depthMask(false);
            global.postRenderDamagedBlocks();
            assertEquals(0.0F, GlStateManager.polygonOffsetState.factor);
            assertEquals(0.0F, GlStateManager.polygonOffsetState.units);
            assertFalse(GlStateManager.polygonOffsetState.polygonOffsetFill.currentState);
            assertTrue(GlStateManager.depthState.maskEnabled);
        } finally {
            RenderContext.end();
        }
    }

    /** 1.12: a solid box in the given colour, from the first corner to the second. */
    @Test
    void aFilledBoxHasAllSixSidesInItsColour() {
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            RenderGlobal.renderFilledBox(1, 2, 3, 4, 6, 8, 1.0F, 0.5F, 0.0F, 1.0F);
            double[] low = {1, 2, 3}, high = {4, 6, 8};
            Set<String> sides = new HashSet<>();
            for (int q = 0; q < capture.size(); q++) {
                int flat = 0;
                String side = null;
                for (int axis = 0; axis < 3; axis++) {
                    double first = capture.get(q, 0, axis);
                    boolean same = true;
                    for (int c = 0; c < 4; c++) {
                        double at = capture.get(q, c, axis);
                        assertTrue(at == low[axis] || at == high[axis], "every corner is a corner of the box");
                        same &= at == first;
                    }
                    if (same) {
                        flat++;
                        side = axis + ":" + first;
                    }
                }
                for (int c = 0; c < 4; c++) assertEquals(0xFFFF7F00L, (long) capture.get(q, c, 5));
                if (flat == 1) sides.add(side);
            }
            assertEquals(6, sides.size());
        } finally {
            RenderContext.endCapture();
        }
    }

    /** 1.12: setWorldAndLoadRenderers(null) drops the chunk lists, the frustum and the dispatcher. */
    @Test
    void takingTheWorldAwayEmptiesTheRenderer() throws Exception {
        RenderGlobal global = renderGlobal();
        global.chunksToUpdate.add(new Object());
        global.renderInfos.add(new Object());
        global.viewFrustum = Allocated.of(ViewFrustum.class);
        try (RunningGame game = new RunningGame()) {
            global.setWorldAndLoadRenderers(null);
        }
        assertTrue(global.chunksToUpdate.isEmpty());
        assertTrue(global.renderInfos.isEmpty());
        assertNull(global.viewFrustum);
        assertNull(global.renderDispatcher);
    }

    /** 1.12.2: loadRenderers makes a new dispatcher for the next world. */
    @Test
    void theNextWorldHasADispatcherAgain() throws Exception {
        RenderGlobal global = renderGlobal();
        var world = Allocated.of(legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient.class);
        try (RunningGame game = new RunningGame()) {
            global.setWorldAndLoadRenderers(null);
            assertNull(global.renderDispatcher);
            global.setWorldAndLoadRenderers(world);
            var made = global.renderDispatcher;
            org.junit.jupiter.api.Assertions.assertNotNull(made);
            global.setWorldAndLoadRenderers(world);
            assertSame(made, global.renderDispatcher);
        }
    }
}
