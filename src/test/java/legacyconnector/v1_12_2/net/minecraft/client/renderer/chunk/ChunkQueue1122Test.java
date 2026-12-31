package legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Queue;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionBufferBuilderPool;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's ChunkRenderDispatcher without worker threads (as on a one-processor machine). */
class ChunkQueue1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    /** A chunk a mod compiles itself. */
    private static RenderChunk ownChunk() {
        return new RenderChunk(null, null, 0) {
            @Override
            public void rebuildChunk(float x, float y, float z, ChunkCompileTaskGenerator generator) {
            }
        };
    }

    private static ChunkCompileTaskGenerator task() {
        return new ChunkCompileTaskGenerator(new RenderChunk(null, null, 0), ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, 0.0);
    }

    @SuppressWarnings("unchecked")
    private static Queue<Runnable> uploads(ChunkRenderDispatcher dispatcher) throws ReflectiveOperationException {
        var field = ChunkRenderDispatcher.class.getDeclaredField("mcc$uploads");
        field.setAccessible(true);
        return (Queue<Runnable>) field.get(dispatcher);
    }

    /** 1.12 without workers: "pC: %03d, single-threaded" of the waiting tasks. */
    @Test
    void theDebugLineCountsTheWaitingTasks() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            dispatcher.mcc$queue().add(task());
            dispatcher.mcc$queue().add(task());
            assertEquals("pC: 002, single-threaded", dispatcher.getDebugInfo());
        }
    }

    @Test
    void waitingTasksAndUploadsAreChunkUpdates() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            assertTrue(dispatcher.hasNoChunkUpdates());
            ChunkCompileTaskGenerator waiting = task();
            dispatcher.mcc$queue().add(waiting);
            assertFalse(dispatcher.hasNoChunkUpdates());
            dispatcher.mcc$queue().remove(waiting);
            uploads(dispatcher).add(() -> { });
            assertFalse(dispatcher.hasNoChunkUpdates());
        }
    }

    @Test
    void noFreeBuffersIsSaidWhenThePoolIsEmpty() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var pool = Allocated.of(SectionBufferBuilderPool.class);
            var modern = Allocated.of(SectionRenderDispatcher.class);
            Allocated.set(modern, SectionRenderDispatcher.class, "bufferPool", pool);
            var level = Allocated.of(LevelRenderer.class);
            Allocated.set(level, LevelRenderer.class, "sectionRenderDispatcher", modern);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "levelRenderer", level);
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            assertTrue(dispatcher.hasNoFreeRenderBuilders());
            Allocated.set(pool, SectionBufferBuilderPool.class, "freeBufferCount", 2);
            assertFalse(dispatcher.hasNoFreeRenderBuilders());
        }
    }

    /** 1.12: one round for time 0; true only when an upload ran. */
    @Test
    void oneRoundRunsOneUpload() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            assertFalse(dispatcher.runChunkUploads(0L));
            int[] ran = {0};
            uploads(dispatcher).add(() -> ran[0]++);
            uploads(dispatcher).add(() -> ran[0]++);
            assertTrue(dispatcher.runChunkUploads(0L));
            assertEquals(1, ran[0]);
        }
    }

    /** 1.12 without workers: a round also works off one waiting build, on the calling thread. */
    @Test
    void oneRoundBuildsOneWaitingChunk() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            var first = new ChunkCompileTaskGenerator(ownChunk(), ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, 0.0);
            var second = new ChunkCompileTaskGenerator(ownChunk(), ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, 0.0);
            dispatcher.mcc$queue().add(first);
            dispatcher.mcc$queue().add(second);
            assertFalse(dispatcher.runChunkUploads(0L), "a build is no upload");
            assertTrue(first.isFinished(), "without a view entity the worker ends the task it took");
            assertFalse(second.isFinished());
            assertEquals(1, dispatcher.mcc$queue().size());
        }
    }

    @Test
    void stoppingTheUpdatesFinishesTasksAndRunsUploads() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            ChunkCompileTaskGenerator waiting = task();
            dispatcher.mcc$queue().add(waiting);
            int[] ran = {0};
            uploads(dispatcher).add(() -> ran[0]++);
            uploads(dispatcher).add(() -> ran[0]++);
            dispatcher.stopChunkUpdates();
            assertTrue(waiting.isFinished());
            assertTrue(dispatcher.mcc$queue().isEmpty());
            assertEquals(2, ran[0]);
        }
    }

    @Test
    void stoppingTheWorkersFinishesTheWaitingTasks() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            ChunkCompileTaskGenerator waiting = task();
            dispatcher.mcc$queue().add(waiting);
            dispatcher.stopWorkerThreads();
            assertTrue(waiting.isFinished());
            assertTrue(dispatcher.mcc$queue().isEmpty());
        }
    }

    @Test
    void aLaterUpdateQueuesATaskThatLeavesWhenItEnds() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            RenderChunk chunk = ownChunk();
            assertTrue(dispatcher.updateChunkLater(chunk));
            assertEquals(1, dispatcher.mcc$queue().size());
            ChunkCompileTaskGenerator queued = dispatcher.mcc$queue().peek();
            assertSame(chunk, queued.getRenderChunk());
            assertEquals(ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, queued.getType());
            queued.finish();
            assertTrue(dispatcher.mcc$queue().isEmpty());
        }
    }

    /** Without a view entity 1.12's worker ends the task at once: it is done when updateChunkNow returns. */
    @Test
    void anUpdateNowDealsWithItsTaskBeforeItReturns() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            RenderChunk chunk = ownChunk();
            assertTrue(dispatcher.updateChunkNow(chunk));
            ChunkCompileTaskGenerator made = RenderChunk.mcc$get$compileTask(chunk);
            assertEquals(ChunkCompileTaskGenerator.Status.DONE, made.getStatus());
            assertTrue(dispatcher.mcc$queue().isEmpty());
        }
    }

    /** 1.12: with a view entity the chunk is built before updateChunkNow returns, from the entity's eyes. */
    @Test
    void anUpdateNowBuildsTheChunkBeforeItReturns() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var item = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class);
            var viewer = Allocated.standingFor(item, net.minecraft.core.BlockPos.ZERO);
            Allocated.set(viewer, net.minecraft.world.entity.Entity.class, "position", new net.minecraft.world.phys.Vec3(3.0, 64.0, 5.0));
            var eyes = net.minecraft.world.entity.Entity.class.getDeclaredField("eyeHeight");
            eyes.setAccessible(true);
            eyes.setFloat(viewer, 1.5F);
            item.mcc$entity = viewer;
            legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$set$renderViewEntity(null, item);

            var from = new java.util.ArrayList<Float>();
            CompiledChunk built = new CompiledChunk();
            RenderChunk chunk = new RenderChunk(null, null, 0) {
                @Override
                public void rebuildChunk(float x, float y, float z, ChunkCompileTaskGenerator generator) {
                    java.util.Collections.addAll(from, x, y, z);
                    generator.setCompiledChunk(built);
                }
            };
            assertTrue(new ChunkRenderDispatcher().updateChunkNow(chunk));
            assertEquals(java.util.List.of(3.0F, 65.5F, 5.0F), from);
            assertEquals(ChunkCompileTaskGenerator.Status.DONE, RenderChunk.mcc$get$compileTask(chunk).getStatus());
            assertSame(built, RenderChunk.mcc$get$compiledChunk(chunk));
        }
    }

    /** 1.12: one round takes one waiting build and really builds that chunk. */
    @Test
    void oneRoundRebuildsTheFirstWaitingChunkOnly() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var item = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class);
            var viewer = Allocated.standingFor(item, net.minecraft.core.BlockPos.ZERO);
            Allocated.set(viewer, net.minecraft.world.entity.Entity.class, "position", new net.minecraft.world.phys.Vec3(3.0, 64.0, 5.0));
            item.mcc$entity = viewer;
            legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$set$renderViewEntity(null, item);
            int[] builds = new int[2];
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            for (int i = 0; i < 2; i++) {
                int at = i;
                dispatcher.mcc$queue().add(new ChunkCompileTaskGenerator(new RenderChunk(null, null, i) {
                    @Override
                    public void rebuildChunk(float x, float y, float z, ChunkCompileTaskGenerator generator) {
                        builds[at]++;
                        generator.setCompiledChunk(new CompiledChunk());
                    }
                }, ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, i)); // the distance: the nearer one is first
            }
            dispatcher.runChunkUploads(0L);
            assertEquals(1, builds[0]);
            assertEquals(0, builds[1]);
        }
    }

    @Test
    void aSecondSortRequestIsLeftToTheWaitingOne() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ChunkRenderDispatcher dispatcher = new ChunkRenderDispatcher();
            RenderChunk chunk = ownChunk();
            assertTrue(dispatcher.updateTransparencyLater(chunk));
            assertTrue(dispatcher.updateTransparencyLater(chunk));
            assertEquals(1, dispatcher.mcc$queue().size());
            assertEquals(ChunkCompileTaskGenerator.Type.RESORT_TRANSPARENCY, dispatcher.mcc$queue().peek().getType());
        }
    }
}
