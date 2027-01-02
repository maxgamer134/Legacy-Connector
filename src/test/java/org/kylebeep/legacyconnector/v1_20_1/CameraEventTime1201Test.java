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

    /** Today's camera forgets an answer in bed. Forge 1.13.2's orientCamera turned a sleeper's view off the bed by the change, as 1.12.2's did. */
    @Test
    void aModOf1132IsHeardInBed() throws ReflectiveOperationException {
        var outOfBed = OldCameraAngles.class.getDeclaredField("outOfBed");
        outOfBed.setAccessible(true);
        var ask = OldCameraAngles.class.getDeclaredMethod("ask", ComputeCameraAngles.class);
        ask.setAccessible(true);
        Object before = outOfBed.get(null);
        boolean client = LoadGuard1201.client;
        LoadGuard1201.client = true;
        outOfBed.set(null, (java.util.function.Predicate<net.minecraft.client.Camera>) camera -> true);
        Object outer = OldCameraAngles.open();
        try {
            var event = event();
            event.setYaw(30.0F);
            LoadGuard1201.<ComputeCameraAngles>whenTheCameraStands("1.13.2", e -> e.setYaw(e.getYaw() + 7.0F)).accept(event);
            assertEquals(37.0F, event.getYaw());
            var lying = event();
            lying.setYaw(-90.0F); // along the bed
            ask.invoke(null, lying);
            assertEquals(-83.0F, lying.getYaw(), 1.0E-3F);
        } finally {
            OldCameraAngles.close(outer);
            LoadGuard1201.client = client;
            outOfBed.set(null, before);
        }
    }

    /** Without its constructor, which asks a running client for its renderer. */
    private static ComputeCameraAngles event() throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (ComputeCameraAngles) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ComputeCameraAngles.class);
    }

    private static String asked(String version) throws ReflectiveOperationException {
        var outOfBed = OldCameraAngles.class.getDeclaredField("outOfBed");
        outOfBed.setAccessible(true);
        Object before = outOfBed.get(null);
        outOfBed.set(null, (java.util.function.Predicate<net.minecraft.client.Camera>) camera -> false);
        var event = event();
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
            outOfBed.set(null, before);
        }
    }
}
