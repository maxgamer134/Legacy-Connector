package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import io.redspace.ironsspellbooks.render.ClientStaffItemExtensions;
import io.redspace.ironsspellbooks.render.StaffArmPose;
import java.util.function.Consumer;
import net.minecraft.client.model.HumanoidModel;

/** The staff pose as add-ons took it from {@code StaffArmPose}: 1.21.1's class only has the enum proxy, its item extensions are a class of their own. Client only. */
public final class StaffPoseClient {
    private StaffPoseClient() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void initializeClientHelper(Consumer consumer) {
        consumer.accept(new ClientStaffItemExtensions());
    }

    public static HumanoidModel.ArmPose pose() {
        return StaffArmPose.STAFF_ARM_POSE.getValue();
    }
}
