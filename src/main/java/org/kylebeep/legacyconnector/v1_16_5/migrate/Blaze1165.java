package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.system.MemoryUtil;

/**
 * 1.16 vertex members 1.17 reshaped (round 10, blaze3d rows), for mods that keep the vertices of a builder and draw them themselves:
 * <ul>
 *   <li>{@code BufferBuilder.DrawState.mode()} answered the GL draw mode the builder began with; 1.17's draw state answers its mode enum;</li>
 *   <li>{@code WorldVertexBufferUploader._end(buffer, glMode, format, vertexCount)} drew such vertices;</li>
 *   <li>{@code VertexFormatElement.Usage.getName()} (1.17 keeps the same name as the usage's {@code toString()}).</li>
 * </ul>
 */
public final class Blaze1165 {
    private Blaze1165() {}

    /** 1.16 {@code DrawState.mode()}: the GL constant 1.16's {@code begin(mode, format)} took (quads as {@code GL_QUADS}, as 1.16 kept them). */
    public static int drawStateMode(MeshData.DrawState state) {
        return glMode(state.mode());
    }

    /** The 1.16 GL constant of a 1.17 draw mode (the inverse of {@link Render1165#mode(int, VertexFormat)}). */
    static int glMode(VertexFormat.Mode mode) {
        return switch (mode) {
            case LINES, DEBUG_LINES -> 1;
            case LINE_STRIP, DEBUG_LINE_STRIP -> 3;
            case TRIANGLES -> 4;
            case TRIANGLE_STRIP -> 5;
            case TRIANGLE_FAN -> 6;
            case QUADS -> 7;
        };
    }

    /** {@link #glMode} for 1.14's {@code BufferBuilder.getDrawMode()}. */
    public static int drawMode(VertexFormat.Mode mode) {
        return glMode(mode);
    }

    /** 1.16 {@code VertexFormatElement.Usage.getName()}: the usage's display name ("Position", "Vertex Color", "UV"...). */
    public static String usageName(VertexFormatElement.Usage usage) {
        return usage.toString();
    }

    /**
     * 1.16 {@code WorldVertexBufferUploader._end(buffer, glMode, format, vertexCount)}: draws the vertices (from the buffer's position on) with the
     * current shader, or the game's shader for the format where none is set (1.16 drew them with the fixed-function pipeline). The vertices are
     * copied into a mesh of 1.17's, so quads get the index buffer 1.17 draws them with.
     */
    public static void end(ByteBuffer buffer, int glMode, VertexFormat format, int vertexCount) {
        if (vertexCount <= 0 || format == null) return;
        int bytes = vertexCount * format.getVertexSize();
        if (buffer.remaining() < bytes) bytes = buffer.remaining() - buffer.remaining() % format.getVertexSize();
        if (bytes <= 0) return;
        VertexFormat.Mode mode = Render1165.mode(glMode, format);
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            Supplier<ShaderInstance> forFormat = Render1165.shaderFor(format);
            if (forFormat != null) RenderSystem.setShader(forFormat);
        }
        try (ByteBufferBuilder memory = new ByteBufferBuilder(bytes)) {
            long to = memory.reserve(bytes);
            MemoryUtil.memCopy(MemoryUtil.memAddress(buffer), to, bytes);
            int vertices = bytes / format.getVertexSize();
            MeshData mesh = new MeshData(memory.build(), new MeshData.DrawState(format, vertices, mode.indexCount(vertices), mode,
                    VertexFormat.IndexType.least(vertices)));
            if (RenderSystem.getShader() != null) BufferUploader.drawWithShader(mesh);
            else mesh.close(); // nothing to draw with: skipped rather than failing the frame
        } finally {
            java.lang.ref.Reference.reachabilityFence(buffer); // only its address was used: a direct buffer nobody else holds stays until it is copied
        }
    }
}
