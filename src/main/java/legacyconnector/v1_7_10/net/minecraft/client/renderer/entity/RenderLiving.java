package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;

public class RenderLiving extends RendererLivingEntity {
    /** 1.6.4's signature (the entity typed as a living entity). */
    protected void renderLivingLabel(EntityLivingBase entity, String label, double x, double y, double z, int maxDistance) {
        super.renderLivingLabel((Entity) entity, label, x, y, z, maxDistance);
    }

    public RenderLiving(ModelBase model, float shadowSize) {
        super(model, shadowSize);
    }

    /** Minecraft 1.5.2's {@code RenderLiving} was concrete: it draws the entity's string texture ({@code EntityLiving.texture}). */
    @Override
    protected legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation getEntityTexture(Entity entity) {
        String path = entity instanceof EntityLivingBase living ? living.getTexture() : null;
        return org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(path);
    }

    /** A mob's name tag: always, or only for a named mob the player looks at. */
    protected boolean canRenderName(EntityLiving entity) {
        return super.canRenderName((EntityLivingBase) entity)
                && (entity.getAlwaysRenderNameTagForRender() || entity.hasCustomNameTag() && mcc$lookedAt(entity));
    }

    @Override
    protected boolean canRenderName(EntityLivingBase entity) {
        return entity instanceof EntityLiving living ? canRenderName(living) : super.canRenderName(entity);
    }

    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
        super.doRender((EntityLivingBase) entity, x, y, z, yaw, partialTicks);
        mcc$gamesLead = false;
        func_110827_b(entity, x, y, z, yaw, partialTicks);
        if (!mcc$gamesLead) mcc$ownLead(entity);
    }

    /** The lead's step was not replaced (render thread only). */
    private static boolean mcc$gamesLead;

    /** Draws the lead of a mob that is held on one: the game does it, after this renderer. */
    protected void func_110827_b(EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
        mcc$gamesLead = true;
    }

    @Override
    public void doRender(EntityLivingBase entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof EntityLiving living) doRender(living, x, y, z, yaw, partialTicks);
        else super.doRender(entity, x, y, z, yaw, partialTicks);
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        doRender((EntityLivingBase) entity, x, y, z, yaw, partialTicks);
    }
}
