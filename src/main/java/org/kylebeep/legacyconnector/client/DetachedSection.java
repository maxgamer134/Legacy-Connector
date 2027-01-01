package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * A 16x16x16 section of the client level that a mod keeps outside the game's section grid: a legacy render chunk the mod created itself
 * for a view of its own (SecurityCraft's camera feeds look at terrain the player's view does not hold). The game's renderer never compiles
 * or draws it, so it has its own vertex buffers, compiled from the client level with the game's section compiler when the mod marks it
 * dirty, and is drawn in a second view ({@link SecondWorldView#renderWorld}) the way the game draws its sections. A section inside the
 * game's grid is never one of these: the game's own compiled section serves it.
 *
 * <p>Render thread only. A section whose owner (the legacy chunk) is gone is freed at the next compile pass ({@link #compileDirty}).
 */
public final class DetachedSection {
    /** How long one second-view frame may spend compiling (1.12 compiled within the frame's remaining time). At least one is compiled. */
    private static final long COMPILE_BUDGET_NANOS = 2_000_000L;
    private static final List<DetachedSection> LIVE = new ArrayList<>();
    private static SectionBufferBuilderPack pack;
    private static SectionCompiler compiler;
    private static boolean failureLogged;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(DetachedSection::levelLeft);
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level.isClientSide()) levelLeft();
        });
    }

    private final WeakReference<Object> owner;
    private final Map<RenderType, VertexBuffer> buffers = new Reference2ObjectArrayMap<>();
    private List<BlockEntity> blockEntities = List.of();
    private int x, y, z;
    private boolean dirty = true;
    /** What the last compile found (layers, which faces see each other), or null before the first one. */
    private net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection compiled;
    private boolean released;

    private DetachedSection(Object owner, int x, int y, int z) {
        this.owner = new WeakReference<>(owner);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** A section at the block origin {@code (x, y, z)} kept for {@code owner} (freed once the owner is gone). Render thread. */
    public static DetachedSection create(Object owner, int x, int y, int z) {
        RenderSystem.assertOnRenderThread();
        DetachedSection s = new DetachedSection(owner, x, y, z);
        LIVE.add(s);
        return s;
    }

    /** Moves the section; it compiles again at its new place. */
    public void moveTo(int x, int y, int z) {
        if (x == this.x && y == this.y && z == this.z) return;
        this.x = x;
        this.y = y;
        this.z = z;
        dirty = true;
        compiled = null;
    }

    public void markDirty() {
        dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    /** The last compile's result, or null while the section has none at its place. */
    public net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection compiled() {
        return compiled;
    }

    /** A compile's result as the game describes its own sections. */
    static final class Compiled extends net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection {
        private final net.minecraft.client.renderer.chunk.VisibilitySet faces;

        Compiled(java.util.Collection<RenderType> layers, net.minecraft.client.renderer.chunk.VisibilitySet faces) {
            hasBlocks.addAll(layers);
            this.faces = faces;
        }

        @Override
        public boolean facesCanSeeEachother(net.minecraft.core.Direction a, net.minecraft.core.Direction b) {
            return faces.visibilityBetween(a, b);
        }
    }

    public BlockPos origin() {
        return new BlockPos(x, y, z);
    }

    /** Sodium has the section at this place and draws it in every view. */
    boolean drawnBySodium() {
        return org.kylebeep.legacyconnector.compat.SodiumSecondView.holds(x, y, z);
    }

    /** Frees the vertex buffers; the section compiles again when it is used. */
    public void releaseBuffers() {
        RenderSystem.assertOnRenderThread();
        empty();
    }

    /** The player leaves the level: what was compiled from it goes. A section a mod still keeps compiles again when it is used. */
    private static void levelLeft() {
        for (DetachedSection s : LIVE) s.empty();
    }

    private void empty() {
        for (VertexBuffer b : buffers.values()) b.close();
        buffers.clear();
        blockEntities = List.of();
        dirty = true;
        compiled = null;
    }

    /** Frees the section for good. */
    public void release() {
        releaseBuffers();
        released = true;
        LIVE.remove(this);
    }

    /**
     * Compiles the dirty ones of {@code sections}, nearest to {@code camera} first, within this frame's compile budget (at least one),
     * and frees the sections whose owners are gone.
     */
    public static void compileDirty(List<DetachedSection> sections, Vec3 camera) {
        RenderSystem.assertOnRenderThread();
        sweep();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || sections.isEmpty()) return;
        List<DetachedSection> dirty = new ArrayList<>();
        for (DetachedSection s : sections) if (s.dirty && !s.released) dirty.add(s);
        if (dirty.isEmpty()) return;
        dirty.sort(Comparator.comparingDouble(s -> s.distanceSq(camera)));
        long end = System.nanoTime() + COMPILE_BUDGET_NANOS;
        for (int i = 0; i < dirty.size(); i++) {
            if (i > 0 && System.nanoTime() > end) break;
            dirty.get(i).compile(level, camera);
        }
    }

    private double distanceSq(Vec3 c) {
        double dx = x + 8 - c.x, dy = y + 8 - c.y, dz = z + 8 - c.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private void compile(ClientLevel level, Vec3 camera) {
        dirty = false;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (compiler == null) compiler = new SectionCompiler(mc.getBlockRenderer(), mc.getBlockEntityRenderDispatcher());
            if (pack == null) pack = new SectionBufferBuilderPack();
            SectionPos pos = SectionPos.of(new BlockPos(x, y, z));
            var region = new RenderRegionCache().createRegion(level, pos, false);
            VertexSorting sorting = VertexSorting.byDistance((float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
            SectionCompiler.Results results = compiler.compile(pos, region, sorting, pack);
            try {
                for (var it = buffers.entrySet().iterator(); it.hasNext(); ) {
                    var e = it.next();
                    if (!results.renderedLayers.containsKey(e.getKey())) {
                        e.getValue().close();
                        it.remove();
                    }
                }
                for (Map.Entry<RenderType, MeshData> e : results.renderedLayers.entrySet()) {
                    VertexBuffer buffer = buffers.computeIfAbsent(e.getKey(), t -> new VertexBuffer(VertexBuffer.Usage.STATIC));
                    buffer.bind();
                    buffer.upload(e.getValue()); // closes the mesh
                }
                compiled = new Compiled(results.renderedLayers.keySet(), results.visibilitySet);
                results.renderedLayers.clear();
                VertexBuffer.unbind();
                List<BlockEntity> bes = new ArrayList<>(results.blockEntities);
                bes.addAll(results.globalBlockEntities);
                blockEntities = bes;
            } finally {
                results.release();
                pack.clearAll();
            }
        } catch (RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A mod's own render chunk could not be compiled", e);
            }
        }
    }

    private static void sweep() {
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            DetachedSection s = LIVE.get(i);
            if (s.owner.get() == null) {
                for (VertexBuffer b : s.buffers.values()) b.close();
                s.buffers.clear();
                s.released = true;
                LIVE.remove(i);
            }
        }
        if (LIVE.isEmpty() && pack != null) {
            pack.close();
            pack = null;
        }
    }

    private AABB box() {
        return new AABB(x, y, z, x + 16, y + 16, z + 16);
    }

    /** Draws {@code type} of the sections in {@code frustum} (translucent from far to near), as the game draws its own sections. */
    static void drawLayer(List<DetachedSection> sections, RenderType type, Vec3 camera, Frustum frustum, Matrix4f modelView, Matrix4f projection) {
        List<DetachedSection> drawn = new ArrayList<>();
        for (DetachedSection s : sections) if (!s.released && s.buffers.containsKey(type) && frustum.isVisible(s.box())) drawn.add(s);
        if (drawn.isEmpty()) return;
        drawn.sort(Comparator.comparingDouble(s -> s.distanceSq(camera)));
        if (type == RenderType.translucent()) java.util.Collections.reverse(drawn);
        type.setupRenderState();
        ShaderInstance shader = RenderSystem.getShader();
        if (shader != null) {
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
            shader.apply();
            var offset = shader.CHUNK_OFFSET;
            for (DetachedSection s : drawn) {
                if (offset != null) {
                    offset.set((float) (s.x - camera.x), (float) (s.y - camera.y), (float) (s.z - camera.z));
                    offset.upload();
                }
                VertexBuffer buffer = s.buffers.get(type);
                buffer.bind();
                buffer.draw();
            }
            if (offset != null) offset.set(0.0F, 0.0F, 0.0F);
            shader.clear();
            VertexBuffer.unbind();
        }
        type.clearRenderState();
    }

    /** Draws the block entities of the sections in {@code frustum} with the game's block entity renderers. */
    static void drawBlockEntities(List<DetachedSection> sections, Vec3 camera, Frustum frustum, Matrix4f modelView, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        var dispatcher = mc.getBlockEntityRenderDispatcher();
        var buffers = mc.renderBuffers().bufferSource();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.mul(modelView);
        RenderSystem.applyModelViewMatrix();
        try {
            PoseStack pose = new PoseStack();
            for (DetachedSection s : sections) {
                if (s.released || s.blockEntities.isEmpty() || !frustum.isVisible(s.box())) continue;
                for (BlockEntity be : s.blockEntities) {
                    if (be.isRemoved() || !net.neoforged.neoforge.client.ClientHooks.isBlockEntityRendererVisible(dispatcher, be, frustum)) continue;
                    BlockPos p = be.getBlockPos();
                    pose.pushPose();
                    pose.translate(p.getX() - camera.x, p.getY() - camera.y, p.getZ() - camera.z);
                    dispatcher.render(be, partialTick, pose, buffers);
                    pose.popPose();
                }
            }
            buffers.endBatch();
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
