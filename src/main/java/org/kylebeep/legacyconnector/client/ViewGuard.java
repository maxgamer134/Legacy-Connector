package org.kylebeep.legacyconnector.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The numbers a frame is seen through, after every mod's hook had its say: the field of view, the projection and the camera's rotation. One that is not
 * a number (or a projection that flattens everything) draws a black picture without any message, and 1.18+ then never leaves
 * {@code Frustum.offsetToFullyIncludeCameraCube} ({@link CameraWatch} ends that search and tells every number); the old game had no such loop. The game's own value
 * stands in for a broken one, and the log says once per kind what was wrong and with which inputs. Good values pass unchanged.
 */
public final class ViewGuard {
    private ViewGuard() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ViewGuard");
    private static boolean fovTold, projectionTold, rotationTold;
    private static int broken;

    /** Broken values replaced so far (client scenarios). */
    public static int broken() {
        return broken;
    }

    public static boolean usableFov(double fov) {
        return fov > 0.0 && fov < 180.0; // false for NaN
    }

    /** Whether the projection is finite and keeps all three directions apart. */
    public static boolean usable(Matrix4f m) {
        if (m == null || !m.isFinite()) return false;
        float d = m.determinant();
        return Float.isFinite(d) && d != 0.0F;
    }

    public static double fov(double answered, double setting, float zoomed, float zoomedBefore) {
        if (usableFov(answered)) return answered;
        // before the player's first tick the factor is 0. The game looks for what is in view with at least the setting; an old mod's own projection
        // (1.16.5's getProjectionMatrix asked the camera itself) asks for the angle again and would search a view of no width for ever
        if (answered == 0.0 && zoomed == 0.0F && zoomedBefore == 0.0F) return setting;
        broken++;
        if (!fovTold) {
            fovTold = true;
            LOG.warn("The field of view came out as {} (setting {}, the player's factor {} after {}): the setting is used", answered, setting, zoomed, zoomedBefore);
        }
        return setting;
    }

    public static Matrix4f projection(Matrix4f answered, double fov, double setting, float zoom, float far) {
        if (usable(answered)) return answered;
        broken++;
        var mc = Minecraft.getInstance();
        int w = Math.max(1, mc.getWindow().getWidth()), h = Math.max(1, mc.getWindow().getHeight());
        if (!projectionTold) {
            projectionTold = true;
            var t = mc.getMainRenderTarget();
            LOG.warn("The projection of the frame is unusable: field of view {} (setting {}), zoom {}, far {}, window {}x{}, target {}x{} (view {}x{}), matrix {}. The game's own is used",
                    fov, setting, zoom, far, w, h, t.width, t.height, t.viewWidth, t.viewHeight, String.valueOf(answered).replace('\n', ' '));
        }
        return own(fov, setting, w, h, far);
    }

    static Matrix4f own(double fov, double setting, int width, int height, float far) {
        double angle = usableFov(fov) ? fov : usableFov(setting) ? setting : 70.0;
        return new Matrix4f().perspective((float) Math.toRadians(angle), (float) width / height, 0.05F, far > 0.05F && Float.isFinite(far) ? far : 1024.0F);
    }

    /** Whether the camera's angles are numbers; says which is not. */
    public static boolean usableAngles(float yaw, float pitch, float roll, Camera camera) {
        if (Float.isFinite(yaw) && Float.isFinite(pitch) && Float.isFinite(roll)) return true;
        broken++;
        if (!rotationTold) {
            rotationTold = true;
            LOG.warn("The camera's angles are no numbers: yaw {}, pitch {}, roll {}, at {}. A broken angle counts as 0", yaw, pitch, roll, camera.position());
        }
        return false;
    }

    public static float angle(float angle) {
        return Float.isFinite(angle) ? angle : 0.0F;
    }

    private static boolean bobTold;

    /** The walk bob of a player: a movement that was no number stays in it, while the position is mended by the server. */
    public static void walkBob(net.minecraft.world.entity.player.Player player) {
        if (Float.isFinite(player.bob) && Float.isFinite(player.oBob) && Float.isFinite(player.walkDist) && Float.isFinite(player.walkDistO)) return;
        broken++;
        if (!bobTold) {
            bobTold = true;
            LOG.warn("The walk bob of the view is no number: bob {} after {}, walked {} after {}, movement {}. It starts anew", player.bob, player.oBob, player.walkDist,
                    player.walkDistO, player.getDeltaMovement());
        }
        player.bob = angle(player.bob);
        player.oBob = angle(player.oBob);
        player.walkDist = angle(player.walkDist);
        player.walkDistO = angle(player.walkDistO);
    }
}
