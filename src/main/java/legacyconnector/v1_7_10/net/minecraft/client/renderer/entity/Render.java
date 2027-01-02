package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;

public abstract class Render {
    protected RenderManager renderManager;
    protected RenderBlocks field_147909_c = new RenderBlocks();
    protected float shadowSize;
    protected float shadowOpaque = 1.0F;

    public abstract void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks);

    /** Not abstract: renderers before Minecraft 1.6 bound their textures themselves and have no such method. */
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }

    protected void bindEntityTexture(Entity entity) {
        // Minecraft 1.5.2 and older: a mod entity names its texture by path ("texture" field / getTexture()); it wins over the renderer's default.
        // Only for entities of such jars: a later mod's own String getTexture() is a helper of its renderer, not a skin path.
        String legacy = entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living
                && org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.namesOwnSkin(entity.getClass()) ? living.getTexture() : null;
        if (legacy != null && legacy != legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.DEFAULT_TEXTURE) loadTexture(legacy);
        else bindTexture(getEntityTexture(entity));
    }

    protected void bindTexture(ResourceLocation location) {
        if (location != null) RenderContext.bindTexture(TextureLocations.modern(location.getResourceDomain(), location.getResourcePath()));
    }

    /** Forge 1.5.2: textures are string paths (see Textures152). */
    protected void loadTexture(String path) {
        ResourceLocation location = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(path);
        if (location != null) bindTexture(location);
        org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.noteSheet(this, path);
    }

    /** The base method was reached: the game draws the shadow and the flames (render thread only). */
    private static boolean mcc$baseDraws;
    private static final ClassValue<Boolean> MCC_OWN_SHADOW_AND_FIRE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "doRenderShadowAndFire", Entity.class, double.class, double.class, double.class, float.class, float.class) != Render.class;
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether the renderer has a {@link #doRenderShadowAndFire} of its own. */
    public static boolean mcc$ownShadowAndFire(Render renderer) {
        return MCC_OWN_SHADOW_AND_FIRE.get(renderer.getClass());
    }

    /** Runs it; whether the game is to draw both. */
    public static boolean mcc$shadowAndFire(Render renderer, Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        boolean outer = mcc$baseDraws;
        mcc$baseDraws = false;
        try {
            renderer.doRenderShadowAndFire(entity, x, y, z, yaw, partialTicks);
            return mcc$baseDraws;
        } finally {
            mcc$baseDraws = outer;
        }
    }

    /** The modern entity renderer draws both around the legacy one, when this is reached. */
    public void doRenderShadowAndFire(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        mcc$baseDraws = true;
    }

    /** The entity the host is drawing, and whether its renderer took care of the text over it (render thread only). */
    private static Entity mcc$drawn;
    private static boolean mcc$ownTag;

    static void mcc$ownTag(Entity entity) {
        if (entity == mcc$drawn) mcc$ownTag = true;
    }

    /** Runs a host's draw of an entity; true when the renderer drew a label of its own (or left the name tag out), so the game must not add its tag. */
    public static boolean mcc$drawsOwnTag(Entity entity, Runnable draw) {
        Entity outer = mcc$drawn;
        boolean outerTag = mcc$ownTag;
        mcc$drawn = entity;
        mcc$ownTag = false;
        mcc$ownLead = false;
        try {
            draw.run();
            return mcc$ownTag;
        } finally {
            mcc$drawn = outer;
            mcc$ownTag = outerTag;
        }
    }

    /** Whether the renderer of a mob drew the lead itself instead of leaving it to the game (render thread only). */
    private static boolean mcc$ownLead;

    static void mcc$ownLead(Entity entity) {
        if (entity == mcc$drawn) mcc$ownLead = true;
    }

    /** Asked once after {@link #mcc$drawsOwnTag}. */
    public static boolean mcc$takeOwnLead() {
        boolean own = mcc$ownLead;
        mcc$ownLead = false;
        return own;
    }

    /** One of 1.7.10's own renderers, not a mod's. */
    public boolean mcc$stock() {
        return getClass().getName().startsWith("legacyconnector.");
    }

    /** Draws a text over the entity, turned to the viewer: dark plate, faint through walls, solid in sight. Nothing beyond {@code maxDistance} blocks. */
    protected void renderLivingLabel(Entity entity, String label, double x, double y, double z, int maxDistance) {
        RenderManager manager = renderManager != null ? renderManager : RenderManager.instance;
        if (label == null || entity == null) return;
        mcc$ownTag(entity);
        if (manager.livingPlayer != null && entity.getDistanceSqToEntity(manager.livingPlayer) > (double) maxDistance * maxDistance) return;
        FontRenderer font = getFontRendererFromRenderManager();
        int half = font.getStringWidth(label) / 2;
        int shift = "deadmau5".equals(label) ? -10 : 0;
        float scale = 0.016666668F * 1.6F;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y + Entity.mcc$get$height(entity) + 0.5F, (float) z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-manager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(manager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-scale, -scale, scale);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.25F);
        t.addVertex(-half - 1, -1 + shift, 0.0D);
        t.addVertex(-half - 1, 8 + shift, 0.0D);
        t.addVertex(half + 1, 8 + shift, 0.0D);
        t.addVertex(half + 1, -1 + shift, 0.0D);
        t.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        font.drawString(label, -half, shift, 0x20FFFFFF);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        font.drawString(label, -half, shift, -1);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }

    /** Asked while the block atlas is put together: the icons this renderer draws with. */
    public void updateIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
    }

    public boolean isStaticEntity() {
        return false;
    }

    public float mcc$shadowSize() {
        return shadowSize;
    }

    public float mcc$shadowOpaque() {
        return shadowOpaque;
    }

    public void setRenderManager(RenderManager manager) {
        this.renderManager = manager;
    }

    public FontRenderer getFontRendererFromRenderManager() {
        return FontRenderer.INSTANCE;
    }

    /** Draws a box untextured and white, offset by (x, y, z) (debug boxes, RenderEntity's placeholder). */
    public static void renderOffsetAABB(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, double x, double y, double z) {
        if (box == null) return;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.mcc$get$instance();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        t.startDrawingQuads();
        t.setTranslation(x, y, z);
        t.setNormal(0.0F, 0.0F, -1.0F);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.setNormal(0.0F, 0.0F, 1.0F);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.setNormal(0.0F, -1.0F, 0.0F);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.setNormal(0.0F, 1.0F, 0.0F);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.setNormal(-1.0F, 0.0F, 0.0F);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.setNormal(1.0F, 0.0F, 0.0F);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.setTranslation(0.0D, 0.0D, 0.0D);
        t.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    /** Draws a box's six faces with the current texture and colour. */
    public static void renderAABB(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) {
        if (box == null) return;
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.draw();
    }
}
