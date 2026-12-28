package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.datafixers.util.Pair;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * Mods that draw their own vertex buffers with 1.16's API (forward stage A1, 1.16.5 -> 1.17.1):
 * <ul>
 *   <li>{@code new VertexFormat(ImmutableList<VertexFormatElement>)}: 1.17 named the elements ({@code VertexFormat(ImmutableMap)}); the names are the
 *       ones 1.17's {@code DefaultVertexFormat} used, and a list equal to a default format answers that format (shaders are picked by format);</li>
 *   <li>{@code VertexFormat.setupBufferState(pointer)}: 1.17 dropped the client-memory pointer (buffers are bound VBOs);</li>
 *   <li>{@code VertexBuffer.draw(matrix, glMode)}: 1.16 loaded the matrix as the GL model-view and drew the arrays; 1.17+ draws with a shader and both
 *       matrices: the current model-view times the matrix, the current projection, the current shader (or the one of the buffer's format);</li>
 *   <li>the 1.16 {@code BufferBuilder} members 1.21.1's builder does not have: {@code popNextBuffer()} (the finished vertices and how to draw them),
 *       {@code sortQuads(x, y, z)} ({@code getVertexFormat()} is a method of {@code CompatBufferBuilder}); {@code RenderType.end(builder, x, y, z)};</li>
 *   <li>{@code new SheetedDecalTextureGenerator(consumer, pose, normal)}: 1.21.1 takes the pose and a texture scale (1, as 1.16 drew).</li>
 * </ul>
 */
public final class Vertex1165 {
    private Vertex1165() {}

    // ------------------------------------------------------------------ formats

    /** {@code new VertexFormat(elements)}. */
    public static VertexFormat newVertexFormat(ImmutableList<VertexFormatElement> elements) {
        VertexFormat known = knownFormat(elements);
        if (known != null) return known;
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.newVertexFormat(names(elements));
    }

    /** The default format with exactly these elements in this order, or null. */
    static VertexFormat knownFormat(List<VertexFormatElement> elements) {
        for (VertexFormat f : List.of(DefaultVertexFormat.BLOCK, DefaultVertexFormat.NEW_ENTITY, DefaultVertexFormat.PARTICLE, DefaultVertexFormat.POSITION,
                DefaultVertexFormat.POSITION_COLOR, DefaultVertexFormat.POSITION_COLOR_NORMAL, DefaultVertexFormat.POSITION_COLOR_LIGHTMAP,
                DefaultVertexFormat.POSITION_TEX, DefaultVertexFormat.POSITION_TEX_COLOR, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL)) {
            if (f.getElements().equals(elements)) return f;
        }
        return null;
    }

    /** The elements under the names 1.17's {@code DefaultVertexFormat} gave them; a second element of the same name gets a number. */
    static ImmutableMap<String, VertexFormatElement> names(List<VertexFormatElement> elements) {
        ImmutableMap.Builder<String, VertexFormatElement> out = ImmutableMap.builder();
        java.util.Set<String> used = new java.util.HashSet<>();
        int padding = 0;
        for (VertexFormatElement e : elements) {
            String name = switch (e.usage()) {
                case POSITION -> "Position";
                case COLOR -> "Color";
                case NORMAL -> "Normal";
                case UV -> "UV" + e.index();
                default -> e == org.kylebeep.legacyconnector.v1_20_1.migrate.Round10ClientCompat.PADDING_ELEMENT ? "Padding" + (padding++ == 0 ? "" : padding) : "Generic";
            };
            String unique = name;
            for (int i = 1; !used.add(unique); i++) unique = name + i;
            out.put(unique, e);
        }
        return out.build();
    }

    /** {@code format.setupBufferState(pointer)}: the pointer was the offset into client memory, 0 for a bound buffer. */
    public static void setupBufferState(VertexFormat format, long pointer) {
        org.kylebeep.legacyconnector.v1_16_5.client.ModVertexArray1165.setup(format::setupBufferState);
    }

    /** {@code format.clearBufferState()}: see {@link org.kylebeep.legacyconnector.v1_16_5.client.ModVertexArray1165}. */
    public static void clearBufferState(VertexFormat format) {
        org.kylebeep.legacyconnector.v1_16_5.client.ModVertexArray1165.clear();
    }

    // ------------------------------------------------------------------ vertex buffers

    /**
     * {@code buffer.bindBuffer()}: 1.16 bound the buffer's vertices to {@code GL_ARRAY_BUFFER}, which the mod's next
     * {@code format.setupBufferState(0L)} pointed the attributes at. 1.17+ {@code bind()} binds only the buffer's vertex array, so those attributes
     * were pointed at whatever buffer was bound last and the vertices drawn were another buffer's. Both are bound here.
     */
    public static void bind(VertexBuffer buffer) {
        buffer.bind();
        org.kylebeep.legacyconnector.v1_16_5.client.ModVertexArray1165.bound(GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_VERTEX_ARRAY_BINDING));
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer.vertexBufferId);
    }

    /**
     * {@code buffer.draw(matrix, glMode)}: the mode is the one the buffer was uploaded with since 1.17. Inside a legacy render state's setup and clear
     * (a mod drawing its own buffers after {@code renderType.setupRenderState()}) the state picks its program for the buffer's own vertex format, as
     * {@code BufferUploader} draws do ({@code LegacyDrawHook}); the shader the state set for its declared format would read attributes the buffer
     * does not have. A shader of another format than the buffer's reads the buffer's attributes by name, and GL's current value for those the buffer
     * lacks, as 1.16's fixed-function draw did ({@link VertexAttributes1165}). While a mod's own program is bound, that program draws
     * ({@code RawPrograms1165.drawKept}, or the program's shader for the buffer's format).
     */
    public static void draw(VertexBuffer buffer, Matrix4f matrix, int glMode) {
        if (org.kylebeep.legacyconnector.v1_16_5.client.RawPrograms1165.drawKept(buffer)) return;
        if (buffer.getFormat() != null) org.kylebeep.legacyconnector.core.glsl.LegacyDrawHook.beforeDraw(buffer.getFormat());
        // a mod's program bound now draws, as BufferUploader's draws do; else the game's shader
        ShaderInstance own = org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.shaderForUploaderDraw(buffer.getFormat());
        ShaderInstance shader = own != null ? own : RenderSystem.getShader();
        if (shader == null) {
            Supplier<ShaderInstance> forFormat = buffer.getFormat() == null ? null : Render1165.shaderFor(buffer.getFormat());
            shader = forFormat != null ? forFormat.get() : null;
        }
        if (shader == null) return; // nothing to draw with (1.16 needed none): skipped rather than failing the frame
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrix);
        buffer.bind();
        VertexFormat drawn = buffer.getFormat();
        if (drawn != null && buffer.mode != null && org.kylebeep.legacyconnector.core.glsl.ClipMesh.on() && drawClipped(buffer, drawn, modelView, shader)) return;
        int[] pointed = VertexAttributes1165.needed(shader.getVertexFormat(), drawn) ? VertexAttributes1165.bind(shader, drawn, buffer.vertexBufferId) : null;
        try {
            buffer.drawWithShader(modelView, new Matrix4f(RenderSystem.getProjectionMatrix()), shader);
        } finally {
            if (pointed != null) VertexAttributes1165.restore(pointed, drawn, buffer.vertexBufferId);
        }
        VertexBuffer.unbind();
    }

    /** Draws the clipped copy of a kept buffer instead of the buffer (ClipMesh), or the buffer is drawn as it is. */
    private static VertexBuffer clippedCopy;

    /**
     * The legacy clip planes that are on now cut the mod's kept buffer as GL cut it at each draw: its vertices (and its own indices, if any) are read
     * back from GL only then, cut ({@link org.kylebeep.legacyconnector.core.glsl.ClipMesh#clipKept}) and the copy drawn in its place. Answers
     * whether the copy was drawn. The buffer's vertex array is bound.
     */
    private static boolean drawClipped(VertexBuffer buffer, VertexFormat format, Matrix4f modelView, ShaderInstance shader) {
        ByteBuffer[] read = new ByteBuffer[2];
        try {
            MeshData cut = org.kylebeep.legacyconnector.core.glsl.ClipMesh.clipKept(format, buffer.mode, () -> read[0] = readBack(GL15.GL_ARRAY_BUFFER, buffer.vertexBufferId),
                    () -> {
                        if (buffer.sequentialIndices != null) return null;
                        read[1] = readBack(GL15.GL_ELEMENT_ARRAY_BUFFER, -1);
                        if (read[1] == null) return null;
                        boolean shorts = buffer.indexType == VertexFormat.IndexType.SHORT;
                        int n = Math.min(buffer.indexCount, read[1].remaining() / (shorts ? 2 : 4));
                        int[] out = new int[n];
                        for (int i = 0; i < n; i++) out[i] = shorts ? read[1].getShort(i * 2) & 0xFFFF : read[1].getInt(i * 4);
                        return out;
                    }, modelView, shader);
            if (cut == null) return false;
            if (clippedCopy == null) clippedCopy = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            clippedCopy.bind();
            clippedCopy.upload(cut);
            int[] pointed = VertexAttributes1165.needed(shader.getVertexFormat(), format) ? VertexAttributes1165.bind(shader, format, clippedCopy.vertexBufferId) : null;
            try {
                clippedCopy.drawWithShader(modelView, new Matrix4f(RenderSystem.getProjectionMatrix()), shader);
            } finally {
                if (pointed != null) VertexAttributes1165.restore(pointed, format, clippedCopy.vertexBufferId);
            }
            VertexBuffer.unbind();
            return true;
        } finally {
            if (read[0] != null) org.lwjgl.system.MemoryUtil.memFree(read[0]);
            if (read[1] != null) org.lwjgl.system.MemoryUtil.memFree(read[1]);
        }
    }

    /** The whole buffer bound to {@code target} ({@code id} bound first unless -1: the element buffer of the bound vertex array), or null. */
    private static ByteBuffer readBack(int target, int id) {
        if (id >= 0) GlStateManager._glBindBuffer(target, id);
        int size = GL15.glGetBufferParameteri(target, GL15.GL_BUFFER_SIZE);
        if (size <= 0) return null;
        ByteBuffer out = org.lwjgl.system.MemoryUtil.memAlloc(size).order(ByteOrder.nativeOrder());
        GL15.glGetBufferSubData(target, 0L, out);
        return out;
    }

    // ------------------------------------------------------------------ the 1.16 BufferBuilder members

    /**
     * {@code builder.popNextBuffer()}: the finished vertices as a new direct buffer (native order, positioned at 0) and how to draw them. The mesh 1.21.1
     * built is closed; the copy belongs to the caller as 1.16's slice of the builder's memory did until the next {@code begin}. A mod calls it after
     * {@code end()} (1.16's {@code finishDrawing}, which queued the vertices): what that {@code end()} finished is popped.
     */
    /**
     * A read of the builder's {@code vertexCounts}: 1.16's queue of finished draws not yet popped, oldest first (a draw {@code end()} finished without
     * vertices counts 0, as 1.16 queued it too). A mod reads the last entry's vertex count and format (VoxelMap's mesh).
     */
    public static java.util.List<MeshData.DrawState> vertexCounts(CompatBufferBuilder builder) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.endedStates(builder);
    }

    /**
     * A read of the builder's {@code buffer}: the vertices of the oldest queued draw from position 0 (1.16's buffer held the queued draws there, in
     * order, until popped or cleared; a mod that slices it after one {@code end()} reads that draw), empty when there are none. Valid until the builder's {@code discard()} or {@code popNextBuffer()}.
     */
    public static ByteBuffer buffer(CompatBufferBuilder builder) {
        MeshData mesh = org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.peekEnded(builder);
        return mesh != null ? org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.meshVertexBuffer(mesh) : ByteBuffer.allocateDirect(0).order(java.nio.ByteOrder.nativeOrder());
    }

    public static Pair<MeshData.DrawState, ByteBuffer> popNextBuffer(CompatBufferBuilder builder) {
        VertexFormat format = builder.format != null ? builder.format : DefaultVertexFormat.POSITION;
        // the vertices 1.16's end() finished (kept by the 1.18.2 row for it), else the ones still being built
        var queued = org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.poll(builder);
        MeshData mesh = queued != null ? queued.mesh() : builder.isBuilding() ? builder.end() : null;
        if (mesh == null) {
            return Pair.of(queued != null ? queued.state() : new MeshData.DrawState(format, 0, 0, VertexFormat.Mode.QUADS, VertexFormat.IndexType.SHORT),
                    ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder()));
        }
        try {
            ByteBuffer src = mesh.vertexBuffer();
            ByteBuffer copy = ByteBuffer.allocateDirect(src.remaining()).order(ByteOrder.nativeOrder());
            copy.put(src.duplicate());
            copy.flip();
            return Pair.of(mesh.drawState(), copy);
        } finally {
            mesh.close();
        }
    }

    /** {@code builder.sortQuads(x, y, z)}: translucent quads sorted back to front from that point (1.21.1 sorts the finished mesh). */
    public static void sortQuads(CompatBufferBuilder builder, float x, float y, float z) {
        builder.setQuadSorting(VertexSorting.byDistance(x, y, z));
    }

    /** {@code renderType.end(builder, cameraX, cameraY, cameraZ)}: 1.20.1's {@code end(builder, sorting)} with the distance from the camera. */
    public static void end(RenderType type, CompatBufferBuilder builder, int x, int y, int z) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.Round9ClientCompat.end(type, builder, VertexSorting.byDistance(x, y, z));
    }

    // ------------------------------------------------------------------ decals

    /** The pose 1.21.1's {@code SheetedDecalTextureGenerator} takes, from 1.16's two matrices. */
    public static PoseStack.Pose pose(Matrix4f pose, Matrix3f normal) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(pose);
        stack.last().normal().set(normal);
        return stack.last();
    }

    /**
     * 1.16's {@code VertexBuffer.uploadLater(builder)} (gone in 1.17): on the render thread the builder's finished draw is uploaded at once; from
     * another thread (a mod's chunk-meshing worker) the upload is queued for the render thread, which takes the draw then, as 1.16 did. The future
     * completes when it is uploaded.
     */
    public static java.util.concurrent.CompletableFuture<Void> uploadLater(VertexBuffer vbo, CompatBufferBuilder builder) {
        if (RenderSystem.isOnRenderThread()) {
            org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.uploadVertexBuffer(vbo, builder);
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }
        return java.util.concurrent.CompletableFuture.runAsync(() -> org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.uploadVertexBuffer(vbo, builder),
                task -> RenderSystem.recordRenderCall(task::run));
    }
}
