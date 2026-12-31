package legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderModernEntity;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/** 1.7.10's ender crystal renderer (mods register it for their own crystal entities): the modern renderer draws vanilla crystals. */
public class RenderEnderCrystal extends Render {
    private static final ResourceLocation enderCrystalTextures = new ResourceLocation("textures/entity/endercrystal/endercrystal.png");

    public RenderEnderCrystal() {
        this.shadowSize = 0.5F;
    }

    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal crystal, double x, double y, double z, float yaw, float partialTicks) {
        bindTexture(enderCrystalTextures);
        if (legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.HostedVanillaDraw.applies(crystal)) {
            legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.HostedVanillaDraw.enderCrystal(
                    legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal.mcc$get$innerRotation(crystal), x, y - crystal.mcc$yShift(), z, partialTicks);
        } else {
            RenderModernEntity.INSTANCE.doRender(crystal, x, y, z, yaw, partialTicks);
        }
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal crystal) doRender(crystal, x, y, z, yaw, partialTicks);
        else RenderModernEntity.INSTANCE.doRender(entity, x, y, z, yaw, partialTicks);
    }

    /** 1.7.10's typed overload, the one a mod's subclass overrides to give its mob its own skin. */
    protected ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal crystal) {
        return enderCrystalTextures;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal crystal ? getEntityTexture(crystal) : enderCrystalTextures;
    }
}
