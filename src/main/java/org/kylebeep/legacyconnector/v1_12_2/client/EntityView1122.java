package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ICamera;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.phys.AABB;

/**
 * Whether a legacy entity is in the picture, asked as 1.12's {@code RenderManager.shouldRender} did: the renderer's own {@code shouldRender}, or the
 * entity's {@code getRenderBoundingBox} (half a block larger) against the view, unless it says {@code ignoreFrustumCheck}; a leashed one also shows
 * when its holder does. The game's own test is told to let such an entity pass ({@code noCulling}: Sodium and Entity Culling add tests of their own to
 * it), so without this one every legacy entity in range was drawn, also those behind the player.
 */
final class EntityView1122 {
    private EntityView1122() {}

    /** Renderer classes of mods with a {@code shouldRender} of their own. */
    private static final ClassValue<Boolean> OWN_TEST = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return !org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "shouldRender", Entity.class, ICamera.class, double.class, double.class, double.class).getName().startsWith("legacyconnector.");
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether the renderer has a {@code shouldRender} of its own. */
    static boolean ownTest(Render<?> renderer) {
        return renderer != null && OWN_TEST.get(renderer.getClass());
    }

    static boolean inView(Entity legacy, Render<Entity> renderer, Predicate<AABB> visible, double camX, double camY, double camZ) {
        if (ownTest(renderer)) return renderer.shouldRender(legacy, camera(visible), camX, camY, camZ);
        // how a 1.12 entity hides itself (an invisible light helper answers false: its default renderer would draw a white box)
        if (org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(legacy.getClass(), "isInRangeToRender3d", double.class, double.class, double.class)
                && !legacy.isInRangeToRender3d(camX, camY, camZ)) return false;
        if (legacy.ignoreFrustumCheck || visible.test(box(legacy))) return true;
        if (!(legacy instanceof EntityLiving living) || !living.getLeashed()) return false;
        Entity holder = living.getLeashHolder();
        return holder != null && visible.test(modern(holder.getRenderBoundingBox()));
    }

    /** The box 1.12 tested; an entity with an empty one got four blocks around it. */
    private static AABB box(Entity legacy) {
        AxisAlignedBB box = legacy.getRenderBoundingBox().grow(0.5D);
        if (box.hasNaN() || box.getAverageEdgeLength() == 0.0D) {
            double x = Entity.mcc$get$posX(legacy), y = Entity.mcc$get$posY(legacy), z = Entity.mcc$get$posZ(legacy);
            return new AABB(x - 2.0D, y - 2.0D, z - 2.0D, x + 2.0D, y + 2.0D, z + 2.0D);
        }
        return modern(box);
    }

    private static AABB modern(AxisAlignedBB box) {
        return new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    private static ICamera camera(Predicate<AABB> visible) {
        return new ICamera() {
            @Override
            public boolean isBoundingBoxInFrustum(AxisAlignedBB box) {
                return visible.test(modern(box));
            }

            @Override
            public void setPosition(double x, double y, double z) {
                // the game's view already stands at the camera
            }
        };
    }
}
