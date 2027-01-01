package legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 tile entity renderer registry. The modern block entity renderer of the hosting block entity asks it for the renderer of a
 * legacy tile entity's class (superclasses included, as vanilla looked them up) and draws through it.
 */
public class TileEntityRendererDispatcher {
    public final Map<Class<? extends TileEntity>, TileEntitySpecialRenderer<? extends TileEntity>> renderers = new HashMap<>();
    public static TileEntityRendererDispatcher instance = new TileEntityRendererDispatcher();
    public static double staticPlayerX;
    public static double staticPlayerY;
    public static double staticPlayerZ;
    /** Forge's batch buffer of the 1.12.2 dispatcher (mods read it by reflection, e.g. BuildCraft's RenderUtil); the shared tessellator here. */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator batchBuffer = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.getInstance();
    public TextureManager renderEngine;
    public World world;
    public Entity entity;
    public float entityYaw;
    public float entityPitch;
    public double entityX;
    public double entityY;
    public double entityZ;
    private static final TileEntityRendererDispatcher DEFAULT = instance;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            DEFAULT.mcc$clearFrame();
            var current = instance;
            if (current != null && current != DEFAULT) current.mcc$clearFrame();
        });
    }

    private void mcc$clearFrame() {
        world = null;
        entity = null;
        mcc$local_cameraHitResult = null;
    }

    private TileEntityRendererDispatcher() {
        // the ones 1.12.2 made here, but for the moving piston's and the structure block's. The game draws its own tile entities and does not look here; a
        // mod's block that makes one of these, or one that extends it, is drawn by it until the mod binds a renderer for it (getRenderer)
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign.class, new TileEntitySignRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner.class, new TileEntityMobSpawnerRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest.class, new TileEntityChestRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnderChest.class, new TileEntityEnderChestRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnchantmentTable.class, new TileEntityEnchantmentTableRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndPortal.class, new TileEntityEndPortalRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndGateway.class, new TileEntityEndGatewayRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon.class, new TileEntityBeaconRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull.class, new TileEntitySkullRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner.class, new TileEntityBannerRenderer());
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityShulkerBox.class, new TileEntityShulkerBoxRenderer(new legacyconnector.v1_12_2.net.minecraft.client.model.ModelShulker()));
        mcc$register(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBed.class, new TileEntityBedRenderer());
    }

    public synchronized void mcc$register(Class<? extends TileEntity> cls, TileEntitySpecialRenderer<? extends TileEntity> renderer) {
        renderers.put(cls, renderer);
        renderer.setRendererDispatcher(this);
    }

    @SuppressWarnings("unchecked")
    public <T extends TileEntity> TileEntitySpecialRenderer<T> getRenderer(Class<? extends TileEntity> teClass) {
        TileEntitySpecialRenderer<? extends TileEntity> renderer;
        synchronized (this) {
            renderer = renderers.get(teClass);
            if (renderer == null && teClass != TileEntity.class && teClass != null) {
                Class<?> sup = teClass.getSuperclass();
                if (sup != null && TileEntity.class.isAssignableFrom(sup)) {
                    renderer = getRenderer((Class<? extends TileEntity>) sup);
                    if (renderer != null) renderers.put(teClass, renderer);
                }
            }
        }
        return (TileEntitySpecialRenderer<T>) renderer;
    }

    public <T extends TileEntity> TileEntitySpecialRenderer<T> getRenderer(TileEntity tileEntityIn) {
        return tileEntityIn == null || tileEntityIn.isInvalid() ? null : getRenderer(tileEntityIn.getClass());
    }

    public void setWorld(World worldIn) {
        world = worldIn;
        if (worldIn == null) entity = null;
    }

    /** Draws a tile entity at the current matrix (the legacy offsets are relative to it). */
    /** Draws a tile entity where it stands, seen from the render position ({@code staticPlayerX/Y/Z}), lit as its block, within its render distance. */
    public void render(TileEntity tileentityIn, float partialTicks, int destroyStage) {
        var drawSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.TILE_DRAW; // coremod hook site (no-op unless listed)
        if (drawSite.listed() && drawSite.active() && tileentityIn != null) drawSite.fire(tileentityIn);
        if (tileentityIn == null || !(tileentityIn.getDistanceSq(entityX, entityY, entityZ) < tileentityIn.getMaxRenderDistanceSquared())) return;
        var pos = tileentityIn.getPos();
        if (!drawingBatch || !tileentityIn.hasFastRenderer()) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
            World lit = world != null ? world : tileentityIn.getWorld();
            if (lit != null) {
                int light = lit.getCombinedLight(pos, 0);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(
                        legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
            }
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
        render(tileentityIn, pos.getX() - staticPlayerX, pos.getY() - staticPlayerY, pos.getZ() - staticPlayerZ, partialTicks, destroyStage, 1.0F);
    }

    public void render(TileEntity tileEntityIn, double x, double y, double z, float partialTicks) {
        render(tileEntityIn, x, y, z, partialTicks, -1, 1.0F);
    }

    public void render(TileEntity tileEntityIn, double x, double y, double z, float partialTicks, float alpha) {
        render(tileEntityIn, x, y, z, partialTicks, -1, alpha);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void render(TileEntity tileEntityIn, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        TileEntitySpecialRenderer renderer = getRenderer(tileEntityIn);
        if (renderer == null) return;
        double[] shift = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$shift();
        try {
            // 1.12.2 asked the tile, while the batch was open; a renderer that is fast itself opened a batch of its own otherwise
            if (drawingBatch && tileEntityIn.hasFastRenderer() || renderer.hasFastRenderer()) {
                var tess = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.getInstance();
                var buffer = tess.getBuffer();
                if (renderEngine != null) renderEngine.bindTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
                // the state of 1.12's batch (drawBatch, FastTESR.render): these quads carry their own light and no normals, and blend
                legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.blendFunc(770, 771);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableBlend();
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.disableCull();
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.shadeModel(
                        org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion() != 0 ? 7425 : 7424);
                buffer.begin(7, legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats.BLOCK);
                renderer.renderTileEntityFast(tileEntityIn, x, y, z, partialTicks, destroyStage, alpha, buffer);
                buffer.setTranslation(0.0D, 0.0D, 0.0D);
                tess.draw();
                legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
            } else {
                renderer.render(tileEntityIn, x, y, z, partialTicks, destroyStage, alpha);
            }
        } catch (RuntimeException | LinkageError e) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$takeBack(shift);
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("rendering tile entity " + tileEntityIn.getClass().getName(), e);
        }
    }

    public void renderTileEntity(TileEntity tileentityIn, float partialTicks, int destroyStage) {
        render(tileentityIn, partialTicks, destroyStage);
    }

    /** Whether a fast-renderer batch is open (between {@link #preDrawBatch} and {@link #drawBatch}). */
    public boolean drawingBatch;

    /** Forge's fast-renderer batch: each renderer draws its own batch here, so the batch only marks itself open. */
    public void preDrawBatch() {
        drawingBatch = true;
    }

    public void drawBatch(int pass) {
        drawingBatch = false;
    }

    private legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer fontRenderer;

    /** The font tile entity renderers draw text with (signs): the one {@link #prepare} was given, else the client's. */
    public legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer getFontRenderer() {
        if (fontRenderer != null) return fontRenderer;
        var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        return mc == null ? null : mc.fontRenderer;
    }

    /** Phantom: what the crosshair is on this frame (the client's current hit result). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult cameraHitResult;
    private legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult mcc$local_cameraHitResult;

    public static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult mcc$get$cameraHitResult(TileEntityRendererDispatcher d) {
        if (d.mcc$local_cameraHitResult != null) return d.mcc$local_cameraHitResult;
        var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        return mc == null ? null : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$objectMouseOver(mc);
    }

    public static void mcc$set$cameraHitResult(TileEntityRendererDispatcher d, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult value) {
        d.mcc$local_cameraHitResult = value;
    }

    /** The frame's view for tile entity renderers: world, textures, viewer and its interpolated position and angles. */
    public void prepare(World worldIn, TextureManager renderEngineIn, legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer fontRendererIn,
            Entity entityIn, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult cameraHitResultIn, float p_190056_6_) {
        if (world != worldIn) setWorld(worldIn);
        renderEngine = renderEngineIn;
        if (fontRendererIn != null) fontRenderer = fontRendererIn;
        mcc$local_cameraHitResult = cameraHitResultIn;
        entity = entityIn;
        if (entityIn == null) return;
        entityYaw = Entity.mcc$get$prevRotationYaw(entityIn) + (Entity.mcc$get$rotationYaw(entityIn) - Entity.mcc$get$prevRotationYaw(entityIn)) * p_190056_6_;
        entityPitch = Entity.mcc$get$prevRotationPitch(entityIn) + (Entity.mcc$get$rotationPitch(entityIn) - Entity.mcc$get$prevRotationPitch(entityIn)) * p_190056_6_;
        entityX = Entity.mcc$get$lastTickPosX(entityIn) + (Entity.mcc$get$posX(entityIn) - Entity.mcc$get$lastTickPosX(entityIn)) * (double) p_190056_6_;
        entityY = Entity.mcc$get$lastTickPosY(entityIn) + (Entity.mcc$get$posY(entityIn) - Entity.mcc$get$lastTickPosY(entityIn)) * (double) p_190056_6_;
        entityZ = Entity.mcc$get$lastTickPosZ(entityIn) + (Entity.mcc$get$posZ(entityIn) - Entity.mcc$get$lastTickPosZ(entityIn)) * (double) p_190056_6_;
    }
}
