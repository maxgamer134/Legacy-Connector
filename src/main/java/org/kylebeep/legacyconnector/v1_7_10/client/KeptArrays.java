package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code glDrawArrays} and {@code glDrawElements} from buffer objects, drawn from the GPU from the second draw of unchanged contents on. A mod that keeps
 * its mesh in buffer objects (a sky full of stars) fills them once and draws them every frame; written out, every corner of it was read and built again in
 * each frame. The copies and their limits are those of {@link KeptDraw}, one set for each different call.
 *
 * <p>Only arrays that lie in buffer objects: memory passed with a pointer call may be another at every draw. A buffer that is filled again, mapped or
 * changed in part ends the copies made from it. What a call takes from the current state is told apart as well: colour and light belong to the state a copy
 * is made for, other current texture coordinates end the copies, and under a current normal that lights the draw it is written out.
 */
public final class KeptArrays {
    /** Not final, so that a client scenario can compare the pictures and the times. */
    public static boolean on = true;
    /** Draws of fewer corners stay in the batch with their neighbours: a draw call of its own costs more. */
    static final int MIN_CORNERS = 64;
    /** Different calls remembered at once, and the frames after which one that is no longer drawn may go for a new one. */
    static final int MAX_CALLS = 2048, UNUSED_FRAMES = 200;

    /** Where one array lies; null in a {@link Call} for an array that is off or empty. */
    record Array(int buffer, int size, int type, int stride, long offset) {}

    /** A draw call and everything it reads. {@code elements}: the buffer of the indices, 0 for {@code glDrawArrays}. */
    record Call(int mode, int first, int count, int elements, int type, long offset, Array vertex, Array normal, Array texture, Array colour, Array light) {
        int[] buffers() {
            return java.util.stream.Stream.of(vertex, normal, texture, colour, light, new Array(elements, 0, 0, 0, 0))
                    .filter(a -> a != null && a.buffer != 0).mapToInt(Array::buffer).distinct().toArray();
        }
    }

    /** The copies of one call. */
    static final class Kept {
        private final KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> store;
        /** Contents changed since the last draw; set by whichever thread fills the buffer. */
        volatile boolean changed;
        long lastFrame;
        private double u, v, q = 1;
        private Runnable draw;

        Kept() {
            store = new KeptDraw.Store<>(BakedLists.keeping(new Runnable[] {() -> draw.run()}, true));
        }

        /** The texture coordinates all corners take when the call brings none: others are other contents. */
        void at(double u, double v, double q) {
            if (u != this.u || v != this.v || q != this.q) changed = true;
            this.u = u;
            this.v = v;
            this.q = q;
        }
    }

    private static final Map<Call, Kept> CALLS = new HashMap<>();
    /** The calls that read a buffer. */
    private static final Map<Integer, Set<Call>> READERS = new ConcurrentHashMap<>();
    private static final Set<Integer> CHANGED = ConcurrentHashMap.newKeySet();
    private static long sweptFrame = -1;
    /** Calls drawn from a copy, for the log. */
    private static long drawn;

    private KeptArrays() {}

    /** Whether such a draw may be kept: a filled one of some size. Points and lines are sized for the screen when they are written out. */
    static boolean worth(int mode, int count) {
        return on && count >= MIN_CORNERS && mode >= 4 && mode <= 9; // GL_TRIANGLES to GL_POLYGON
    }

    /** Draws the call from its copy for the current state; false when nothing was drawn. {@code writeOut} draws it corner by corner, for making a copy. */
    static boolean draw(Call call, Runnable writeOut) {
        if (call == null || !RenderSystem.isOnRenderThread() || DisplayLists.recording()) return false;
        Kept kept = kept(call, KeptDraw.frame());
        if (kept == null) return false;
        if (call.texture == null && RenderContext.unitTexture2d()) kept.at(RenderContext.immediate().currentU(), RenderContext.immediate().currentV(), RenderContext.immediate().currentQ());
        if (kept.changed) {
            kept.changed = false;
            kept.store.change();
            kept.store.layers.change();
        }
        if (kept.store.layers.wantsBox() && KeptDraw.Layers.watching(KeptDraw.frame())) kept.store.layers.box(ClientArrays.box(call));
        if (call.normal == null && RenderContext.litByCurrentNormal()) {
            if (RenderContext.depthTestedPass()) kept.store.layers.pass(KeptDraw.frame(), true, RenderContext.writesDepth(), RenderContext::poseKey);
            return false;
        }
        kept.draw = writeOut;
        try {
            boolean done = BakedLists.drawKept(kept.store);
            if (done) drawn++;
            return done;
        } finally {
            kept.draw = null;
        }
    }

    /** The memory of a call, made on its first draw; null when there is no room. Render thread. */
    static Kept kept(Call call, long frame) {
        settle();
        Kept kept = CALLS.get(call);
        if (kept == null) {
            if (CALLS.size() >= MAX_CALLS && !sweep(frame)) return null;
            CALLS.put(call, kept = new Kept());
            for (int buffer : call.buffers()) READERS.computeIfAbsent(buffer, k -> ConcurrentHashMap.newKeySet()).add(call);
        }
        kept.lastFrame = frame;
        return kept;
    }

    /** The contents of a buffer are, or may be, others from now on. Any thread. */
    static void changed(int buffer) {
        if (READERS.containsKey(buffer)) CHANGED.add(buffer);
    }

    /** Marks what the buffers changed since the last draw belong to; a buffer that is gone takes its calls along. */
    private static void settle() {
        if (CHANGED.isEmpty()) return;
        for (Integer buffer : CHANGED) {
            CHANGED.remove(buffer); // before it is looked at: a change that comes now counts for the next draw
            boolean gone = !ClientArrays.exists(buffer);
            Set<Call> readers = READERS.get(buffer);
            if (readers == null) continue;
            for (Call call : java.util.List.copyOf(readers)) {
                if (gone) forget(call);
                else CALLS.get(call).changed = true;
            }
        }
    }

    /** Makes room once a frame at most; false when every call was drawn lately. */
    private static boolean sweep(long frame) {
        if (sweptFrame == frame) return false;
        sweptFrame = frame;
        for (Map.Entry<Call, Kept> e : java.util.List.copyOf(CALLS.entrySet())) if (frame - e.getValue().lastFrame > UNUSED_FRAMES) forget(e.getKey());
        return CALLS.size() < MAX_CALLS;
    }

    private static void forget(Call call) {
        Kept kept = CALLS.remove(call);
        if (kept != null) kept.store.release();
        for (int buffer : call.buffers()) {
            Set<Call> readers = READERS.get(buffer);
            if (readers == null) continue;
            readers.remove(call);
            if (readers.isEmpty()) READERS.remove(buffer);
        }
    }

    /** For the log. */
    static String stats() {
        return CALLS.size() + " array draws known, " + drawn + " drawn from copies";
    }

    /** Calls remembered now. */
    static int calls() {
        return CALLS.size();
    }
}
