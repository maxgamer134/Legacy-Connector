package legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * Legacy TESR registry. Modern rendering drives it through {@code LegacyBlockEntityRenderer}, which refreshes the
 * camera fields below before every legacy render call.
 */
public class TileEntityRendererDispatcher {
    public static TileEntityRendererDispatcher instance = new TileEntityRendererDispatcher();
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            var dispatcher = instance;
            if (dispatcher == null) return;
            dispatcher.field_147551_g = null;
            if (dispatcher.worldObj != null) dispatcher.func_147543_a(null);
        });
    }
    public static double staticPlayerX;
    public static double staticPlayerY;
    public static double staticPlayerZ;
    /** The chunk mesh threads look renderers up too, which adds a found parent's; null keys and values stay allowed, as in 1.7.10's HashMap. */
    public Map mapSpecialRenderers = java.util.Collections.synchronizedMap(new HashMap());
    public TextureManager renderEngine = TextureManager.INSTANCE;
    public World worldObj;
    public EntityLivingBase field_147551_g;
    public float field_147562_h;
    public float field_147563_i;
    public double field_147560_j;
    public double field_147561_k;
    public double field_147558_l;

    public TileEntityRendererDispatcher() {
        // the nine 1.7.10 made here. The game draws its own tile entities and does not look here; a mod's tile entity that extends one of these is drawn by
        // its parent's renderer (getSpecialRendererByClass) until the mod binds one for it, and legacy code asks for them by class
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign.class, new TileEntitySignRenderer());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner.class, new TileEntityMobSpawnerRenderer());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityPiston.class, new TileEntityRendererPiston());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.class, new TileEntityChestRenderer());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnderChest.class, new TileEntityEnderChestRenderer());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable.class,
                new legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderEnchantmentTable());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEndPortal.class, new RenderEndPortal());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon.class, new TileEntityBeaconRenderer());
        mcc$own(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull.class, new TileEntitySkullRenderer());
    }

    private void mcc$own(Class<? extends TileEntity> type, TileEntitySpecialRenderer renderer) {
        renderer.func_147497_a(this);
        mapSpecialRenderers.put(type, renderer);
    }

    public TileEntitySpecialRenderer getSpecialRendererByClass(Class cls) {
        TileEntitySpecialRenderer r = (TileEntitySpecialRenderer) mapSpecialRenderers.get(cls);
        if (r == null && cls != TileEntity.class && cls != null) {
            r = getSpecialRendererByClass(cls.getSuperclass());
            if (r != null) mapSpecialRenderers.put(cls, r);
        }
        return r;
    }

    public boolean hasSpecialRenderer(TileEntity te) {
        return getSpecialRenderer(te) != null;
    }

    public TileEntitySpecialRenderer getSpecialRenderer(TileEntity te) {
        return te == null ? null : getSpecialRendererByClass(te.getClass());
    }

    /** Renders at a camera-relative offset; the active render context provides the matrix and buffers. */
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
        TileEntitySpecialRenderer r = getSpecialRenderer(te);
        if (r != null) r.renderTileEntityAt(te, x, y, z, partialTicks);
    }

    public void renderTileEntity(TileEntity te, float partialTicks) {
        renderTileEntityAt(te, te.xCoord - staticPlayerX, te.yCoord - staticPlayerY, te.zCoord - staticPlayerZ, partialTicks);
    }

    public FontRenderer getFontRenderer() {
        return FontRenderer.INSTANCE;
    }

    /**
     * 1.7.10's {@code setWorld}: the world the renderers draw in, and each renderer told of it ({@code onWorldChange}), once per renderer (the
     * class map holds a renderer again for each subclass it was looked up for). Renderers make what they need for the world there, such as
     * the piston renderer's block renderer.
     */
    public void func_147543_a(World world) {
        worldObj = world;
        java.util.Set<TileEntitySpecialRenderer> told = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Object value : new java.util.ArrayList<Object>(mapSpecialRenderers.values())) {
            if (!(value instanceof TileEntitySpecialRenderer renderer) || !told.add(renderer)) continue;
            try {
                renderer.onWorldChange(world);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("TileEntitySpecialRenderer.onWorldChange", renderer, e, null);
            }
        }
    }

    /** Caches the view for the frame: world, viewer, its interpolated look and position (the camera fields). */
    public void cacheActiveRenderInfo(World world, TextureManager textures, FontRenderer font, EntityLivingBase viewer, float partialTicks) {
        if (worldObj != world) func_147543_a(world);
        renderEngine = textures;
        field_147551_g = viewer;
        var m = viewer == null ? null : viewer.mcc$entity;
        if (m == null) return;
        field_147562_h = net.minecraft.util.Mth.lerp(partialTicks, m.yRotO, m.getYRot());
        field_147563_i = net.minecraft.util.Mth.lerp(partialTicks, m.xRotO, m.getXRot());
        field_147560_j = net.minecraft.util.Mth.lerp(partialTicks, m.xOld, m.getX());
        field_147561_k = net.minecraft.util.Mth.lerp(partialTicks, m.yOld, m.getY());
        field_147558_l = net.minecraft.util.Mth.lerp(partialTicks, m.zOld, m.getZ());
    }

    public void mcc$setCamera(double x, double y, double z) {
        staticPlayerX = x;
        staticPlayerY = y;
        staticPlayerZ = z;
        field_147560_j = x;
        field_147561_k = y;
        field_147558_l = z;
    }

    // Members125 batch 2

    /** Phantom fields {@code playerYaw} and {@code playerPitch} of 1.2.5's dispatcher: the view's angles, read from the modern camera. */
    public static float mcc$get$playerYaw(TileEntityRendererDispatcher d) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().yRot();
    }

    public static void mcc$set$playerYaw(TileEntityRendererDispatcher d, float v) {
    }

    public static float mcc$get$playerPitch(TileEntityRendererDispatcher d) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().xRot();
    }

    public static void mcc$set$playerPitch(TileEntityRendererDispatcher d, float v) {
    }
}
