package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import com.mojang.blaze3d.vertex.MeshData;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * Minecraft 1.18.2 drew a buffer in two steps: {@code builder.end()} closed it (no result) and {@code BufferUploader.end(builder)} drew it with the
 * current shader. 1.19 made {@code end()} answer the finished buffer, 1.21.1 calls it {@code MeshData}. The first step keeps the mesh per builder, the
 * second draws it (forward stage B, mc-calls.tsv).
 */
public final class Render1182 {
    private static final Map<CompatBufferBuilder, MeshData> ENDED = Collections.synchronizedMap(new WeakHashMap<>());

    private Render1182() {}

    /** {@code bufferBuilder.end()}. */
    public static void end(CompatBufferBuilder builder) {
        MeshData mesh = builder.end();
        if (mesh != null) ENDED.put(builder, mesh);
        else ENDED.remove(builder);
    }

    /** {@code BufferUploader.end(bufferBuilder)}: draws what the builder's {@code end()} finished (nothing for a builder that got no vertex). */
    public static void upload(CompatBufferBuilder builder) {
        MeshData mesh = ENDED.remove(builder);
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
    }

    /** {@code vertexBuffer.upload(bufferBuilder)}: binds the VBO (1.16.5–1.18.2 bound it internally), uploads the mesh {@link #end} finished, and unbinds. */
    public static void uploadVertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer vbo, CompatBufferBuilder builder) {
        if (vbo == null || builder == null) return;
        MeshData mesh = ENDED.remove(builder);
        if (mesh == null) mesh = builder.end();
        if (mesh != null) {
            vbo.bind();
            try {
                vbo.upload(mesh);
            } finally {
                com.mojang.blaze3d.vertex.VertexBuffer.unbind();
            }
        }
    }

    // ---- render layers: Forge 40 told a block model which chunk layer it was meshing through a thread-local (MinecraftForgeClient.getRenderType);
    // 1.21.1 passes it to getQuads. The bridge of the old getQuads (mc-bridges.tsv) records it here before it calls the mod's model.
    private static final ThreadLocal<net.minecraft.client.renderer.RenderType> LAYER = new ThreadLocal<>();

    /** Bridge argument of {@code getQuads(state, side, rand, data, renderType)}: records the layer, answers the model data. */
    public static net.neoforged.neoforge.client.model.data.ModelData layer(net.neoforged.neoforge.client.model.data.ModelData data,
            net.minecraft.client.renderer.RenderType layer) {
        LAYER.set(layer);
        return data;
    }

    /** {@code MinecraftForgeClient.getRenderType()}: the layer being meshed on this thread, or null (items, entities: every layer). */
    public static net.minecraft.client.renderer.RenderType currentLayer() {
        return LAYER.get();
    }

    /** {@code ForgeHooksClient.setRenderType(layer)}: mods that mesh blocks themselves set it around their calls. */
    public static void setLayer(net.minecraft.client.renderer.RenderType layer) {
        LAYER.set(layer);
    }

    /** A call of the old {@code model.getQuads(state, side, rand, data)}: the layer is the current one, as in Forge 40. */
    public static java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(net.minecraft.client.resources.model.BakedModel model,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, java.util.Random random,
            net.neoforged.neoforge.client.model.data.ModelData data) {
        return model.getQuads(state, side, Random1182.source(random), data == null ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY : data,
                LAYER.get());
    }
}
