package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Assembles legacy immediate-mode geometry (Tessellator, glBegin/glEnd) into quads for {@link RenderContext}:
 * quads as they are, triangles/fans/strips as degenerate quads, points as screen-aligned squares {@code glPointSize} pixels wide
 * (lines go through the line pipeline, see {@link RenderContext#line}).
 *
 * <p>An instance belongs to one thread (the Tessellator and the glBegin vertices are per thread). The vertex arrays of a draw
 * that is emitted right away are reused by the next draws, so a renderer drawing thousands of vertices a frame allocates none;
 * a draw kept for later ({@link #take}, display lists and vertex states) keeps its arrays.</p>
 */
public final class LegacyVertices {
    public static final int GL_POINTS = 0, GL_LINES = 1, GL_LINE_LOOP = 2, GL_LINE_STRIP = 3, GL_TRIANGLES = 4,
            GL_TRIANGLE_STRIP = 5, GL_TRIANGLE_FAN = 6, GL_QUADS = 7, GL_QUAD_STRIP = 8, GL_POLYGON = 9;
    /** Doubles per vertex: x, y, z, u, v, argb, light, own colour, own light (set by setBrightness, not the context's;
     * {@link #LIGHT_OF_PLACE} when that is the world's light in front of a standard block's face, {@link #LIGHT_OF_BLOCK} when the block answered it), normal
     * current when the vertex was added (three signed bytes like 1.7.10's Tessellator, bit 24 set; 0 = none), atlas UV (1 when its UVs came
     * from an atlas icon while a block was captured, see {@link RenderContext#takeAtlasUv}). */
    public static final int STRIDE = 14;
    /** Set in a vertex's normal slot when the mod wrote the normal into the raw buffer itself; the three bytes it wrote are below it. */
    public static final int RAW_NORMAL = 0x2000000;

    /** The normal slot of a vertex whose normal the mod wrote into the raw buffer. */
    public static int rawNormal(int written) {
        return RAW_NORMAL | written & 0xFFFFFF;
    }

    private static boolean hasRawNormal(double[] v) {
        return v.length > 9 && ((int) v[9] & RAW_NORMAL) != 0;
    }

    /** Index of the atlas-UV tag in a vertex array. */
    public static final int ATLAS_UV = 10;
    /** Index of the mark of a standard block's face (see {@link #standardFaces}) in a vertex array. */
    public static final int STANDARD = 11;
    /** The own-light mark of a brightness that is the world's light in front of the face (see {@link #lightOfPlace}). */
    static final double LIGHT_OF_PLACE = 2.0D;
    /** The own-light mark of a brightness the drawn block itself answered for its face, other than the world's there (see {@link #lightOfBlock}). */
    static final double LIGHT_OF_BLOCK = 3.0D;
    /** The q its texture coordinates (slots 3 and 4) were divided by, see RenderContext.quad. */
    public static final int Q = 12;
    /** 1 on a corner whose edge to the next is not drawn when the face is drawn as lines ({@code glEdgeFlag}). */
    public static final int NO_EDGE = 13;
    /** Vertex arrays kept for reuse at most (a huge draw must not keep its memory for good). */
    private static final int MAX_SPARE = 16384;

    private final List<double[]> vertices = new ArrayList<>();
    private final ArrayList<double[]> spare = new ArrayList<>();
    private int mode = GL_QUADS;
    private boolean drawing;
    private double u, v, q = 1;
    private boolean noEdge;
    private int argb = 0xFFFFFFFF;
    private boolean hasColor;
    private int light = -1;
    private boolean lightOfPlace, lightOfBlock;
    private float nx, ny = 1, nz;
    private boolean hasNormal;
    /** Packed normal of the next vertex (see STRIDE), and whether the draw set different normals (one per face or vertex). */
    private int packedNormal;
    private boolean normalVaried;
    private double tx, ty, tz;
    private boolean colorDisabled;
    private boolean standardFaces;

    /**
     * Marks the vertices added until the matching call with false as faces of a standard block, which 1.7.10 lit smoothly; returns the previous
     * value. Kept on each vertex: a block's faces are emitted together when the draw ends, long after the standard block was drawn.
     */
    public boolean standardFaces(boolean on) {
        boolean was = standardFaces;
        standardFaces = on;
        return was;
    }

    /** Whether a vertex was added as part of a standard block's face. */
    static boolean standard(double[] v) {
        return v.length > STANDARD && v[STANDARD] != 0.0D;
    }

    public void begin(int mode) {
        this.mode = mode;
        this.drawing = true;
        recycle();
        hasColor = false;
        hasNormal = false;
        normalVaried = false;
        colorDisabled = false;
        light = -1;
    }

    /** The primitive the draw's vertices are taken as when it ends. */
    public void mode(int mode) {
        this.mode = mode;
    }

    /** Continues a draw split by a texture binding, keeping its current vertex attributes and primitive mode. */
    public void resume() {
        drawing = true;
        normalVaried = false;
    }

    /** Drops geometry begun but never ended (a legacy renderer that threw midway). */
    public void cancel() {
        drawing = false;
        recycle();
    }

    /** Clears the current vertices, keeping their arrays for the next draws. */
    private void recycle() {
        int n = vertices.size();
        for (int i = 0; i < n && spare.size() < MAX_SPARE; i++) {
            double[] a = vertices.get(i);
            if (a.length == STRIDE) spare.add(a); // (a vertex state can bring shorter arrays)
        }
        vertices.clear();
    }

    public boolean isDrawing() {
        return drawing;
    }

    public void uv(double u, double v) {
        uv(u, v, 1);
    }

    /** {@code glTexCoord4}: the coordinates divided by {@code q}, and q for what lies between the corners. */
    public void uv(double u, double v, double q) {
        this.u = u;
        this.v = v;
        this.q = q;
    }

    /**
     * The vertices so far keep the colour that was current when they were added, although none was set since the draw began (a ring whose inner edge has
     * the colour set before {@code glBegin} and whose outer one is set in between: without this both took the last colour).
     */
    public void keepColors() {
        if (hasColor) return;
        for (int i = 0; i < vertices.size(); i++) vertices.get(i)[7] = 1.0D;
    }

    /** The current texture coordinates, which every vertex takes that brings none; they outlive a draw. */
    double currentU() {
        return u;
    }

    double currentV() {
        return v;
    }

    double currentQ() {
        return q;
    }

    public void color(float r, float g, float b, float a) {
        if (colorDisabled) return;
        argb = clamp(a) << 24 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
        hasColor = true;
    }

    public void color(int r, int g, int b, int a) {
        if (colorDisabled) return;
        argb = (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
        hasColor = true;
    }

    public void disableColor() {
        colorDisabled = true;
    }

    /** The explicit colour (ARGB) or -1 when none is set, for {@link #setColorState}. */
    public long colorState() {
        return hasColor ? argb & 0xFFFFFFFFL : -1L;
    }

    public void setColorState(long state) {
        hasColor = state >= 0;
        if (hasColor) argb = (int) state;
    }

    private static int clamp(float f) {
        return Math.max(0, Math.min(255, (int) (f * 255.0F)));
    }

    /** The light just set is the world's own in front of a standard block's face: a bright one is no glow of the block. Until the next {@link #light}. */
    public void lightOfPlace() {
        lightOfPlace = true;
    }

    /** The light just set is the block's own answer for a standard face, and not the world's there. Until the next {@link #light}. */
    public void lightOfBlock() {
        lightOfBlock = true;
    }

    public void light(int packed) {
        this.light = packed;
        this.lightOfPlace = false;
        this.lightOfBlock = false;
    }

    public void normal(float x, float y, float z) {
        int packed = 0x1000000 | (clampByte(x) & 0xFF) | (clampByte(y) & 0xFF) << 8 | (clampByte(z) & 0xFF) << 16;
        if (hasNormal && packed != packedNormal) normalVaried = true;
        packedNormal = packed;
        nx = x;
        ny = y;
        nz = z;
        hasNormal = true;
    }

    private static int clampByte(float f) {
        return Math.max(-127, Math.min(127, Math.round(f * 127.0F)));
    }

    /** The normal a vertex was added with, or null (none set, or a vertex array from elsewhere). */
    private static float[] ownNormal(double[] v) {
        if (v.length <= 9) return null;
        int p = (int) v[9];
        if ((p & 0x1000000) == 0) return null;
        return new float[] {(byte) p / 127.0F, (byte) (p >> 8) / 127.0F, (byte) (p >> 16) / 127.0F};
    }

    /**
     * The normal of a quad as a whole in a draw that set a normal per face or vertex: the sum of its first three corners' normals, or null when the
     * draw did not vary its normal (one normal for the whole draw lights all of it, as GL did). It serves what keeps one normal per quad (captured
     * blocks) and corners without a normal; a drawn corner is lit by its own ({@link RenderContext.State#cornerNormals}).
     */
    private static float[] variedNormal(Snapshot s, double[] a, double[] b, double[] c) {
        if (!s.varied) return null;
        float x = 0, y = 0, z = 0;
        for (double[] v : new double[][] {a, b, c}) {
            float[] n = ownNormal(v);
            if (n == null) continue;
            x += n[0];
            y += n[1];
            z += n[2];
        }
        double len = Math.sqrt(x * x + y * y + z * z);
        return len > 1.0E-6 ? new float[] {(float) (x / len), (float) (y / len), (float) (z / len)} : null;
    }

    public void translation(double x, double y, double z) {
        tx = x;
        ty = y;
        tz = z;
    }

    public void addTranslation(double x, double y, double z) {
        tx += x;
        ty += y;
        tz += z;
    }

    /** {@code glEdgeFlag}: whether the edges from the next corners on are drawn when faces are drawn as lines. */
    public void edge(boolean drawn) {
        noEdge = !drawn;
    }

    boolean edge() {
        return !noEdge;
    }

    /** A corner with a colour, normal and texture coordinates of its own where given (one to four, q last); what is current stays as it was. */
    void evaluated(double x, double y, double z, double[] colour, float[] normal, double[] tex) {
        double u0 = u, v0 = v, q0 = q;
        int argb0 = argb, packed0 = packedNormal;
        boolean color0 = hasColor, normal0 = hasNormal;
        float x0 = nx, y0 = ny, z0 = nz;
        if (colour != null) color((float) colour[0], (float) colour[1], (float) colour[2], (float) colour[3]);
        if (tex != null) {
            double by = tex.length > 3 && tex[3] != 0 ? tex[3] : 1;
            uv(tex[0] / by, tex.length > 1 ? tex[1] / by : 0, by);
        }
        if (normal != null) normal(normal[0], normal[1], normal[2]);
        vertex(x, y, z);
        uv(u0, v0, q0);
        argb = argb0;
        hasColor = color0;
        if (normal != null && !normal0) {
            // the draw keeps the normal its corners were given: it would have none after the last one
            return;
        }
        packedNormal = packed0;
        hasNormal = normal0;
        nx = x0;
        ny = y0;
        nz = z0;
    }

    public void vertex(double x, double y, double z) {
        if (!drawing) return;
        RenderContext.State s = hasColor && light >= 0 ? null : RenderContext.state();
        int color = hasColor ? argb : RenderContext.argb(s);
        int n = spare.size();
        double[] a = n > 0 ? spare.remove(n - 1) : new double[STRIDE];
        a[0] = x + tx;
        a[1] = y + ty;
        a[2] = z + tz;
        a[3] = u;
        a[4] = v;
        a[5] = color & 0xFFFFFFFFL;
        a[6] = light >= 0 ? light : RenderContext.vertexLight(s);
        // [7]: the vertex carries its own colour; otherwise it takes the colour current when the geometry is emitted (display lists replay later)
        a[7] = hasColor ? 1.0D : 0.0D;
        a[8] = light < 0 ? 0.0D : lightOfPlace ? LIGHT_OF_PLACE : lightOfBlock ? LIGHT_OF_BLOCK : 1.0D;
        a[9] = hasNormal ? packedNormal : 0;
        a[ATLAS_UV] = RenderContext.takeAtlasUv() ? 1.0D : 0.0D;
        a[STANDARD] = standardFaces ? 1.0D : 0.0D;
        a[Q] = q;
        a[NO_EDGE] = noEdge ? 1.0D : 0.0D;
        vertices.add(a);
    }

    /**
     * A vertex a mod wrote into 1.7.10's raw buffer itself: its place as it is (the mod added the translation), {@code light} and {@code normal} (three signed
     * bytes) -1 when the draw has none.
     */
    public void rawVertex(float x, float y, float z, float u, float v, boolean ownColor, int color, int light, int normal) {
        RenderContext.State s = ownColor && light >= 0 ? null : RenderContext.state();
        int n = spare.size();
        double[] a = n > 0 ? spare.remove(n - 1) : new double[STRIDE];
        if (normal >= 0) normal((byte) normal / 127.0F, (byte) (normal >> 8) / 127.0F, (byte) (normal >> 16) / 127.0F);
        a[0] = x;
        a[1] = y;
        a[2] = z;
        a[3] = u;
        a[4] = v;
        a[5] = (ownColor ? color : RenderContext.argb(s)) & 0xFFFFFFFFL;
        a[6] = light >= 0 ? light : RenderContext.vertexLight(s);
        a[7] = ownColor ? 1.0D : 0.0D;
        a[8] = light >= 0 ? 1.0D : 0.0D;
        a[9] = normal >= 0 ? packedNormal : 0;
        a[ATLAS_UV] = RenderContext.takeAtlasUv() ? 1.0D : 0.0D;
        a[STANDARD] = 0.0D;
        a[Q] = 1.0D;
        a[NO_EDGE] = 0.0D;
        vertices.add(a);
    }

    /**
     * The vertices added since {@link #begin} ({x, y, z, u, v, argb, light, own colour}); live list. Its arrays are reused once the
     * draw ends: a caller keeping them copies them, and arrays put in it must belong to this list alone.
     */
    public List<double[]> mcc$vertices() {
        return vertices;
    }

    public double mcc$tx() {
        return tx;
    }

    public double mcc$ty() {
        return ty;
    }

    public double mcc$tz() {
        return tz;
    }

    /**
     * A finished draw: what {@link #emit} needs to produce its quads later (display lists keep these). A kept snapshot is compiled
     * on its first emit: its filled primitives as quads of corners with their face normals, so a display list called every frame
     * does not assemble triangles, strips and fans or work out normals again. Its vertex arrays are never changed (the colour a
     * corner without its own takes is applied as it is written), so a list may be called by several threads.
     */
    public static final class Snapshot {
        private final int mode;
        private final List<double[]> vertices;
        private final float nx, ny, nz;
        private final boolean hasNormal;
        private final boolean varied;
        private final boolean kept;
        private volatile Compiled compiled;
        /** Emits so far (racy on purpose: only decides when to compile). */
        private int emits;

        public Snapshot(int mode, List<double[]> vertices, float nx, float ny, float nz, boolean hasNormal) {
            this(mode, vertices, nx, ny, nz, hasNormal, false, true);
        }

        private Snapshot(int mode, List<double[]> vertices, float nx, float ny, float nz, boolean hasNormal, boolean varied, boolean kept) {
            this.mode = mode;
            this.vertices = vertices;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.hasNormal = hasNormal;
            this.varied = varied;
            this.kept = kept;
        }

        public int mode() {
            return mode;
        }

        /** The box of its corners (min x, y, z, max x, y, z), null when it has none. */
        float[] box() {
            if (vertices.isEmpty()) return null;
            float[] box = RenderContext.emptyBox();
            for (double[] v : vertices) RenderContext.grow(box, (float) v[0], (float) v[1], (float) v[2]);
            return box;
        }

        public List<double[]> vertices() {
            return vertices;
        }

        public float nx() {
            return nx;
        }

        public float ny() {
            return ny;
        }

        public float nz() {
            return nz;
        }

        public boolean hasNormal() {
            return hasNormal;
        }
    }

    /** A kept draw's filled primitives: 4 corners per quad, and per quad the face normal used outside screens. */
    private record Compiled(double[][] corners, float[] normals) {}

    /** Ends the draw without emitting it; the snapshot owns its vertex arrays. */
    public Snapshot take() {
        drawing = false;
        Snapshot s = new Snapshot(mode, new ArrayList<>(vertices), nx, ny, nz, hasNormal, normalVaried, true);
        vertices.clear();
        return s;
    }

    /** Emits the assembled primitives; returns the vertex count like the legacy Tessellator. */
    public int end() {
        drawing = false;
        int n = vertices.size();
        try {
            emit(new Snapshot(mode, vertices, nx, ny, nz, hasNormal, normalVaried, false));
        } finally {
            recycle();
        }
        return n;
    }

    public static void emit(Snapshot s) {
        RenderContext.State st = RenderContext.state();
        // corners without a colour of their own take the current one (applied as they are written, see RenderContext.color)
        st.drawColor = RenderContext.argbQuiet(st) & 0xFFFFFFFFL;
        st.drawColorSet = true;
        // a kept draw holds no lightmap coordinates of its own unless it was given them: GL's current ones at the call apply, as the colour does
        st.drawLight = s.kept ? RenderContext.vertexLight(st) : -1;
        st.inDraw = true;
        st.shadowCache = 0;
        st.lineBuffer = null;
        // the GL provoking vertex (flat shading): the last of each primitive, as the corners are assembled the last corner of each quad,
        // but the first vertex of a polygon and the corner taken from vertex 2i + 4 of a quad strip
        st.provoking = s.mode == GL_POLYGON ? 0 : s.mode == GL_QUAD_STRIP ? 2 : 3;
        float depth = RenderContext.holdable(st) ? RenderContext.depthOf(st, s.vertices()) : Float.NaN;
        st.drawType = null;
        if (GuiHold.goesOn(RenderContext.gui(st), depth)) GuiHold.white(() -> emitAll(st, s)); // another type drawn next ends the held batch here
        else emitAll(st, s);
        flushGui(st, depth);
    }

    private static void emitAll(RenderContext.State st, Snapshot s) {
        try {
            st.cornerNormals = s.varied;
            // compiled from the second emit on: a snapshot drawn once (1.12.2's buffer uploads) is not worth it
            if (s.kept && RenderContext.polygonMode(st) == RenderContext.GL_FILL && filled(s.mode) && (s.compiled != null || s.emits++ > 0)) emitCompiled(st, s);
            else emitPrimitives(st, s);
        } finally {
            st.inDraw = false;
            st.shadowCache = 0;
            st.lineBuffer = null;
            st.drawBuffer = null;
            st.drawColorSet = false;
            st.drawLight = -1;
            st.cornerNormals = false;
            st.provoking = 3;
        }
    }

    private static boolean filled(int mode) {
        return mode == GL_QUADS || mode == GL_TRIANGLES || mode == GL_TRIANGLE_FAN || mode == GL_POLYGON || mode == GL_TRIANGLE_STRIP
                || mode == GL_QUAD_STRIP;
    }

    /** A kept draw from its compiled quads (compiled now if this is its first emit): the same quads emitPrimitives produces. */
    private static void emitCompiled(RenderContext.State st, Snapshot s) {
        Compiled c = s.compiled;
        if (c == null) s.compiled = c = compile(s);
        double[][] corners = c.corners();
        float[] normals = c.normals();
        boolean gui = RenderContext.gui(st) != null;
        st.flatGuiQuad = !s.hasNormal && gui;
        st.noOwnNormal = !s.hasNormal;
        st.ownNormal = s.hasNormal;
        try {
            for (int q = 0, n = corners.length / 4; q < n; q++) {
                if (hasRawNormal(corners[q * 4]) && !st.itemBrightness.isEmpty()) {
                    // lit by what the mod wrote, as at the first emit
                    emitFilled(st, s, corners[q * 4], corners[q * 4 + 1], corners[q * 4 + 2], corners[q * 4 + 3]);
                    st.flatGuiQuad = !s.hasNormal && gui;
                    st.noOwnNormal = !s.hasNormal;
                    st.ownNormal = s.hasNormal;
                    continue;
                }
                float fx, fy, fz;
                if (!s.hasNormal && gui) {
                    // see emitFilled: GL's default current normal, facing the viewer
                    fx = 0.0F;
                    fy = 0.0F;
                    fz = 1.0F;
                } else {
                    fx = normals[q * 3];
                    fy = normals[q * 3 + 1];
                    fz = normals[q * 3 + 2];
                    if (!s.hasNormal && !st.itemBrightness.isEmpty()
                            && facesInward(corners[q * 4], corners[q * 4 + 1], corners[q * 4 + 2], corners[q * 4 + 3], fx, fy, fz)) {
                        fx = -fx;
                        fy = -fy;
                        fz = -fz;
                    }
                }
                RenderContext.quad(st, corners[q * 4], corners[q * 4 + 1], corners[q * 4 + 2], corners[q * 4 + 3], fx, fy, fz);
            }
        } finally {
            st.flatGuiQuad = false;
            st.noOwnNormal = false;
            st.ownNormal = false;
        }
    }

    private static Compiled compile(Snapshot s) {
        List<double[]> quads = new ArrayList<>();
        List<double[]> v = s.vertices;
        int n = v.size();
        switch (s.mode) {
            case GL_QUADS -> {
                for (int i = 0; i + 3 < n; i += 4) add(quads, v.get(i), v.get(i + 1), v.get(i + 2), v.get(i + 3));
            }
            case GL_TRIANGLES -> {
                for (int i = 0; i + 2 < n; i += 3) add(quads, v.get(i), v.get(i + 1), v.get(i + 2), v.get(i + 2));
            }
            case GL_TRIANGLE_FAN, GL_POLYGON -> {
                for (int i = 1; i + 1 < n; i++) add(quads, v.get(0), v.get(i), v.get(i + 1), v.get(i + 1));
            }
            case GL_TRIANGLE_STRIP -> {
                for (int i = 0; i + 2 < n; i++) {
                    if ((i & 1) == 0) add(quads, v.get(i), v.get(i + 1), v.get(i + 2), v.get(i + 2));
                    else add(quads, v.get(i + 1), v.get(i), v.get(i + 2), v.get(i + 2));
                }
            }
            case GL_QUAD_STRIP -> {
                for (int i = 0; i + 3 < n; i += 2) add(quads, v.get(i), v.get(i + 1), v.get(i + 3), v.get(i + 2));
            }
            default -> {
            }
        }
        double[][] corners = quads.toArray(new double[0][]);
        float[] normals = new float[corners.length / 4 * 3];
        for (int q = 0; q < corners.length / 4; q++) {
            float[] f = faceNormal(s, corners[q * 4], corners[q * 4 + 1], corners[q * 4 + 2]);
            normals[q * 3] = f[0];
            normals[q * 3 + 1] = f[1];
            normals[q * 3 + 2] = f[2];
        }
        return new Compiled(corners, normals);
    }

    private static void add(List<double[]> quads, double[] a, double[] b, double[] c, double[] d) {
        quads.add(a);
        quads.add(b);
        quads.add(c);
        quads.add(d);
    }

    /** The normal emitFilled gives a quad outside screens: the draw's own, or the face normal of its first three corners. */
    private static float[] faceNormal(Snapshot s, double[] a, double[] b, double[] c) {
        float fx = s.nx, fy = s.ny, fz = s.nz;
        float[] own = variedNormal(s, a, b, c);
        if (own != null) return own;
        if (!s.hasNormal) {
            double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
            double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
            double cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
            double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
            if (len > 1.0E-9) {
                fx = (float) (cx / len);
                fy = (float) (cy / len);
                fz = (float) (cz / len);
            }
        }
        return new float[] {fx, fy, fz};
    }

    private static void emitPrimitives(RenderContext.State st, Snapshot s) {
        List<double[]> vertices = s.vertices();
        int n = vertices.size();
        switch (s.mode()) {
            case GL_QUADS -> {
                for (int i = 0; i + 3 < n; i += 4) emit(st, s, vertices.get(i), vertices.get(i + 1), vertices.get(i + 2), vertices.get(i + 3));
            }
            case GL_TRIANGLES -> {
                for (int i = 0; i + 2 < n; i += 3) emit(st, s, vertices.get(i), vertices.get(i + 1), vertices.get(i + 2), vertices.get(i + 2));
            }
            case GL_POLYGON -> {
                int drawn = RenderContext.polygonMode(st);
                if (drawn == RenderContext.GL_POINT) {
                    Points frame = n > 2 ? Points.current(st) : null;
                    if (frame != null) for (int i = 0; i < n; i++) frame.corner(st, s, vertices.get(i));
                } else if (drawn == RenderContext.GL_LINE) {
                    // its outline, not the triangles it is filled with
                    LineStrip strip = LineStrip.inScreen(st) ? LineStrip.current(st) : null;
                    st.stippleCount[0] = 0;
                    for (int i = 0; i < n && n > 2; i++) edge(st, s, vertices.get(i), vertices.get((i + 1) % n), strip);
                } else {
                    for (int i = 1; i + 1 < n; i++) emit(st, s, vertices.get(0), vertices.get(i), vertices.get(i + 1), vertices.get(i + 1));
                }
            }
            case GL_TRIANGLE_FAN -> {
                for (int i = 1; i + 1 < n; i++) emit(st, s, vertices.get(0), vertices.get(i), vertices.get(i + 1), vertices.get(i + 1));
            }
            case GL_TRIANGLE_STRIP -> {
                for (int i = 0; i + 2 < n; i++) {
                    if ((i & 1) == 0) emit(st, s, vertices.get(i), vertices.get(i + 1), vertices.get(i + 2), vertices.get(i + 2));
                    else emit(st, s, vertices.get(i + 1), vertices.get(i), vertices.get(i + 2), vertices.get(i + 2));
                }
            }
            case GL_QUAD_STRIP -> {
                for (int i = 0; i + 3 < n; i += 2) emit(st, s, vertices.get(i), vertices.get(i + 1), vertices.get(i + 3), vertices.get(i + 2));
            }
            case GL_LINES -> {
                LineStrip strip = LineStrip.current(st);
                for (int i = 0; i + 1 < n; i += 2) {
                    st.stippleCount[0] = 0; // GL counted each separate line from its start, a strip or loop once
                    line(st, s, vertices.get(i), vertices.get(i + 1), strip);
                }
            }
            case GL_LINE_STRIP -> {
                LineStrip strip = LineStrip.current(st);
                st.stippleCount[0] = 0;
                for (int i = 0; i + 1 < n; i++) line(st, s, vertices.get(i), vertices.get(i + 1), strip);
            }
            case GL_LINE_LOOP -> {
                LineStrip strip = LineStrip.current(st);
                st.stippleCount[0] = 0;
                for (int i = 0; i < n && n > 1; i++) line(st, s, vertices.get(i), vertices.get((i + 1) % n), strip);
            }
            case GL_POINTS -> {
                // no point primitive in the modern pipelines: a square glPointSize window pixels wide around each point, facing the
                // camera, as GL rasterised it (JER's ore distribution graphs plot their curves as points)
                Points frame = Points.current(st);
                if (frame == null) return;
                for (int i = 0; i < n; i++) frame.emit(st, s, vertices.get(i));
            }
            default -> {
            }
        }
    }

    /**
     * 1.7.10 drew immediately: in a screen, what comes later (blitted textures, items) must cover this draw, so it is not left batched until the end
     * of the frame (Thaumonomicon lines showed over the research icons). Only plain rectangles stay for the next one like them ({@link GuiHold}).
     */
    private static void flushGui(RenderContext.State st, float depth) {
        var gui = RenderContext.gui(st);
        if (gui == null || RenderContext.holdable(st) && GuiHold.hold(gui, st.drawType, depth)) return;
        GuiHold.white(gui::flush);
    }

    /** A line of a screen, and one of the world with a texture along it, is drawn as {@link LineStrip} says, every other one by its colour. */
    static void line(RenderContext.State st, Snapshot s, double[] a, double[] b, LineStrip strip) {
        if (st.lineStipple && st.stipplePattern != 0xFFFF) {
            LineStrip camera = strip != null ? strip : LineStrip.camera(st);
            if (camera != null) {
                camera.stipple(a, b, st.stippleFactor, st.stipplePattern, st.stippleCount, (p, q) -> whole(st, s, p, q, strip));
                return;
            }
        }
        whole(st, s, a, b, strip);
    }

    private static void whole(RenderContext.State st, Snapshot s, double[] a, double[] b, LineStrip strip) {
        if (strip == null || !LineStrip.drawn(LineStrip.inScreen(st), a, b)) {
            line(st, s, a, b);
            return;
        }
        double[][] c = strip.corners(a, b);
        if (c != null) RenderContext.unculled(() -> emitFilled(st, s, c[0], c[1], c[2], c[3]));
    }

    /**
     * A line is a thin quad where neither {@link LineStrip} nor the line pipeline can draw it: one GUI unit wide in screens (no camera to be had),
     * a hair wide in the world; it lies in the xy plane when the segment does, and otherwise is widened sideways.
     */
    private static void line(RenderContext.State st, Snapshot s, double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-9) return;
        boolean gui = RenderContext.gui(st) != null;
        // in the world a real line, a pixel wide at any distance (a hair-wide quad vanished into dots: CustomOreGen's wireframes)
        if (!gui && RenderContext.line(a, b)) return;
        double half = gui ? 0.5D : 0.01D;
        double px, py, pz;
        if (Math.abs(dz) < 1.0E-6) {
            double l2 = Math.sqrt(dx * dx + dy * dy);
            px = -dy / l2 * half;
            py = dx / l2 * half;
            pz = 0;
        } else {
            // perpendicular to the segment and to the up axis (or the x axis for a vertical one)
            double ux = 0, uy = 1, uz = 0;
            if (Math.abs(dy) > 0.999D * len) {
                ux = 1;
                uy = 0;
            }
            px = dy * uz - dz * uy;
            py = dz * ux - dx * uz;
            pz = dx * uy - dy * ux;
            double l2 = Math.sqrt(px * px + py * py + pz * pz);
            px = px / l2 * half;
            py = py / l2 * half;
            pz = pz / l2 * half;
        }
        double[] v0 = a.clone(), v1 = b.clone(), v2 = b.clone(), v3 = a.clone();
        v0[0] += px; v0[1] += py; v0[2] += pz;
        v1[0] += px; v1[1] += py; v1[2] += pz;
        v2[0] -= px; v2[1] -= py; v2[2] -= pz;
        v3[0] -= px; v3[1] -= py; v3[2] -= pz;
        // filled whatever the polygon mode: in GL_LINE mode the quad's own edges were lines again, recursing until the stack
        // overflowed (CustomOreGen's wireframes crashed the game)
        RenderContext.unculled(() -> emitFilled(st, s, v0, v1, v2, v3));
    }

    /** The legacy camera at one draw, to turn a point into the square GL drew for it. */
    private static final class Points {
        private final org.joml.Matrix4f modelView = new org.joml.Matrix4f();
        private final org.joml.Matrix4f projection = new org.joml.Matrix4f();
        private final org.joml.Matrix4f inverse = new org.joml.Matrix4f();
        private final float size;
        private final int width, height;

        private Points(float size, int width, int height) {
            this.size = size;
            this.width = width;
            this.height = height;
        }

        static Points current(RenderContext.State st) {
            if (st.bakeColor != 0) st.bakeFacing = true;
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            Points p = new Points(RenderContext.pointSize(), Math.max(1, window.getWidth()), Math.max(1, window.getHeight()));
            if (!RenderContext.legacyViewMatrices(p.modelView, p.projection)) return null;
            if (Math.abs(p.modelView.determinant()) < 1.0E-20F) return null;
            p.modelView.invert(p.inverse);
            return p;
        }

        /** A corner of a filled primitive under {@code glPolygonMode(GL_POINT)}: not the ones whose edge {@code glEdgeFlag} took out. */
        void corner(RenderContext.State st, Snapshot s, double[] v) {
            if (v.length <= NO_EDGE || v[NO_EDGE] == 0.0D) emit(st, s, v);
        }

        void emit(RenderContext.State st, Snapshot s, double[] v) {
            org.joml.Vector4f eye = modelView.transform(new org.joml.Vector4f((float) v[0], (float) v[1], (float) v[2], 1.0F));
            // the clip-space w of the point (its distance along the view for a perspective, 1 for an orthographic projection)
            float w = projection.m03() * eye.x + projection.m13() * eye.y + projection.m23() * eye.z + projection.m33() * eye.w;
            if (w <= 0.0F || projection.m00() == 0.0F || projection.m11() == 0.0F) return; // behind the eye
            // half the square in eye units: a window pixel spans 2w / (P00 * width) across and 2w / (P11 * height) up at this depth
            float hx = size * w / (Math.abs(projection.m00()) * width), hy = size * w / (Math.abs(projection.m11()) * height);
            org.joml.Vector3f right = inverse.transformDirection(new org.joml.Vector3f(hx, 0.0F, 0.0F));
            org.joml.Vector3f up = inverse.transformDirection(new org.joml.Vector3f(0.0F, hy, 0.0F));
            // filled whatever the polygon mode, which is not for points
            RenderContext.unculled(() -> emitFilled(st, s, corner(v, right, up, -1, -1), corner(v, right, up, 1, -1), corner(v, right, up, 1, 1), corner(v, right, up, -1, 1)));
        }

        private static double[] corner(double[] v, org.joml.Vector3f right, org.joml.Vector3f up, int sx, int sy) {
            double[] c = v.clone();
            c[0] += sx * right.x + sy * up.x;
            c[1] += sx * right.y + sy * up.y;
            c[2] += sx * right.z + sy * up.z;
            return c;
        }
    }

    private static void edge(RenderContext.State st, Snapshot s, double[] a, double[] b, LineStrip strip) {
        if (a.length <= NO_EDGE || a[NO_EDGE] == 0.0D) line(st, s, a, b, strip);
    }

    private static void emit(RenderContext.State st, Snapshot s, double[] a, double[] b, double[] c, double[] d) {
        int drawn = RenderContext.polygonMode(st);
        if (drawn == RenderContext.GL_POINT) {
            Points frame = Points.current(st);
            if (frame == null) return;
            frame.corner(st, s, a);
            frame.corner(st, s, b);
            frame.corner(st, s, c);
            if (c != d) frame.corner(st, s, d);
            return;
        }
        // filled primitives are drawn as their edges (CustomOreGen's wireframes)
        if (drawn == RenderContext.GL_LINE) {
            LineStrip strip = LineStrip.inScreen(st) ? LineStrip.current(st) : null;
            st.stippleCount[0] = 0;
            edge(st, s, a, b, strip);
            edge(st, s, b, c, strip);
            if (c != d) {
                edge(st, s, c, d, strip);
                edge(st, s, d, a, strip);
            } else {
                edge(st, s, c, a, strip);
            }
            return;
        }
        emitFilled(st, s, a, b, c, d);
    }

    /**
     * A block drawn as an item by a legacy handler that sets no normals (RedPower's inventory boxes) was lit by whatever normal GL held, never by its winding: the
     * handlers wind their quads either way, and a face wound inward came out lit as the back of the block (the item as dark as the unlit side). The face normal is turned to
     * point away from the handler's origin, where such handlers centre the block.
     */
    private static boolean facesInward(double[] a, double[] b, double[] c, double[] d, float nx, float ny, float nz) {
        double cx = (a[0] + b[0] + c[0] + d[0]) / 4, cy = (a[1] + b[1] + c[1] + d[1]) / 4, cz = (a[2] + b[2] + c[2] + d[2]) / 4;
        return cx * nx + cy * ny + cz * nz < -1.0E-6;
    }

    private static void emitFilled(RenderContext.State st, Snapshot s, double[] a, double[] b, double[] c, double[] d) {
        float fx = s.nx(), fy = s.ny(), fz = s.nz();
        boolean gui = RenderContext.gui(st) != null;
        float[] own = variedNormal(s, a, b, c);
        if (!st.itemBrightness.isEmpty() && hasRawNormal(a) && RenderContext.followsOwnLights(st)) {
            // the item set its lights itself, and they are followed: what it wrote is lit by them as GL did it. Its lights are turned with it,
            // so straight up, which stands for the full light below, is the side they leave dark (#293)
            int p = (int) a[9];
            fx = (byte) p / 127.0F;
            fy = (byte) (p >> 8) / 127.0F;
            fz = (byte) (p >> 16) / 127.0F;
            // the slot's GL_RESCALE_NORMAL only undoes the matrix: a normal written half as long is lit half as much
            if (!st.normalizeNormals) st.normalLength = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        } else if (!st.itemBrightness.isEmpty() && hasRawNormal(a)) {
            // Such an item is lit evenly and fully (1.7.10 had its lights relative to the item there): as a block's top face here,
            // not each face by its own direction, which left the cover darker than its block (#293)
            fx = 0.0F;
            fy = 1.0F;
            fz = 0.0F;
        } else if (own != null) {
            fx = own[0];
            fy = own[1];
            fz = own[2];
        } else if (!s.hasNormal() && gui) {
            // GL's default current normal, facing the viewer: a face normal of a quad wound for y-down screen space points
            // away, and a screen drawn with GUI item lighting on came out black (the Thaumonomicon's frame)
            fx = 0.0F;
            fy = 0.0F;
            fz = 1.0F;
        } else if (!s.hasNormal()) {
            // Face normal from the first three corners.
            double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
            double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
            double cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
            double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
            if (len > 1.0E-9) {
                fx = (float) (cx / len);
                fy = (float) (cy / len);
                fz = (float) (cz / len);
                if (!st.itemBrightness.isEmpty() && facesInward(a, b, c, d, fx, fy, fz)) {
                    fx = -fx;
                    fy = -fy;
                    fz = -fz;
                }
            }
        }
        st.flatGuiQuad = !s.hasNormal() && gui;
        // not the items lit as a block's top face above: they keep that normal
        st.noOwnNormal = !s.hasNormal() && own == null && !hasRawNormal(a);
        st.ownNormal = s.hasNormal();
        try {
            RenderContext.quad(st, a, b, c, d, fx, fy, fz);
        } finally {
            st.flatGuiQuad = false;
            st.noOwnNormal = false;
            st.ownNormal = false;
            st.normalLength = 1.0F;
        }
    }
}
