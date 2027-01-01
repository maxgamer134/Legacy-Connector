package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/** 1.7.10's falling block renderer as mods subclass or instantiate it: the modern renderer of the entity's type draws it, a hosted mod entity as its block. */
public class RenderFallingBlock extends Render {
    public RenderFallingBlock() {
        this.shadowSize = 0.5F;
    }

    /** 1.7.10's bridge: a falling block goes to the typed method, which subclasses override (and call back into as super). */
    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock f) {
            doRender(f, x, y, z, yaw, partialTicks);
        } else {
            RenderModernEntity.INSTANCE.doRender(entity, x, y, z, yaw, partialTicks);
        }
    }

    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock f, double x, double y, double z, float yaw, float partialTicks) {
        if (HostedVanillaDraw.applies(f)) {
            if (f.getBlock() != null) {
                HostedVanillaDraw.block(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(f.getBlock(),
                        legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock.mcc$get$metadata(f)), x, y - f.mcc$yShift(), z);
            }
        } else {
            RenderModernEntity.INSTANCE.doRender(f, x, y, z, yaw, partialTicks); // (it takes the middle of the block to the bottom itself)
        }
    }

    protected ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock block) {
        return legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.locationBlocksTexture;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock block ? getEntityTexture(block) : legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.locationBlocksTexture;
    }
}
