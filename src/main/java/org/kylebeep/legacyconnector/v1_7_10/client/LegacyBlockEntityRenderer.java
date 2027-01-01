package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.client.LatePasses;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.slf4j.LoggerFactory;

/**
 * Runs the legacy TileEntitySpecialRenderer bound to a legacy tile entity. Legacy TESRs receive camera-relative
 * coordinates and translate by them themselves; the pose is pre-translated by the inverse so the final placement
 * equals the modern block position while distance checks inside the legacy code still see real distances.
 */
public class LegacyBlockEntityRenderer implements BlockEntityRenderer<LegacyBlockEntity> {
    /** Consecutive failures per renderer class: a renderer that keeps failing is disabled, an occasional one is not. */
    private static final java.util.Map<Class<?>, Integer> FAILURES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAX_FAILURES = 20;
    /** All failures per renderer class, only for logging: a renderer that fails for some blocks and works for others must not log every frame. */
    private static final java.util.Map<Class<?>, Integer> TOTAL = new java.util.concurrent.ConcurrentHashMap<>();
    /** A block entity whose render just failed is skipped for a few seconds (it would fail again every frame). */
    private static final java.util.Map<net.minecraft.world.level.block.entity.BlockEntity, Long> RETRY_AT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final long RETRY_NANOS = 5_000_000_000L;
    /** Farther than this from the camera a block entity cannot be rendered where it is stored (render distance is at most 32 chunks). */
    private static final double FAR = 4096;

    @Override
    public void render(LegacyBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        renderTile(be, be.legacy(), partialTick, pose, buffers, light, overlay);
    }

    /** Draws legacy tile entity {@code te} hosted by {@code be} (a hosted tile entity, or a mod's own moving-piston tile entity) with its renderer. */
    public static void renderTile(net.minecraft.world.level.block.entity.BlockEntity be, TileEntity te, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        if (te == null) return;
        TileEntityRendererDispatcher dispatcher = TileEntityRendererDispatcher.instance;
        TileEntitySpecialRenderer renderer = dispatcher.getSpecialRenderer(te);
        if (renderer == null || FAILURES.getOrDefault(renderer.getClass(), 0) >= MAX_FAILURES) return;
        Long retryAt = RETRY_AT.get(be);
        if (retryAt != null) {
            if (System.nanoTime() - retryAt < 0) return;
            RETRY_AT.remove(be);
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 origin = RenderEvents1710.legacyOrigin(partialTick); // in third person not the camera
        dispatcher.mcc$setCamera(origin.x, origin.y, origin.z);
        if (be.getLevel() != null && te.worldObj == null) te.worldObj = World.mcc$wrap(be.getLevel());
        // a new world (joined, changed dimension): the renderers hear of it as in 1.7.10, where they make their block renderer for it
        if (be.getLevel() != null && (dispatcher.worldObj == null || dispatcher.worldObj.mcc$level() != be.getLevel())) {
            dispatcher.func_147543_a(World.mcc$wrap(be.getLevel()));
        }
        refreshEnvironment(dispatcher, Minecraft.getInstance(), partialTick);
        double x = be.getBlockPos().getX() - origin.x, y = be.getBlockPos().getY() - origin.y, z = be.getBlockPos().getZ() - origin.z;
        if (Math.abs(x) > FAR || Math.abs(y) > FAR || Math.abs(z) > FAR || org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(be.getLevel())) {
            // The block is not where the camera sees it: a moving Create contraption (contraption-local position in its render world)
            // or a Sable/Create Aeronautics sub-level (stored in plot chunks ~20 million blocks out, drawn through the ship's pose).
            // The pose already places the block; its translation is the block's offset from the camera, which the legacy renderer
            // gets instead (the -x/+x round trip in float would be off by blocks at plot coordinates, and distances would be absurd).
            var m = pose.last().pose();
            x = m.m30() + cam.x - origin.x;
            y = m.m31() + cam.y - origin.y;
            z = m.m32() + cam.z - origin.z;
        }
        RenderContext.beginWorld(pose, buffers, light, overlay);
        RenderContext.startCulled();
        boolean pushed = false, later = false;
        double[] shift = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$shift();
        try {
            pose.pushPose();
            pushed = true;
            pose.translate(-x, -y, -z);
            later = renderPasses(te, renderer, x, y, z, partialTick, LatePasses.defers(buffers));
            if (FAILURES.containsKey(renderer.getClass())) FAILURES.remove(renderer.getClass());
        } catch (RuntimeException | LinkageError e) {
            legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$takeBack(shift);
            int n = FAILURES.merge(renderer.getClass(), 1, Integer::sum);
            RETRY_AT.put(be, System.nanoTime() + RETRY_NANOS);
            int total = TOTAL.merge(renderer.getClass(), 1, Integer::sum);
            boolean power = total == 1 || total == 10 || total == 100 || total == 1000 || total == 10000 || total == 100000;
            if (power || n == MAX_FAILURES) {
                LoggerFactory.getLogger("LegacyConnector/Render").error("Legacy renderer {} failed ({} times so far{}){}", renderer.getClass().getName(), total,
                        total > 1 ? ", later failures are not logged" : "", n >= MAX_FAILURES ? "; it keeps failing and is disabled" : "", total == 1 ? e : null);
            }
        } finally {
            // the end of the frame only pops what legacy code pushed through GL11: this push is ours (left in place, every legacy tile
            // entity of the frame leaked a matrix and the frame crashed with "Pose stack not empty")
            RenderContext.end();
            if (pushed && !pose.clear()) pose.popPose();
        }
        if (later) LatePasses.add(be, pose, (p, b) -> renderTile(be, te, partialTick, p, b, light, overlay));
    }

    /**
     * 1.7.10 drew the tile entities twice a frame: RenderGlobal.renderEntities ran in pass 0 (opaque) and again in pass 1
     * (translucent), each time for the tile entities whose {@code shouldRenderInPass(pass)} is true, with
     * {@code MinecraftForgeClient.getRenderPass()} answering that pass. Renderers draw different things per pass: ChromatiCraft's
     * crystal pylon draws its crystal and halo only in pass 1 (its energy beams in pass 0), so with a single call answering pass 0
     * a placed pylon was invisible.
     */
    private static boolean renderPasses(TileEntity te, TileEntitySpecialRenderer renderer, double x, double y, double z, float partialTick, boolean defer) {
        int previous = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$get$renderPass();
        // 1.7.10 renderers often read the raw blockType / blockMetadata fields (not the getters): the fields are filled lazily by the
        // getters, so fill them first (a toy block's renderer cast blockType and dereferenced null)
        te.getBlockType();
        te.getBlockMetadata();
        try {
            // renderers that draw a whole block with the world renderer's RenderBlocks (RenderGlobal.renderBlocksRg) read the world through it
            var global = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().renderGlobal;
            if (global != null && global.renderBlocksRg != null) global.renderBlocksRg.blockAccess = te.getWorldObj();
        } catch (RuntimeException | LinkageError ignored) {
            // the renderer then draws against whatever the block renderer has
        }
        // A renderer that is also the block handler of its block (MalisisRenderer: one object for the world block, the tile entity and the item) is
        // called by chunk meshing threads (IsbrhBlockModel.capture) while it draws here: its fields (the shape, the vertex lists, the Tessellator it kept)
        // are shared, so two threads drew into each other (an IndexOutOfBounds in the Tessellator, a door drawn at a quarter of its size). Same
        // lock order as the capture: capture lock first, then the renderer's monitor. The capture lock is taken for every tile renderer, as for items:
        // renderers keep the Tessellator they read at construction (the render thread's) and the capture draws into it from a mesh thread.
        boolean shared = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$isBlockHandler(renderer);
        boolean heldLock = RenderContext.holdItemLock(); // every tile renderer: a mod's renderers keep the one Tessellator (and the capture's thread-bound ones are not theirs)
        try {
            if (shared) {
                synchronized (renderer) {
                    return renderPassesLocked(te, renderer, x, y, z, partialTick, defer);
                }
            } else {
                return renderPassesLocked(te, renderer, x, y, z, partialTick, defer);
            }
        } finally {
            RenderContext.releaseItemLock(heldLock);
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(previous);
        }
    }

    /** True when pass 1 is wanted and was left for {@link LatePasses}. */
    private static boolean renderPassesLocked(TileEntity te, TileEntitySpecialRenderer renderer, double x, double y, double z, float partialTick, boolean defer) {
        boolean later = false;
        {
            for (int pass = 0; pass < 2; pass++) {
                if (LatePasses.running() && pass == 0 || !te.shouldRenderInPass(pass)) continue;
                if (pass == 1 && defer) {
                    later = true;
                    continue;
                }
                legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(pass);
                RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F); // renderTileEntity reset the colour for every pass
                if (LatePasses.running()) LatePasses.state(LatePasses.fastGraphics());
                // a coremod hook may stand in for this call (TileEntityRendererDispatcher.renderTileEntityAt's renderer call)
                if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender.TILE_RENDER.listed()
                        || !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender.legacyTile(renderer, te, x, y, z, partialTick)) {
                    boolean audit = org.kylebeep.legacyconnector.core.degraded.RenderAudit.sampling(renderer.getClass());
                    long quads0 = audit ? RenderContext.quadCount() : 0, draws0 = audit ? RenderContext.drawCount() : 0;
                    renderer.renderTileEntityAt(te, x, y, z, partialTick);
                    if (audit) org.kylebeep.legacyconnector.core.degraded.RenderAudit.sampled("tile entity", renderer.getClass(), RenderContext.quadCount() - quads0, RenderContext.drawCount() - draws0, RenderContext.texture());
                }
            }
        }
        return later;
    }

    /**
     * The start of a frame: the world and viewer of the dispatcher, as 1.7.10 cached them every frame. An item drawn with a tile entity's renderer
     * before any legacy tile entity was in view found no world there.
     */
    static void startFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var dispatcher = TileEntityRendererDispatcher.instance;
        if (dispatcher.worldObj == null || dispatcher.worldObj.mcc$level() != mc.level) dispatcher.func_147543_a(World.mcc$wrap(mc.level));
        if (mc.getCameraEntity() instanceof net.minecraft.world.entity.LivingEntity living) {
            dispatcher.field_147551_g = (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(living);
        }
    }

    /** The viewer and settings legacy renderers read from the dispatchers (rotationYaw of the camera entity, fancyGraphics). */
    private static void refreshEnvironment(TileEntityRendererDispatcher dispatcher, Minecraft mc, float partialTick) {
        var camera = mc.getCameraEntity();
        if (camera instanceof net.minecraft.world.entity.LivingEntity living) {
            var view = (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(living);
            dispatcher.field_147551_g = view;
            var manager = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance;
            manager.livingPlayer = view;
            view(dispatcher, manager, camera, partialTick, mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            manager.viewerPosX = dispatcher.field_147560_j;
            manager.viewerPosY = dispatcher.field_147561_k;
            manager.viewerPosZ = dispatcher.field_147558_l;
        }
        var manager = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance;
        if (manager.options == null) manager.options = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    /**
     * Where the viewer looks, as both dispatchers' {@code cacheActiveRenderInfo} worked it out: between the ticks, and in the front view turned around for
     * the entities' dispatcher only. Tile entity renderers turn labels and flat pictures to the camera by that one.
     */
    static void view(TileEntityRendererDispatcher tiles, legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager entities,
            net.minecraft.world.entity.Entity viewer, float partialTick, boolean fromTheFront) {
        float yaw = viewer.yRotO + (viewer.getYRot() - viewer.yRotO) * partialTick, pitch = viewer.xRotO + (viewer.getXRot() - viewer.xRotO) * partialTick;
        tiles.field_147562_h = yaw;
        tiles.field_147563_i = pitch;
        entities.playerViewY = fromTheFront ? yaw + 180.0F : yaw;
        entities.playerViewX = pitch;
    }

    @Override
    public boolean shouldRenderOffScreen(LegacyBlockEntity be) {
        return true;
    }

    /** Whether the block entity is stored where it is drawn (not a contraption's or a Sable sub-level's), so world culling applies. */
    private static boolean placed(LegacyBlockEntity be, Vec3 camera) {
        var p = be.getBlockPos();
        return !org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(be.getLevel())
                && Math.abs(p.getX() - camera.x) <= FAR && Math.abs(p.getY() - camera.y) <= FAR && Math.abs(p.getZ() - camera.z) <= FAR;
    }

    /**
     * 1.7.10's distance cull (TileEntityRendererDispatcher.renderTileEntity): drawn while {@code getDistanceFrom(camera)} is below
     * {@code getMaxRenderDistanceSquared()}, 64 blocks unless the tile entity says otherwise (ChromatiCraft's pylons, beacons).
     */
    @Override
    public boolean shouldRender(LegacyBlockEntity be, Vec3 camera) {
        TileEntity te = be.legacy();
        if (te == null) return false;
        if (!placed(be, camera)) return BlockEntityRenderer.super.shouldRender(be, camera);
        try {
            return te.getDistanceFrom(camera.x, camera.y, camera.z) < te.getMaxRenderDistanceSquared();
        } catch (RuntimeException | LinkageError e) {
            return BlockEntityRenderer.super.shouldRender(be, camera);
        }
    }

    /**
     * The frustum cull box: the tile entity's {@code getRenderBoundingBox()}, as 1.7.10's RenderGlobal tested it (renderers that
     * draw beyond their block declare a bigger or the infinite box; the block's own cube cut them off whenever it left the view).
     */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(LegacyBlockEntity be) {
        TileEntity te = be.legacy();
        if (!TileEntityRendererDispatcher.instance.hasSpecialRenderer(te)) return BlockEntityRenderer.super.getRenderBoundingBox(be); // RenderGlobal asked only these
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (!placed(be, camera)) return BlockEntityRenderer.super.getRenderBoundingBox(be);
        try {
            var box = te.getRenderBoundingBox();
            if (box == null) return BlockEntityRenderer.super.getRenderBoundingBox(be);
            if (Double.isInfinite(box.minX) || Double.isInfinite(box.minY) || Double.isInfinite(box.minZ) || Double.isInfinite(box.maxX)
                    || Double.isInfinite(box.maxY) || Double.isInfinite(box.maxZ)) return net.minecraft.world.phys.AABB.INFINITE;
            return new net.minecraft.world.phys.AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        } catch (RuntimeException | LinkageError e) {
            return BlockEntityRenderer.super.getRenderBoundingBox(be);
        }
    }
}
