package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/** Up to 1.20.1 Camera.setup turned the camera with setRotation(yaw, pitch); NeoForge 1.21.1 adds the roll, save for a sleeper. Hooks on the call follow. */
class CameraTurnCalls1201Test {
    private static final String CAMERA = "net/minecraft/client/Camera";

    @Test
    void aHookOnTheCallFollowsTheRoll() {
        assertEquals("setRotation(FFF)V", TargetRemap.at(CAMERA, "setRotation", "(FF)V"));
        CallShape1201.Row row = TargetRemap.callShape(CAMERA, "setRotation", "(FF)V");
        assertNotNull(row);
        assertEquals("(FFF)V", row.newDesc());
    }
}
