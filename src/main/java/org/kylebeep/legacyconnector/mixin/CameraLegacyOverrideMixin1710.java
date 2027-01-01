package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_7_10.client.EasedEye;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The camera takes the eye height ({@code yOffset}) and the third person distance a legacy mod's {@code EntityRenderer} subclass left in the legacy objects
 * (see {@link LegacyRendererOverrides}). A no-op without such a subclass.
 */
@Mixin(Camera.class)
public abstract class CameraLegacyOverrideMixin1710 implements EasedEye.Holder {
    @Unique
    private final EasedEye legacyconnector$eased = new EasedEye();

    @Shadow
    private Entity entity;

    @Shadow
    private float partialTickTime;

    @Override
    public EasedEye legacyconnector$easedEye() {
        return legacyconnector$eased;
    }

    /** The mod's change of the eye height goes the way the camera's own eye height goes. */
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void legacyconnector$easeEye(CallbackInfo ci) {
        if (entity != null) legacyconnector$eased.tick(LegacyRendererOverrides.eyeChange(entity), LegacyRendererOverrides.placesCamera());
    }

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), require = 0)
    private float legacyconnector$thirdPersonDistance(float normal) {
        normal = org.kylebeep.legacyconnector.v1_12_2.client.Client1122.thirdPersonDistance(normal, partialTickTime);
        return LegacyRendererOverrides.thirdPersonDistance(normal, partialTickTime);
    }

    /**
     * The raise goes in right after the eyes are placed, before the third person camera backs away: 1.7.10 started that ray at the lifted eye and
     * stopped it at the blocks it met there. Lifted only afterwards, the ray started low and a giant suit's camera ran into every hill and wall near the ground.
     */
    @Inject(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$eyeHeight(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partialTick, CallbackInfo ci) {
        double raise = LegacyRendererOverrides.eyeRaise((Camera) (Object) this, entity, partialTick);
        if (raise == 0.0) return;
        Vec3 p = getPosition();
        setPosition(p.x, p.y + raise, p.z);
    }
}
