package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL31C;

/**
 * Renderer fields a mod's accessors read to sort the translucent quads of the chunk sections for a view of its own (a portal, a camera feed): up to 1.20.1
 * {@code CompiledChunk.transparencyState}, {@code ChunkRenderDispatcher.freeBuffers} and {@code GameRenderer.tick}.
 *
 * <p>The old state let a builder answer the section's quads again in another order, which the mod uploads to a buffer of its own. 1.21.1's holds only the
 * quads' centres; their vertices are in the section's vertex buffer. They are read back from there when a mod asks, once per compiled section.
 */
public final class SectionQuads1201 {
    private SectionQuads1201() {}

    /** By the 1.21.1 state (identity): a section compiled again has a new one. */
    private static final Map<MeshData.SortState, CompatBufferBuilder.SortState> STATES = new MapMaker().weakKeys().concurrencyLevel(1).makeMap();

    /**
     * {@code compiled.transparencyState}; null for a section without translucent quads (as before), one no renderer draws, off the render thread, and while the
     * section's buffer already holds the vertices of its next compile.
     */
    public static CompatBufferBuilder.SortState transparencyState(SectionRenderDispatcher.CompiledSection compiled) {
        MeshData.SortState state = compiled.transparencyState;
        if (state == null || !RenderSystem.isOnRenderThread()) return null;
        CompatBufferBuilder.SortState known = STATES.get(state);
        if (known != null) return known;
        SectionRenderDispatcher.RenderSection section = section(compiled);
        if (section == null) return null;
        VertexBuffer buffer = section.getBuffer(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent());
        VertexFormat format = buffer.getFormat();
        if (format == null) return null;
        ByteBuffer vertices = read(buffer.vertexBufferId, state.centroids().length * 4 * format.getVertexSize());
        if (vertices == null) return null;
        CompatBufferBuilder.SortState out = state(vertices, format, state.centroids(), state.indexType());
        STATES.put(state, out);
        return out;
    }

    /** The old state of these quads. */
    static CompatBufferBuilder.SortState state(ByteBuffer vertices, VertexFormat format, Vector3f[] centroids, VertexFormat.IndexType indexType) {
        int count = centroids.length * 4;
        return CompatBufferBuilder.SortState.of(vertices, centroids,
                new MeshData.DrawState(format, count, VertexFormat.Mode.QUADS.indexCount(count), VertexFormat.Mode.QUADS, indexType));
    }

    private static SectionRenderDispatcher.RenderSection section(SectionRenderDispatcher.CompiledSection compiled) {
        LevelRenderer renderer = Minecraft.getInstance().levelRenderer;
        for (SectionRenderDispatcher.RenderSection s : renderer.visibleSections) if (s.compiled.get() == compiled) return s;
        if (renderer.viewArea != null) for (SectionRenderDispatcher.RenderSection s : renderer.viewArea.sections) if (s.compiled.get() == compiled) return s;
        return null;
    }

    /** The buffer's bytes, or null when it does not hold exactly {@code size}. Read through the copy binding, which no draw uses. */
    private static ByteBuffer read(int id, int size) {
        int before = GL15C.glGetInteger(GL31C.GL_COPY_READ_BUFFER);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, id);
        try {
            if (size <= 0 || GL15C.glGetBufferParameteri(GL31C.GL_COPY_READ_BUFFER, GL15C.GL_BUFFER_SIZE) != size) return null;
            ByteBuffer out = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
            GL15C.glGetBufferSubData(GL31C.GL_COPY_READ_BUFFER, 0L, out);
            return out;
        } finally {
            GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, before);
        }
    }

    /** {@code dispatcher.freeBuffers}: the buffer packs no compile task uses now, the pool's own queue. */
    public static Queue<SectionBufferBuilderPack> freeBuffers(SectionRenderDispatcher dispatcher) {
        return dispatcher.bufferPool.freeBuffers;
    }

    /** {@code gameRenderer.tick}: the ticks it counted for the rain; the level renderer counts them now. */
    public static int tick(GameRenderer renderer) {
        return Minecraft.getInstance().levelRenderer.getTicks();
    }
}
