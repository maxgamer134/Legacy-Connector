package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyVertices;

/** 1.7.10 Tessellator: buffered legacy geometry, emitted into the active render context on draw(). */
public class Tessellator {
    /** The object in {@code instance}, for the shim itself: shim code may not read a virtual field directly. */
    private static final Tessellator mcc$shared = new Tessellator();

    /**
     * The render thread's Tessellator. Legacy code reads the field through {@link #mcc$get$instance} (a virtual field): a
     * chunk-meshing thread that captures legacy block renderers gets a Tessellator of its own, so it never shares a draw with the
     * render thread (or another chunk thread), and the public fields mods read back ({@link #color}, {@link #isDrawing}) belong to
     * the caller's thread.
     */
    public static final Tessellator instance = mcc$shared;
    private static final ThreadLocal<Tessellator> LOCAL = new ThreadLocal<>();

    /** {@code Tessellator.instance} as legacy code reads it: this thread's own Tessellator once it has one, else the render thread's. */
    public static Tessellator mcc$get$instance() {
        Tessellator own = LOCAL.get();
        return own != null ? own : instance;
    }

    /** Gives the calling thread (a chunk-meshing thread about to capture a block renderer) a Tessellator of its own; idempotent. */
    public static void mcc$bindThread() {
        if (LOCAL.get() == null) LOCAL.set(new Tessellator());
    }

    /**
     * The Tessellator a call on this object draws with. A mod may keep {@code Tessellator.instance} in a field it filled while the game started,
     * which is the render thread's object; its block renderer then draws with that object on a chunk-meshing thread. Such a call goes to the
     * calling thread's own Tessellator, the one the capture reads: on the render thread's object the vertices were dropped (it was not drawing),
     * so the block was invisible, or they landed in whatever the render thread drew at that moment.
     */
    private Tessellator mcc$target() {
        if (this != mcc$shared) return this;
        Tessellator own = LOCAL.get();
        return own != null ? own : this;
    }

    /**
     * Forge 1.7.10's buffer all Tessellators share (nativeBufferSize, 0x200000 ints) and its views, static there: a mod's own Tessellator takes them for its
     * draws. The emulation does not draw from them, so they are made only when a mod reads one.
     */
    private static final class SharedBuffer {
        static final java.nio.ByteBuffer BYTES = GLAllocation.createDirectByteBuffer(0x200000 * 4);
        static final java.nio.IntBuffer INTS = BYTES.asIntBuffer();
        static final java.nio.FloatBuffer FLOATS = BYTES.asFloatBuffer();
        static final java.nio.ShortBuffer SHORTS = BYTES.asShortBuffer();
    }

    public static java.nio.ByteBuffer mcc$get$byteBuffer() {
        return SharedBuffer.BYTES;
    }

    public static java.nio.IntBuffer mcc$get$intBuffer() {
        return SharedBuffer.INTS;
    }

    public static java.nio.FloatBuffer mcc$get$floatBuffer() {
        return SharedBuffer.FLOATS;
    }

    public static java.nio.ShortBuffer mcc$get$shortBuffer() {
        return SharedBuffer.SHORTS;
    }

    private LegacyVertices v() {
        return mcc$target().vertices;
    }

    public boolean isDrawing;
    /**
     * 1.7.10's fields of the same names: the current vertex colour (ABGR, as the real Tessellator packed it) and brightness. Mods read them
     * by reflection to save and restore the state (Applied Energistics 2's RenderBlocksWorkaround keeps the colour of each face it lights
     * and sets it again with setColorRGBA_I for every part drawn from the cached lighting: a failed read gave 0, which drew every cable
     * bus part black).
     */
    public int color = 0xFFFFFFFF;
    public int brightness;
    /**
     * The rest of 1.7.10's draw state, kept as it kept it: {@code startDrawing} clears it, each setter marks what it sets, a finished draw has no vertices. Mods read
     * it by reflection, an access transformer or in a subclass (Schematica Plus copies a draw with it, Factorization draws the quads as lines by
     * changing the mode before the draw ends).
     */
    public int vertexCount, drawMode, normal;
    public boolean hasColor, hasTexture, hasBrightness, hasNormals, isColorDisabled;
    public double textureU, textureV;
    /**
     * The colour and normal last taken up: a mod may write the fields directly instead of calling the setters ({@code hasColor = true; color = abgr;}), which
     * the next vertex then uses. A write is told by them from what the setters themselves noted here.
     */
    private boolean mcc$colorTaken, mcc$normalTaken;
    private int mcc$takenColor, mcc$takenNormal;
    private final LegacyVertices vertices = new LegacyVertices();

    /**
     * 1.7.10's raw buffer view of the draw: 8 ints per vertex (x, y, z, u, v as float bits, colour ABGR, normal, brightness). Mods take
     * {@code rawBufferIndex}, let a block render, then rewrite the new vertices in place (Thermal Dynamics clamps a block into a cover's
     * thin slab; without this its covers were whole blocks, drawn outside their slots). What they write goes back into the draw.
     */
    /** Declared for linking; mod code reads and writes them through the accessors below. */
    public int[] rawBuffer;
    public int rawBufferIndex;
    public double xOffset, yOffset, zOffset;
    /** Phantom: see {@link #mcc$get$rawBufferSize}. */
    @Deprecated
    private int rawBufferSize;
    /** 1.7.10's size of the raw buffer in ints: 0 until the first vertex, then 65536, doubled when fewer than 32 are free. */
    private int mcc$rawSize;
    /** The raw buffer, made when a mod asks for it, and what it held when its first {@link #rawCount} vertices were copied into it. */
    private int[] rawView, rawBefore;
    private int rawCount;
    private static final boolean LITTLE = java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN;

    public static int mcc$get$rawBufferIndex(Tessellator t) {
        return t.v().mcc$vertices().size() * 8;
    }

    public static int[] mcc$get$rawBuffer(Tessellator t) {
        t = t.mcc$target();
        java.util.List<double[]> list = t.vertices.mcc$vertices();
        int n = list.size(), length = Math.max(t.mcc$rawSize, n * 8);
        if (t.rawView == null) {
            t.rawView = new int[length];
            t.rawBefore = new int[length];
            t.rawCount = 0;
        } else if (t.rawView.length < length) {
            t.rawView = java.util.Arrays.copyOf(t.rawView, length);
            t.rawBefore = java.util.Arrays.copyOf(t.rawBefore, length);
        }
        int[] raw = t.rawView, before = t.rawBefore;
        for (int i = Math.min(t.rawCount, n); i < n; i++) {
            double[] v = list.get(i);
            int o = i * 8;
            for (int k = 0; k < 5; k++) raw[o + k] = before[o + k] = Float.floatToRawIntBits((float) v[k]);
            raw[o + 5] = before[o + 5] = mcc$swap((int) (long) v[5]);
            raw[o + 6] = before[o + 6] = 0;
            raw[o + 7] = before[o + 7] = (int) v[6];
        }
        t.rawCount = n;
        return raw;
    }

    public static int mcc$get$rawBufferSize(Tessellator t) {
        return t.mcc$target().mcc$rawSize;
    }

    /** A mod that fills the buffer itself grows it with the size (GTNHLib's Tessellator). */
    public static void mcc$set$rawBufferSize(Tessellator t, int size) {
        t.mcc$target().mcc$rawSize = Math.max(0, size);
    }

    public static double mcc$get$xOffset(Tessellator t) {
        return t.v().mcc$tx();
    }

    public static double mcc$get$yOffset(Tessellator t) {
        return t.v().mcc$ty();
    }

    public static double mcc$get$zOffset(Tessellator t) {
        return t.v().mcc$tz();
    }

    /**
     * Writing the index drops the vertices past it, as the next ones overwrote them; a higher one takes in the vertices the mod wrote into the buffer
     * itself (GTNHLib writes eight ints and moves the index by eight).
     */
    public static void mcc$set$rawBufferIndex(Tessellator t, int index) {
        t = t.mcc$target();
        java.util.List<double[]> list = t.vertices.mcc$vertices();
        int want = Math.max(0, index / 8);
        while (list.size() > want) list.remove(list.size() - 1);
        t.rawCount = Math.min(t.rawCount, list.size());
        if (list.size() == want || t.rawView == null) return;
        int[] raw = mcc$get$rawBuffer(t);
        for (int i = list.size(); i < want && i * 8 + 7 < raw.length; i++) {
            int o = i * 8;
            t.vertices.rawVertex(Float.intBitsToFloat(raw[o]), Float.intBitsToFloat(raw[o + 1]), Float.intBitsToFloat(raw[o + 2]),
                    Float.intBitsToFloat(raw[o + 3]), Float.intBitsToFloat(raw[o + 4]), t.hasColor, mcc$unswap(raw[o + 5]),
                    t.hasBrightness ? raw[o + 7] : -1, t.hasNormals ? raw[o + 6] & 0xFFFFFF : -1);
            System.arraycopy(raw, o, t.rawBefore, o, 8);
            t.rawCount = i + 1;
        }
    }

    /** A replaced buffer takes the place of the view; vertices past the draw's count are not added. */
    public static void mcc$set$rawBuffer(Tessellator t, int[] raw) {
        if (raw == null) return;
        mcc$get$rawBuffer(t);
        t = t.mcc$target();
        t.rawView = raw;
        if (t.rawBefore.length != raw.length) t.rawBefore = java.util.Arrays.copyOf(t.rawBefore, raw.length);
    }

    public static void mcc$set$xOffset(Tessellator t, double x) {
        t.v().translation(x, t.v().mcc$ty(), t.v().mcc$tz());
    }

    public static void mcc$set$yOffset(Tessellator t, double y) {
        t.v().translation(t.v().mcc$tx(), y, t.v().mcc$tz());
    }

    public static void mcc$set$zOffset(Tessellator t, double z) {
        t.v().translation(t.v().mcc$tx(), t.v().mcc$ty(), z);
    }

    /** ARGB to the raw buffer's colour (ABGR on a little-endian machine) and back. */
    private static int mcc$swap(int c) {
        return LITTLE ? c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF : Integer.rotateLeft(c, 8);
    }

    private static int mcc$unswap(int c) {
        return LITTLE ? mcc$swap(c) : Integer.rotateRight(c, 8);
    }

    private void mcc$applyRaw() {
        int[] raw = rawView;
        if (raw == null) return;
        java.util.List<double[]> list = vertices.mcc$vertices();
        int n = Math.min(rawCount, list.size());
        rawCount = 0; // copied anew when it is asked for again
        for (int i = 0; i < n && i * 8 + 7 < raw.length; i++) {
            double[] v = list.get(i);
            for (int k = 0; k < 5; k++) if (raw[i * 8 + k] != rawBefore[i * 8 + k]) v[k] = Float.intBitsToFloat(raw[i * 8 + k]);
            if (raw[i * 8 + 5] != rawBefore[i * 8 + 5]) {
                int c = raw[i * 8 + 5];
                v[5] = mcc$unswap(c) & 0xFFFFFFFFL;
                v[7] = 1.0D;
            }
            // a normal written by hand (Thermal Dynamics gives every vertex of a cover icon the same one, so it is lit evenly)
            if (raw[i * 8 + 6] != rawBefore[i * 8 + 6]) v[9] = LegacyVertices.rawNormal(raw[i * 8 + 6]);
            if (raw[i * 8 + 7] != rawBefore[i * 8 + 7]) {
                v[6] = raw[i * 8 + 7];
                v[8] = 1.0D;
            }
        }
    }

    public int draw() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.draw", this);
        Tessellator target = mcc$target();
        if (target != this) return target.draw();
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.TESSELLATOR.listed()) { // coremod place at its head
            Integer answer = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.tessellatorDraws(this);
            if (answer != null) return answer;
        }
        if (!isDrawing) throw new IllegalStateException("Not tesselating!");
        mcc$applyRaw();
        if (mcc$rawSize > 0x20000 && vertices.mcc$vertices().size() * 8 < mcc$rawSize << 3) { // as 1.7.10 gave a large buffer back
            mcc$rawSize = 0x10000;
            rawView = rawBefore = null;
        }
        isDrawing = false;
        vertexCount = 0;
        vertices.mode(drawMode);
        if (DisplayLists.recording()) {
            // compiling a display list: the draw is kept and replayed by glCallList (also run now when compiling and executing)
            var draw = vertices.take();
            if (!DisplayLists.recording() || !DisplayLists.record(() -> LegacyVertices.emit(draw))) LegacyVertices.emit(draw);
            return draw.vertices().size() * 32;
        }
        // 1.7.10 returns the bytes drawn: eight ints a vertex
        if (!org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.seeThroughParticle(drawMode, vertices.mcc$vertices())) return vertices.end() * 32;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setDepthWrite(false);
        try {
            return vertices.end() * 32;
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setDepthWrite(true);
        }
    }

    /** Whether a draw begun now would hold nothing but what is added to it, so what it drew may be kept and drawn again ({@code GroupObject}). */
    public boolean mcc$mayKeep() {
        return this == mcc$shared && !isDrawing && vertices.mcc$tx() == 0.0D && vertices.mcc$ty() == 0.0D && vertices.mcc$tz() == 0.0D
                && !DisplayLists.recording() && !org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on
                && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    /** Ends the draw without drawing it. */
    public LegacyVertices.Snapshot mcc$take() {
        if (!isDrawing) throw new IllegalStateException("Not tesselating!");
        mcc$applyRaw();
        isDrawing = false;
        vertexCount = 0;
        vertices.mode(drawMode);
        return vertices.take();
    }

    /** Keeps the plain quads drawn with it instead of drawing them (a model box that draws itself, see ModelBox). */
    public static final class mcc$Recorder extends Tessellator {
        private final java.util.ArrayList<double[]> kept = new java.util.ArrayList<>();
        private boolean plain = true;

        @Override
        public int draw() {
            if (!isDrawing) throw new IllegalStateException("Not tesselating!");
            Tessellator self = this;
            self.mcc$applyRaw();
            isDrawing = false;
            vertexCount = 0;
            self.vertices.mode(drawMode);
            var draw = self.vertices.take();
            int n = draw.vertices().size();
            if (draw.mode() != LegacyVertices.GL_QUADS || n % 4 != 0) plain = false;
            for (double[] v : draw.vertices()) if (v.length < 10 || v[7] != 0.0D || v[8] != 0.0D) plain = false;
            kept.addAll(draw.vertices());
            return n * 32;
        }

        /** x, y, z, u, v and the normal of each vertex; null when something else than uncoloured quads was drawn, or nothing. */
        public float[] quads() {
            if (!plain || kept.isEmpty() || isDrawing) return null;
            float[] out = new float[kept.size() * 8];
            int o = 0;
            for (double[] v : kept) {
                for (int k = 0; k < 5; k++) out[o + k] = (float) v[k];
                int p = (int) v[9];
                boolean normal = (p & 0x1000000) != 0;
                out[o + 5] = normal ? (byte) p / 127.0F : 0.0F;
                out[o + 6] = normal ? (byte) (p >> 8) / 127.0F : 1.0F;
                out[o + 7] = normal ? (byte) (p >> 16) / 127.0F : 0.0F;
                o += 8;
            }
            return out;
        }
    }

    /** Forge's texture switch splits the current batch without starting a new legacy draw. */
    public void mcc$flush() {
        Tessellator target = mcc$target();
        if (target != this) {
            target.mcc$flush();
            return;
        }
        if (!isDrawing) return;
        draw();
        vertices.resume();
        isDrawing = true;
    }

    /** Leaves a draw that a failed legacy renderer began and never ended, so the next renderer does not hit "Already tesselating!". */
    public void mcc$reset() {
        Tessellator target = mcc$target();
        if (target != this) {
            target.mcc$reset();
            return;
        }
        // (a mod may have ended the draw itself: isDrawing = false, then reset())
        if (!isDrawing && vertexCount == 0) return;
        isDrawing = false;
        vertexCount = 0;
        rawCount = 0;
        vertices.cancel();
    }

    static {
        org.kylebeep.legacyconnector.core.client.SharedTessellators.add(new org.kylebeep.legacyconnector.core.client.SharedTessellators.Shared() {
            @Override
            public boolean atRest() {
                Tessellator t = mcc$get$instance();
                LegacyVertices v = t.v();
                return !t.isDrawing && v.mcc$tx() == 0 && v.mcc$ty() == 0 && v.mcc$tz() == 0;
            }

            @Override
            public double[] now() {
                Tessellator t = mcc$get$instance();
                LegacyVertices v = t.v();
                return new double[] {v.mcc$tx(), v.mcc$ty(), v.mcc$tz(), t.isDrawing ? 1.0D : 0.0D};
            }

            @Override
            public void translation(double x, double y, double z) {
                mcc$get$instance().v().translation(x, y, z);
            }

            @Override
            public void drop() {
                mcc$get$instance().mcc$reset();
            }
        });
    }

    /** Drops what was recorded since the last draw (GTNH's and later Forge's {@code reset()}); an unfinished draw is abandoned. */
    public void reset() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.reset", this);
        mcc$reset();
    }

    public void startDrawingQuads() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.startDrawingQuads", this);
        startDrawing(LegacyVertices.GL_QUADS);
    }

    public void startDrawing(int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.startDrawing", this, mode);
        Tessellator target = mcc$target();
        if (target != this) {
            // the mod looked at this object's isDrawing (the render thread's) before it began: a draw open on its own thread ends here, as it would have ended it
            if (target.isDrawing) target.draw();
            target.startDrawing(mode);
            if (!isDrawing) hasColor = hasNormals = mcc$colorTaken = mcc$normalTaken = false;
            return;
        }
        if (isDrawing) throw new IllegalStateException("Already tesselating!");
        isDrawing = true;
        vertexCount = 0;
        drawMode = mode;
        hasNormals = hasColor = hasTexture = hasBrightness = isColorDisabled = mcc$colorTaken = mcc$normalTaken = false;
        vertices.begin(mode);
    }

    public void setTextureUV(double u, double v) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setTextureUV", this, u, v);
        Tessellator t = mcc$target();
        t.hasTexture = true;
        t.textureU = u;
        t.textureV = v;
        t.vertices.uv(u, v);
    }

    public void setBrightness(int brightness) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setBrightness", this, brightness);
        Tessellator t = mcc$target();
        t.hasBrightness = true;
        t.brightness = brightness;
        t.vertices.light(brightness);
    }

    /** {@link #setBrightness} for a standard block's face; {@code place}: it is the world's light of the place the face looks at, not a glow. */
    public void mcc$faceBrightness(int brightness, boolean place, boolean block) {
        setBrightness(brightness);
        if (place) mcc$target().vertices.lightOfPlace();
        else if (block) mcc$target().vertices.lightOfBlock();
    }

    public void setColorOpaque_F(float r, float g, float b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setColorOpaque_F", this, r, g, b);
        setColorOpaque((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F));
    }

    public void setColorRGBA_F(float r, float g, float b, float a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setColorRGBA_F", this, r, g, b, a);
        setColorRGBA((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (a * 255.0F));
    }

    public void setColorOpaque(int r, int g, int b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setColorOpaque", this, r, g, b);
        setColorRGBA(r, g, b, 255);
    }

    public void setColorRGBA(int r, int g, int b, int a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setColorRGBA", this, r, g, b, a);
        // 1.7.10 clamped each component to 0-255: a fade computed past its end (CandyCraft's weather, alpha -510) is 0, not its low byte
        r = Math.max(0, Math.min(255, r));
        g = Math.max(0, Math.min(255, g));
        b = Math.max(0, Math.min(255, b));
        a = Math.max(0, Math.min(255, a));
        v().color(r, g, b, a);
        own(r, g, b, a);
    }

    /** A colour the mod set, which counts for nothing once it disabled the colour of the draw. */
    private void own(int r, int g, int b, int a) {
        Tessellator t = mcc$target();
        if (t.isColorDisabled) return;
        t.hasColor = true;
        note(r, g, b, a);
    }

    private static int to255(float f) {
        return Math.max(0, Math.min(255, (int) (f * 255.0F)));
    }

    private void note(int r, int g, int b, int a) {
        Tessellator t = mcc$target();
        t.color = (a & 255) << 24 | (b & 255) << 16 | (g & 255) << 8 | (r & 255);
        t.mcc$takenColor = t.color;
        t.mcc$colorTaken = true;
        if (t == this || isDrawing) return; // the render thread draws with this object: its colour stays
        color = mcc$takenColor = t.color;
        mcc$colorTaken = true;
    }

    /**
     * Records the colour 1.7.10's renderer would have set for an untinted face (its shade) in {@link #color} without making it the vertex colour:
     * the emulation draws such faces uncoloured so the modern pipeline shades them, while a mod that reads the field back sees what it saw in 1.7.10.
     */
    public void mcc$noteFaceColor(float shade) {
        int c = to255(shade);
        note(c, c, c, 255);
    }

    /** Marks what is drawn until the matching call with false as a standard block's faces (smooth lit in 1.7.10); returns the previous value. */
    public boolean mcc$standardFaces(boolean on) {
        return v().standardFaces(on);
    }

    public void setColorOpaque_I(int rgb) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setColorOpaque_I", this, rgb);
        setColorOpaque(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
    }

    public void setColorRGBA_I(int rgb, int alpha) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setColorRGBA_I", this, rgb, alpha);
        setColorRGBA(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha);
    }

    /** The explicit vertex colour (ARGB), or -1 when none is set (the emulation then lets the modern pipeline shade). */
    public long mcc$colorState() {
        return v().colorState();
    }

    public void mcc$setColorState(long state) {
        v().setColorState(state);
        if (state >= 0) note((int) (state >> 16) & 255, (int) (state >> 8) & 255, (int) state & 255, (int) (state >> 24) & 255);
    }

    public void disableColor() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.disableColor", this);
        Tessellator t = mcc$target();
        t.isColorDisabled = true;
        t.vertices.disableColor();
    }

    public void setNormal(float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setNormal", this, x, y, z);
        Tessellator t = mcc$target();
        t.hasNormals = true;
        t.normal = t.mcc$takenNormal = (byte) (int) (x * 127.0F) & 255 | ((byte) (int) (y * 127.0F) & 255) << 8 | ((byte) (int) (z * 127.0F) & 255) << 16;
        t.mcc$normalTaken = true;
        if (t != this && !isDrawing) {
            normal = mcc$takenNormal = t.normal;
            mcc$normalTaken = true;
        }
        t.vertices.normal(x, y, z);
    }

    public void setTranslation(double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.setTranslation", this, x, y, z);
        v().translation(x, y, z);
    }

    public void addTranslation(float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.addTranslation", this, x, y, z);
        v().addTranslation(x, y, z);
    }

    public void addVertexWithUV(double x, double y, double z, double u, double v) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.addVertexWithUV", this, x, y, z, u, v);
        setTextureUV(u, v);
        addVertex(x, y, z);
    }

    public void addVertex(double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.addVertex", this, x, y, z);
        Tessellator t = mcc$target();
        if (t == this || !isDrawing) { // the shared object's fields are the render thread's while that draws with it
            if (hasColor && (!mcc$colorTaken || color != mcc$takenColor)) {
                t.vertices.color(color & 255, color >> 8 & 255, color >> 16 & 255, color >>> 24);
                mcc$takenColor = color;
                mcc$colorTaken = true;
            }
            if (hasNormals && (!mcc$normalTaken || normal != mcc$takenNormal)) {
                t.vertices.normal((byte) normal / 127.0F, (byte) (normal >> 8) / 127.0F, (byte) (normal >> 16) / 127.0F);
                mcc$takenNormal = normal;
                mcc$normalTaken = true;
            }
        }
        if (t.vertices.isDrawing()) {
            t.vertexCount++;
            if (t.vertices.mcc$vertices().size() * 8 >= t.mcc$rawSize - 32) t.mcc$rawSize = t.mcc$rawSize == 0 ? 0x10000 : t.mcc$rawSize * 2;
        }
        t.vertices.vertex(x, y, z);
    }

    /** Forge: set while the chunk renderer draws world geometry (mods check it to tell world from item rendering). */
    public static boolean renderingWorldRenderer = false;
    /** Forge: whether the draw uses the default (block atlas) texture. */
    public boolean defaultTexture = false;

    public void func_154352_a(byte r, byte g, byte b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("T7.func_154352_a", this, r, g, b);
        setColorOpaque(r & 255, g & 255, b & 255);
    }

    /**
     * Sorts the quads drawn so far back to front as seen from (x, y, z) (translucent geometry, as 1.7.10's chunk renderer did) and
     * returns them as a vertex state in 1.7.10's raw format: 8 ints per vertex (x, y, z, u, v as float bits, colour ABGR, light,
     * normal).
     */
    public legacyconnector.v1_7_10.net.minecraft.client.shader.TesselatorVertexState getVertexState(float x, float y, float z) {
        mcc$target().mcc$applyRaw();
        java.util.List<double[]> list = v().mcc$vertices();
        int quads = list.size() / 4;
        double cx = x + v().mcc$tx(), cy = y + v().mcc$ty(), cz = z + v().mcc$tz();
        Integer[] order = new Integer[quads];
        double[] dist = new double[quads];
        for (int q = 0; q < quads; q++) {
            order[q] = q;
            double mx = 0, my = 0, mz = 0;
            for (int i = 0; i < 4; i++) {
                double[] v = list.get(q * 4 + i);
                mx += v[0] * 0.25D;
                my += v[1] * 0.25D;
                mz += v[2] * 0.25D;
            }
            mx -= cx;
            my -= cy;
            mz -= cz;
            dist[q] = mx * mx + my * my + mz * mz;
        }
        java.util.Arrays.sort(order, (a, b) -> Double.compare(dist[b], dist[a]));
        java.util.List<double[]> sorted = new java.util.ArrayList<>(list.size());
        for (int q = 0; q < quads; q++) {
            for (int i = 0; i < 4; i++) sorted.add(list.get(order[q] * 4 + i));
        }
        for (int i = quads * 4; i < list.size(); i++) sorted.add(list.get(i));
        list.clear();
        list.addAll(sorted);
        int[] raw = new int[list.size() * 8];
        boolean color = false;
        for (int i = 0; i < list.size(); i++) {
            double[] v = list.get(i);
            int o = i * 8;
            raw[o] = Float.floatToRawIntBits((float) v[0]);
            raw[o + 1] = Float.floatToRawIntBits((float) v[1]);
            raw[o + 2] = Float.floatToRawIntBits((float) v[2]);
            raw[o + 3] = Float.floatToRawIntBits((float) v[3]);
            raw[o + 4] = Float.floatToRawIntBits((float) v[4]);
            int argb = (int) (long) v[5];
            raw[o + 5] = argb & 0xFF00FF00 | (argb & 255) << 16 | (argb >> 16) & 255;
            raw[o + 7] = (int) v[6]; // 6 holds the normal
            color |= v.length > 7 && v[7] != 0.0D;
        }
        var state = new legacyconnector.v1_7_10.net.minecraft.client.shader.TesselatorVertexState(raw, raw.length, list.size(), mcc$target().hasTexture, mcc$target().hasBrightness,
                mcc$target().hasNormals, color);
        // copies: the draw's own vertex arrays are reused by the next draws
        java.util.List<double[]> kept = new java.util.ArrayList<>(list.size());
        for (double[] v : list) kept.add(v.clone());
        state.mcc$vertices = kept;
        return state;
    }

    /** Replaces the vertices of the current draw with a saved state (one of {@link #getVertexState}, or built from raw data). */
    public void setVertexState(legacyconnector.v1_7_10.net.minecraft.client.shader.TesselatorVertexState state) {
        Tessellator t = mcc$target();
        t.mcc$applyRaw();
        while (state.getRawBuffer().length > t.mcc$rawSize && t.mcc$rawSize > 0) t.mcc$rawSize <<= 1;
        t.vertexCount = state.getVertexCount();
        t.hasTexture = state.getHasTexture();
        t.hasBrightness = state.getHasBrightness();
        t.hasColor = state.getHasColor();
        t.hasNormals = state.getHasNormals();
        java.util.List<double[]> list = t.vertices.mcc$vertices();
        list.clear();
        if (state.mcc$vertices != null) {
            // copies: the state can be set again, and the draw's arrays are reused once it ends
            for (double[] v : state.mcc$vertices) list.add(v.clone());
            return;
        }
        int[] raw = state.getRawBuffer();
        int n = Math.min(state.getVertexCount(), raw.length / 8);
        for (int i = 0; i < n; i++) {
            int o = i * 8;
            int abgr = raw[o + 5];
            long argb = (abgr & 0xFF00FF00 | (abgr & 255) << 16 | (abgr >> 16) & 255) & 0xFFFFFFFFL;
            list.add(new double[] {Float.intBitsToFloat(raw[o]), Float.intBitsToFloat(raw[o + 1]), Float.intBitsToFloat(raw[o + 2]),
                    Float.intBitsToFloat(raw[o + 3]), Float.intBitsToFloat(raw[o + 4]), argb, state.getHasBrightness() ? raw[o + 7] : -1,
                    state.getHasColor() ? 1.0D : 0.0D});
        }
    }
}
