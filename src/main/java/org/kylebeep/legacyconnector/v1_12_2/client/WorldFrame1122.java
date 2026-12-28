package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.particle.Particle;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Where 1.12.2 had its origin while it drew the world: the view entity's interpolated position, its feet (RenderGlobal.renderEntities, RenderManager.cacheActiveRenderInfo and
 * ParticleManager take {@code lastTickPos + (pos - lastTickPos) * partialTicks}; the camera transform held the eye height and the third-person distance). The place handed to
 * a renderer, the render manager's and the tile entity dispatcher's positions, the particles' and the pose all start there, so a mod that subtracts the player's position itself
 * lands in the same place as one that uses what it is given. The modern pose starts at the camera: relative to it, what such mods drew was an eye height too high.
 */
public final class WorldFrame1122 {
    private WorldFrame1122() {}

    public static Vec3 origin(Camera camera, float partial) {
        Entity viewer = camera.entity();
        return viewer == null ? camera.position() : place(viewer, partial);
    }

    /** The origin of the frame being drawn. */
    public static Vec3 origin(float partial) {
        return origin(Minecraft.getInstance().gameRenderer.getMainCamera(), partial);
    }

    static Vec3 place(Entity entity, float partial) {
        return new Vec3(Mth.lerp(partial, entity.xOld, entity.getX()), Mth.lerp(partial, entity.yOld, entity.getY()), Mth.lerp(partial, entity.zOld, entity.getZ()));
    }

    /** Moves a pose that starts at the camera to the origin. */
    public static void toOrigin(PoseStack pose, Vec3 origin, Vec3 camera) {
        pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
    }

    /** Tells every place a mod reads the origin from. */
    public static void tell(RenderManager manager, Vec3 origin) {
        if (manager != null) {
            manager.setRenderPosition(origin.x, origin.y, origin.z);
            manager.viewerPosX = origin.x;
            manager.viewerPosY = origin.y;
            manager.viewerPosZ = origin.z;
        }
        TileEntityRendererDispatcher.staticPlayerX = origin.x;
        TileEntityRendererDispatcher.staticPlayerY = origin.y;
        TileEntityRendererDispatcher.staticPlayerZ = origin.z;
        Particle.interpPosX = origin.x;
        Particle.interpPosY = origin.y;
        Particle.interpPosZ = origin.z;
    }
}
