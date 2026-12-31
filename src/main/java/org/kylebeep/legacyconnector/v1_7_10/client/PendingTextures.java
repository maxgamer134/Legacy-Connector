package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/**
 * GL textures that legacy code creates on a thread without a GL context. Legacy mods ran their lifecycle (preInit, init, a
 * texture made in a constructor) on the client's main thread, which owned the GL context; here those run on loader worker
 * threads, where a native GL call would abort the JVM. Dropping the calls (the old behaviour) left the texture empty while the mod
 * believed it uploaded (a minimap's clip mask: an empty mask wrote no depth, so every map tile failed the depth test and the
 * minimap stayed black).
 *
 * <p>Off the render thread {@code glGenTextures} hands out a pending handle (a range no driver returns). Binding it on that thread
 * makes it the thread's bound texture, and what targets it there (texture parameters, image uploads, the TextureUtil helpers) is
 * recorded, pixel data copied as GL would have read it at the call. The first time the handle reaches GL on the render thread
 * (a bind, an upload, a delete) a real texture is made and the recorded calls are replayed into it in order; from then on the
 * handle stands for that texture. Calls on a worker thread that target an ordinary texture id stay no-ops, as before (chunk
 * building threads bind the atlases; there is nothing to defer for them).</p>
 */
public final class PendingTextures {
    /** Pending handles: above every id a driver hands out in practice and outside the shim's other handle ranges (0x4..., 0x5...). */
    public static final int FIRST = 0x60000000;
    public static final int END = 0x70000000;

    private static final AtomicInteger NEXT = new AtomicInteger(FIRST);
    private static final Map<Integer, Pending> PENDING = new ConcurrentHashMap<>();
    /** The texture bound to GL_TEXTURE_2D by legacy code on this (worker) thread: a pending handle, or 0. */
    private static final ThreadLocal<int[]> BOUND = ThreadLocal.withInitial(() -> new int[1]);

    private static final class Pending {
        final List<IntConsumer> calls = new ArrayList<>();
        volatile int real;
        boolean deleted;
    }

    private PendingTextures() {}

    public static boolean isPending(int id) {
        return id >= FIRST && id < END;
    }

    /** {@code glGenTextures} off the render thread: a handle for a texture made when it first reaches GL. */
    public static int generate() {
        int id = NEXT.getAndIncrement();
        if (id >= END) {
            NEXT.set(END);
            return 0;
        }
        PENDING.put(id, new Pending());
        return id;
    }

    /** A legacy bind of {@code GL_TEXTURE_2D} off the render thread. */
    public static void noteBind(int id) {
        BOUND.get()[0] = isPending(id) ? id : 0;
    }

    /** The pending handle legacy code bound on this worker thread, or 0. */
    public static int bound() {
        return BOUND.get()[0];
    }

    /**
     * Records {@code call} (given the real texture's id, which is bound to GL_TEXTURE_2D when it runs) for the pending texture {@code id}.
     * Returns false when {@code id} is not a pending handle, so the caller keeps its own off-thread behaviour.
     */
    public static boolean record(int id, IntConsumer call) {
        if (!isPending(id)) return false;
        Pending p = PENDING.get(id);
        if (p == null) return true; // never handed out, or deleted: GL ignores calls on it
        synchronized (p) {
            if (p.deleted) return true;
            if (p.real == 0) {
                p.calls.add(call);
                return true;
            }
        }
        int real = p.real;
        RenderSystem.recordRenderCall(() -> replay(real, List.of(call)));
        return true;
    }

    /** Records a call aimed at the texture bound on this worker thread; false when that is not a pending handle. */
    public static boolean recordBound(IntConsumer call) {
        return record(bound(), call);
    }

    /**
     * The GL texture for {@code id}: ordinary ids unchanged; a pending handle becomes a real texture on its first use on the render
     * thread, filled with what was recorded for it. Off the render thread an unrealized handle gives 0.
     */
    public static int resolve(int id) {
        if (!isPending(id)) return id;
        Pending p = PENDING.get(id);
        if (p == null) return 0;
        int real = p.real;
        if (real != 0) return real;
        if (!RenderSystem.isOnRenderThread()) return 0;
        List<IntConsumer> calls;
        synchronized (p) {
            if (p.deleted) return 0;
            if (p.real != 0) return p.real;
            real = GlStateManager._genTexture();
            calls = new ArrayList<>(p.calls);
            p.calls.clear();
            p.real = real;
        }
        replay(real, calls);
        return real;
    }

    /**
     * Makes every texture still waiting for its first use (render thread, once the mods have loaded): 1.7.10 had them on the graphics card by then, here
     * their pixels would stay in memory until something draws them, for many the whole session.
     */
    public static void makeWaiting() {
        for (Map.Entry<Integer, Pending> e : PENDING.entrySet()) {
            boolean filled;
            synchronized (e.getValue()) {
                filled = !e.getValue().calls.isEmpty();
            }
            if (filled) resolve(e.getKey());
        }
    }

    /** {@code glDeleteTextures} of a pending handle: its recorded calls are dropped, its texture deleted if it was made. */
    public static void delete(int id) {
        Pending p = PENDING.remove(id);
        if (p == null) return;
        int real;
        synchronized (p) {
            p.deleted = true;
            p.calls.clear();
            real = p.real;
        }
        if (real == 0) return;
        if (RenderSystem.isOnRenderThread()) GlStateManager._deleteTexture(real);
        else RenderSystem.recordRenderCall(() -> GlStateManager._deleteTexture(real));
    }

    /** Runs recorded calls with {@code real} bound, then gives GL_TEXTURE_2D of the active unit back to what was bound. */
    private static void replay(int real, List<IntConsumer> calls) {
        if (calls.isEmpty()) return;
        int previous = org.lwjgl.opengl.GL11C.glGetInteger(org.lwjgl.opengl.GL11C.GL_TEXTURE_BINDING_2D);
        int byNumber = RenderContext.mcc$boundById();
        GlStateManager._bindTexture(real);
        for (IntConsumer call : calls) {
            try {
                call.accept(real);
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/PendingTextures").warn("A deferred texture call failed", e);
            }
        }
        GlStateManager._bindTexture(previous);
        RenderContext.mcc$boundById(byNumber);
    }

    // ------------------------------------------------------------------ copies of the pixel data a call passed

    /** The bytes GL would have read from {@code pixels} at the call (from its position to its limit), in a buffer of their own. */
    public static ByteBuffer copy(ByteBuffer pixels) {
        if (pixels == null) return null;
        ByteBuffer copy = ByteBuffer.allocateDirect(pixels.remaining()).order(ByteOrder.nativeOrder());
        copy.put(pixels.duplicate()).flip();
        return copy;
    }

    public static IntBuffer copy(IntBuffer pixels) {
        if (pixels == null) return null;
        IntBuffer copy = ByteBuffer.allocateDirect(pixels.remaining() * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        copy.put(pixels.duplicate()).flip();
        return copy;
    }

    public static int[] copy(int[] pixels) {
        return pixels == null ? null : pixels.clone();
    }

    public static int[][] copy(int[][] levels) {
        if (levels == null) return null;
        int[][] copy = new int[levels.length][];
        for (int i = 0; i < levels.length; i++) copy[i] = copy(levels[i]);
        return copy;
    }
}
