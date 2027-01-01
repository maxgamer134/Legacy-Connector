package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.mojang.blaze3d.vertex.MeshData;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * Minecraft 1.18.2 drew a buffer in two steps: {@code builder.end()} closed it (no result) and {@code BufferUploader.end(builder)} drew it with the
 * current shader. 1.19 made {@code end()} answer the finished buffer, 1.21.1 calls it {@code MeshData}. The first step keeps the mesh per builder, the
 * second draws it (forward stage B, mc-calls.tsv).
 */
public final class Render1182 {
    /**
     * The draws the builder's {@code end()} finished and nothing drew yet, oldest first: 1.16-1.18's builder queued each finished draw (its
     * {@code vertexCounts}) until {@code BufferUploader.end}/{@code popNextBuffer} took it, so a mod can finish several draws in one builder and
     * draw them one by one (a texture bound before each). An {@code end()} without vertices queues a draw of none, as 1.16 did.
     */
    private static final Map<CompatBufferBuilder, java.util.ArrayDeque<Ended>> ENDED = Collections.synchronizedMap(new WeakHashMap<>());

    /** A finished draw: its mesh (null for a draw without vertices) and what it holds. */
    public record Ended(MeshData mesh, MeshData.DrawState state) {}

    private Render1182() {}

    /** {@code bufferBuilder.end()}. */
    public static void end(CompatBufferBuilder builder) {
        MeshData mesh = builder.end();
        MeshData.DrawState state = mesh != null ? mesh.drawState() : new MeshData.DrawState(
                builder.format != null ? builder.format : com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION, 0, 0,
                builder.mode != null ? builder.mode : com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.VertexFormat.IndexType.SHORT);
        synchronized (ENDED) {
            ENDED.computeIfAbsent(builder, b -> new java.util.ArrayDeque<>()).addLast(new Ended(mesh, state));
        }
    }

    /** The oldest finished draw nothing took yet, handed over (null when none is queued): 1.16's {@code popNextBuffer()}. */
    public static Ended poll(CompatBufferBuilder builder) {
        synchronized (ENDED) {
            java.util.ArrayDeque<Ended> q = ENDED.get(builder);
            if (q == null) return null;
            Ended e = q.pollFirst();
            if (q.isEmpty()) ENDED.remove(builder);
            return e;
        }
    }

    /** The mesh of the oldest finished draw, handed over (null for none, or for a draw without vertices). */
    public static MeshData takeEnded(CompatBufferBuilder builder) {
        Ended e = poll(builder);
        return e == null ? null : e.mesh();
    }

    /** The mesh of the oldest finished draw, still queued (null for none): the vertices at the start of 1.16's {@code buffer}. */
    public static MeshData peekEnded(CompatBufferBuilder builder) {
        synchronized (ENDED) {
            java.util.ArrayDeque<Ended> q = ENDED.get(builder);
            Ended e = q == null ? null : q.peekFirst();
            return e == null ? null : e.mesh();
        }
    }

    /** What each queued draw holds, oldest first: 1.16's {@code vertexCounts}. */
    public static java.util.List<MeshData.DrawState> endedStates(CompatBufferBuilder builder) {
        synchronized (ENDED) {
            java.util.ArrayDeque<Ended> q = ENDED.get(builder);
            java.util.List<MeshData.DrawState> out = new java.util.ArrayList<>(q == null ? 0 : q.size());
            if (q != null) for (Ended e : q) out.add(e.state());
            return out;
        }
    }

    /** {@code discard()}/{@code clear()}: the queued draws are dropped and their memory given back, as 1.16 reset its queue and buffer. */
    public static void dropEnded(CompatBufferBuilder builder) {
        java.util.ArrayDeque<Ended> q;
        synchronized (ENDED) {
            q = ENDED.remove(builder);
        }
        if (q != null) for (Ended e : q) if (e.mesh() != null) e.mesh().close();
    }

    /** {@code BufferUploader.end(bufferBuilder)}: draws the oldest draw the builder's {@code end()} finished (nothing for one without vertices). */
    public static void upload(CompatBufferBuilder builder) {
        MeshData mesh = takeEnded(builder);
        if (mesh != null) org.kylebeep.legacyconnector.v1_20_1.migrate.LightmapColorDraws1201.drawWithShader(mesh);
    }

    /** {@code vertexBuffer.upload(bufferBuilder)}: binds the VBO (1.16.5–1.18.2 bound it internally), uploads the mesh {@link #end} finished, and unbinds. */
    public static void uploadVertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer vbo, CompatBufferBuilder builder) {
        if (vbo == null || builder == null) return;
        Ended queued = poll(builder);
        MeshData mesh = queued != null ? queued.mesh() : builder.end();
        if (mesh != null) {
            vbo.bind();
            try {
                vbo.upload(mesh);
            } finally {
                com.mojang.blaze3d.vertex.VertexBuffer.unbind();
            }
        } else {
            org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.emptyBuffer(vbo);
        }
    }

    // ---- render layers: Forge 36/40 told a block model which chunk layer it was meshing through a thread-local (MinecraftForgeClient.getRenderLayer /
    // getRenderType); 1.21.1 passes it to getQuads. The bridge of the old getQuads (mc-bridges.tsv) sets it around its call of the mod's model.
    private static final ThreadLocal<net.minecraft.client.renderer.RenderType> LAYER = new ThreadLocal<>();

    /**
     * The 1.21.1 {@code getQuads(state, side, rand, data, renderType)} of a model that declares Forge 36/40's four-argument one: the render type is
     * the current layer while the mod's method runs (Forge set it around each chunk layer it meshed), and the one before is back after. The game's
     * section compile and Sodium's meshing both ask once per render type of the block, so a multi-layer model hands each layer only its own quads.
     */
    public static java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(Object model, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.Direction side, net.minecraft.util.RandomSource random, Object data, net.minecraft.client.renderer.RenderType layer) {
        net.minecraft.client.renderer.RenderType before = LAYER.get();
        if (layer == null) LAYER.remove();
        else LAYER.set(layer);
        try {
            return org.kylebeep.legacyconnector.client.FaintCutout.ofModel(model, ((LegacyQuads1182) model).getQuads(state, side, Random1182.random(random),
                    data instanceof net.neoforged.neoforge.client.model.data.ModelData d ? d : net.neoforged.neoforge.client.model.data.ModelData.EMPTY), layer);
        } finally {
            if (before == null) LAYER.remove();
            else LAYER.set(before);
        }
    }

    /** {@code MinecraftForgeClient.getRenderType()}: the layer being meshed on this thread, or null (items, entities: every layer). */
    public static net.minecraft.client.renderer.RenderType currentLayer() {
        return LAYER.get();
    }

    /** {@code ForgeHooksClient.setRenderType(layer)}: mods that mesh blocks themselves set it around their calls (null clears it). */
    public static void setLayer(net.minecraft.client.renderer.RenderType layer) {
        if (layer == null) LAYER.remove();
        else LAYER.set(layer);
    }

    /**
     * Forge 40's {@code ModelBlockRenderer.tesselateWithAO(level, model, state, pos, pose, consumer, checkSides, rand, seed, overlay, data)} (a mod
     * drawing a block model itself, smooth lit: FramedBlocks' chest lid, once per render type after {@code ForgeHooksClient.setRenderType}): 1.21.1's,
     * for the current layer. Forge 40 answered whether a quad was drawn; this answers true.
     */
    public static boolean tesselateWithAO(net.minecraft.client.renderer.block.ModelBlockRenderer renderer, net.minecraft.world.level.BlockAndTintGetter level,
            net.minecraft.client.resources.model.BakedModel model, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos,
            com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, boolean checkSides, java.util.Random random,
            long seed, int overlay, net.neoforged.neoforge.client.model.data.ModelData data) {
        renderer.tesselateWithAO(level, model, state, pos, pose, consumer, checkSides, Random1182.source(random), seed, overlay,
                data == null ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY : data, LAYER.get());
        return true;
    }

    /** For a mixin's redirect of the old call in the block renderer: its own call asks for the layer being meshed; {@link #unlayer} follows. */
    public static net.neoforged.neoforge.client.model.data.ModelData layered(net.neoforged.neoforge.client.model.data.ModelData data,
            net.minecraft.client.renderer.RenderType layer) {
        setLayer(layer);
        return data;
    }

    /** After {@link #layered}: the redirect's answer as it is (kept for a chunk builder that asks, {@link HookedQuads1182}), no layer current any more. */
    public static java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> unlayer(
            java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads, net.minecraft.client.resources.model.BakedModel model,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, net.minecraft.util.RandomSource random,
            net.neoforged.neoforge.client.model.data.ModelData data, net.minecraft.client.renderer.RenderType layer) {
        setLayer(null);
        return HookedQuads1182.answered(side, quads);
    }

    /**
     * A call of the old {@code model.getQuads(state, side, rand, data)}: the layer is the current one, as in Forge 40. The game's model of several parts
     * (fences, walls, panes, a mod's ropes) gave all of them then, whatever the layer; 1.21.1's leaves out a part whose own layer is another one, so a
     * mod's block drawn as cutout lost the fence it shows inside. The layer still reaches each part: one a mod made may answer by it.
     */
    public static java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(net.minecraft.client.resources.model.BakedModel model,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, java.util.Random random,
            net.neoforged.neoforge.client.model.data.ModelData data) {
        return nested(model, state, side, Random1182.source(random), data == null ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY : data, LAYER.get());
    }

    private static java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> nested(net.minecraft.client.resources.model.BakedModel model,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, net.minecraft.util.RandomSource random,
            net.neoforged.neoforge.client.model.data.ModelData data, net.minecraft.client.renderer.RenderType layer) {
        // a subclass may answer by itself, and without a layer or a state the game's method leaves nothing out
        if (layer == null || state == null || model == null || model.getClass() != net.minecraft.client.resources.model.MultiPartBakedModel.class)
            return model.getQuads(state, side, random, data, layer);
        var parts = (net.minecraft.client.resources.model.MultiPartBakedModel) model;
        java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads = new java.util.ArrayList<>();
        long seed = random.nextLong();
        for (var part : parts.selectors) {
            if (!part.getLeft().test(state)) continue;
            var own = net.neoforged.neoforge.client.model.data.MultipartModelData.resolve(data, part.getRight());
            quads.addAll(nested(part.getRight(), state, side, net.minecraft.util.RandomSource.create(seed), own, layer));
        }
        return quads;
    }

    /**
     * A write of 1.18.2's {@code BufferUploader} binding caches ({@code lastVertexArrayObject}, {@code lastVertexBufferObject},
     * {@code lastIndexBufferObject}): a mod bound its own objects and tells vanilla to bind again; 1.21.1 keeps one cache, invalidated here.
     */
    public static void forgetBinding(int ignored) {
        com.mojang.blaze3d.vertex.BufferUploader.invalidate();
    }

    /** A write of 1.18.2's {@code BufferUploader.lastFormat}: as {@link #forgetBinding}. */
    public static void forgetFormat(com.mojang.blaze3d.vertex.VertexFormat ignored) {
        com.mojang.blaze3d.vertex.BufferUploader.invalidate();
    }

    /**
     * A write of 1.18.2's {@code VertexBuffer.sequentialIndices} (boolean): a mod that filled the buffer itself (its vertex data, {@code format},
     * {@code mode}, {@code indexCount}) asks for the shared quad index buffer. 1.18.2 bound it at each draw; 1.21.1 keeps the index buffer and the
     * vertex attributes in the buffer's vertex array, set up by its own {@code upload}, and draws with the index type of {@code sequentialIndices}.
     * True sets the vertex array up as that upload does (the format's attributes over the mod's vertex data, the shared index buffer sized for
     * {@code indexCount}); false forgets the shared buffer (the mod's own indices).
     */
    public static void sequentialIndices(com.mojang.blaze3d.vertex.VertexBuffer buffer, boolean sequential) {
        if (!sequential) {
            buffer.sequentialIndices = null;
            return;
        }
        com.mojang.blaze3d.systems.RenderSystem.assertOnRenderThread();
        if (buffer.mode == null) return;
        buffer.bind();
        com.mojang.blaze3d.vertex.VertexFormat format = buffer.getFormat();
        if (format != null) {
            com.mojang.blaze3d.platform.GlStateManager._glBindBuffer(org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER, buffer.vertexBufferId);
            format.setupBufferState();
        }
        com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer indices = com.mojang.blaze3d.systems.RenderSystem.getSequentialBuffer(buffer.mode);
        indices.bind(buffer.indexCount);
        buffer.sequentialIndices = indices;
        com.mojang.blaze3d.vertex.VertexBuffer.unbind();
    }

    /** A read of 1.18.2's {@code VertexBuffer.sequentialIndices}. */
    public static boolean sequentialIndices(com.mojang.blaze3d.vertex.VertexBuffer buffer) {
        return buffer.sequentialIndices != null;
    }

    /**
     * 1.17-1.18 {@code VertexBuffer.drawChunkLayer()}: draws the uploaded buffer with whatever shader the caller applied (the chunk-layer path: the
     * caller sets the shader's uniforms and calls {@code apply()} itself). 1.21.1 splits it into {@code bind()} and {@code draw()}.
     */
    public static void drawChunkLayer(com.mojang.blaze3d.vertex.VertexBuffer buffer) {
        buffer.bind();
        buffer.draw();
    }

    /**
     * 1.17-1.18 {@code BufferUploader._end(buffer, mode, format, vertexCount, indexType, indexCount, sequentialIndex)}: draws the vertices at the
     * buffer's position with the current shader. The vertices are copied into a 1.21.1 mesh; a buffer with its own index list (1.18's sorted
     * translucent quads: the indices follow the vertices in the buffer) gives the mesh a copy of that list, so the faces draw in the caller's order.
     */
    public static void end(java.nio.ByteBuffer buffer, com.mojang.blaze3d.vertex.VertexFormat.Mode mode, com.mojang.blaze3d.vertex.VertexFormat format,
            int vertexCount, com.mojang.blaze3d.vertex.VertexFormat.IndexType indexType, int indexCount, boolean sequentialIndex) {
        Layout l = layout(buffer, mode, format, vertexCount, indexType, indexCount, sequentialIndex);
        if (l == null || com.mojang.blaze3d.systems.RenderSystem.getShader() == null) return; // 1.18 drew nothing without a shader either
        long from = org.lwjgl.system.MemoryUtil.memAddress(buffer);
        try (com.mojang.blaze3d.vertex.ByteBufferBuilder vertices = new com.mojang.blaze3d.vertex.ByteBufferBuilder(l.vertexBytes());
                com.mojang.blaze3d.vertex.ByteBufferBuilder indices = l.indexBytes() > 0 ? new com.mojang.blaze3d.vertex.ByteBufferBuilder(l.indexBytes()) : null) {
            org.lwjgl.system.MemoryUtil.memCopy(from, vertices.reserve(l.vertexBytes()), l.vertexBytes());
            MeshData mesh = new MeshData(vertices.build(), l.state());
            if (indices != null) {
                org.lwjgl.system.MemoryUtil.memCopy(from + l.vertexBytes(), indices.reserve(l.indexBytes()), l.indexBytes());
                ((org.kylebeep.legacyconnector.mixin.MeshDataIndexAccess) (Object) mesh).legacyconnector$setIndexBuffer(indices.build());
                org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.markSortedIndices(l.state());
            }
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
        } finally {
            java.lang.ref.Reference.reachabilityFence(buffer); // only its address was used: a direct buffer nobody else holds stays until it is copied
        }
    }

    /** What {@link #end} copies: the mesh's draw state, the vertex bytes, and the bytes of the caller's own index list after them (0: sequential). */
    public record Layout(MeshData.DrawState state, int vertexBytes, int indexBytes) {}

    /**
     * The layout of a 1.18 {@code _end} buffer, or null when it holds no whole vertex. The caller's index list is used when {@code sequentialIndex} is
     * false and the buffer holds all its vertices and all its indices; otherwise the mesh draws with its mode's sequential indices.
     */
    public static Layout layout(java.nio.ByteBuffer buffer, com.mojang.blaze3d.vertex.VertexFormat.Mode mode, com.mojang.blaze3d.vertex.VertexFormat format,
            int vertexCount, com.mojang.blaze3d.vertex.VertexFormat.IndexType indexType, int indexCount, boolean sequentialIndex) {
        if (vertexCount <= 0 || format == null || mode == null) return null;
        int size = format.getVertexSize();
        int vertices = Math.min(vertexCount, buffer.remaining() / size);
        if (vertices <= 0) return null;
        int vertexBytes = vertices * size;
        if (!sequentialIndex && indexType != null && indexCount > 0 && vertices == vertexCount
                && (long) buffer.remaining() >= vertexBytes + (long) indexCount * indexType.bytes) {
            return new Layout(new MeshData.DrawState(format, vertices, indexCount, mode, indexType), vertexBytes, indexCount * indexType.bytes);
        }
        return new Layout(new MeshData.DrawState(format, vertices, mode.indexCount(vertices), mode,
                com.mojang.blaze3d.vertex.VertexFormat.IndexType.least(vertices)), vertexBytes, 0);
    }
}
