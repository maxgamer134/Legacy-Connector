package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RegionRenderCacheBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormatElement;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodState;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Coremod hook places of Minecraft 1.12.2's chunk renderer (round 8, part B), at the places of 1.21's section renderer that do the same thing:
 * <ul>
 * <li>{@code ChunkRenderContainer.preRenderChunk} (the chunk's translation before one of its layers is drawn): {@code LevelRenderer.renderSectionLayer},
 * where each section's {@code CHUNK_OFFSET} is set. The hooks run inside a legacy render context of their own; what they do to the legacy model-view
 * matrix (1.12 code moved a chunk with {@code GlStateManager.translate}) is applied to the section: a translation joins the chunk offset, anything
 * else is folded into the shader's model-view matrix for that section ({@code view * T(offset) * M * T(-offset)}, the 1.12 order), restored after.</li>
 * <li>{@code RenderChunk.setPosition} (a section placed at a new origin): {@code RenderSection.setOrigin}, which 1.21 calls only when the origin
 * changes (as 1.12's hook, inside its "position changed" branch), once from the constructor.</li>
 * <li>{@code RenderChunk.postRenderBlocks} and {@code ChunkRenderDispatcher.uploadChunk} (a compiled layer, before it is finished and uploaded):
 * {@code SectionCompiler.compile}, the started layers in 1.12's order before their meshes are built. The hooks get a legacy buffer begun as 1.12 began a chunk layer (block
 * format, origin at the section's corner); what they put in it is appended to the section's 1.21 mesh, so geometry a hook adds is drawn with the
 * section (and sorted with it when translucent). They see only what legacy code adds, not the 1.21 blocks' vertices.</li>
 * <li>{@code RenderChunk.rebuildChunk} (a tile entity of the chunk found; all blocks compiled): {@code SectionCompiler.compile}, where it asks for a block's
 * block entity, and between the two places above.</li>
 * <li>{@code RenderChunk.resortTransparency} (a hook that does the translucent resort): the 1.21 resort task, before it sorts. The 1.21 resort still
 * runs: it orders the section's index buffer, which covers every quad, including those hooks appended.</li>
 * </ul>
 * Legacy views ({@link RenderChunk}, {@link CompiledChunk}, {@link ChunkCompileTaskGenerator}) are kept per section, so legacy code that keys data by the
 * RenderChunk sees one object per section. Sodium meshes sections in a task of its own: the places of the compile run there ({@code SodiumMeshingHooks1122Mixin}),
 * with chunks of {@link SectionChunks1122}; the ones of drawing, moving and resorting have no counterpart in it and do not fire. Each place does nothing unless the loader listed a hook for it. Nothing here knows a mod.
 */
public final class CoremodSitesR8B1122 {
    /** Initialises the sites (so the start report sees their keys). */
    public static void touch() {
    }

    private CoremodSitesR8B1122() {}

    private static final String R = "net/minecraft/client/renderer/";
    private static final Class<?> RENDER_CHUNK = RenderChunk.class;
    private static final Class<?> COMPILED = CompiledChunk.class;
    private static final Class<?> GENERATOR = ChunkCompileTaskGenerator.class;
    private static final Class<?> LAYER = BlockRenderLayer.class;
    private static final Class<?> BUFFER = BufferBuilder.class;

    /** ChunkRenderContainer.preRenderChunk, at the end (the chunk's translation is set). Value: the chunk. */
    public static final Site PRE_RENDER = CoremodSites.site("chunk about to be drawn", new Class<?>[] {RENDER_CHUNK},
            R + "ChunkRenderContainer.func_178003_a(Lnet/minecraft/client/renderer/chunk/RenderChunk;)V#tail").returns(void.class);
    /** RenderChunk.setPosition, when the position changes (before it is set). Values: the chunk, the new x, y, z. */
    public static final Site SECTION_MOVED = CoremodSites.site("chunk moved to a new position", new Class<?>[] {RENDER_CHUNK, int.class, int.class, int.class},
            R + "chunk/RenderChunk.func_189562_a(III)V#after:aload 0").returns(void.class);
    /** RenderChunk.postRenderBlocks, first thing. Values: the chunk, the layer, the camera x, y, z, the layer's buffer, the compiled chunk. */
    public static final Site POST_RENDER = CoremodSites.site("chunk layer compiled", new Class<?>[] {RENDER_CHUNK, LAYER, float.class, float.class, float.class, BUFFER, COMPILED},
            R + "chunk/RenderChunk.func_178584_a(Lnet/minecraft/util/BlockRenderLayer;FFFLnet/minecraft/client/renderer/BufferBuilder;Lnet/minecraft/client/renderer/chunk/CompiledChunk;)V#after:aload 1")
            .returns(void.class);
    /** ChunkRenderDispatcher.uploadChunk, first thing. Values: the layer, its buffer, the chunk, the compiled chunk, the squared camera distance. */
    public static final Site UPLOAD = CoremodSites.site("chunk layer uploaded", new Class<?>[] {LAYER, BUFFER, RENDER_CHUNK, COMPILED, double.class},
            R + "chunk/ChunkRenderDispatcher.func_188245_a(Lnet/minecraft/util/BlockRenderLayer;Lnet/minecraft/client/renderer/BufferBuilder;Lnet/minecraft/client/renderer/chunk/RenderChunk;Lnet/minecraft/client/renderer/chunk/CompiledChunk;D)Lcom/google/common/util/concurrent/ListenableFuture;#head")
            .returns(void.class);
    /**
     * RenderChunk.rebuildChunk, for each tile entity of the chunk's blocks, before its renderer is looked up. Values: a list that lives as long as the compile
     * (the transformer made one at the method's start and hands it to {@link #BLOCKS_DONE} as well), the tile entity.
     */
    public static final Site TILE_FOUND = CoremodSites.site("tile entity of a compiled chunk", new Class<?>[] {List.class, TileEntity.class},
            R + "chunk/RenderChunk.func_178581_b(FFFLnet/minecraft/client/renderer/chunk/ChunkCompileTaskGenerator;)V#after:ifnull").returns(void.class);
    /** RenderChunk.rebuildChunk, after its blocks and layers, before the sides are computed. Values: the chunk, the list of {@link #TILE_FOUND}. */
    public static final Site BLOCKS_DONE = CoremodSites.site("blocks of a chunk compiled", new Class<?>[] {RENDER_CHUNK, List.class},
            R + "chunk/RenderChunk.func_178581_b(FFFLnet/minecraft/client/renderer/chunk/ChunkCompileTaskGenerator;)V#after:goto").returns(void.class);
    /** RenderChunk.resortTransparency, where it takes the task's buffers: the hook does the resort. Values: the chunk, the camera x, y, z, the task. */
    public static final Site RESORT = CoremodSites.site("chunk translucency resorted", new Class<?>[] {RENDER_CHUNK, float.class, float.class, float.class, GENERATOR},
            R + "chunk/RenderChunk.func_178570_a(FFFLnet/minecraft/client/renderer/chunk/ChunkCompileTaskGenerator;)V#replace:func_178545_d()Lnet/minecraft/client/renderer/RegionRenderCacheBuilder;")
            .returns(void.class);

    /** Whether a place of the section compile is listed (fixed at start). */
    public static final boolean COMPILE = POST_RENDER.listed() || UPLOAD.listed() || TILE_FOUND.listed() || BLOCKS_DONE.listed();

    /** The camera position of the section renderer (any thread), or null before a level is drawn. */
    public static Vec3 camera() {
        // Sodium sets up the frame itself: the game's dispatcher is told of no camera
        if (SectionChunks1122.serves()) return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Minecraft mc = Minecraft.getInstance();
        var renderer = mc == null ? null : mc.levelRenderer;
        SectionRenderDispatcher dispatcher = renderer == null ? null : renderer.getSectionRenderDispatcher();
        return dispatcher == null ? null : dispatcher.getCameraPosition();
    }

    // ---- drawing (render thread): LevelRenderer.renderSectionLayer

    private static SectionRenderDispatcher.RenderSection drawing;
    private static boolean viewChanged;
    private static final PoseStack POSE = new PoseStack();
    private static final float[] OFFSET = new float[3];
    private static final Matrix4f VIEW = new Matrix4f();
    private static final float EPSILON = 1.0E-6F;

    /** renderSectionLayer reads the origin of the section it is about to draw. */
    public static void drawing(SectionRenderDispatcher.RenderSection section) {
        drawing = section;
    }

    /**
     * The chunk offset of the section about to be drawn (the hooks' translation added), from the offset 1.21 computed ({@code x, y, z}) and the
     * model-view matrix of the pass. The returned array is reused: read it at once.
     */
    public static float[] sectionOffset(float x, float y, float z, Matrix4f modelView) {
        SectionRenderDispatcher.RenderSection section = drawing;
        drawing = null;
        float[] out = OFFSET;
        out[0] = x;
        out[1] = y;
        out[2] = z;
        ShaderInstance shader = RenderSystem.getShader();
        if (section == null || !PRE_RENDER.active()) {
            restoreView(shader, modelView);
            return out;
        }
        Matrix4f moved;
        try {
            moved = preRender(section);
        } catch (RuntimeException e) {
            RenderErrors1122.report("running the chunk pre-render hooks", e);
            moved = null;
        }
        if (shader != null) {
            // a hook may have used GL in between (another program, textures): the section's shader is bound and applied again
            if (RenderSystem.getShader() != shader) RenderSystem.setShader(() -> shader);
            GlStateManager._glUseProgram(shader.getId());
            shader.apply();
        }
        if (moved == null) {
            restoreView(shader, modelView);
        } else if (translationOnly(moved)) {
            restoreView(shader, modelView);
            out[0] += moved.m30();
            out[1] += moved.m31();
            out[2] += moved.m32();
        } else if (shader != null && shader.MODEL_VIEW_MATRIX != null && modelView != null) {
            VIEW.set(modelView).translate(x, y, z).mul(moved).translate(-x, -y, -z);
            shader.MODEL_VIEW_MATRIX.set(VIEW);
            shader.MODEL_VIEW_MATRIX.upload();
            viewChanged = true;
        }
        return out;
    }

    /** renderSectionLayer finished its sections: a model-view matrix changed for one of them is put back. */
    public static void sectionsDrawn(Matrix4f modelView) {
        drawing = null;
        restoreView(RenderSystem.getShader(), modelView);
    }

    private static void restoreView(ShaderInstance shader, Matrix4f modelView) {
        if (!viewChanged) return;
        viewChanged = false;
        if (shader != null && shader.MODEL_VIEW_MATRIX != null && modelView != null) {
            shader.MODEL_VIEW_MATRIX.set(modelView);
            shader.MODEL_VIEW_MATRIX.upload();
        }
    }

    /** Runs the hooks for a section in a legacy render context; the legacy model-view matrix they left, or null when they did not move it. */
    private static Matrix4f preRender(SectionRenderDispatcher.RenderSection section) {
        RenderChunk view = RenderChunk.mcc$view(section);
        while (!POSE.clear()) POSE.popPose();
        POSE.setIdentity();
        RenderContext.beginWorld(POSE, Minecraft.getInstance().renderBuffers().bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        try {
            PRE_RENDER.fire(view);
        } finally {
            RenderContext.end();
        }
        while (!POSE.clear()) POSE.popPose();
        Matrix4f m = POSE.last().pose();
        return identity(m) ? null : m;
    }

    private static boolean near(float value, float expected) {
        return Math.abs(value - expected) < EPSILON;
    }

    private static boolean translationOnly(Matrix4f m) {
        return near(m.m00(), 1) && near(m.m01(), 0) && near(m.m02(), 0) && near(m.m03(), 0)
                && near(m.m10(), 0) && near(m.m11(), 1) && near(m.m12(), 0) && near(m.m13(), 0)
                && near(m.m20(), 0) && near(m.m21(), 0) && near(m.m22(), 1) && near(m.m23(), 0) && near(m.m33(), 1);
    }

    private static boolean identity(Matrix4f m) {
        return translationOnly(m) && near(m.m30(), 0) && near(m.m31(), 0) && near(m.m32(), 0);
    }

    // ---- moving (render thread): RenderSection.setOrigin

    /** A section is placed at a new origin (it still has the old one). */
    public static void sectionMoved(SectionRenderDispatcher.RenderSection section, int x, int y, int z) {
        if (!SECTION_MOVED.active()) return;
        try {
            SECTION_MOVED.fire(RenderChunk.mcc$view(section), x, y, z);
        } catch (RuntimeException e) {
            RenderErrors1122.report("running the chunk position hooks", e);
        }
    }

    // ---- compiling (section compile threads): RebuildTask.doTask -> SectionCompiler.compile

    /** The section a thread compiles, and the legacy compiled chunk its layers fill. */
    static final class Compile {
        final RenderChunk view;
        final net.minecraft.core.BlockPos origin;
        /** What the hooks of {@link #TILE_FOUND} collect for those of {@link #BLOCKS_DONE}: the list a coremod's {@code rebuildChunk} made at its start. */
        final List<Object> found = new ArrayList<>(0);
        /** The layers 1.12 started for the blocks with a tile entity. */
        final Set<BlockRenderLayer> asked = EnumSet.noneOf(BlockRenderLayer.class);
        /** A renderer of its own meshes the section: the layers of the blocks it drew, and the states already looked at. */
        final Set<BlockRenderLayer> drawn = EnumSet.noneOf(BlockRenderLayer.class);
        final Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        CompiledChunk compiled;

        Compile(RenderChunk view, net.minecraft.core.BlockPos origin) {
            this.view = view;
            this.origin = origin;
        }
    }

    private static final ThreadLocal<Compile> COMPILING = new ThreadLocal<>();
    /** A legacy buffer per compile thread and layer, made when first needed (1.12's per-worker region buffers). */
    private static final ThreadLocal<BufferBuilder[]> LAYER_BUFFERS = ThreadLocal.withInitial(() -> new BufferBuilder[BlockRenderLayer.values().length]);

    /** A rebuild task is about to compile this section on this thread. */
    public static void compileStarts(SectionRenderDispatcher.RenderSection section) {
        if (!COMPILE || section == null) return;
        compiling(new Compile(RenderChunk.mcc$view(section), section.getOrigin().immutable()));
    }

    static void compiling(Compile compile) {
        COMPILING.set(compile);
    }

    /** The compile of this thread ended: when it finished, the legacy compiled chunk becomes the view of the section's next compiled state. */
    public static void compileEnds(boolean finished) {
        if (!COMPILE) return;
        Compile c = COMPILING.get();
        if (c == null) return;
        COMPILING.remove();
        if (finished && c.compiled != null) c.view.mcc$compiled(c.compiled);
    }

    /**
     * The compile found a block entity: 1.12's {@code rebuildChunk} asked for the tile entity of each block that has one, whether anything draws it or not.
     * The layers its block is drawn in are started, as 1.12 started them, also when the block's model has nothing to draw there: hooks add to started layers only.
     */
    public static void blockEntity(BlockEntity be) {
        Compile c = COMPILING.get();
        if (c == null || be == null) return;
        try {
            startsLayersOf(c, StatesBridge1122.toLegacy(be.getBlockState()));
            if (!TILE_FOUND.listed() || !TILE_FOUND.active()) return;
            TileEntity tile = be instanceof Legacy1122BlockEntity own ? own.legacy() : TileViews1122.view(WorldBridge1122.wrap(be.getLevel()), be);
            if (tile != null) TILE_FOUND.fire(c.found, tile);
        } catch (RuntimeException e) {
            RenderErrors1122.report("running the chunk's tile entity hooks", e);
        }
    }

    /** The layers of a block 1.12 drew in the chunk (every one it says it renders in, unless it is not drawn at all). */
    static void startsLayersOf(Compile c, IBlockState state) {
        if (state == null || state.getBlock().getDefaultState().getRenderType() == EnumBlockRenderType.INVISIBLE) return;
        for (BlockRenderLayer layer : BlockRenderLayer.values()) if (state.getBlock().canRenderInLayer(state, layer)) c.asked.add(layer);
    }

    /**
     * All blocks of the compile are in their layers, before 1.21 builds the meshes: 1.12's {@code postRenderBlocks} for every started layer, the end of
     * {@code rebuildChunk}, then {@code uploadChunk} for every started layer, each time in the order of 1.12's layers (a hook can ask which layers are still to
     * come). What the hooks put in the legacy buffers is appended to the layers.
     *
     * @param started the layers with their mesh builders
     * @param begin   starts a layer that is not started yet
     */
    public static void layersFilled(Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> started, SectionPos pos,
            Function<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> begin) {
        Compile c = COMPILING.get();
        if (c == null || started == null || pos == null) return;
        for (BlockRenderLayer layer : BlockRenderLayer.values()) if (started.get(CompiledChunk.mcc$type(layer)) != null) c.drawn.add(layer);
        filled(c, pos.minBlockX(), pos.minBlockY(), pos.minBlockZ(), type -> {
            var mesh = started.get(type);
            return mesh != null ? mesh : begin.apply(type);
        });
    }

    // ---- a renderer that meshes sections itself (Sodium's workers): the same steps, the quads go to its vertex sinks

    /** The section this thread meshes, begun by the first thing found in it. */
    private static Compile sinkCompile(int ox, int oy, int oz) {
        Compile c = COMPILING.get();
        if (c != null && c.origin.getX() == ox && c.origin.getY() == oy && c.origin.getZ() == oz) return c;
        RenderChunk chunk = SectionChunks1122.at(ox, oy, oz);
        if (chunk == null) return null;
        chunk.clearNeedsUpdate(); // from here on a change needs another compile
        compiling(c = new Compile(chunk, new net.minecraft.core.BlockPos(ox, oy, oz)));
        return c;
    }

    /** A block with a model is meshed: its layers are started and used. */
    public static void sinkBlock(int ox, int oy, int oz, net.minecraft.world.level.block.state.BlockState state, net.minecraft.client.resources.model.BakedModel model) {
        try {
            Compile c = sinkCompile(ox, oy, oz);
            if (c == null || c.drawn.size() == BlockRenderLayer.values().length || !c.seen.add(state)) return;
            draws(c, model.getRenderTypes(state, net.minecraft.util.RandomSource.create(42L), net.neoforged.neoforge.client.model.data.ModelData.EMPTY));
        } catch (RuntimeException e) {
            RenderErrors1122.report("reading the layers of a meshed block", e);
        }
    }

    static void draws(Compile c, Iterable<RenderType> types) {
        for (RenderType type : types) for (BlockRenderLayer layer : BlockRenderLayer.values()) if (CompiledChunk.mcc$type(layer) == type) c.drawn.add(layer);
    }

    /** The task read a block's fluid, which it meshes unless it is empty. */
    public static void sinkFluid(int ox, int oy, int oz, net.minecraft.world.level.material.FluidState fluid) {
        if (fluid == null || fluid.isEmpty()) return;
        try {
            Compile c = sinkCompile(ox, oy, oz);
            if (c != null && c.seen.add(fluid)) draws(c, List.of(net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderLayer(fluid)));
        } catch (RuntimeException e) {
            RenderErrors1122.report("reading the layer of a meshed fluid", e);
        }
    }

    /** {@link #blockEntity} in a section of that corner. */
    public static void sinkBlockEntity(int ox, int oy, int oz, BlockEntity be) {
        if (be != null && sinkCompile(ox, oy, oz) != null) blockEntity(be);
    }

    /**
     * {@link #layersFilled} for a renderer with a vertex sink per layer, and the end of the compile. Sinks may share their state between layers, so each is
     * asked for right before its quads.
     */
    public static void sinksFilled(int ox, int oy, int oz, Function<RenderType, ? extends VertexConsumer> sinks) {
        boolean finished = false;
        try {
            Compile c = sinkCompile(ox, oy, oz);
            if (c != null) filled(c, ox, oy, oz, sinks);
            finished = c != null;
        } catch (RuntimeException e) {
            RenderErrors1122.report("running the chunk compile hooks", e);
        } finally {
            compileEnds(finished);
        }
    }

    /** @param sinks where a layer's quads go; asked only for a layer that gets some, right before them */
    static void filled(Compile c, int ox, int oy, int oz, Function<RenderType, ? extends VertexConsumer> sinks) {
        if (c.origin.getX() != ox || c.origin.getY() != oy || c.origin.getZ() != oz) return; // not the section this thread was told about
        boolean post = POST_RENDER.listed() && POST_RENDER.active(), done = BLOCKS_DONE.listed() && BLOCKS_DONE.active(), upload = UPLOAD.listed() && UPLOAD.active();
        if (!post && !done && !upload) return;
        CompiledChunk compiled = c.compiled = new CompiledChunk();
        BlockRenderLayer[] layers = BlockRenderLayer.values();
        for (BlockRenderLayer layer : layers) {
            if (c.drawn.contains(layer)) compiled.mcc$setLayerUsed(layer);
            if (c.drawn.contains(layer) || c.asked.contains(layer)) compiled.setLayerStarted(layer);
        }
        Vec3 camera = camera();
        double cx = camera == null ? ox + 8.0D : camera.x, cy = camera == null ? oy + 8.0D : camera.y, cz = camera == null ? oz + 8.0D : camera.z;
        BufferBuilder[] buffers = LAYER_BUFFERS.get();
        try {
            if (post || upload) {
                for (BlockRenderLayer layer : layers) {
                    if (!compiled.isLayerStarted(layer)) continue;
                    BufferBuilder buffer = fresh(buffers, layer);
                    c.view.preRenderBlocks(buffer, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(ox, oy, oz));
                    // 1.12's postRenderBlocks, with its hook place: sorts a translucent layer and finishes the buffer
                    c.view.postRenderBlocks(layer, (float) cx, (float) cy, (float) cz, buffer, compiled);
                }
            }
            if (done) BLOCKS_DONE.fire(c.view, c.found);
            double dx = ox + 8.0D - cx, dy = oy + 8.0D - cy, dz = oz + 8.0D - cz;
            for (BlockRenderLayer layer : layers) {
                if (!post && !upload || !compiled.isLayerStarted(layer)) continue;
                BufferBuilder buffer = buffers[layer.ordinal()];
                if (upload) UPLOAD.fire(layer, buffer, c.view, compiled, dx * dx + dy * dy + dz * dz);
                append(buffer, sinks, CompiledChunk.mcc$type(layer));
            }
        } catch (RuntimeException e) {
            RenderErrors1122.report("running the chunk compile hooks", e);
        } finally {
            for (BufferBuilder buffer : buffers) if (buffer != null) buffer.mcc$abort();
        }
    }

    /** The thread's buffer of a layer, empty and without what hooks kept in fields they added to it (1.12's {@code begin} reset it, and hooks do so there). */
    private static BufferBuilder fresh(BufferBuilder[] buffers, BlockRenderLayer layer) {
        BufferBuilder buffer = buffers[layer.ordinal()];
        if (buffer == null) return buffers[layer.ordinal()] = new BufferBuilder(2048);
        buffer.mcc$abort();
        CoremodState.forget(buffer);
        return buffer;
    }

    /** Appends the quads of a legacy chunk buffer (positions relative to the section's corner) to the layer of a 1.21 section. */
    private static void append(BufferBuilder legacy, Function<RenderType, ? extends VertexConsumer> sinks, RenderType type) {
        VertexFormat format = legacy.getVertexFormat();
        int n = legacy.getVertexCount();
        if (format == null || n < 4 || legacy.getDrawMode() != 7) return;
        int stride = format.getSize();
        if (stride <= 0) return;
        // finishDrawing set the limit to the quads it had; what a hook added at the upload lies behind it, and the vertex count says how much there is
        ByteBuffer bytes = legacy.getByteBuffer().duplicate().order(java.nio.ByteOrder.nativeOrder()).clear();
        n = Math.min(n, bytes.capacity() / stride);
        n -= n % 4;
        int pos = format.mcc$offsetOf(VertexFormatElement.EnumUsage.POSITION, 0);
        if (pos < 0) return;
        VertexFormatElement posE = format.mcc$elementOf(VertexFormatElement.EnumUsage.POSITION, 0);
        int uv = format.mcc$offsetOf(VertexFormatElement.EnumUsage.UV, 0);
        VertexFormatElement uvE = format.mcc$elementOf(VertexFormatElement.EnumUsage.UV, 0);
        int lm = format.mcc$offsetOf(VertexFormatElement.EnumUsage.UV, 1);
        VertexFormatElement lmE = format.mcc$elementOf(VertexFormatElement.EnumUsage.UV, 1);
        int color = format.mcc$offsetOf(VertexFormatElement.EnumUsage.COLOR, 0);
        VertexFormatElement colorE = format.mcc$elementOf(VertexFormatElement.EnumUsage.COLOR, 0);
        int normal = format.mcc$offsetOf(VertexFormatElement.EnumUsage.NORMAL, 0);
        VertexFormatElement normalE = format.mcc$elementOf(VertexFormatElement.EnumUsage.NORMAL, 0);
        boolean noColor = legacy.isColorDisabled();
        if (n < 4) return;
        VertexConsumer builder = sinks.apply(type);
        float[] p = new float[12];
        for (int q = 0; q < n; q += 4) {
            for (int v = 0; v < 4; v++) {
                int base = (q + v) * stride + pos;
                p[v * 3] = (float) read(bytes, base, posE, 0);
                p[v * 3 + 1] = (float) read(bytes, base, posE, 1);
                p[v * 3 + 2] = (float) read(bytes, base, posE, 2);
            }
            // the face normal of the quad (its diagonals), for a format without normals
            float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2];
            float bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
            float fx = ay * bz - az * by, fy = az * bx - ax * bz, fz = ax * by - ay * bx;
            float len = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
            if (len > 1.0E-8F) {
                fx /= len;
                fy /= len;
                fz /= len;
            } else {
                fx = 0;
                fy = 1;
                fz = 0;
            }
            for (int v = 0; v < 4; v++) {
                int base = (q + v) * stride;
                int argb = 0xFFFFFFFF;
                if (color >= 0 && !noColor) argb = color(bytes, base + color, colorE);
                float u = 0, w = 0;
                if (uv >= 0) {
                    u = (float) read(bytes, base + uv, uvE, 0);
                    w = (float) read(bytes, base + uv, uvE, 1);
                }
                int light = LightTexture.FULL_BRIGHT;
                if (lm >= 0) light = light(bytes, base + lm, lmE);
                float nx = fx, ny = fy, nz = fz;
                if (normal >= 0) {
                    float scale = switch (normalE.getType()) {
                        case BYTE, UBYTE -> 1.0F / 127.0F;
                        case SHORT, USHORT -> 1.0F / 32767.0F;
                        default -> 1.0F;
                    };
                    nx = (float) read(bytes, base + normal, normalE, 0) * scale;
                    ny = (float) read(bytes, base + normal, normalE, 1) * scale;
                    nz = (float) read(bytes, base + normal, normalE, 2) * scale;
                }
                builder.addVertex(p[v * 3], p[v * 3 + 1], p[v * 3 + 2], argb, u, w, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
            }
        }
    }

    private static int color(ByteBuffer b, int at, VertexFormatElement e) {
        int r, g, bl, a;
        if (e.getType() == VertexFormatElement.EnumType.UBYTE || e.getType() == VertexFormatElement.EnumType.BYTE) {
            // 1.12 wrote r, g, b, a in memory order on a little-endian machine (reversed on a big-endian one)
            int b0 = b.get(at) & 255, b1 = b.get(at + 1) & 255, b2 = b.get(at + 2) & 255, b3 = e.getElementCount() > 3 ? b.get(at + 3) & 255 : 255;
            boolean little = java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN;
            r = little ? b0 : b3;
            g = little ? b1 : b2;
            bl = little ? b2 : b1;
            a = little ? b3 : b0;
        } else if (e.getType() == VertexFormatElement.EnumType.FLOAT) {
            r = clamp((float) read(b, at, e, 0));
            g = clamp((float) read(b, at, e, 1));
            bl = clamp((float) read(b, at, e, 2));
            a = e.getElementCount() > 3 ? clamp((float) read(b, at, e, 3)) : 255;
        } else {
            r = (int) read(b, at, e, 0) & 255;
            g = (int) read(b, at, e, 1) & 255;
            bl = (int) read(b, at, e, 2) & 255;
            a = e.getElementCount() > 3 ? (int) read(b, at, e, 3) & 255 : 255;
        }
        return a << 24 | r << 16 | g << 8 | bl;
    }

    private static int clamp(float value) {
        return Math.max(0, Math.min(255, (int) (value * 255.0F)));
    }

    /** The packed light (block | sky << 16) of a legacy lightmap element (1.12 wrote block light first). */
    private static int light(ByteBuffer b, int at, VertexFormatElement e) {
        int block, sky;
        if (e.getType() == VertexFormatElement.EnumType.SHORT || e.getType() == VertexFormatElement.EnumType.USHORT) {
            block = b.getShort(at) & 0xFFFF;
            sky = b.getShort(at + 2) & 0xFFFF;
        } else if (e.getType() == VertexFormatElement.EnumType.BYTE || e.getType() == VertexFormatElement.EnumType.UBYTE) {
            block = b.get(at) & 0xFF;
            sky = b.get(at + 1) & 0xFF;
        } else {
            sky = (int) read(b, at, e, 0);
            block = (int) read(b, at, e, 1);
        }
        return block & 0xFFFF | (sky & 0xFFFF) << 16;
    }

    private static double read(ByteBuffer b, int at, VertexFormatElement e, int component) {
        if (component >= e.getElementCount()) return 0;
        int i = at + component * e.getType().getSize();
        if (i < 0 || i + e.getType().getSize() > b.capacity()) return 0;
        return switch (e.getType()) {
            case FLOAT -> b.getFloat(i);
            case UBYTE -> b.get(i) & 255;
            case BYTE -> b.get(i);
            case USHORT -> b.getShort(i) & 0xFFFF;
            case SHORT -> b.getShort(i);
            case UINT -> b.getInt(i) & 0xFFFFFFFFL;
            case INT -> b.getInt(i);
        };
    }

    // ---- resorting (section compile threads): ResortTransparencyTask.doTask

    private static final ThreadLocal<RegionRenderCacheBuilder> RESORT_BUFFERS = ThreadLocal.withInitial(RegionRenderCacheBuilder::mcc$small);

    /** The 1.21 resort task of a section is about to sort its translucent layer (it has translucent geometry and a sort state). */
    public static void resorted(SectionRenderDispatcher.RenderSection section) {
        if (section == null || !RESORT.active()) return;
        RegionRenderCacheBuilder buffers = RESORT_BUFFERS.get();
        BufferBuilder translucent = buffers.getWorldRendererByLayer(BlockRenderLayer.TRANSLUCENT);
        try {
            RenderChunk view = RenderChunk.mcc$view(section);
            Vec3 camera = camera();
            net.minecraft.core.BlockPos origin = section.getOrigin();
            double cx = camera == null ? origin.getX() + 8.0D : camera.x, cy = camera == null ? origin.getY() + 8.0D : camera.y,
                    cz = camera == null ? origin.getZ() + 8.0D : camera.z;
            double dx = origin.getX() + 8.0D - cx, dy = origin.getY() + 8.0D - cy, dz = origin.getZ() + 8.0D - cz;
            ChunkCompileTaskGenerator task = new ChunkCompileTaskGenerator(view, ChunkCompileTaskGenerator.Type.RESORT_TRANSPARENCY, dx * dx + dy * dy + dz * dz);
            task.setCompiledChunk(view.getCompiledChunk());
            task.setRegionRenderCacheBuilder(buffers);
            task.setStatus(ChunkCompileTaskGenerator.Status.COMPILING);
            if (translucent.isDrawing) translucent.mcc$abort();
            RESORT.fire(view, (float) cx, (float) cy, (float) cz, task);
        } catch (RuntimeException e) {
            RenderErrors1122.report("running the chunk resort hooks", e);
        } finally {
            if (translucent.isDrawing) translucent.mcc$abort();
        }
    }
}
