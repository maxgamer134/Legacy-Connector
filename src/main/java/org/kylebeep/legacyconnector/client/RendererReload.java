package org.kylebeep.legacyconnector.client;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * A legacy mod's "rebuild every chunk" ({@code RenderGlobal.loadRenderers}). A renderer that asks for it while it draws has the turn of the legacy
 * renderers, and the modern reload may wait for the chunk builder threads to end (Sodium joins them), one of which can be waiting for that same turn:
 * the game would stand still. So such a request, and one from another thread, waits for the render thread's next task; any other runs at once. Leaving
 * the world ends those threads too ({@link #outsideDraw}).
 */
public final class RendererReload {
    /** Number of the newest request that waits. */
    private static final AtomicInteger NEWEST = new AtomicInteger();

    private RendererReload() {}

    public static void request() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        request(mayEndMeshers(mc.isSameThread()), mc::schedule, () -> {
            if (mc.levelRenderer != null) mc.levelRenderer.allChanged();
        });
    }

    /** Runs {@code work}, which may end the chunk builder threads, at once, or as the render thread's next task when a legacy renderer draws now. */
    public static void outsideDraw(Runnable work) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mayEndMeshers(mc.isSameThread())) work.run();
        else mc.schedule(work);
    }

    /** Whether this thread may wait for the chunk builder threads to end: none of them can be waiting for something it has. */
    static boolean mayEndMeshers(boolean renderThread) {
        return renderThread && !org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.active()
                && !org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.holdsTurn();
    }

    /** Several requests that wait are one reload: the newest one's. The game drops waiting tasks when a world is left; the next request still runs. */
    static void request(boolean now, Consumer<Runnable> later, Runnable reload) {
        if (now) {
            reload.run();
            return;
        }
        int number = NEWEST.incrementAndGet();
        later.accept(() -> {
            if (NEWEST.get() == number) reload.run();
        });
    }
}
