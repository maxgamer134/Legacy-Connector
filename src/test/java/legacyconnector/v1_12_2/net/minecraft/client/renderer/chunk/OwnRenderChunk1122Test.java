package legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** A RenderChunk a mod makes itself. */
class OwnRenderChunk1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    @Test
    void theCompiledStateStartsEmptyAndKeepsWhatIsWritten() {
        RenderChunk chunk = new RenderChunk(null, null, 0);
        assertSame(CompiledChunk.DUMMY, RenderChunk.mcc$get$compiledChunk(chunk));
        CompiledChunk compiled = new CompiledChunk();
        RenderChunk.mcc$set$compiledChunk(chunk, compiled);
        assertSame(compiled, RenderChunk.mcc$get$compiledChunk(chunk));
    }

    /** 1.12: the constructor makes one vertex buffer per layer. */
    @Test
    void everyLayerHasItsOwnVertexBuffer() {
        RenderChunk chunk = new RenderChunk(null, null, 0);
        for (int i = 0; i < BlockRenderLayer.values().length; i++) {
            assertNotNull(chunk.getVertexBufferByLayer(i));
            assertSame(chunk.getVertexBufferByLayer(i), chunk.getVertexBufferByLayer(i));
        }
        assertNotSame(chunk.getVertexBufferByLayer(0), chunk.getVertexBufferByLayer(1));
    }

    @Test
    void theChunkAnswersTheWorldItWasMadeFor() throws Exception {
        WorldClient world = Allocated.of(WorldClient.class);
        assertSame(world, new RenderChunk(world, null, 0).getWorld());
    }

    /** 1.12: setPosition makes the chunk's matrix, scaled by 1.000001 about its middle; multModelviewMatrix multiplies by it. */
    @Test
    void theModelviewMatrixGrowsTheChunkAboutItsMiddle() {
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderChunk chunk = new RenderChunk(null, null, 0);
            chunk.setPosition(0, 0, 0);
            chunk.multModelviewMatrix();
            var matrix = pose.last().pose();
            assertEquals(1.000001F, matrix.m00());
            assertEquals(1.000001F, matrix.m11());
            assertEquals(1.000001F, matrix.m22());
            float shift = -8.0F + 1.000001F * 8.0F;
            assertEquals(shift, matrix.m30(), 1.0e-6F);
            assertEquals(shift, matrix.m31(), 1.0e-6F);
            assertEquals(shift, matrix.m32(), 1.0e-6F);
        } finally {
            RenderContext.end();
        }
    }
}
