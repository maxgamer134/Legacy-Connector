package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.OldCameraAngles;

/** Forge 1.13.2 posted CameraSetup in orientCamera, before the pull back acts; 1.14.4 to 1.20.1 after the camera was placed. */
class CameraEventTime1201Test {
    @Test
    void onlyModsFrom1144OnWaitForTheCamera() throws ReflectiveOperationException {
        assertEquals("at once", asked("1.13.2"));
        for (String version : new String[] {"1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"}) assertEquals("later", asked(version), version);
    }

    private static String asked(String version) throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var event = (ComputeCameraAngles) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ComputeCameraAngles.class);
        boolean client = LoadGuard1201.client;
        LoadGuard1201.client = true;
        Object outer = OldCameraAngles.open();
        try {
            int[] calls = {0};
            LoadGuard1201.<ComputeCameraAngles>whenTheCameraStands(version, e -> calls[0]++).accept(event);
            return calls[0] == 1 ? "at once" : "later";
        } finally {
            OldCameraAngles.close(outer);
            LoadGuard1201.client = client;
        }
    }
}
