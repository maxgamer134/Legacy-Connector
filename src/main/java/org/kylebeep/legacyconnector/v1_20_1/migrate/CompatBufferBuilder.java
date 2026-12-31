package org.kylebeep.legacyconnector.v1_20_1.migrate;

import org.kylebeep.legacyconnector.core.flags.Flags;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Map;
import java.util.WeakHashMap;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The 1.20.1 {@code BufferBuilder}: a long-lived object you {@code begin(mode, format)}, fill and {@code end()}. 1.21.1 has no such object (a builder exists
 * from {@code Tesselator.begin} until it is built), so the loader renames the class in mod code to this one, which creates the real builder in
 * {@link #begin} and forwards every vertex call. {@code Tesselator.getBuilder()} and {@code Tesselator.end()} are redirected to {@link #of} and
 * {@link #end(Tesselator)}; {@code BufferBuilder.RenderedBuffer} became {@link MeshData}, so {@code BufferUploader.drawWithShader(builder.end())} links as it is.
 * <p>
 * Mods subclass it as they subclassed 1.20.1's builder (a builder that scales every vertex's alpha, a wrapper that offsets positions): the 1.21.1 vertex
 * calls ({@code addVertex}, {@code setColor}, the block renderer's packed {@code addVertex}) go through the 1.20.1 methods ({@code vertex}, {@code color},
 * the full {@code vertex(x, y, z, r, g, b, a, ...)}), so such an override sees every vertex, as it did when 1.20.1's model renderer called those methods.
 */
public class CompatBufferBuilder implements VertexConsumer {
    private static final Map<Tesselator, CompatBufferBuilder> OF_TESSELATOR = new WeakHashMap<>();

    private final Tesselator tesselator;
    private ByteBufferBuilder own;
    private BufferBuilder real;

    /** {@code new BufferBuilder(int)}: a private builder with its own memory. */
    public CompatBufferBuilder(int capacity) {
        this.tesselator = null;
        this.own = new CollectedBuffer(Math.max(capacity, 256));
        this.modOwned = true;
    }

    /**
     * The mod made this builder for itself ({@code new BufferBuilder(capacity)}): it reads the vertices back in the format it began with (a model captured on
     * the CPU, replayed vertex by vertex), so a shader pack renderer must not widen that format (see {@code IrisState.unextended}).
     */
    private boolean modOwned;

    private CompatBufferBuilder(Tesselator tesselator) {
        this.tesselator = tesselator;
    }

    /** The mesh of a finished 1.21.1 draw, seen as a 1.20.1 builder that is "building" until {@link #end()} hands the mesh over (RenderType.end overrides). */
    private MeshData finished;

    private CompatBufferBuilder(ByteBufferBuilder memory) {
        this.tesselator = null;
        this.own = memory;
    }

    /** The memory this builder writes into (what {@code RenderBuffers.fixedBuffers} entries hand to the buffer source); null for a tesselator's builder. */
    public ByteBufferBuilder memory() {
        return own;
    }

    /** A builder over memory owned by someone else (a section buffer pack's {@code builder(RenderType)}). */
    public static CompatBufferBuilder over(ByteBufferBuilder memory) {
        return new CompatBufferBuilder(memory);
    }

    /** A builder that has already been filled and ended: {@link #end()} answers {@code mesh} once. */
    public static CompatBufferBuilder ofMesh(MeshData mesh) {
        CompatBufferBuilder b = new CompatBufferBuilder((Tesselator) null);
        b.finished = mesh;
        return b;
    }

    /** A batch was begun and nothing was written to it: it is "building", and {@link #end()} answers null once. */
    private boolean emptyBatch;

    /** The builder of a batch of the buffer source that got no vertex: what 1.20.1 handed to {@code RenderType.end} all the same. */
    static CompatBufferBuilder ofEmptyBatch(VertexFormat.Mode mode, VertexFormat format) {
        CompatBufferBuilder b = new CompatBufferBuilder((Tesselator) null);
        b.mode = mode;
        b.format = format;
        b.emptyBatch = true;
        return b;
    }

    /** The tesselator a 1.20.1 builder stood for (1.21.1's {@code LevelRenderer.buildClouds} takes the tesselator and begins on it itself). */
    public static Tesselator tesselatorOf(CompatBufferBuilder builder) {
        return builder != null && builder.tesselator != null ? builder.tesselator : Tesselator.getInstance();
    }

    /** {@code Tesselator.getBuilder()}. */
    public static synchronized CompatBufferBuilder of(Tesselator tesselator) {
        return OF_TESSELATOR.computeIfAbsent(tesselator, CompatBufferBuilder::new);
    }

    /**
     * Set while a mod type's 1.20.1 {@code ParticleRenderType.end} runs after the particle engine drew its particles itself
     * ({@code Round10ClientCompat.flushParticleEnd}): its {@code tesselator.end()} has nothing left to draw then.
     */
    static final ThreadLocal<Boolean> AFTER_ENGINE_DRAW = new ThreadLocal<>();

    /** {@code Tesselator.end()}: build and draw with the current shader. */
    public static void end(Tesselator tesselator) {
        CompatBufferBuilder b = of(tesselator);
        if (AFTER_ENGINE_DRAW.get() != null && b.real == null && b.finished == null && b.restored == null) return;
        MeshData mesh = b.end();
        if (mesh != null) LightmapColorDraws1201.drawWithShader(mesh);
    }

    /** The 1.21.1 builder a mod's 1.20.1 {@code ParticleRenderType.begin(builder, textureManager)} started on the tesselator's builder (null when it started none). */
    public static BufferBuilder startedOf(Tesselator tesselator) {
        CompatBufferBuilder b;
        synchronized (CompatBufferBuilder.class) {
            b = OF_TESSELATOR.get(tesselator);
        }
        return b == null ? null : b.real;
    }

    /**
     * The 1.21.1 builder a mod's {@code ParticleRenderType.begin(builder, textures)} started, handed to the particle engine: the engine builds and draws it
     * itself, so this wrapper lets go of it (a mod's 1.20.1 {@code end} is never called by 1.21.1; keeping it would make the next frame's begin fail with
     * "Already building!").
     */
    public static BufferBuilder handOver(Tesselator tesselator) {
        CompatBufferBuilder b;
        synchronized (CompatBufferBuilder.class) {
            b = OF_TESSELATOR.get(tesselator);
        }
        if (b == null) return null;
        BufferBuilder started = b.real;
        b.real = null;
        return started;
    }

    /** Takes over a builder that 1.21.1 code started ({@code ParticleRenderType.begin(Tesselator, TextureManager)}): a mod's 1.20.1 code then fills and ends it. */
    public void adopt(BufferBuilder started) {
        this.real = started;
    }

    /** The builder {@link #adopt} took over, or the one begun since, goes back to who draws it; null when it was ended. */
    public BufferBuilder letGo() {
        BufferBuilder left = real;
        real = null;
        return left;
    }

    /**
     * The builder holds a mesh 1.21.1 code built for it (1.16's {@code drawClouds} began and filled the caller's builder; 1.21.1's {@code buildClouds}
     * answers the mesh): the next {@link #end()} answers it, as the end of the builder that wrote it.
     */
    public void hold(MeshData mesh) {
        if (finished != null) finished.close();
        finished = mesh;
    }

    /** The 1.21.1 builder this one writes into while it is building; null before {@code begin} and after {@code end}. */
    public BufferBuilder started() {
        return real;
    }

    private static final boolean DIAG = Flags.BUFFER_DIAG.on();
    private Throwable beganAt;

    /** {@code BufferBuilder.format} (a public-in-practice field of 1.20.1 that renderers read): the format of the last {@code begin}. */
    public VertexFormat format;
    /** {@code BufferBuilder.defaultColorSet}: 1.20.1 flag for {@code defaultColor}: vertices that write no colour get {@link #defaultR} to {@link #defaultA} at {@link #endVertex}. */
    public boolean defaultColorSet;
    private int defaultR = 255, defaultG = 255, defaultB = 255, defaultA = 255;

    // ---- raw element writers of 1.20.1 (putByte/putShort/putFloat/nextElement) ----------------------------------------------------
    // 1.21.1's builder takes typed vertex calls only, so the raw bytes of one vertex are staged here and decoded into those calls when the last element
    // of the vertex is passed (nextElement) or a whole buffer is handed over (putBulkData(ByteBuffer)). An element the game's builder has no setter for
    // (a mod's own, such as a float texture coordinate set for unit 1) goes in raw through NeoForge's misc(element, data). Raw writes after a typed
    // vertex(x, y, z) continue that vertex, as the 1.16-1.20.1 builder's element index did: they start at the first element it still lacks, and the
    // last nextElement fills those elements of it instead of starting another vertex.

    // ---- 1.20.1 quad sorting ------------------------------------------------------------------------------------------------------
    // 1.20.1: setQuadSorting(sorting) on a QUADS batch, then end() wrote the index buffer through putSortedQuadIndices(indexType), which sorted
    // sortingPoints (the quad centres) and wrote six indices per quad through intConsumer(offset, type). getSortState() kept the batch so that
    // restoreSortState(state) + setQuadSorting(new) + end() gave the same quads with new indices (a preview re-sorted as the camera moves).
    // 1.21.1 sorts a finished mesh (MeshData.sortQuads) by asking a VertexSorting for the quad order; the sorting handed to it here runs
    // putSortedQuadIndices, so a subclass that overrides it (a preview drawn front to back) decides the order, as it did in 1.20.1.

    /** 1.20.1 {@code BufferBuilder.mode}: the mode of the last {@code begin} (or of the restored sort state). */
    public VertexFormat.Mode mode;
    /** 1.20.1 {@code BufferBuilder.sorting}: the sorting set by {@link #setQuadSorting} for this batch; null when unsorted. */
    public VertexSorting sorting;
    /** 1.20.1 {@code BufferBuilder.sortingPoints}: the quad centres being sorted (set while {@link #putSortedQuadIndices} runs). */
    public Vector3f[] sortingPoints;
    /** 1.20.1 {@code BufferBuilder.nextElementByte}: the offset handed to {@link #intConsumer}; the indices are collected, so it is always 0. */
    public int nextElementByte;

    private SortState sortState;
    private SortState restored;
    private it.unimi.dsi.fastutil.ints.IntArrayList sortedIndices;
    private static boolean warnedOddIndices;

    /**
     * 1.20.1's {@code BufferBuilder.SortState}: the vertices of a sorted batch, kept so that {@link #restoreSortState} can sort them again. The vertex
     * data is copied when the batch ends, so a state asked for before {@code end()} (as 1.20.1 code did) holds the batch once it has ended.
     */
    public static final class SortState {
        MeshData.DrawState drawState;
        java.nio.ByteBuffer vertices;
        Vector3f[] points;
        VertexSorting sorting;

        /** The state of quads another renderer sorted: their vertices, their centres and how they are drawn. */
        static SortState of(java.nio.ByteBuffer vertices, Vector3f[] points, MeshData.DrawState drawState) {
            SortState s = new SortState();
            s.vertices = vertices;
            s.points = points;
            s.drawState = drawState;
            return s;
        }
    }

    /** {@code getSortState()}: the state of this batch (filled with its vertices when the batch ends sorted). */
    public SortState getSortState() {
        if (sortState == null) sortState = new SortState();
        sortState.sorting = sorting;
        return sortState;
    }

    /**
     * {@code restoreSortState(state)}: the next {@link #end()} answers the state's vertices again, sorted by the sorting set after this call (1.20.1 wrote
     * only new indices; 1.21.1's {@code VertexBuffer.upload} takes a whole mesh, so the vertices are uploaded again). A state that holds no vertices
     * restores nothing.
     */
    public void restoreSortState(SortState state) {
        if (state == null || state.vertices == null || own == null) return;
        if (real != null) dropBuilding();
        restored = state;
        mode = state.drawState.mode();
        format = state.drawState.format();
        sortingPoints = state.points;
        sorting = state.sorting;
        sortState = null;
    }

    /** 1.19.2 {@code setQuadSortOrigin(x, y, z)}: the quads of this batch are sorted back to front from that point (1.20's distance sorting). */
    public void setQuadSortOrigin(float x, float y, float z) {
        setQuadSorting(VertexSorting.byDistance(x, y, z));
    }

    /** 1.20.1 {@code setQuadSorting(sorting)}: the quads of this batch are sorted when it ends (QUADS batches only, as in 1.20.1). */
    public void setQuadSorting(VertexSorting sorting) {
        if (mode == VertexFormat.Mode.QUADS) this.sorting = sorting;
    }

    /** 1.20.1 {@code putSortedQuadIndices(indexType)}: sorts {@link #sortingPoints} and writes six indices per quad (overridable, as in 1.20.1). */
    public void putSortedQuadIndices(VertexFormat.IndexType indexType) {
        if (sortingPoints == null || sorting == null) throw new IllegalStateException("Sorting state uninitialized");
        int[] order = sorting.sort(sortingPoints);
        it.unimi.dsi.fastutil.ints.IntConsumer out = intConsumer(nextElementByte, indexType);
        int stride = mode.primitiveStride;
        for (int quad : order) {
            out.accept(quad * stride);
            out.accept(quad * stride + 1);
            out.accept(quad * stride + 2);
            out.accept(quad * stride + 2);
            out.accept(quad * stride + 3);
            out.accept(quad * stride);
        }
    }

    /** 1.20.1 {@code intConsumer(offset, indexType)}: where {@link #putSortedQuadIndices} writes its indices (collected, then handed to the mesh). */
    public it.unimi.dsi.fastutil.ints.IntConsumer intConsumer(int offset, VertexFormat.IndexType indexType) {
        return index -> {
            if (sortedIndices != null) sortedIndices.add(index);
        };
    }

    /** Sorts the quads of a finished mesh through {@link #putSortedQuadIndices} and keeps the batch for {@link #getSortState}. */
    private void sortFinished(MeshData mesh) {
        SortState keep = sortState;
        if (keep != null) {
            java.nio.ByteBuffer src = mesh.vertexBuffer();
            java.nio.ByteBuffer copy = java.nio.ByteBuffer.allocateDirect(src.remaining()).order(java.nio.ByteOrder.nativeOrder());
            copy.put(src.duplicate());
            copy.flip();
            keep.vertices = copy;
            keep.drawState = mesh.drawState();
            keep.sorting = sorting;
        }
        VertexSorting legacy = sorting;
        VertexFormat.IndexType indexType = mesh.drawState().indexType();
        mesh.sortQuads(own, centroids -> {
            sortingPoints = centroids;
            if (keep != null) keep.points = centroids;
            int[] order = quadOrder(centroids, indexType, legacy);
            return order;
        });
    }

    private int[] quadOrder(Vector3f[] centroids, VertexFormat.IndexType indexType, VertexSorting legacy) {
        sortedIndices = new it.unimi.dsi.fastutil.ints.IntArrayList(centroids.length * 6);
        nextElementByte = 0;
        try {
            putSortedQuadIndices(indexType);
            int[] order = quadOrder(sortedIndices, centroids.length, mode.primitiveStride);
            if (order != null) return order;
            if (!warnedOddIndices) {
                warnedOddIndices = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("{}.putSortedQuadIndices wrote indices that are not six per quad; "
                        + "its quads are sorted by the batch's sorting instead (APPROXIMATION)", getClass().getName());
            }
            return legacy.sort(centroids);
        } finally {
            sortedIndices = null;
        }
    }

    /**
     * The quad order behind indices written as 1.20.1 wrote them (quad {@code q}: {@code q*s, q*s+1, q*s+2, q*s+2, q*s+3, q*s}, one run per quad); null
     * when the indices have another shape, which a 1.21.1 index buffer built from a quad order cannot express.
     */
    static int[] quadOrder(it.unimi.dsi.fastutil.ints.IntList indices, int quads, int stride) {
        if (indices.size() != quads * 6) return null;
        int[] order = new int[quads];
        for (int k = 0; k < quads; k++) {
            int base = indices.getInt(k * 6);
            if (base % stride != 0 || indices.getInt(k * 6 + 1) != base + 1 || indices.getInt(k * 6 + 2) != base + 2
                    || indices.getInt(k * 6 + 3) != base + 2 || indices.getInt(k * 6 + 4) != base + 3 || indices.getInt(k * 6 + 5) != base) return null;
            int quad = base / stride;
            if (quad >= quads) return null;
            order[k] = quad;
        }
        return order;
    }

    /** The mesh of a restored sort state: its vertices copied into this builder's memory. */
    private MeshData rebuild(SortState state) {
        java.nio.ByteBuffer src = state.vertices.duplicate();
        int bytes = src.remaining();
        long to = own.reserve(bytes);
        org.lwjgl.system.MemoryUtil.memCopy(org.lwjgl.system.MemoryUtil.memAddress(src), to, bytes);
        return new MeshData(own.build(), state.drawState);
    }

    private byte[] raw;
    private int rawElement;
    /** The element the raw writes of this vertex began at: past 0 they continue a vertex a typed {@code vertex(x, y, z)} opened. -1: none yet. */
    private int rawFrom = -1;
    /**
     * The vertices written since {@link #begin}: 1.16.5's {@code BufferBuilder.vertices} (opened by mods' access transformers), which a mod reads
     * right after a vertex for that vertex's index ({@code vertices - 1}).
     */
    public int vertices;

    /** Before a raw write: where the vertex's raw writes begin (the first element the open vertex lacks, or 0 for a new vertex). */
    private void rawStart() {
        if (rawFrom >= 0) return;
        rawFrom = 0;
        if (real instanceof org.kylebeep.legacyconnector.core.client.BuilderElements open) {
            int missing = open.legacyconnector$elementsToFill();
            if (missing != 0) {
                java.util.List<com.mojang.blaze3d.vertex.VertexFormatElement> elements = format.getElements();
                for (int i = 0; i < elements.size(); i++) {
                    if ((elements.get(i).mask() & missing) != 0) {
                        rawFrom = i;
                        break;
                    }
                }
            }
        }
        rawElement = rawFrom;
    }

    private byte[] raw() {
        int size = format.getVertexSize();
        if (raw == null || raw.length != size) raw = new byte[size];
        return raw;
    }

    /** {@code currentElement()}: the element the raw writers address. */
    public com.mojang.blaze3d.vertex.VertexFormatElement currentElement() {
        rawStart();
        return format.getElements().get(rawElement);
    }

    /** {@code nextElement()}: moves to the next element of the vertex; after the last one the staged vertex is written. */
    public void nextElement() {
        rawStart();
        rawElement++;
        if (rawElement >= format.getElements().size()) {
            int from = rawFrom;
            rawElement = 0;
            rawFrom = -1;
            flushRaw(raw(), from);
        }
    }

    /** {@code isCurrentBatchEmpty()}: no vertex was written since {@code begin}. */
    public boolean isCurrentBatchEmpty() {
        return vertices == 0;
    }

    private int rawBase(int index) {
        rawStart();
        return format.getOffset(currentElement()) + index;
    }

    /** The last vertex looked at as a buffer; only read and written at given places, so it can be used again. */
    private java.nio.ByteBuffer rawView;

    private java.nio.ByteBuffer view(byte[] vertex) {
        java.nio.ByteBuffer v = rawView;
        if (v == null || v.array() != vertex) rawView = v = java.nio.ByteBuffer.wrap(vertex).order(java.nio.ByteOrder.nativeOrder());
        return v;
    }

    private java.nio.ByteBuffer rawView() {
        return view(raw());
    }

    public void putByte(int index, byte value) {
        raw()[rawBase(index)] = value;
    }

    public void putShort(int index, short value) {
        rawView().putShort(rawBase(index), value);
    }

    public void putFloat(int index, float value) {
        rawView().putFloat(rawBase(index), value);
    }

    /** {@code uvShort(u, v, index)}: two shorts (overlay or light coordinates) at {@code index} bytes into the current element. */
    public VertexConsumer uvShort(short u, short v, int index) {
        putShort(index, u);
        putShort(index + 2, v);
        return this;
    }

    /** {@code putBulkData(ByteBuffer)}: whole vertices in this builder's format. */
    public void putBulkData(java.nio.ByteBuffer buffer) {
        int size = format.getVertexSize();
        java.nio.ByteBuffer src = buffer.duplicate().order(java.nio.ByteOrder.nativeOrder());
        byte[] one = new byte[size];
        while (src.remaining() >= size) {
            src.get(one);
            flushRaw(one, 0);
        }
    }

    /** {@code putBulkData(pose, quad, brightness, r, g, b, lights, overlay, readAlpha)} of 1.20.1: 1.21.1 also takes the alpha (opaque here). */
    public void putBulkData(com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.renderer.block.model.BakedQuad quad, float[] brightness,
            float r, float g, float b, int[] lights, int overlay, boolean readAlpha) {
        b().putBulkData(pose, quad, brightness, r, g, b, 1.0F, lights, overlay, readAlpha);
        vertices += 4;
    }

    /** The staged vertex from element {@code from} on: from 0 a new vertex, past 0 the rest of the vertex a typed call opened. */
    private void flushRaw(byte[] vertex, int from) {
        java.nio.ByteBuffer in = view(vertex);
        java.util.List<com.mojang.blaze3d.vertex.VertexFormatElement> elements = format.getElements();
        BufferBuilder out = b();
        if (from <= 0) {
            int pos = -1;
            for (int i = 0; i < elements.size(); i++) if (elements.get(i) == com.mojang.blaze3d.vertex.VertexFormatElement.POSITION) pos = format.getOffset(elements.get(i));
            if (pos < 0) return;
            out.addVertex(in.getFloat(pos), in.getFloat(pos + 4), in.getFloat(pos + 8));
            vertices++;
        }
        for (int i = Math.max(from, 0); i < elements.size(); i++) {
            com.mojang.blaze3d.vertex.VertexFormatElement e = elements.get(i);
            int o = format.getOffset(e);
            if (e == com.mojang.blaze3d.vertex.VertexFormatElement.POSITION) {
                continue;
            } else if (e == com.mojang.blaze3d.vertex.VertexFormatElement.COLOR) {
                out.setColor(vertex[o] & 0xFF, vertex[o + 1] & 0xFF, vertex[o + 2] & 0xFF, vertex[o + 3] & 0xFF);
            } else if (e == com.mojang.blaze3d.vertex.VertexFormatElement.UV0) {
                out.setUv(in.getFloat(o), in.getFloat(o + 4));
            } else if (e == com.mojang.blaze3d.vertex.VertexFormatElement.UV1) {
                out.setUv1(in.getShort(o), in.getShort(o + 2));
            } else if (e == com.mojang.blaze3d.vertex.VertexFormatElement.UV2) {
                out.setUv2(in.getShort(o), in.getShort(o + 2));
            } else if (e == com.mojang.blaze3d.vertex.VertexFormatElement.NORMAL) {
                out.setNormal(vertex[o] / 127.0F, vertex[o + 1] / 127.0F, vertex[o + 2] / 127.0F);
            } else {
                // an element of the mod's own: its bytes as they are (four to an int, the element's memory order)
                int[] data = new int[(e.byteSize() + 3) / 4];
                for (int k = 0; k < e.byteSize(); k++) data[k >> 2] |= (vertex[o + k] & 0xFF) << ((k & 3) * 8);
                out.misc(e, data);
            }
        }
        java.util.Arrays.fill(vertex, (byte) 0);
    }

    /** {@code putBulkData(pose, quad, r, g, b, light, overlay)} of 1.20.1: 1.21.1 also takes the alpha (opaque here). */
    public void putBulkData(com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.renderer.block.model.BakedQuad quad, float r, float g, float b, int light, int overlay) {
        putBulkData(pose, quad, r, g, b, 1.0F, light, overlay);
    }

    /**
     * 1.20.1 RenderType.end(BufferBuilder, VertexSorting), adapted to 1.21.1.
     *
     * The modern RenderType owns render-state setup/cleanup and draws MeshData;
     * translucent layers still need their quad indices sorted using the same
     * allocator that produced the mesh. LateEffectBuffers creates its builders
     * with the private-capacity constructor, so that allocator is available here.
     */
    public static void drawWithRenderType(RenderType renderType, CompatBufferBuilder builder, VertexSorting sorting) {
        if (renderType == null || builder == null || sorting == null) {
            throw new IllegalArgumentException("RenderType, builder and vertex sorting must be non-null");
        }

        drawWithRenderType(builder, renderType.sortOnUpload(), sorting, renderType::draw);
    }

    /**
     * Shared mesh-building path used by the RenderType bridge and CPU-only tests.
     * Keeping the draw operation as a callback avoids initializing Minecraft's
     * client RenderType registry from a standalone JUnit test.
     */
    static void drawWithRenderType(CompatBufferBuilder builder, boolean sortOnUpload,
            VertexSorting sorting, java.util.function.Consumer<MeshData> draw) {
        if (builder == null || sorting == null || draw == null) {
            throw new IllegalArgumentException("Builder, vertex sorting and draw callback must be non-null");
        }
        if (sortOnUpload && builder.own == null) {
            throw new IllegalStateException("Cannot sort a RenderType mesh without its original ByteBufferBuilder");
        }

        MeshData mesh = builder.end();
        if (mesh == null) return;
        if (sortOnUpload) mesh.sortQuads(builder.own, sorting);
        // RenderType.draw performs the 1.21.1 setup/draw/clear sequence and
        // transfers MeshData ownership to the renderer, which closes it.
        draw.accept(mesh);
    }

    /**
     * Forge's {@code BufferBuilder.getVertexFormat()} (patched into the builder by Forge 36 and 40 at least; renderers that write raw vertex data ask it): the format
     * of the last {@code begin}, null before the first.
     */
    public VertexFormat getVertexFormat() {
        return format;
    }

    public void begin(VertexFormat.Mode mode, VertexFormat format) {
        this.format = format;
        this.mode = mode;
        this.restored = null;
        this.rawElement = 0;
        this.rawFrom = -1;
        this.vertices = 0;
        if (real != null) throw new IllegalStateException("Already building!", beganAt);
        if (DIAG) beganAt = new Throwable("previous begin");
        if (tesselator != null) real = tesselator.begin(mode, format);
        else if (modOwned) real = org.kylebeep.legacyconnector.compat.IrisState.unextended(() -> new BufferBuilder(own, mode, format));
        else real = new BufferBuilder(own, mode, format);
    }

    /** The tesselator this builder belongs to ({@code Tesselator.getBuilder()}), or null for a private builder. */
    public Tesselator tesselator() {
        return tesselator;
    }

    public boolean isBuilding() {
        return real != null || finished != null || emptyBatch;
    }

    /** 1.20.1 {@code end()} returned the {@code RenderedBuffer}; null when no vertex was written (1.21.1's {@code build()} contract). */
    public MeshData end() {
        if (finished != null) {
            MeshData m = finished;
            finished = null;
            return m;
        }
        if (emptyBatch) {
            emptyBatch = false;
            EMPTY.set(new MeshData.DrawState(format, 0, 0, mode, VertexFormat.IndexType.SHORT));
            return null;
        }
        MeshData mesh;
        if (restored != null) {
            mesh = rebuild(restored);
            restored = null;
        } else {
            BufferBuilder b = real;
            if (b == null) throw new IllegalStateException("BufferBuilder not started");
            real = null;
            mesh = b.build();
        }
        try {
            if (mesh != null && sorting != null && own != null && mesh.drawState().mode() == VertexFormat.Mode.QUADS) sortFinished(mesh);
        } finally {
            // 1.20.1's end() reset the batch's sorting
            sorting = null;
            sortingPoints = null;
            sortState = null;
        }
        if (mesh == null) EMPTY.set(new MeshData.DrawState(format, 0, 0, mode, VertexFormat.IndexType.SHORT));
        return mesh;
    }

    /** What the last builder of this thread that ended without a vertex was started with. */
    private static final ThreadLocal<MeshData.DrawState> EMPTY = ThreadLocal.withInitial(() ->
            new MeshData.DrawState(com.mojang.blaze3d.vertex.DefaultVertexFormat.BLOCK, 0, 0, VertexFormat.Mode.QUADS, VertexFormat.IndexType.SHORT));

    static MeshData.DrawState emptyDrawState() {
        return EMPTY.get();
    }

    /** {@code BufferBuilder.endOrDiscardIfEmpty()}: the mesh, or null when nothing was written (1.21.1's {@code build()} answers null for an empty mesh, and frees it). */
    public MeshData endOrDiscardIfEmpty() {
        return real == null && finished == null && restored == null && !emptyBatch ? null : end();
    }

    /** A read of 1.20.1's {@code BufferBuilder.building} field (mods widen it): whether a batch is open (stage D row). */
    public static boolean buildingField(CompatBufferBuilder builder) {
        return builder.isBuilding();
    }

    /** {@code BufferBuilder.building()} (the 1.20.1 spelling of {@link #isBuilding}). */
    public boolean building() {
        return isBuilding();
    }

    /** {@code vertex(x, y, z, r, g, b, a, u, v, overlay, light, nx, ny, nz)}: one full vertex (and the 1.20.1 {@code endVertex}, which 1.21.1 does not need). */
    public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        vertices++;
        b().addVertex(x, y, z);
        b().setColor(r, g, b, a).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
    }

    /**
     * The packed full vertex of 1.21.1 (what {@code putBulkData} writes for every quad corner). 1.20.1's {@code putBulkData} wrote it through the full
     * {@code vertex(...)} above, so a subclass that overrides that method gets it here too; this class itself writes it straight away.
     */
    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        if (getClass() == CompatBufferBuilder.class) {
            vertices++;
            b().addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz);
            return;
        }
        vertex(x, y, z, (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, (color >>> 24) / 255.0F, u, v, overlay, light,
                nx, ny, nz);
    }

    // ---- what library mixins into 1.20.1's BufferBuilder added (compat/stand-in-mixins.tsv forwards their methods here) ----------------------

    /** The vertices written since {@link #begin} (1.20.1's private {@code vertices} counter). */
    public int writtenVertices() {
        return vertices;
    }

    /**
     * 1.16.5's {@code ensureCapacity(int)} (opened by mods' access transformers): grew the buffer before a raw write. 1.21.1's builder grows its memory
     * itself as vertices are written, so there is nothing to make room for.
     */
    public void ensureCapacity(int bytes) {
    }

    /** Forge 1.16.5's {@code IForgeVertexBuilder.getVertexBuilder()}: the builder itself as a vertex consumer. */
    public VertexConsumer getVertexBuilder() {
        return this;
    }

    /** Whole vertices in the builder's format appended at once (a mixin's raw copy into 1.20.1's buffer). */
    public void appendVertices(java.nio.ByteBuffer data) {
        if (real == null) throw new IllegalStateException("BufferBuilder not started");
        int size = format.getVertexSize();
        if (data.remaining() % size != 0) throw new IllegalArgumentException("Cannot append buffer with non-whole number of vertices");
        putBulkData(data);
    }

    /** A builder that holds ready vertex data for one draw: quads of the format, as if written (a mixin that set 1.20.1's buffer fields directly). */
    public void beginWith(java.nio.ByteBuffer data, VertexFormat format, int vertices) {
        if (real != null) dropBuilding();
        // 1.20.1 took the given buffer in place of its own, which a mod may have freed first (freeMemory): the data is copied into new memory then
        if (own == null && tesselator == null) own = new CollectedBuffer(Math.max(256, vertices * format.getVertexSize()));
        begin(VertexFormat.Mode.QUADS, format);
        java.nio.ByteBuffer slice = data.duplicate();
        slice.limit(Math.min(slice.limit(), slice.position() + vertices * format.getVertexSize()));
        putBulkData(slice);
    }

    /** The builder's own memory given back (1.20.1's buffer freed by a mixin); the builder is not used afterwards. */
    public void freeMemory() {
        real = null;
        if (own != null) {
            own.close();
            own = null;
        }
    }

    /** {@code discard()} (a mod's): what is being written and the draw a 1.16/1.18 {@code end()} kept for later are dropped. */
    public void discard() {
        org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.dropEnded(this);
        dropBuilding();
    }

    /** Drops what is being written; a finished draw still queued stays. */
    private void dropBuilding() {
        real = null;
        restored = null;
        sorting = null;
        sortingPoints = null;
        sortState = null;
        if (own != null) own.discard();
    }

    private BufferBuilder b() {
        if (real == null) throw new IllegalStateException("BufferBuilder not started");
        return real;
    }

    // ---- 1.21.1 VertexConsumer ------------------------------------------------------------------------------------------------
    // Every vertex call answers this builder, as 1.20.1's did: a chain such as builder.vertex(..).endVertex() must end on this object, whose endVertex
    // writes the default colour (the 1.21.1 builder's would not), and every vertex counts for isCurrentBatchEmpty.
    // The 1.21.1 calls end in the 1.20.1 methods below, which write: a subclass's override of a 1.20.1 method applies to both.
    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        return vertex(x, y, z);
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        return color(r, g, b, a);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return uv(u, v);
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return overlayCoords(u, v);
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return uv2(u, v);
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return normal(x, y, z);
    }

    // ---- 1.20.1 names ---------------------------------------------------------------------------------------------------------
    public VertexConsumer vertex(double x, double y, double z) {
        vertices++;
        b().addVertex((float) x, (float) y, (float) z);
        return this;
    }

    public VertexConsumer vertex(Matrix4f pose, float x, float y, float z) {
        Vector3f p = pose.transformPosition(x, y, z, new Vector3f());
        return vertex(p.x(), p.y(), p.z());
    }

    public VertexConsumer color(int r, int g, int b, int a) {
        b().setColor(r, g, b, a);
        return this;
    }

    public VertexConsumer color(float r, float g, float b, float a) {
        return setColor(r, g, b, a);
    }

    public VertexConsumer color(int argb) {
        return setColor(argb);
    }

    public VertexConsumer uv(float u, float v) {
        b().setUv(u, v);
        return this;
    }

    public VertexConsumer uv2(int u, int v) {
        b().setUv2(u, v);
        return this;
    }

    public VertexConsumer uv2(int light) {
        return setLight(light);
    }

    public VertexConsumer overlayCoords(int u, int v) {
        b().setUv1(u, v);
        return this;
    }

    public VertexConsumer overlayCoords(int overlay) {
        return setOverlay(overlay);
    }

    public VertexConsumer normal(float x, float y, float z) {
        b().setNormal(x, y, z);
        return this;
    }

    public VertexConsumer normal(Matrix3f m, float x, float y, float z) {
        Vector3f v = m.transform(x, y, z, new Vector3f());
        return setNormal(v.x(), v.y(), v.z());
    }

    /**
     * The 1.20.1 end of a vertex. 1.21.1 finishes a vertex with the next {@code addVertex}, and throws "Missing elements in vertex" for a colour that was
     * never written, so the default colour of {@link #defaultColor} is written here: {@code setColor} is ignored when the vertex already has a colour (or
     * the format has none), which is exactly "a colour for vertices that write none".
     */
    public void endVertex() {
        if (defaultColorSet && real != null) {
            try {
                real.setColor(defaultR, defaultG, defaultB, defaultA);
            } catch (RuntimeException ignored) {
                // no vertex started: nothing to colour
            }
        }
    }

    /** {@code BufferBuilder.clear()}: drops what was written so far (the 1.21.1 builder cannot be reset; the memory is reused by the next {@code begin}). */
    public void clear() {
        discard();
    }

    /** {@code DefaultedVertexConsumer.defaultColor(r, g, b, a)}: a colour for the vertices that write none (applied by {@link #endVertex}). */
    public void defaultColor(int r, int g, int b, int a) {
        defaultR = r;
        defaultG = g;
        defaultB = b;
        defaultA = a;
        defaultColorSet = true;
    }

    public void unsetDefaultColor() {
        defaultColorSet = false;
    }
}
