package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** 1.7.10's squid renderer (also the base of mod sea creatures). */
public class RenderSquid extends RenderLiving {
    private static final ResourceLocation squidTextures = new ResourceLocation("textures/entity/squid.png");

    public RenderSquid(ModelBase model, float shadowSize) {
        super(model, shadowSize);
    }

    public void doRender(EntitySquid squid, double x, double y, double z, float yaw, float partialTicks) {
        super.doRender(squid, x, y, z, yaw, partialTicks);
    }

    protected ResourceLocation getEntityTexture(EntitySquid squid) {
        return squidTextures;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof EntitySquid squid ? getEntityTexture(squid) : squidTextures;
    }

    @Override
    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof EntitySquid squid) doRender(squid, x, y, z, yaw, partialTicks);
        else super.doRender(entity, x, y, z, yaw, partialTicks);
    }

    /** It turns about its middle, the way it swims (a vanilla squid's own angles when it is one). */
    protected void rotateCorpse(EntitySquid squid, float age, float bodyYaw, float partialTicks) {
        float pitch;
        float spin;
        if (squid.mcc$entity instanceof net.minecraft.world.entity.animal.squid.Squid modern) {
            pitch = modern.xBodyRotO + (modern.xBodyRot - modern.xBodyRotO) * partialTicks;
            spin = modern.zBodyRotO + (modern.zBodyRot - modern.zBodyRotO) * partialTicks;
        } else {
            pitch = squid.prevSquidPitch + (squid.squidPitch - squid.prevSquidPitch) * partialTicks;
            spin = squid.prevSquidYaw + (squid.squidYaw - squid.prevSquidYaw) * partialTicks;
        }
        GL11.glTranslatef(0.0F, 0.5F, 0.0F);
        GL11.glRotatef(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(spin, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.0F, -1.2F, 0.0F);
    }

    /** The age value fed to the model is the angle of the tentacles. */
    protected float handleRotationFloat(EntitySquid squid, float partialTicks) {
        if (squid.mcc$entity instanceof net.minecraft.world.entity.animal.squid.Squid modern) {
            return modern.oldTentacleAngle + (modern.tentacleAngle - modern.oldTentacleAngle) * partialTicks;
        }
        return squid.lastTentacleAngle + (squid.tentacleAngle - squid.lastTentacleAngle) * partialTicks;
    }

    @Override
    protected float handleRotationFloat(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        return entity instanceof EntitySquid squid ? handleRotationFloat(squid, partialTicks) : super.handleRotationFloat(entity, partialTicks);
    }

    @Override
    protected void rotateCorpse(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float age, float bodyYaw, float partialTicks) {
        if (entity instanceof EntitySquid squid) rotateCorpse(squid, age, bodyYaw, partialTicks);
        else super.rotateCorpse(entity, age, bodyYaw, partialTicks);
    }
}
