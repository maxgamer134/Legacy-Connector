package org.kylebeep.legacyconnector.mixinplugin.late;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Vex;

/** Stands in for {@code CoremodSitesBodies1122} in {@link PlacesChecks#poses}: a hook that turns the head and the arms. */
public final class StandInBodies1122 {
    private StandInBodies1122() {}

    public static boolean posesMobs() {
        return true;
    }

    public static void mobPosed(HumanoidModel<?> model, LivingEntity mob, float swing, float amount, float age, float yaw, float pitch) {
        model.head.yRot = 0.5F;
        model.rightArm.xRot = model.leftArm.xRot = 9;
    }

    public static void vexPosed(VexModel model, Vex vex, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, float swing, float amount, float age,
            float yaw, float pitch) {
        head.yRot = 0.5F;
        leftArm.xRot = 9;
    }
}
