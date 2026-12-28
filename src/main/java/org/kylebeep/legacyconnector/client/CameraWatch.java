package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A camera no picture can be drawn from: a mod's number (a field of view, an angle, an eye height, a movement) that is NaN, infinite or zero ends up in the
 * view or projection matrix. The world is black then, and the game's search for a frustum around the camera ({@code Frustum.offsetToFullyIncludeCameraCube})
 * never ends, both without an error. This names the number in the log, once per kind, and lets that search end.
 */
public final class CameraWatch {
    private CameraWatch() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Camera");
    /** The search moves 4 blocks a step; a usable camera needs a handful of steps, a spyglass some dozens. */
    public static final int MAX_STEPS = 4096;

    private static boolean searchReported;
    private static boolean matrixReported;

    /** Whether the frustum search has to stop: {@code step} steps were taken without an end. Reports the first time. */
    public static boolean endless(int step, Matrix4fc frustum, double x, double y, double z) {
        if (step < MAX_STEPS) return false;
        if (!searchReported) {
            searchReported = true;
            LOG.error("The camera has no usable view (culling frustum not found after {} steps, now at {} {} {}); the search was ended, the world may be black. "
                    + "Culling matrix:\n{}\n{}", step, x, y, z, frustum, describe());
        }
        return true;
    }

    /** The matrices the level is about to be drawn with: reports the first that no picture can come from. */
    public static void drawing(Matrix4fc view, Matrix4fc projection) {
        if (matrixReported || usable(view) && usable(projection)) return;
        matrixReported = true;
        LOG.error("The level is drawn with an unusable camera, the world is black. View:\n{}\nProjection:\n{}\n{}", view, projection, describe());
    }

    /** Finite, and not flat: a matrix that maps the world onto nothing has the determinant 0. */
    static boolean usable(Matrix4fc m) {
        float determinant = m.determinant();
        return m.isFinite() && Float.isFinite(determinant) && determinant != 0.0F;
    }

    /** What the camera is made of now, one value per line (also for scenarios: {@code Java.type(...CameraWatch).describe()}). */
    public static String describe() {
        StringBuilder out = new StringBuilder();
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        line(out, "camera position", () -> camera.position());
        line(out, "camera pitch, yaw, roll", () -> camera.xRot() + ", " + camera.yRot() + ", " + camera.getRoll());
        line(out, "camera rotation", () -> camera.rotation());
        line(out, "camera eye height, before", () -> camera.eyeHeight + ", " + camera.eyeHeightOld);
        line(out, "partial tick of the camera, of the timer", () -> camera.getPartialTickTime() + ", " + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        line(out, "field of view: setting, with it, without", () -> mc.options.fov().get() + ", "
                + mc.gameRenderer.getFov(camera, camera.getPartialTickTime(), true) + ", " + mc.gameRenderer.getFov(camera, camera.getPartialTickTime(), false));
        line(out, "projection for 70 degrees", () -> "\n" + mc.gameRenderer.getProjectionMatrix(70.0));
        line(out, "far plane", () -> mc.gameRenderer.getDepthFar());
        line(out, "window, main target", () -> mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", "
                + mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
        line(out, "model view matrix", () -> "\n" + new Matrix4f(RenderSystem.getModelViewMatrix()));
        line(out, "shader colour", () -> java.util.Arrays.toString(RenderSystem.getShaderColor()));
        line(out, "fog start, end, colour", () -> RenderSystem.getShaderFogStart() + ", " + RenderSystem.getShaderFogEnd() + ", "
                + java.util.Arrays.toString(RenderSystem.getShaderFogColor()));
        var player = mc.player;
        if (player == null) return out.toString();
        line(out, "player position, before", () -> player.position() + ", " + new Vec3(player.xo, player.yo, player.zo));
        line(out, "player pitch, yaw, before", () -> player.getXRot() + ", " + player.getYRot() + ", " + player.xRotO + ", " + player.yRotO);
        line(out, "player movement", () -> player.getDeltaMovement());
        line(out, "player size, eye height", () -> player.getBbWidth() + " x " + player.getBbHeight() + ", " + player.getEyeHeight());
        line(out, "player bob, before, walked, before", () -> player.bob + ", " + player.oBob + ", " + player.walkDist + ", " + player.walkDistO);
        line(out, "player hurt time, duration, direction", () -> player.hurtTime + ", " + player.hurtDuration + ", " + player.getHurtDir());
        line(out, "player speed: attribute, walking, view modifier", () -> player.getAttributeValue(Attributes.MOVEMENT_SPEED) + ", "
                + player.getAbilities().getWalkingSpeed() + ", " + player.getFieldOfViewModifier());
        return out.toString();
    }

    private static void line(StringBuilder out, String name, java.util.function.Supplier<Object> value) {
        out.append("  ").append(name).append(": ");
        try {
            out.append(value.get());
        } catch (RuntimeException | LinkageError e) {
            out.append(e);
        }
        out.append('\n');
    }
}
