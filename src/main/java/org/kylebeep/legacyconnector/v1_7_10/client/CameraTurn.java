package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * {@code EntityRenderer.orientCamera} of the old games: turns the matrix by the camera, for code that set up a projection and an empty model-view of its
 * own (a sky drawn with another far plane). The turn is the modern camera's, with what mods' CameraSetup handlers and the view behind or before the
 * player made of it. The old games also moved the matrix from the eye to the feet of the viewer, where their world was drawn from; here legacy code
 * draws from the camera, so it stays there.
 */
public final class CameraTurn {
    private CameraTurn() {
    }

    /** Under the game's own projection the camera is in the game's model-view already, and nothing is done. */
    public static void apply() {
        // the render context empties the game's model-view while a legacy projection is in force
        if (!RenderSystem.isOnRenderThread() || !RenderSystem.getModelViewMatrix().equals(new Matrix4f(), 1.0E-6F)) return;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        apply(camera.getRoll(), camera.getXRot(), camera.getYRot());
    }

    static void apply(float roll, float pitch, float yaw) {
        RenderContext.rotate(roll, 0.0F, 0.0F, 1.0F);
        RenderContext.rotate(pitch, 1.0F, 0.0F, 0.0F);
        RenderContext.rotate(yaw + 180.0F, 0.0F, 1.0F, 0.0F);
    }
}
