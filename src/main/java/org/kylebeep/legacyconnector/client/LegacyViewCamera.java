package org.kylebeep.legacyconnector.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * A camera at the render view entity as it stands now. Legacy code moves that entity in the middle of a frame (the far side of a portal) and asks
 * the renderer for the fog there; the game's own camera stays where the frame began. No camera event is posted for it.
 */
public final class LegacyViewCamera extends Camera {
    /** A camera looking as the entity does, at a place of the caller's. */
    public LegacyViewCamera(Entity entity, float partialTicks, double x, double y, double z) {
        set("initialized", true);
        set("level", entity.level());
        set("entity", entity);
        setRotation(entity.getViewYRot(partialTicks), entity.getViewXRot(partialTicks));
        setPosition(x, y, z);
    }

    /** At the entity's eyes, or as far behind or before it as the game's camera is in the third person. */
    public static LegacyViewCamera at(Entity entity, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        Camera main = mc.gameRenderer.getMainCamera();
        // the eyes of the entity the game looks from move smoothly when it sneaks
        float eyes = main.getEntity() == entity ? Mth.lerp(partialTicks, main.eyeHeightOld, main.eyeHeight) : entity.getEyeHeight();
        var camera = new LegacyViewCamera(entity, partialTicks, Mth.lerp(partialTicks, entity.xo, entity.getX()), Mth.lerp(partialTicks, entity.yo, entity.getY()) + eyes,
                Mth.lerp(partialTicks, entity.zo, entity.getZ()));
        if (!mc.options.getCameraType().isFirstPerson()) {
            float yaw = camera.getYRot(), pitch = camera.getXRot();
            if (mc.options.getCameraType().isMirrored()) camera.setRotation(yaw + 180.0F, -pitch);
            camera.move(-camera.getMaxZoom(4.0F), 0.0F, 0.0F);
            camera.setRotation(yaw, pitch); // 1.12.2's fog took the entity's look in every view
        }
        return camera;
    }

    private void set(String field, Object value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(Camera.class, this, field, value);
    }
}
