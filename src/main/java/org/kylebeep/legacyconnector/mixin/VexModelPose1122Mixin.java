package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.monster.Vex;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesRender1122.BIPED_ANGLES}): ModelVex was a ModelBiped in 1.12.2, so the hooks at the end of its
 * setRotationAngles posed vexes too. A no-op without such hooks.
 */
@CoremodHook
@Mixin(VexModel.class)
public abstract class VexModelPose1122Mixin {
    @Shadow @Final private ModelPart head;
    @Shadow @Final private ModelPart body;
    @Shadow @Final private ModelPart rightArm;
    @Shadow @Final private ModelPart leftArm;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/monster/Vex;FFFFF)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodBodies1122VexPosed(Vex vex, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (CoremodSitesBodies1122.posesMobs()) {
            CoremodSitesBodies1122.vexPosed((VexModel) (Object) this, vex, head, body, rightArm, leftArm, swing, amount, age, yaw, pitch);
        }
    }
}
