package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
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
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * Mods that draw their own vertex buffers with 1.16's API (forward stage A1, 1.16.5 -> 1.17.1):
 * <ul>
 *   <li>{@code new VertexFormat(ImmutableList<VertexFormatElement>)}: 1.17 named the elements ({@code VertexFormat(ImmutableMap)}); the names are the
 *       ones 1.17's {@code DefaultVertexFormat} used, and a list equal to a default format answers that format (shaders are picked by format);</li>
 *   <li>{@code VertexFormat.setupBufferState(pointer)}: 1.17 dropped the client-memory pointer (buffers are bound VBOs);</li>
 *   <li>{@code VertexBuffer.draw(matrix, glMode)}: 1.16 loaded the matrix as the GL model-view and drew the arrays; 1.17+ draws with a shader and both
 *       matrices: the current model-view times the matrix, the current projection, the current shader (or the one of the buffer's format);</li>
 *   <li>the 1.16 {@code BufferBuilder} members 1.21.1's builder does not have: {@code popNextBuffer()} (the finished vertices and how to draw them),
 *       {@code getVertexFormat()}, {@code sortQuads(x, y, z)}; {@code RenderType.end(builder, x, y, z)};</li>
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
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleClientCompat.newVertexFormat(names(elements));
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
                default -> e == org.kylepitcock.legacyconnector.v1_20_1.migrate.Round10ClientCompat.PADDING_ELEMENT ? "Padding" + (padding++ == 0 ? "" : padding) : "Generic";
            };
            String unique = name;
            for (int i = 1; !used.add(unique); i++) unique = name + i;
            out.put(unique, e);
        }
        return out.build();
    }

    /** {@code format.setupBufferState(pointer)}: the pointer was the offset into client memory, 0 for a bound buffer. */
    public static void setupBufferState(VertexFormat format, long pointer) {
        format.setupBufferState();
    }

    /** {@code format.clearBufferState()} as 1.16 called it: unchanged, listed for symmetry. */
    public static void clearBufferState(VertexFormat format) {
        format.clearBufferState();
    }

    // ------------------------------------------------------------------ vertex buffers

    /** {@code buffer.draw(matrix, glMode)}: the mode is the one the buffer was uploaded with since 1.17. */
    public static void draw(VertexBuffer buffer, Matrix4f matrix, int glMode) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            Supplier<ShaderInstance> forFormat = buffer.getFormat() == null ? null : Render1165.shaderFor(buffer.getFormat());
            shader = forFormat != null ? forFormat.get() : null;
        }
        if (shader == null) return; // nothing to draw with (1.16 needed none): skipped rather than failing the frame
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrix);
        buffer.bind();
        buffer.drawWithShader(modelView, new Matrix4f(RenderSystem.getProjectionMatrix()), shader);
        VertexBuffer.unbind();
    }

    // ------------------------------------------------------------------ the 1.16 BufferBuilder members

    /**
     * {@code builder.popNextBuffer()}: the finished vertices as a new direct buffer (native order, positioned at 0) and how to draw them. The mesh 1.21.1
     * built is closed; the copy belongs to the caller as 1.16's slice of the builder's memory did until the next {@code begin}.
     */
    public static Pair<MeshData.DrawState, ByteBuffer> popNextBuffer(CompatBufferBuilder builder) {
        VertexFormat format = builder.format != null ? builder.format : DefaultVertexFormat.POSITION;
        MeshData mesh = builder.isBuilding() ? builder.end() : null;
        if (mesh == null) {
            return Pair.of(new MeshData.DrawState(format, 0, 0, VertexFormat.Mode.QUADS, VertexFormat.IndexType.SHORT),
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

    /** {@code builder.getVertexFormat()}: the format of the last {@code begin}. */
    public static VertexFormat getVertexFormat(CompatBufferBuilder builder) {
        return builder.format;
    }

    /** {@code builder.sortQuads(x, y, z)}: translucent quads sorted back to front from that point (1.21.1 sorts the finished mesh). */
    public static void sortQuads(CompatBufferBuilder builder, float x, float y, float z) {
        builder.setQuadSorting(VertexSorting.byDistance(x, y, z));
    }

    /** {@code renderType.end(builder, cameraX, cameraY, cameraZ)}: 1.20.1's {@code end(builder, sorting)} with the distance from the camera. */
    public static void end(RenderType type, CompatBufferBuilder builder, int x, int y, int z) {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.Round9ClientCompat.end(type, builder, VertexSorting.byDistance(x, y, z));
    }

    // ------------------------------------------------------------------ decals

    /** The pose 1.21.1's {@code SheetedDecalTextureGenerator} takes, from 1.16's two matrices. */
    public static PoseStack.Pose pose(Matrix4f pose, Matrix3f normal) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(pose);
        stack.last().normal().set(normal);
        return stack.last();
    }
}
