package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * GL display lists on top of the emulated fixed-function state. While a list is being compiled, the emulated GL calls and
 * Tessellator draws are kept as actions instead of being run (GL_COMPILE) or as well as being run (GL_COMPILE_AND_EXECUTE);
 * {@code glCallList} replays them against whatever the matrix, colour and texture are at that moment, as the driver did.
 * Legacy renderers compile their geometry once and call the list every frame (OpenBlocks' flags, Mystcraft's books ...).
 *
 * <p>A finished list is kept compiled: its actions in an array, its Tessellator draws as {@link LegacyVertices.Snapshot}s that
 * keep the primitives they assemble into (quads with their face normals, worked out on the first call), so a call per frame
 * only writes vertices. Lists are found by id in a paged table (no boxing per call); ids outside it use a map.</p>
 *
 * <p>A list that is called again and again in the world is baked into GPU meshes by {@link BakedLists} (its recorded draws run once
 * into a recorder, the call after that draws the buffers); what cannot be baked keeps the replay above.</p>
 */
public final class DisplayLists {
    public static final int GL_COMPILE = 4864;
    public static final int GL_COMPILE_AND_EXECUTE = 4865;
    private static final int MAX_DEPTH = 8;
    private static final Runnable[] EMPTY = new Runnable[0];
    private static volatile boolean bake = !"false".equals(Flags.DISPLAY_LIST_BAKE.get());

    /** Turns baking on or off while the game runs (probes and measurements; the switch only sets the start value). */
    public static void setBake(boolean on) {
        bake = on;
    }

    static boolean baking() {
        return bake;
    }

    /** A compiled list: its actions and what {@link BakedLists} keeps of it. */
    static final class Entry {
        final Runnable[] actions;
        /** Calls so far (racy on purpose: only decides when to bake). */
        int calls;
        /** The baked meshes ({@link BakedLists.Baked}), null while there are none. */
        volatile Object baked;
        /** Bakes made so far, and whether baking this list is given up (not bakeable, or its calls never agree with a bake). */
        int bakes;
        volatile boolean off;
        /** Its copies for items in slots ({@link BakedLists#drawInSlot}), null while it was not called there. */
        volatile KeptDraw.Store<RenderContext.SlotState, Entry> slots;
        /** Such a copy: what it was made under. */
        RenderContext.SlotState slot;
        /** Copies per state of a list that is called under several, null until {@link BakedLists} finds that out; render thread only. */
        KeptDraw.Store<RenderContext.BakeState, Entry> kept;
        /** The passes over it that no copy can draw, null until there was one. */
        KeptDraw.Layers layers;
        /** The animated icons it was made with ({@link #drawsSprite}), null without one; render thread only. */
        String[] sprites;

        Entry(Runnable[] actions) {
            this.actions = actions;
        }
    }

    private static final AtomicInteger NEXT = new AtomicInteger(1);
    /** Ids 0 .. PAGES * PAGE - 1 (glGenLists hands them out from 1 up), by page; pages are made on first use. */
    private static final int PAGE_BITS = 10, PAGE = 1 << PAGE_BITS, PAGES = 4096;
    private static final AtomicReferenceArray<AtomicReferenceArray<Entry>> TABLE = new AtomicReferenceArray<>(PAGES);
    /** Lists with ids outside the table (a mod choosing its own ids). */
    private static final Map<Integer, Entry> OTHER = new ConcurrentHashMap<>();
    private static final ThreadLocal<Recording> RECORDING = new ThreadLocal<>();
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private static final class Recording {
        final int id;
        final List<Runnable> actions = new ArrayList<>();
        final boolean execute;
        /** The animated icons the list draws, see {@link #drawsSprite}. */
        final List<String> sprites = new ArrayList<>(0);
        /** The texture the list's code believes bound (1.12.2's state cache, see {@link #recordBind}); null when that is not known. */
        ResourceLocation bound = RenderContext.texture();

        Recording(int id, boolean execute) {
            this.id = id;
            this.execute = execute;
        }
    }

    /** The list being called from outside any list; render thread only. */
    private static Entry calling;

    /** Whether {@link #drawsSprite} has a list to tell. */
    static boolean notesSprites() {
        return COMPILING.get() != 0 || calling != null;
    }

    /**
     * An animated icon was asked for its place in the atlas. A list asks only while it is made (and one that is baked runs no list it calls either), so it
     * keeps the icon's name and says at every call that the icon is drawn: Sodium stops the animation of one nobody draws.
     */
    static void drawsSprite(String id) {
        Recording r = COMPILING.get() == 0 ? null : RECORDING.get();
        if (r != null) {
            if (!r.sprites.contains(id)) r.sprites.add(id);
            return;
        }
        Entry e = calling;
        if (e == null) return;
        if (e.sprites != null) for (String s : e.sprites) if (s.equals(id)) return;
        int n = e.sprites == null ? 0 : e.sprites.length;
        String[] more = n == 0 ? new String[1] : java.util.Arrays.copyOf(e.sprites, n + 1);
        more[n] = id;
        e.sprites = more;
    }

    private DisplayLists() {}

    private static boolean inTable(int id) {
        return id >= 0 && id < PAGES * PAGE;
    }

    static Entry get(int id) {
        if (!inTable(id)) return OTHER.get(id);
        AtomicReferenceArray<Entry> page = TABLE.get(id >>> PAGE_BITS);
        return page == null ? null : page.get(id & (PAGE - 1));
    }

    /** Stores a list and returns the one it replaced (its baked meshes are released by the caller). */
    private static Entry put(int id, Entry entry) {
        if (!inTable(id)) {
            return entry == null ? OTHER.remove(id) : OTHER.put(id, entry);
        }
        int p = id >>> PAGE_BITS;
        AtomicReferenceArray<Entry> page = TABLE.get(p);
        if (page == null) {
            if (entry == null) return null;
            TABLE.compareAndSet(p, null, new AtomicReferenceArray<>(PAGE));
            page = TABLE.get(p);
        }
        return page.getAndSet(id & (PAGE - 1), entry);
    }

    public static int generate(int range) {
        return NEXT.getAndAdd(Math.max(1, range));
    }

    public static void delete(int list, int range) {
        for (int i = 0; i < Math.max(1, range); i++) release(put(list + i, null));
    }

    private static void release(Entry old) {
        if (old == null) return;
        if (old.baked != null) BakedLists.release(old);
        KeptDraw.Store<RenderContext.SlotState, Entry> slots = old.slots;
        if (slots != null) slots.release();
        if (old.kept != null) BakedLists.releaseKept(old);
    }

    /**
     * Lists being compiled on any thread: while none is, {@link #recording} answers without a thread-local lookup, and the emulated
     * GL calls check it before building the action they would record (a lambda per call otherwise).
     */
    private static final AtomicInteger COMPILING = new AtomicInteger();
    /** Whether the render thread compiles one: a list another thread began and never ended would cost each of its calls the lookup. */
    private static boolean renderThreadRecords;

    /** Sets the list this thread compiles; null: none. */
    private static void recordingIs(Recording r) {
        if (r == null) RECORDING.remove();
        else RECORDING.set(r);
        if (RenderSystem.isOnRenderThread()) renderThreadRecords = r != null;
    }

    public static void begin(int list, int mode) {
        if (RECORDING.get() == null) COMPILING.incrementAndGet();
        recordingIs(new Recording(list, mode == GL_COMPILE_AND_EXECUTE));
    }

    public static void end() {
        Recording r = RECORDING.get();
        if (r == null) return;
        recordingIs(null);
        COMPILING.decrementAndGet();
        Entry made = new Entry(r.actions.toArray(EMPTY));
        if (!r.sprites.isEmpty()) made.sprites = r.sprites.toArray(new String[0]);
        release(put(r.id, made));
    }

    /** The list this thread is compiling, or null: for {@link #dropOpened}. */
    static Object open() {
        return COMPILING.get() == 0 ? null : RECORDING.get();
    }

    /**
     * A renderer failed: a list it began and did not end is closed and not kept, or every later draw of this thread would go into it instead of on the
     * screen. {@code then} is what {@link #open} answered before the renderer ran: that list belongs to somebody else and goes on.
     */
    static void dropOpened(Object then) {
        Object now = open();
        if (now == null || now == then) return;
        RECORDING.remove();
        COMPILING.decrementAndGet();
    }

    /** Compiles what {@code body} draws as list {@code id}; a list this thread is compiling at the moment is set aside and goes on afterwards. */
    public static void compile(int id, Runnable body) {
        Recording outer = RECORDING.get();
        if (outer != null) {
            recordingIs(null);
            COMPILING.decrementAndGet();
        }
        try {
            begin(id, GL_COMPILE);
            try {
                body.run();
            } finally {
                end();
            }
        } finally {
            if (outer != null) {
                COMPILING.incrementAndGet();
                recordingIs(outer);
            }
        }
    }

    /**
     * The list of a model part ({@code ModelRenderer.compileDisplayList}), for mods that place the part themselves and call its list. {@code draw} writes the
     * boxes with the light, colour and texture of the moment, so it is run with every call and never baked.
     */
    public static int part(Runnable draw) {
        int id = generate(1);
        Entry entry = new Entry(new Runnable[] {draw});
        entry.off = true;
        release(put(id, entry));
        return id;
    }

    /** {@code glIsList}: a list that was compiled (or is being compiled) under this id and not deleted since. */
    public static boolean exists(int list) {
        if (get(list) != null) return true;
        Recording r = RECORDING.get();
        return r != null && r.id == list;
    }

    public static boolean recording() {
        return COMPILING.get() != 0 && (RenderSystem.isOnRenderThread() ? renderThreadRecords : RECORDING.get() != null);
    }

    /**
     * Keeps {@code action} in the list being compiled.
     *
     * @return true if the action must not run now (compile only); false when nothing is compiling or the list also executes
     */
    public static boolean record(Runnable action) {
        Recording r = RECORDING.get();
        if (r == null) return false;
        r.actions.add(action);
        return !r.execute;
    }

    /**
     * Keeps something today's game draws for the old one (a text, a rectangle or a picture of a screen) in the list being compiled, whole: it is drawn with every call
     * of the list, under the matrix and state of then. The GL calls it makes itself are its own business and are not kept a second time.
     *
     * @return false when nothing is compiling and the caller has to draw
     */
    public static boolean whole(Runnable draw) {
        Recording r = RECORDING.get();
        if (r == null) return false;
        r.actions.add(() -> {
            if (BakedLists.making) throw LIVE; // written by the game's own code, past the recorder: such a list is replayed
            draw.run();
        });
        if (!r.execute) return true;
        recordingIs(null);
        COMPILING.decrementAndGet();
        try {
            draw.run();
        } finally {
            COMPILING.incrementAndGet();
            recordingIs(r);
        }
        return true;
    }

    private static final RuntimeException LIVE = new RuntimeException("text or a picture of a screen in the list", null, false, false) {};

    /**
     * Keeps a bind of a texture in the list being compiled, as the driver kept the {@code glBindTexture} both games' texture managers end in: a call
     * of the list draws with that texture whatever is bound then, and leaves it bound. 1.12.2 ({@code cached}) made the GL call only when its state
     * manager had another texture noted, so binding the texture that is already bound is not part of its list.
     *
     * @return as {@link #record}
     */
    public static boolean recordBind(ResourceLocation texture, boolean cached, Runnable bind) {
        Recording r = RECORDING.get();
        if (r == null) return false;
        if (cached && texture != null && texture.equals(r.bound)) return !r.execute;
        r.bound = texture;
        r.actions.add(bind);
        return !r.execute;
    }

    /** {@code glCallList}: runs a compiled list (lists calling lists are followed to a limited depth). */
    public static void call(int list) {
        if (SectionLists.owns(list)) {
            SectionLists.call(list);
            return;
        }
        Entry e = get(list);
        if (e == null || e.actions.length == 0) return;
        int[] depth = DEPTH.get();
        if (depth[0] >= MAX_DEPTH) return;
        if (e.sprites != null) for (String s : e.sprites) AtlasUV.markActive(s);
        boolean outermost = depth[0] == 0 && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
        if (outermost) calling = e;
        depth[0]++;
        try {
            if (bake && depth[0] == 1 && !e.off && BakedLists.tryCall(e)) return;
            if (e.kept != null && depth[0] == 1 && BakedLists.drawKept(e.kept)) return;
            KeptDraw.Layers layers = depth[0] != 1 ? null : e.layers != null ? e.layers : e.kept != null ? e.kept.layers : null;
            if (layers == null || !layers.wantsBox() || !KeptDraw.Layers.watching(KeptDraw.frame()) || !RenderContext.measure()) {
                for (Runnable a : e.actions) a.run();
                return;
            }
            float[] box = null;
            try {
                for (Runnable a : e.actions) a.run();
            } finally {
                box = RenderContext.measured();
            }
            layers.box(box);
        } finally {
            if (outermost) calling = null;
            depth[0]--;
        }
    }

    /** Replays a list's actions once, for the recorder that bakes it. */
    static void runActions(Entry e) {
        for (Runnable a : e.actions) a.run();
    }

    /** Baked list counts for logs and probes. */
    public static String bakeStats() {
        return BakedLists.stats() + ", " + COMPILING.get() + " being compiled, " + KeptArrays.stats() + ", " + KeptDraw.Layers.writtenOut + " written out for another pass";
    }

    /** Drops every baked mesh (the atlas was stitched again: the baked texture coordinates are stale). */
    public static void clearBaked() {
        BakedLists.clearAll();
    }
}
