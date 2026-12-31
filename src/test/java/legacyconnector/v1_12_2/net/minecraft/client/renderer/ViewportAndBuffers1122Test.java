package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2's viewport numbers, chunk buffers and the move to a chunk before it is drawn. */
class ViewportAndBuffers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** 1.12: each frame's updateRenderInfo reads GL_VIEWPORT (x, y, width, height) into VIEWPORT. */
    @Test
    void updatingTheRenderInfoFillsTheViewport() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var window = Allocated.of(com.mojang.blaze3d.platform.Window.class);
            for (String name : new String[] {"framebufferWidth", "width"}) Allocated.set(window, com.mojang.blaze3d.platform.Window.class, name, 854);
            for (String name : new String[] {"framebufferHeight", "height"}) Allocated.set(window, com.mojang.blaze3d.platform.Window.class, name, 480);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "window", window);
            var renderer = Allocated.of(net.minecraft.client.renderer.GameRenderer.class);
            Allocated.set(renderer, net.minecraft.client.renderer.GameRenderer.class, "mainCamera", Allocated.of(net.minecraft.client.Camera.class));
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameRenderer", renderer);

            ActiveRenderInfo.updateRenderInfo((Entity) null, false);

            assertEquals(0, ActiveRenderInfo.VIEWPORT.get(0));
            assertEquals(0, ActiveRenderInfo.VIEWPORT.get(1));
            assertEquals(854, ActiveRenderInfo.VIEWPORT.get(2));
            assertEquals(480, ActiveRenderInfo.VIEWPORT.get(3));
        }
    }

    /** 1.12: BufferBuilders of 2097152, 131072, 131072 and 262144 ints for the four layers. */
    @Test
    void theRegionBuilderHasOneBufferOfItsSizePerLayer() {
        RegionRenderCacheBuilder builder = new RegionRenderCacheBuilder();
        assertEquals(8388608, builder.getWorldRendererByLayer(BlockRenderLayer.SOLID).getByteBuffer().capacity());
        assertEquals(524288, builder.getWorldRendererByLayer(BlockRenderLayer.CUTOUT_MIPPED).getByteBuffer().capacity());
        assertEquals(524288, builder.getWorldRendererByLayer(BlockRenderLayer.CUTOUT).getByteBuffer().capacity());
        assertEquals(1048576, builder.getWorldRendererByLayer(BlockRenderLayer.TRANSLUCENT).getByteBuffer().capacity());
        assertNotSame(builder.getWorldRendererByLayer(BlockRenderLayer.CUTOUT), builder.getWorldRendererByLayer(BlockRenderLayer.CUTOUT_MIPPED));
    }

    @Test
    void aLayersIdIsItsPlaceInTheLayers() {
        RegionRenderCacheBuilder builder = new RegionRenderCacheBuilder();
        BlockRenderLayer[] layers = BlockRenderLayer.values();
        for (int i = 0; i < layers.length; i++) assertSame(builder.getWorldRendererByLayer(layers[i]), builder.getWorldRendererByLayerId(i));
    }

    /** 1.12: translates by the chunk's corner less the view entity's position. */
    @Test
    void preRenderChunkMovesToTheChunkFromTheViewer() {
        ChunkRenderContainer container = new ChunkRenderContainer() {
            @Override
            public void renderChunkLayer(BlockRenderLayer layer) {
            }
        };
        RenderChunk chunk = new RenderChunk(null, null, 0);
        chunk.setPosition(16, 64, -32);
        container.initialize(10.0, 20.0, 30.0);
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            container.preRenderChunk(chunk);
            var moved = pose.last().pose();
            assertEquals(6.0F, moved.m30(), 1.0e-5F);
            assertEquals(44.0F, moved.m31(), 1.0e-5F);
            assertEquals(-62.0F, moved.m32(), 1.0e-5F);
        } finally {
            RenderContext.end();
        }
    }
}
