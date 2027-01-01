package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * When an old mod is asked for the camera's angles. Forge (1.13.2 to 1.20.1) posted the event in {@code GameRenderer.renderLevel}, after the camera was placed:
 * the event had the angles the view really got (turned round in front of the player, along the bed of a sleeping one), and a mod's answer turned the view on
 * the spot. NeoForge posts it while the camera is set up, before it is pulled back from the player: the same answer moved the camera round the player, came
 * out mirrored from the front and was lost in bed. Listeners of old mods wait until the camera stands; today's mods are asked when NeoForge asks them.
 */
public final class OldCameraAngles {
    private static List<Consumer<ViewportEvent.ComputeCameraAngles>> waiting;
    private static boolean asking;

    private OldCameraAngles() {}

    /** The camera is being set up; what {@link #close} takes back at the end (a mod may set up a camera of its own inside). */
    public static Object open() {
        var outer = waiting;
        waiting = new ArrayList<>(0);
        return outer;
    }

    @SuppressWarnings("unchecked")
    public static void close(Object outer) {
        waiting = (List<Consumer<ViewportEvent.ComputeCameraAngles>>) outer;
    }

    /** True when the listener is called once the camera stands; false when no camera is being set up. */
    public static boolean later(ViewportEvent.ComputeCameraAngles event, Consumer<ViewportEvent.ComputeCameraAngles> listener) {
        if (waiting == null) return false;
        waiting.add(listener);
        return true;
    }

    /** The angles after the waiting listeners, or null when there are none. */
    public static ViewportEvent.ComputeCameraAngles ask(Camera camera, float partialTick) {
        if (waiting == null || waiting.isEmpty() || asking) return null;
        return ask(new ViewportEvent.ComputeCameraAngles(camera, partialTick, camera.getYRot(), camera.getXRot(), camera.getRoll()));
    }

    static ViewportEvent.ComputeCameraAngles ask(ViewportEvent.ComputeCameraAngles event) {
        asking = true; // the old event did not come from setup: a listener that sets up a camera of its own is not asked again
        try {
            for (var listener : waiting) listener.accept(event);
        } finally {
            asking = false;
        }
        return event;
    }
}
