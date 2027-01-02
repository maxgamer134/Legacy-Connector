package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * When an old mod is asked for the camera's angles. Forge (1.14.4 to 1.20.1) posted the event in {@code GameRenderer.renderLevel}, after the camera was placed:
 * the event had the angles the view really got (turned round in front of the player, along the bed of a sleeping one), and a mod's answer turned the view on
 * the spot. NeoForge posts it while the camera is set up, before it is pulled back from the player: the same answer moved the camera round the player, came
 * out mirrored from the front and was lost in bed. Listeners of old mods wait until the camera stands; today's mods are asked when NeoForge asks them.
 * <p>Up to 1.13.2 {@code orientCamera} posted it with the angles of the entity, and its three turns were the last calls before the eye height, so they acted
 * on the world before the pull back did: the answer moves the view round the player and is mirrored from the front, just as NeoForge's event does it. Those
 * mods are asked at once; only in bed, where today's camera forgets the answer, it is added afterwards ({@link #atOnce}).</p>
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

    /** The listener of a mod up to 1.12.2: asked now, and its answer kept for a viewer who lies in bed and looks out of his own eyes. */
    public static void atOnce(ViewportEvent.ComputeCameraAngles event, Runnable listener) {
        float yaw = event.getYaw(), pitch = event.getPitch(), roll = event.getRoll();
        listener.run();
        Camera camera = event.getCamera();
        if (waiting == null || camera.isDetached() || !(camera.getEntity() instanceof LivingEntity viewer) || !viewer.isSleeping()) return;
        float newYaw = event.getYaw(), newPitch = event.getPitch(), newRoll = event.getRoll();
        if (newYaw == yaw && newPitch == pitch && newRoll == roll) return;
        waiting.add(placed -> {
            Vector3f angles = inBed(view(placed.getYaw(), placed.getPitch(), placed.getRoll()), view(yaw, pitch, roll), view(newYaw, newPitch, newRoll));
            placed.setYaw(angles.x);
            placed.setPitch(angles.y);
            placed.setRoll(angles.z);
        });
    }

    /**
     * {@code orientCamera} posted the event between the pull back and its own three turns, on the matrix of the world: a mod that turned it there with GL
     * calls turned the view round the player, before the answer of the event did. Today's camera knows angles only, so both turns are written as one answer. A
     * matrix that is no turn (moved, stretched) leaves the view as it is.
     */
    public static void turned(ViewportEvent.ComputeCameraAngles event, Matrix4fc drawn) {
        Vector3f angles = turned(new Matrix3f(drawn), event.getYaw(), event.getPitch(), event.getRoll());
        if (angles == null) return;
        event.setYaw(angles.x);
        event.setPitch(angles.y);
        event.setRoll(angles.z);
    }

    static Vector3f turned(Matrix3f drawn, float yaw, float pitch, float roll) {
        Matrix3f same = new Matrix3f();
        if (!drawn.isFinite() || drawn.equals(same, 1.0E-6F)) return null;
        if (!new Matrix3f(drawn).transpose().mul(drawn).equals(same, 1.0E-3F) || drawn.determinant() < 0.0F) return null;
        return angles(new Matrix3f(drawn).mul(view(yaw, pitch, roll)));
    }

    /** The turn of the world for a view: roll, pitch, and the yaw half a turn on, in the order of the old calls. */
    static Matrix3f view(float yaw, float pitch, float roll) {
        return new Matrix3f().rotateZ(radians(roll)).rotateX(radians(pitch)).rotateY(radians(yaw + 180.0F));
    }

    /**
     * {@code orientCamera} turned a sleeper's view along the bed, took the entity's own yaw and pitch back and then turned by the event's: along the bed when
     * the mod changed nothing, else off it by the change. Yaw, pitch and roll of that view.
     */
    static Vector3f inBed(Matrix3f bed, Matrix3f asked, Matrix3f answered) {
        return angles(new Matrix3f(bed).mul(new Matrix3f(asked).transpose()).mul(answered));
    }

    /** Yaw, pitch and roll whose {@link #view} is this turn. */
    private static Vector3f angles(Matrix3f m) { // m<column><row>
        float pitch = (float) Math.toDegrees(Math.asin(Math.max(-1.0F, Math.min(1.0F, m.m12()))));
        return new Vector3f(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-m.m02(), m.m22())) - 180.0F), pitch,
                (float) Math.toDegrees(Math.atan2(-m.m10(), m.m11())));
    }

    private static float radians(float degrees) {
        return (float) Math.toRadians(degrees);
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
