package org.kylebeep.legacyconnector.core.client;

import com.google.common.collect.MapMaker;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;

/**
 * The camera's {@code rotation} as old code knows it. Up to 1.20.4 the camera's own frame looked along +Z with +X to its left; 1.21.1's looks along -Z with -X
 * to its left, half a turn about the camera's own Y axis apart. Both games keep the value in a field of the same name and type, so old code that writes the
 * field (a guided missile's picture) had the view turned to the opposite side.
 *
 * <p>Old code gets a quaternion of its own per camera, in the old frame. It stays the same object, so a change in place and a kept reference work as they did;
 * what old code changed is carried into the game's field before the game or another mod reads it ({@link #settle}). The game and native mods keep the field.
 *
 * <p>Old games did not build the view from that field: {@code GameRenderer.renderLevel} turned it by the angles ({@code xRot}, {@code yRot}) and the event's
 * roll, and the field only turned what faces the camera (particles, name tags). 1.21.1 builds the view from the field. So once old code has written the angles or the
 * field by hand, {@link #view} answers what the angles say, until the game turns the camera again. The three direction vectors hold world directions, the same
 * in both games.
 */
public final class OldCameraFrame {
    private OldCameraFrame() {}

    /** One camera's rotation in the old frame, and what both sides held when they last agreed. */
    static final class Frame {
        final Quaternionf old = new Quaternionf();
        private final Quaternionf settledOld = new Quaternionf();
        private final Quaternionf settledReal = new Quaternionf();
        /** Old code wrote the angles or the rotation since the game last turned the camera. */
        private boolean byHand;

        Frame(Quaternionf real) {
            take(real);
        }

        /** The game's field is right: old code sees it from here on, and what it wrote before is gone, as a turn of the camera overwrote it in the old games. */
        void take(Quaternionf real) {
            toOld(real, old);
            settledOld.set(old);
            settledReal.set(real);
            byHand = false;
        }

        /** Brings both sides together: old code's change goes into {@code real}, else a change of the game's field is taken over. */
        void settle(Quaternionf real) {
            if (!old.equals(settledOld)) {
                toReal(old, real);
                settledOld.set(old);
                settledReal.set(real);
                byHand = true;
            } else if (!real.equals(settledReal)) {
                take(real);
            }
        }

        void written() {
            byHand = true;
        }

        boolean byHand() {
            return byHand;
        }
    }

    private static final ConcurrentMap<Camera, Frame> FRAMES = new MapMaker().weakKeys().makeMap();

    /** {@code real * (0, -1, 0, 0)}: exact, only signs and places change. {@code into} may be {@code real}. */
    static Quaternionf toOld(Quaternionf real, Quaternionf into) {
        return into.set(real.z, -real.w, -real.x, real.y);
    }

    /** {@code old * (0, 1, 0, 0)}, the way back of {@link #toOld}. */
    static Quaternionf toReal(Quaternionf old, Quaternionf into) {
        return into.set(-old.z, old.w, old.x, -old.y);
    }

    private static Frame settled(Camera camera) {
        Frame frame = FRAMES.get(camera);
        if (frame == null) {
            frame = FRAMES.computeIfAbsent(camera, c -> new Frame(c.rotation));
        }
        frame.settle(camera.rotation);
        return frame;
    }

    /** Before the game or a native mod reads the field. Costs a lookup; a camera no old code asked about has nothing to settle. */
    public static void settle(Camera camera) {
        Frame frame = FRAMES.get(camera);
        if (frame != null) frame.settle(camera.rotation);
    }

    /** The game has just turned the camera by angles ({@code Camera.setRotation}). */
    public static void turned(Camera camera) {
        Frame frame = FRAMES.get(camera);
        if (frame != null) frame.take(camera.rotation);
    }

    /** Whether the angles old code wrote by hand, or next to a rotation it wrote by hand, turn the level. */
    public static boolean byHand(Camera camera) {
        Frame frame = FRAMES.get(camera);
        if (frame == null) return false;
        frame.settle(camera.rotation);
        return frame.byHand();
    }

    /** The rotation that turns the level: {@code Camera.rotation()}, or what the angles say while old code's own hold. */
    public static Quaternionf view(Camera camera) {
        return byHand(camera) ? ofAngles(camera.yRot, camera.xRot, camera.getRoll()) : camera.rotation();
    }

    /** {@code Camera.setRotation}'s own formula. */
    static Quaternionf ofAngles(float yaw, float pitch, float roll) {
        float radians = (float) (Math.PI / 180.0);
        return new Quaternionf().rotationYXZ((float) Math.PI - yaw * radians, -pitch * radians, -roll * radians);
    }

    // ---- what old code's reads and writes go to (rows of forward/1.20.1/mc-calls.tsv) ---------------------------------------------------------

    /** Reads of the field {@code rotation}, and {@code Camera.rotation()}: the camera's own object, as in the old games. */
    public static Quaternionf rotation(Camera camera) {
        return settled(camera).old;
    }

    public static void setRotation(Camera camera, Quaternionf rotation) {
        Frame frame = settled(camera);
        frame.old.set(rotation);
        frame.settle(camera.rotation);
    }

    public static float xRot(Camera camera) {
        return camera.xRot;
    }

    public static void setXRot(Camera camera, float pitch) {
        settled(camera).written();
        camera.xRot = pitch;
    }

    public static float yRot(Camera camera) {
        return camera.yRot;
    }

    public static void setYRot(Camera camera, float yaw) {
        settled(camera).written();
        camera.yRot = yaw;
    }

    /** Forge's {@code Camera.setAnglesInternal(yaw, pitch)}: the two angles and nothing else. */
    public static void setAngles(Camera camera, float yaw, float pitch) {
        setYRot(camera, yaw);
        setXRot(camera, pitch);
    }
}
