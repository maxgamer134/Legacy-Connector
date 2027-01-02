package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;

/**
 * Where the camera's rotation is while the level is drawn. Up to 1.20.4 every pose of the level held it and RenderSystem's model view was the identity; 1.21.1
 * puts it into RenderSystem's model view from the entities to the weather, and the poses of that part hold only what comes after it. The layer hands mods poses
 * that lack what RenderSystem holds, which is right for everything drawn through a buffer source or {@code BufferUploader} (they multiply RenderSystem's in).
 * {@code VertexBuffer.drawWithShader(modelView, projection, shader)} takes the whole model view: a mod that gives it a pose's own matrix needs the rotation in it.
 * Nothing here changes RenderSystem's state.
 */
public final class LevelPose1201 {
    private LevelPose1201() {}

    /**
     * {@code buffer.drawWithShader(pose.last().pose(), projection, shader)} (loader {@code PoseDraw1201Pass}: only calls whose first matrix is a pose's own;
     * a mod that multiplied RenderSystem's model view in keeps its call).
     */
    public static void drawWithShader(VertexBuffer buffer, Matrix4f pose, Matrix4f projection, ShaderInstance shader) {
        buffer.drawWithShader(whole(pose), projection, shader);
    }

    /** The whole model view for a pose's matrix: with the camera's rotation where only RenderSystem holds it, else the matrix itself. */
    public static Matrix4f whole(Matrix4f pose) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null || minecraft.gameRenderer == null) return pose;
        Camera camera = minecraft.gameRenderer.getMainCamera();
        return camera == null ? pose : whole(pose, RenderSystem.getModelViewMatrix(), org.kylebeep.legacyconnector.core.client.OldCameraFrame.view(camera));
    }

    /**
     * RenderSystem's model view is the camera's rotation and nothing else exactly between the level renderer's push and pop of it, and in the first person
     * hand (whose pose starts with its inverse). In an interface it is a shift, in the sky and after the level the identity: 1.20.1 had the same there.
     */
    static Matrix4f whole(Matrix4f pose, Matrix4fc system, Quaternionf camera) {
        Matrix4f view = new Matrix4f().rotation(camera.conjugate(new Quaternionf()));
        return system.equals(view, 1.0E-5F) ? view.mul(pose) : pose;
    }

    /** The pose for a hook or a method that got the level's pose with the rotation in it: {@code modelView} without what RenderSystem holds. */
    public static PoseStack pose(Matrix4f modelView) {
        return pose(modelView, RenderSystem.getModelViewMatrix());
    }

    static PoseStack pose(Matrix4f modelView, Matrix4fc system) {
        PoseStack stack = new PoseStack();
        Matrix4f missing = Math.abs(system.determinant()) < 1.0E-6F ? new Matrix4f(modelView) : new Matrix4f(system).invert().mul(modelView);
        if (!missing.equals(new Matrix4f(), 1.0E-4F)) stack.mulPose(missing);
        return stack;
    }

    /** The way back of {@link #pose(Matrix4f)}: {@code modelView} itself while the pose is the one made from it, else what the changed pose means. */
    static Matrix4f withPose(Matrix4f modelView, Matrix4fc pose, Matrix4fc system) {
        Matrix4f changed = Math.abs(system.determinant()) < 1.0E-6F ? new Matrix4f(pose) : new Matrix4f(system).mul(pose);
        return changed.equals(modelView, 1.0E-4F) ? modelView : changed;
    }

    /**
     * 1.20.1 {@code LevelRenderer.renderClouds(pose, projection, partialTick, x, y, z)} called by a mod: 1.21.1 draws the clouds' buffer with the pose times a
     * separate view matrix and asks RenderSystem for nothing, so the view is what the mod's pose means here.
     */
    public static void renderClouds(LevelRenderer renderer, PoseStack pose, Matrix4f projection, float partialTick, double x, double y, double z) {
        renderer.renderClouds(new PoseStack(), new Matrix4f(whole(pose.last().pose())), projection, partialTick, x, y, z);
    }
}
