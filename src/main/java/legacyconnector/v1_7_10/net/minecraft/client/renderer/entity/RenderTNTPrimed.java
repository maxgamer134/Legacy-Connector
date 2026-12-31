package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/** 1.7.10's primed TNT renderer (a mod's explosive extends it and draws its own block): the modern renderer draws vanilla TNT. */
public class RenderTNTPrimed extends Render {
    public RenderTNTPrimed() {
        this.shadowSize = 0.5F;
    }

    public void doRender(EntityTNTPrimed tnt, double x, double y, double z, float yaw, float partialTicks) {
        bindEntityTexture(tnt);
        if (HostedVanillaDraw.applies(tnt)) HostedVanillaDraw.primedTnt(EntityTNTPrimed.mcc$get$fuse(tnt), x, y - tnt.mcc$yShift(), z, partialTicks);
        else RenderModernEntity.INSTANCE.doRender(tnt, x, y, z, yaw, partialTicks);
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof EntityTNTPrimed tnt) doRender(tnt, x, y, z, yaw, partialTicks);
        else RenderModernEntity.INSTANCE.doRender(entity, x, y, z, yaw, partialTicks);
    }

    protected ResourceLocation getEntityTexture(EntityTNTPrimed tnt) {
        return legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.locationBlocksTexture;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof EntityTNTPrimed tnt ? getEntityTexture(tnt) : legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.locationBlocksTexture;
    }
}
