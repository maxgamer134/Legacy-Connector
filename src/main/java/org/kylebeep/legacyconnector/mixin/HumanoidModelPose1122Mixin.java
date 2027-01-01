package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesRender1122.BIPED_ANGLES}): 1.12.2 coremods changed the pose at the end of ModelBiped.setRotationAngles. The
 * models of zombies, skeletons and endermen call this method first and set their arms then, in both games. Players are posed in
 * {@link LivingEntityRendererRender1122Mixin}. A no-op without such hooks.
 */
@CoremodHook
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelPose1122Mixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodBodies1122MobPosed(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (CoremodSitesBodies1122.posesMobs() && !(entity instanceof AbstractClientPlayer)) {
            CoremodSitesBodies1122.mobPosed((HumanoidModel<?>) (Object) this, entity, swing, amount, age, yaw, pitch);
        }
    }
}
