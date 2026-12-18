package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.neoforged.neoforge.client.IArmPoseTransformer;

/** Constructor parameters used by NeoForge before the legacy mod binds its own arm pose callback. */
public final class ClientArmPoseParameters1201 {
    private ClientArmPoseParameters1201() {}

    // Only the interval before ClientCompat.createArmPose binds the original callback is inert.
    // Do not initialize ArmPose or a mod class here: this provider runs inside ArmPose's static initializer.
    private static final IArmPoseTransformer UNBOUND = (model, entity, arm) -> {};

    /** NeoForge enum-extension parameter-provider signature. */
    public static Object parameter(int index, Class<?> type) {
        if (index == 0 && type == boolean.class) return false;
        if (index == 1 && type == IArmPoseTransformer.class) return UNBOUND;
        throw new IllegalArgumentException("Unexpected ArmPose constructor parameter " + index + ": " + type);
    }
}