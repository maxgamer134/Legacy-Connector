package legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.RegionRenderCacheBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's chunk compile task. */
class CompileTask1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    @Test
    void aNewTaskWaitsForItsChunk() {
        RenderChunk chunk = new RenderChunk(null, null, 0);
        var task = new ChunkCompileTaskGenerator(chunk, ChunkCompileTaskGenerator.Type.RESORT_TRANSPARENCY, 4.0);
        assertSame(chunk, task.getRenderChunk());
        assertEquals(ChunkCompileTaskGenerator.Type.RESORT_TRANSPARENCY, task.getType());
        assertEquals(ChunkCompileTaskGenerator.Status.PENDING, task.getStatus());
        assertFalse(task.isFinished());
    }

    @Test
    void theTaskHoldsItsBuffersAndResult() {
        var task = new ChunkCompileTaskGenerator(new RenderChunk(null, null, 0), ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, 0.0);
        CompiledChunk compiled = new CompiledChunk();
        RegionRenderCacheBuilder buffers = new RegionRenderCacheBuilder();
        task.setCompiledChunk(compiled);
        task.setRegionRenderCacheBuilder(buffers);
        assertSame(compiled, task.getCompiledChunk());
        assertSame(buffers, task.getRegionRenderCacheBuilder());
    }

    /** 1.12: finish() leaves the task done and finished, and an unfinished rebuild asks for another. */
    @Test
    void finishingEndsTheTaskAndAsksForTheRebuildAgain() {
        RenderChunk chunk = new RenderChunk(null, null, 0);
        chunk.clearNeedsUpdate();
        var task = new ChunkCompileTaskGenerator(chunk, ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, 0.0);
        task.finish();
        assertTrue(task.isFinished());
        assertEquals(ChunkCompileTaskGenerator.Status.DONE, task.getStatus());
        assertTrue(chunk.needsUpdate());
    }
}
