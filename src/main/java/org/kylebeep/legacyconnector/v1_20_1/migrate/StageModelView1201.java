package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_20_1.ForgeApiTailClient1201;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The pose of a level stage for a mod that fills the matrices of its own GL programs. Up to 1.20.1 the pose held the camera's rotation and RenderSystem's model
 * view was the identity at every stage; from the entities to the weather 1.21.1 has the rotation in RenderSystem, which a program of the mod knows nothing of.
 * For such a mod (loader {@code RawPose1201Pass}) both are as they were from its question for the pose to the end of its listener: what it draws through the
 * game's buffers meanwhile gets the rotation from the pose, once. The buffers are drawn before and after, so nobody's vertices meet the other's model view.
 * Render thread only.
 */
public final class StageModelView1201 {
    private StageModelView1201() {}

    /** The stage whose translated listener is running, and the pose it got here (null: it has not asked, or RenderSystem holds nothing). */
    private static RenderLevelStageEvent running;
    private static PoseStack whole;

    /** Draws what waits in the game's buffers (replaced in unit tests, which have no game). */
    static Runnable flush = () -> Minecraft.getInstance().renderBuffers().bufferSource().endBatch();

    /** Before a translated listener: what {@link #leave} takes back (a listener may post a stage itself). */
    public static Object[] enter(PoseStack pose, Integer depth, RenderLevelStageEvent event) {
        Object[] state = {pose, depth, running, whole};
        running = event;
        whole = null;
        return state;
    }

    /** After it, whether it returned or threw. */
    public static void leave(Object[] state) {
        PoseStack changed = whole;
        running = (RenderLevelStageEvent) state[2];
        whole = (PoseStack) state[3];
        if (changed == null) return;
        try {
            flush.run();
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** {@code event.getPoseStack()} in a jar that uploads matrices itself. */
    public static PoseStack pose(RenderLevelStageEvent event) {
        PoseStack pose = ForgeApiTailClient1201.levelStagePose(event);
        if (event != running) return pose; // kept past its listener: nothing would put the model view back
        if (whole != null) return whole;
        Matrix4f system = RenderSystem.getModelViewMatrix();
        if (system.equals(new Matrix4f(), 1.0E-6F)) return pose;
        PoseStack with = new PoseStack();
        with.mulPose(new Matrix4f(system).mul(pose.last().pose()));
        flush.run();
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        return whole = with;
    }
}
