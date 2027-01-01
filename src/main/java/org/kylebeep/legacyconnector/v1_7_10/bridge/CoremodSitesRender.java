package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * World render places of 1.7.10's coremod sites (client only): the tile entity and entity renderer calls a hook stands in for, the chunk render pass
 * of the world renderer and the chunk sections marked for a rebuild. Keyed by the 1.7.10 method; no mod is known here. Initialised by the start report
 * ({@link #touch}) or by the first mixin that asks; every modern place first reads {@link Site#listed()} (one field) and does nothing else without a
 * listed hook.
 *
 * <p>Renderer views: a hook that replaced {@code TileEntitySpecialRenderer.renderTileEntityAt} / {@code Render.doRender} decides whether the draw happens
 * by calling the renderer it was given. A legacy tile entity or entity hosted by the layer is offered its own legacy renderer (the call is replayed where
 * the layer makes it, {@code LegacyBlockEntityRenderer} / {@code LegacyEntityRenderer}). A modern block entity or entity with a legacy view is offered a
 * renderer view ({@link TileView}, {@link EntityView}) whose render method draws the modern renderer in the current legacy pose (the pose the hook may
 * have moved with GL11 calls), so the modern draw happens through the hook or not at all.</p>
 */
public final class CoremodSitesRender {
    private CoremodSitesRender() {}

    private static final Class<?> TESR = TileEntitySpecialRenderer.class;
    private static final Class<?> TILE = TileEntity.class;
    private static final Class<?> RENDER = Render.class;
    private static final Class<?> ENTITY = Entity.class;

    /** TileEntityRendererDispatcher.renderTileEntityAt: stands in for {@code renderer.renderTileEntityAt(te, x, y, z, partialTicks)}. */
    public static final Site TILE_RENDER = CoremodSites.site("tile entity renderer call",
            new Class<?>[] {TESR, TILE, double.class, double.class, double.class, float.class},
            "net/minecraft/client/renderer/tileentity/TileEntityRendererDispatcher.func_147549_a(Lnet/minecraft/tileentity/TileEntity;DDDF)V"
                    + "#replace:func_147500_a(Lnet/minecraft/tileentity/TileEntity;DDDF)V");

    /** RenderManager.renderEntityWithPosYaw (func_147939_a): stands in for {@code render.doRender(entity, x, y, z, yaw, partialTicks)}. */
    public static final Site ENTITY_RENDER = CoremodSites.site("entity renderer call",
            new Class<?>[] {RENDER, ENTITY, double.class, double.class, double.class, float.class, float.class},
            "net/minecraft/client/renderer/entity/RenderManager.func_147939_a(Lnet/minecraft/entity/Entity;DDDFFZ)Z"
                    + "#replace:func_76986_a(Lnet/minecraft/entity/Entity;DDDFF)V");

    /**
     * RenderGlobal.renderSortedRenderers: stands in for {@code renderAllRenderLists(pass, partialTicks)} (the chunk display lists of a pass). Values: the
     * world renderer, the pass (0 opaque, 1 translucent), the partial tick. Modern place: the level render stage before that pass's sections.
     */
    public static final Site CHUNK_PASS = CoremodSites.site("chunk render pass",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal.class, int.class, double.class},
            "net/minecraft/client/renderer/RenderGlobal.func_72724_a(IIID)I#replace:func_72733_a(ID)V");

    /**
     * RenderGlobal.markBlocksForUpdate, after a chunk section renderer was marked dirty. Values: the block range (1.7.10's arguments: one block outside
     * the changed blocks on every side) and the section renderer (none: the modern sections have no legacy view, so null).
     */
    public static final Site SECTIONS_DIRTY = CoremodSites.site("chunk sections marked for a rebuild",
            new Class<?>[] {int.class, int.class, int.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.client.renderer.WorldRenderer.class},
            "net/minecraft/client/renderer/RenderGlobal.func_72725_b(IIIIII)V"
                    + "#after:invokevirtual net/minecraft/client/renderer/WorldRenderer.func_78914_f()V");

    static {
        if (CHUNK_PASS.listed()) NeoForge.EVENT_BUS.addListener(CoremodSitesRender::onLevelStage);
    }

    /** Initialises the class (the start report counts these places; registers the chunk pass listener when a hook is listed). */
    public static void touch() {}

    /**
     * Render thread only: depth of hook calls of the two renderer places in progress. A hook's own draws (an x-ray pass drawing the entity again with
     * {@code RenderManager.getEntityRenderObject(e).doRender}, which reaches the modern dispatcher for modern entities) go straight to the renderer,
     * as they reached the renderer directly in 1.7.10 (the hook would otherwise recurse into itself).
     */
    private static int depth;

    // ---- tile entities

    /** Legacy tile entity views of modern block entities, made once per block entity (render thread). The value is the entity itself when there is none.
     * Held weakly: both hold the block entity. */
    private static final Map<BlockEntity, Object> TILE_VIEWS = new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();
    private static final TileView TILE_VIEW = new TileView();

    /**
     * {@link #TILE_RENDER} for a legacy tile entity the layer hosts (LegacyBlockEntityRenderer, per render pass): true when a hook stood in for
     * {@code renderer.renderTileEntityAt}, which the caller then leaves out.
     */
    public static boolean legacyTile(TileEntitySpecialRenderer renderer, TileEntity te, double x, double y, double z, float partialTicks) {
        if (depth > 0 || !TILE_RENDER.active()) return false;
        depth++;
        try {
            return TILE_RENDER.stands(renderer, te, x, y, z, partialTicks);
        } finally {
            depth--;
        }
    }

    /**
     * {@link #TILE_RENDER} for a modern block entity (BlockEntityRenderDispatcher.setupAndRender): true when a hook stood in for the renderer call
     * (it drew through the {@link TileView} or chose not to). Block entities without a legacy view, and the layer's own legacy host (replayed in
     * LegacyBlockEntityRenderer), are left to the game.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean modernTile(BlockEntityRenderer renderer, BlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay, Operation<Void> original) {
        if (depth > 0 || renderer instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyBlockEntityRenderer || be.getLevel() == null
                || !TILE_RENDER.active()) return false;
        TileEntity te = tileView(be);
        if (te == null) return false;
        // the pose is at the block, relative to the camera; 1.7.10's x, y, z are relative to its origin. The pose is moved there so a hook's own translate(x, y, z) lands on the block
        var m = pose.last().pose();
        var shift = org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710.worldShift(new net.minecraft.world.phys.Vec3(m.m30(), m.m31(), m.m32()),
                net.minecraft.world.phys.Vec3.atLowerCornerOf(be.getBlockPos()), partialTicks);
        double x = m.m30() - shift.x, y = m.m31() - shift.y, z = m.m32() - shift.z;
        TileView view = TILE_VIEW;
        Object[] saved = view.save();
        view.set(renderer, be, buffers, light, overlay, original);
        RenderContext.beginWorld(pose, buffers, light, overlay);
        pose.pushPose();
        depth++;
        try {
            pose.translate(-x, -y, -z);
            return TILE_RENDER.stands(view, te, x, y, z, partialTicks);
        } finally {
            depth--;
            pose.popPose();
            RenderContext.end();
            view.restore(saved);
        }
    }

    private static TileEntity tileView(BlockEntity be) {
        Object v = TILE_VIEWS.get(be);
        if (v == null) {
            TileEntity made = null;
            try {
                made = TileEntityBridge.viewOf(be);
            } catch (RuntimeException | LinkageError e) {
                // no view: the hook is not offered this block entity
            }
            v = made != null ? made : be;
            TILE_VIEWS.put(be, v);
        }
        if (!(v instanceof TileEntity te)) return null;
        te.worldObj = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(be.getLevel());
        te.xCoord = be.getBlockPos().getX();
        te.yCoord = be.getBlockPos().getY();
        te.zCoord = be.getBlockPos().getZ();
        return te;
    }

    /**
     * The renderer offered for a modern block entity: {@code renderTileEntityAt} draws the modern renderer at (x, y, z) of the current legacy pose. The
     * block entity of the call is drawn through the wrapped call; another block entity a hook passes is drawn by its own modern renderer, a legacy
     * one by its legacy renderer.
     */
    static final class TileView extends TileEntitySpecialRenderer {
        @SuppressWarnings("rawtypes")
        private BlockEntityRenderer renderer;
        private BlockEntity be;
        private MultiBufferSource buffers;
        private int light;
        private int overlay;
        private Operation<Void> original;

        @SuppressWarnings("rawtypes")
        void set(BlockEntityRenderer renderer, BlockEntity be, MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
            this.renderer = renderer;
            this.be = be;
            this.buffers = buffers;
            this.light = light;
            this.overlay = overlay;
            this.original = original;
        }

        Object[] save() {
            return renderer == null ? null : new Object[] {renderer, be, buffers, light, overlay, original};
        }

        @SuppressWarnings({"rawtypes", "unchecked"})
        void restore(Object[] s) {
            if (s == null) set(null, null, null, 0, 0, null);
            else set((BlockEntityRenderer) s[0], (BlockEntity) s[1], (MultiBufferSource) s[2], (Integer) s[3], (Integer) s[4], (Operation<Void>) s[5]);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
            PoseStack pose = RenderContext.pose();
            if (pose == null || te == null) return;
            BlockEntity target = te.mcc$host;
            if (target == null || target instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity) {
                // a legacy tile entity: its own legacy renderer, as the dispatcher would have called it
                legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance.renderTileEntityAt(te, x, y, z, partialTicks);
                return;
            }
            pose.pushPose();
            try {
                pose.translate(x, y, z);
                MultiBufferSource out = buffers != null ? buffers : RenderContext.buffers();
                if (target == be && original != null) {
                    original.call(renderer, be, partialTicks, pose, out, light, overlay);
                } else {
                    BlockEntityRenderer other = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(target);
                    if (other != null) other.render(target, partialTicks, pose, out, RenderContext.light(), RenderContext.overlay());
                }
            } finally {
                pose.popPose();
            }
        }
    }

    // ---- entities

    private static final EntityView ENTITY_VIEW = new EntityView();

    /**
     * {@link #ENTITY_RENDER} for a legacy entity the layer hosts (LegacyEntityRenderer, in its legacy pose): true when a hook stood in for
     * {@code renderer.doRender}, which the caller then leaves out.
     */
    public static boolean legacyEntity(Render renderer, Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (depth > 0 || !ENTITY_RENDER.active()) return false;
        depth++;
        try {
            return ENTITY_RENDER.stands(renderer, entity, x, y, z, yaw, partialTicks);
        } finally {
            depth--;
        }
    }

    /** Whether it runs a mod's own renderer, also for one of the game's mobs: the hook is asked there, with that renderer ({@link #legacyEntity}). */
    static boolean runsAnOldOne(EntityRenderer<?> renderer) {
        return org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.inside(renderer) instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityRenderer;
    }

    /**
     * {@link #ENTITY_RENDER} for a modern entity (EntityRenderDispatcher.render, the renderer call): true when a hook stood in for it (it drew through
     * the {@link EntityView} or chose not to). (x, y, z) are the dispatcher's arguments (camera relative in the world); the pose is already moved to
     * them plus the renderer's offset. Hosted legacy entities are replayed in LegacyEntityRenderer instead.
     */
    @SuppressWarnings("rawtypes")
    public static boolean modernEntity(EntityRenderer renderer, net.minecraft.world.entity.Entity entity, double x, double y, double z, float yaw,
            float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        if (depth > 0 || runsAnOldOne(renderer)
                || entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost || !ENTITY_RENDER.active()) return false;
        Entity legacy;
        try {
            legacy = EntityBridge.wrap(entity);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        if (legacy == null) return false;
        var m = pose.last().pose();
        // the pose's translation is (x, y, z) plus the renderer's offset: the offset is kept for the view's draw
        double ox = m.m30() - x, oy = m.m31() - y, oz = m.m32() - z;
        // the place handed out and the pose start at 1.7.10's origin, the dispatcher's at the camera
        var shift = org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710.worldShift(new net.minecraft.world.phys.Vec3(x, y, z),
                new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partialTicks, entity.xOld, entity.getX()), net.minecraft.util.Mth.lerp(partialTicks, entity.yOld, entity.getY()),
                        net.minecraft.util.Mth.lerp(partialTicks, entity.zOld, entity.getZ())), partialTicks);
        EntityView view = ENTITY_VIEW;
        Object[] saved = view.save();
        view.set(renderer, entity, buffers, light, ox, oy, oz, original);
        RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        pose.pushPose();
        depth++;
        try {
            pose.translate(shift.x - m.m30(), shift.y - m.m31(), shift.z - m.m32());
            return ENTITY_RENDER.stands(view, legacy, x - shift.x, y - shift.y, z - shift.z, yaw, partialTicks);
        } finally {
            depth--;
            pose.popPose();
            RenderContext.end();
            view.restore(saved);
        }
    }

    /**
     * The renderer offered for a modern entity: {@code doRender} draws the modern renderer at (x, y, z) of the current legacy pose. The entity of the call
     * is drawn through the wrapped call (with the renderer's offset); another entity a hook passes goes through the modern dispatcher.
     */
    static final class EntityView extends Render {
        @SuppressWarnings("rawtypes")
        private EntityRenderer renderer;
        private net.minecraft.world.entity.Entity entity;
        private MultiBufferSource buffers;
        private int light;
        private double ox, oy, oz;
        private Operation<Void> original;

        @SuppressWarnings("rawtypes")
        void set(EntityRenderer renderer, net.minecraft.world.entity.Entity entity, MultiBufferSource buffers, int light, double ox, double oy, double oz,
                Operation<Void> original) {
            this.renderer = renderer;
            this.entity = entity;
            this.buffers = buffers;
            this.light = light;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.original = original;
        }

        Object[] save() {
            return renderer == null ? null : new Object[] {renderer, entity, buffers, light, ox, oy, oz, original};
        }

        @SuppressWarnings({"rawtypes", "unchecked"})
        void restore(Object[] s) {
            if (s == null) set(null, null, null, 0, 0, 0, 0, null);
            else set((EntityRenderer) s[0], (net.minecraft.world.entity.Entity) s[1], (MultiBufferSource) s[2], (Integer) s[3], (Double) s[4], (Double) s[5],
                    (Double) s[6], (Operation<Void>) s[7]);
        }

        @Override
        public void doRender(Entity e, double x, double y, double z, float yaw, float partialTicks) {
            PoseStack pose = RenderContext.pose();
            var target = e == null ? null : e.mcc$entity;
            if (pose == null || target == null) return;
            if (target != entity || original == null) {
                // another entity: the dispatcher draws it (its hook place passes straight through while a hook runs)
                if (target instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return;
                Minecraft.getInstance().getEntityRenderDispatcher().render(target, x, y, z, yaw, partialTicks, pose, RenderContext.buffers(), RenderContext.light());
                return;
            }
            pose.pushPose();
            try {
                pose.translate(x + ox, y + oy, z + oz);
                original.call(renderer, entity, yaw, partialTicks, pose, buffers != null ? buffers : RenderContext.buffers(), light);
            } finally {
                pose.popPose();
            }
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity e) {
            return null;
        }
    }

    // ---- chunk passes and sections

    /**
     * {@link #CHUNK_PASS}: 1.7.10 drew the opaque chunk lists (pass 0) right after the sky and the translucent ones (pass 1) after the entities and tile
     * entities; the modern stages before those section draws are AFTER_SKY and AFTER_BLOCK_ENTITIES. The legacy call the hook stands in for
     * (RenderGlobal.renderAllRenderLists) has nothing to do: the modern level renderer draws the sections.
     */
    private static void onLevelStage(RenderLevelStageEvent e) {
        int pass;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) pass = 0;
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) pass = 1;
        else return;
        if (!CHUNK_PASS.active()) return;
        var global = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().renderGlobal;
        if (global == null) return;
        double partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        int previous = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$swapRenderPass(pass);
        try {
            CHUNK_PASS.fire(global, pass, partial);
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(previous);
        }
    }

    /**
     * {@link #SECTIONS_DIRTY} from LevelRenderer.setBlockDirty(pos) (1.7.10 markBlockForUpdate: the block and one around it), setBlocksDirty
     * (markBlockRangeForRenderUpdate: the range and one around it) and the ranges legacy code marks (RenderGlobal.markBlocksForUpdate): the arguments 1.7.10's markBlocksForUpdate received. Fired once per modern call
     * (1.7.10 fired once per section renderer that was not dirty yet; the modern renderer keeps no such state outside its section objects).
     */
    public static void sectionsDirty(int x1, int y1, int z1, int x2, int y2, int z2) {
        if (!SECTIONS_DIRTY.active() || org.kylebeep.legacyconnector.core.client.DirtySections.heard()) return;
        SECTIONS_DIRTY.fire(x1, y1, z1, x2, y2, z2, null);
    }
}
