package legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.PriorityBlockingQueue;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RegionRenderCacheBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.kylebeep.legacyconnector.v1_12_2.client.Fields1122;

/**
 * 1.12.2 ChunkRenderDispatcher ({@code RenderGlobal.renderDispatcher}): builds and uploads chunks. The modern section dispatcher of the level
 * renderer does the work and is looked up at each call (it is made anew with the renderer). No 1.12.2 worker threads run, so
 * {@link #listThreadedWorkers} is empty, the state 1.12.2 has on a one-processor machine: tasks legacy code puts into
 * {@link #queueChunkUpdates} are then done by {@link #runChunkUploads} on the render thread.
 */
public class ChunkRenderDispatcher {
    private final List<ChunkRenderWorker> listThreadedWorkers = new ArrayList<>();
    /** Not final: legacy code replaces it with a queue of its own. */
    private PriorityBlockingQueue<ChunkCompileTaskGenerator> queueChunkUpdates = new PriorityBlockingQueue<>();
    /** The queue of a 1.8.9 mod in its place: 1.8.9 declared any blocking queue ({@link #mcc$queue}); null while there is none. */
    private volatile java.util.concurrent.BlockingQueue<ChunkCompileTaskGenerator> mcc$otherQueue;
    /** Uploads of chunks legacy code compiles itself, asked for off the render thread. */
    private final Queue<Runnable> mcc$uploads = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final legacyconnector.v1_12_2.net.minecraft.client.renderer.VertexBufferUploader vertexUploader =
            new legacyconnector.v1_12_2.net.minecraft.client.renderer.VertexBufferUploader();
    private final legacyconnector.v1_12_2.net.minecraft.client.renderer.WorldVertexBufferUploader worldVertexUploader =
            new legacyconnector.v1_12_2.net.minecraft.client.renderer.WorldVertexBufferUploader();
    private final ChunkRenderWorker renderWorker;

    public ChunkRenderDispatcher() {
        this(-1);
    }

    /** @param countRenderBuilders Forge's number of build buffers; the modern dispatcher sizes its own pool */
    public ChunkRenderDispatcher(int countRenderBuilders) {
        this.renderWorker = new ChunkRenderWorker(this, RegionRenderCacheBuilder.mcc$small()); // every view has a dispatcher, and most never use its buffers
    }

    /** The tasks legacy code queued. */
    public java.util.concurrent.BlockingQueue<ChunkCompileTaskGenerator> mcc$queue() {
        var other = mcc$otherQueue;
        return other != null ? other : queueChunkUpdates;
    }

    /** Puts another queue in its place. */
    public void mcc$setQueue(java.util.concurrent.BlockingQueue<ChunkCompileTaskGenerator> queue) {
        if (queue instanceof PriorityBlockingQueue<ChunkCompileTaskGenerator> p) {
            queueChunkUpdates = p;
            mcc$otherQueue = null;
        } else {
            mcc$otherQueue = queue;
        }
    }

    private static SectionRenderDispatcher modern() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.levelRenderer == null ? null : mc.levelRenderer.getSectionRenderDispatcher();
    }

    @SuppressWarnings("unchecked")
    private static Runnable nextUpload() {
        SectionRenderDispatcher d = modern();
        var uploads = d == null ? null : (Queue<Runnable>) Fields1122.get(SectionRenderDispatcher.class, d, "toUpload");
        return uploads == null ? null : uploads.poll();
    }

    public String getDebugInfo() {
        SectionRenderDispatcher d = modern();
        return d == null ? "pC: 000, single-threaded" : d.getStats();
    }

    /** Runs waiting builds and uploads until none is left or the time is over (0: one round); true when an upload ran. */
    public boolean runChunkUploads(long finishTimeNano) {
        boolean uploaded = false;
        boolean worked;
        do {
            worked = false;
            if (listThreadedWorkers.isEmpty()) {
                ChunkCompileTaskGenerator task = mcc$queue().poll();
                if (task != null) {
                    try {
                        renderWorker.processTask(task);
                        worked = true;
                    } catch (InterruptedException e) {
                        org.slf4j.LoggerFactory.getLogger("LegacyConnector/ChunkRender").warn("Skipped task due to interrupt");
                    }
                }
            }
            Runnable upload = mcc$uploads.poll();
            if (upload == null) upload = nextUpload();
            if (upload != null) {
                upload.run();
                worked = true;
                uploaded = true;
            }
        } while (finishTimeNano != 0L && worked && finishTimeNano >= System.nanoTime());
        return uploaded;
    }

    /** Queues a rebuild with the modern dispatcher; true as in 1.12.2 when the task was taken. */
    public boolean updateChunkLater(RenderChunk chunkRenderer) {
        if (chunkRenderer.mcc$compilesItself()) {
            chunkRenderer.getLockCompileTask().lock();
            try {
                var task = chunkRenderer.makeCompileTaskChunk();
                boolean taken = mcc$offer(task);
                if (!taken) task.finish();
                return taken;
            } finally {
                chunkRenderer.getLockCompileTask().unlock();
            }
        }
        var section = chunkRenderer.mcc$section();
        SectionRenderDispatcher d = modern();
        if (section == null || d == null) return updateChunkNow(chunkRenderer);
        mcc$rebuild(section, d);
        return true;
    }

    /** Queues a build. It reads the world on the render thread first (NeoForge's model data belongs to it), so another thread hands it over. */
    private static void mcc$rebuild(SectionRenderDispatcher.RenderSection section, SectionRenderDispatcher d) {
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) section.rebuildSectionAsync(d, new RenderRegionCache());
        else Minecraft.getInstance().execute(() -> section.rebuildSectionAsync(d, new RenderRegionCache()));
    }

    /** Builds the chunk before returning. Off the render thread it is queued instead: the modern build uploads at once, which needs the GL context. */
    public boolean updateChunkNow(RenderChunk chunkRenderer) {
        if (chunkRenderer.mcc$compilesItself()) {
            chunkRenderer.getLockCompileTask().lock();
            try {
                renderWorker.processTask(chunkRenderer.makeCompileTaskChunk());
            } catch (InterruptedException e) {
                // 1.12 went on as well
            } finally {
                chunkRenderer.getLockCompileTask().unlock();
            }
            return true;
        }
        var section = chunkRenderer.mcc$section();
        SectionRenderDispatcher d = modern();
        if (section == null || d == null) {
            chunkRenderer.mcc$takenForCompile(); // a chunk a mod made itself is compiled when it is drawn
            return true;
        }
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) d.rebuildSectionSync(section, new RenderRegionCache());
        else mcc$rebuild(section, d);
        return true;
    }

    public boolean updateTransparencyLater(RenderChunk chunkRenderer) {
        if (chunkRenderer.mcc$compilesItself()) {
            chunkRenderer.getLockCompileTask().lock();
            try {
                var task = chunkRenderer.makeCompileTaskTransparency();
                return task == null || mcc$offer(task); // none: the task that waits will do
            } finally {
                chunkRenderer.getLockCompileTask().unlock();
            }
        }
        return mcc$resort(chunkRenderer);
    }

    /** Queues a task of a chunk legacy code compiles itself; it leaves the queue when it is ended before its turn. */
    private boolean mcc$offer(ChunkCompileTaskGenerator task) {
        task.addFinishRunnable(() -> mcc$queue().remove(task));
        return mcc$queue().offer(task);
    }

    /**
     * Puts a compiled layer's vertices into the chunk's buffer ({@code distanceSq}: 1.12 uploaded the nearest first, here they go in the order
     * they come). The game uploads its own sections itself; this serves the chunks legacy code compiles.
     */
    public com.google.common.util.concurrent.ListenableFuture<Object> uploadChunk(legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer layer,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder buffer, RenderChunk chunk, CompiledChunk compiled, double distanceSq) {
        return uploadChunk(layer, buffer, chunk, compiled);
    }

    /** 1.8.9's form, without a distance. Off the render thread the upload waits for {@link #runChunkUploads}. */
    public com.google.common.util.concurrent.ListenableFuture<Object> uploadChunk(legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer layer,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder buffer, RenderChunk chunk, CompiledChunk compiled) {
        if (!legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            var task = com.google.common.util.concurrent.ListenableFutureTask.<Object>create(() -> uploadChunk(layer, buffer, chunk, compiled), null);
            mcc$uploads.add(task);
            return task;
        }
        // OpenGlHelper.useVbo() is always true here, so there is no display list to fill
        uploadVertexBuffer(buffer, chunk.getVertexBufferByLayer(layer.ordinal()));
        buffer.setTranslation(0.0D, 0.0D, 0.0D);
        return com.google.common.util.concurrent.Futures.immediateFuture(null);
    }

    private void uploadVertexBuffer(legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder buffer,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexBuffer target) {
        vertexUploader.setVertexBuffer(target);
        vertexUploader.draw(buffer);
    }

    /** Records a chunk's vertices into a display list, a hair larger than they are (1.12 hid the seams between chunks so). */
    private void uploadDisplayList(legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder buffer, int list, RenderChunk chunk) {
        legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glNewList(list, 4864);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.pushMatrix();
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.translate(-8.0F, -8.0F, -8.0F);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.scale(1.000001F, 1.000001F, 1.000001F);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.translate(8.0F, 8.0F, 8.0F);
        worldVertexUploader.draw(buffer);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.popMatrix();
        legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glEndList();
    }

    boolean mcc$resort(RenderChunk chunk) {
        var section = chunk.mcc$section();
        SectionRenderDispatcher d = modern();
        if (section == null || d == null) return true;
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return section.resortTransparency(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent(), d);
        Minecraft.getInstance().execute(() -> section.resortTransparency(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent(), d));
        return true;
    }

    /** Finishes the waiting tasks legacy code queued. (The modern dispatcher's own are dropped by the level renderer.) */
    public void clearChunkUpdates() {
        for (ChunkCompileTaskGenerator task; (task = mcc$queue().poll()) != null; ) task.finish();
    }

    public void stopChunkUpdates() {
        clearChunkUpdates();
        while (runChunkUploads(0L)) {
        }
    }

    /** Stops legacy work without uploading into the renderer of a departing world. */
    public void mcc$discardWorldWork() {
        var other = mcc$otherQueue;
        mcc$discard(queueChunkUpdates);
        if (other != null && other != queueChunkUpdates) mcc$discard(other);
        for (Runnable upload; (upload = mcc$uploads.poll()) != null; ) {
            if (upload instanceof java.util.concurrent.Future<?> future) future.cancel(false);
        }
    }

    private static void mcc$discard(Queue<ChunkCompileTaskGenerator> queue) {
        try {
            for (ChunkCompileTaskGenerator task; (task = queue.poll()) != null; ) {
                try {
                    task.finish();
                } catch (RuntimeException | LinkageError e) {
                    org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("ChunkCompileTaskGenerator.finish", task, e, null);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("ChunkRenderDispatcher.queue", queue, e, null);
        }
    }

    public boolean hasNoChunkUpdates() {
        SectionRenderDispatcher d = modern();
        return mcc$queue().isEmpty() && mcc$uploads.isEmpty() && (d == null || d.isQueueEmpty());
    }

    public boolean hasNoFreeRenderBuilders() {
        SectionRenderDispatcher d = modern();
        return d != null && d.getFreeBufferCount() == 0;
    }

    /** The buffers are not pooled here (see {@link #allocateRenderBuilder}). */
    public void freeRenderBuilder(RegionRenderCacheBuilder builder) {
    }

    public RegionRenderCacheBuilder allocateRenderBuilder() throws InterruptedException {
        return RegionRenderCacheBuilder.mcc$small();
    }

    public ChunkCompileTaskGenerator getNextChunkUpdate() throws InterruptedException {
        return mcc$queue().take();
    }

    public void stopWorkerThreads() {
        clearChunkUpdates();
        for (ChunkRenderWorker worker : listThreadedWorkers) worker.notifyToStop();
        listThreadedWorkers.clear();
    }
}
