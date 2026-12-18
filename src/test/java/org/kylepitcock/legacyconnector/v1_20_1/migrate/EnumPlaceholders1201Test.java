package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** The placeholder arguments NeoForge's enum extender asks for while a declared enum class initialises. */
class EnumPlaceholders1201Test {
    @Test
    void anArmPoseGetsANonNullTransformer() {
        assertEquals(Boolean.FALSE, EnumPlaceholders1201.armPose(0, boolean.class));
        assertInstanceOf(net.neoforged.neoforge.client.IArmPoseTransformer.class,
                EnumPlaceholders1201.armPose(1, net.neoforged.neoforge.client.IArmPoseTransformer.class));
        assertThrows(IllegalArgumentException.class, () -> EnumPlaceholders1201.armPose(2, Object.class));
    }
}
