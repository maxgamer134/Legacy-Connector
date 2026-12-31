package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemPotion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/**
 * Renderer of thrown items (snowballs, eggs, potions, mod grenades), as 1.7.10 had it: the item's icon as one flat face half a block wide, turned to the
 * viewer; a splash potion's liquid in its colour behind the bottle. Drawn from the icon and not from the item's model, so an item without a model of
 * its own is seen too.
 */
public class RenderSnowball extends Render {
    private final Item itemForRender;
    private final int metadata;
    /** The icon a 1.4.7 mod gave in place of an item, else null. */
    private final IIcon mcc$icon;

    public RenderSnowball(Item item) {
        this(item, 0);
    }

    public RenderSnowball(Item item, int damage) {
        this.itemForRender = item;
        this.metadata = damage;
        this.mcc$icon = null;
    }

    /** 1.4.7's renderer of one icon (forward/1.4.7: it was given by its index in the item sheet). */
    public RenderSnowball(IIcon icon) {
        this.itemForRender = null;
        this.metadata = 0;
        this.mcc$icon = icon;
    }

    /** The icon it draws now, null for none. */
    IIcon mcc$drawn() {
        if (mcc$icon != null) return mcc$icon;
        return itemForRender == null ? null : itemForRender.getIconFromDamage(metadata);
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        IIcon icon = mcc$drawn();
        if (icon == null) return;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);
        GL11.glEnable(0x803A); // GL_RESCALE_NORMAL
        GL11.glScalef(0.5F, 0.5F, 0.5F);
        bindEntityTexture(entity);
        Tessellator t = Tessellator.mcc$get$instance();
        if (icon == ItemPotion.func_94589_d("bottle_splash") && entity instanceof EntityPotion potion) {
            int color = PotionHelper.func_77915_a(potion.getPotionDamage(), false);
            GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            GL11.glPushMatrix();
            mcc$face(this, t, ItemPotion.func_94589_d("overlay"));
            GL11.glPopMatrix();
            GL11.glColor3f(1.0F, 1.0F, 1.0F);
        }
        mcc$face(this, t, icon);
        GL11.glDisable(0x803A);
        GL11.glPopMatrix();
    }

    /** The icon as a face one unit wide, a quarter of it below the origin, turned to the viewer (also the fireballs'). */
    static void mcc$face(Render renderer, Tessellator t, IIcon icon) {
        RenderManager manager = renderer.renderManager != null ? renderer.renderManager : RenderManager.instance;
        float u0 = icon.getMinU(), u1 = icon.getMaxU(), v0 = icon.getMinV(), v1 = icon.getMaxV();
        GL11.glRotatef(180.0F - manager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-manager.playerViewX, 1.0F, 0.0F, 0.0F);
        t.startDrawingQuads();
        t.setNormal(0.0F, 1.0F, 0.0F);
        t.addVertexWithUV(-0.5D, -0.25D, 0.0D, u0, v1);
        t.addVertexWithUV(0.5D, -0.25D, 0.0D, u1, v1);
        t.addVertexWithUV(0.5D, 0.75D, 0.0D, u1, v0);
        t.addVertexWithUV(-0.5D, 0.75D, 0.0D, u0, v0);
        t.draw();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationItemsTexture;
    }
}
