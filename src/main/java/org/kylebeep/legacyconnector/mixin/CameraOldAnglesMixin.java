package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.kylebeep.legacyconnector.core.client.OldCameraAngles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Old mods' camera angles, asked for when the camera stands where it will look from ({@link OldCameraAngles}). */
@Mixin(Camera.class)
public abstract class CameraOldAnglesMixin {
    @Shadow
    protected abstract void setRotation(float yaw, float pitch, float roll);

    @WrapMethod(method = "setup", require = 0)
    private void legacyconnector$oldAngles(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, Operation<Void> original) {
        Object outer = OldCameraAngles.open();
        try {
            original.call(level, entity, detached, mirrored, partialTick);
            var angles = OldCameraAngles.ask((Camera) (Object) this, partialTick);
            if (angles != null) OldCameraAngles.turn((Camera) (Object) this, angles, () -> setRotation(angles.getYaw(), angles.getPitch(), angles.getRoll()));
        } finally {
            OldCameraAngles.close(outer);
        }
    }
}
