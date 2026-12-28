package org.kylebeep.legacyconnector.v1_13_2.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.client.WorldLastCount;
import org.kylebeep.legacyconnector.client.WorldLastDepth;
import org.kylebeep.legacyconnector.v1_14_4.client.RenderWorldLast1144;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Draw1144;
import org.kylebeep.legacyconnector.v1_20_1.ZombieAid1201;

/**
 * Forge 25's {@code RenderWorldLastEvent} (1.13.2). As in 1.14.4 the camera's rotation was in the GL model-view ({@link RenderWorldLast1144}), but the view
 * entity's feet were its origin: 1.13 moved the world down by the eye height (and back by the third-person distance) in GL as well. Handlers subtract the
 * player's interpolated position or {@code TileEntityRendererDispatcher.staticPlayerX}, the same place then; from the camera what they drew floated an eye
 * height too high. Both the matrix and those fields have the feet as their origin while the handlers run.
 */
public class RenderWorldLast1132 extends Event {
    private final LevelRenderer context;
    private final float partialTicks;

    public RenderWorldLast1132(LevelRenderer context, float partialTicks) {
        this.context = context;
        this.partialTicks = partialTicks;
    }

    public LevelRenderer getContext() {
        return context;
    }

    public float getPartialTicks() {
        return partialTicks;
    }

    /** Called at the end of the level ({@code AFTER_LEVEL}). */
    public static void post(RenderLevelStageEvent e, float partialTicks) {
        if (!heard()) return;
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        Vec3 camera = e.getCamera().position();
        Vec3 feet = viewer != null ? new Vec3(Mth.lerp(partialTicks, viewer.xOld, viewer.getX()), Mth.lerp(partialTicks, viewer.yOld, viewer.getY()),
                Mth.lerp(partialTicks, viewer.zOld, viewer.getZ())) : camera;
        WorldLastDepth.draw(() -> RenderWorldLast1144.atEnd(fromFeet(e.getModelViewMatrix(), camera, feet), () -> Draw1144.seenFrom(feet,
                () -> WorldLastCount.during(() -> NeoForge.EVENT_BUS.post(new RenderWorldLast1132(e.getLevelRenderer(), partialTicks))))));
    }

    /** Whether a mod listens to the event (without one nothing is posted and no depth is copied). */
    public static boolean heard() {
        return ZombieAid1201.Listeners.any(NeoForge.EVENT_BUS, RenderWorldLast1132.class);
    }

    /** The camera's rotation for places given from the feet instead of the camera. */
    static Matrix4f fromFeet(Matrix4f rotation, Vec3 camera, Vec3 feet) {
        return new Matrix4f(rotation).translate((float) (feet.x - camera.x), (float) (feet.y - camera.y), (float) (feet.z - camera.z));
    }
}
