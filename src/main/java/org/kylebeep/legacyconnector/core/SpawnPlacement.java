package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** {@code preparePlayerToSpawn} of the older versions: the entity goes up block by block until it collides with nothing, and stands still. */
public final class SpawnPlacement {
    private SpawnPlacement() {}

    public static void liftToFreeSpace(Entity entity) {
        if (entity == null) return;
        var level = entity.level();
        double y = entity.getY();
        // the older versions started above 0, the bottom of their worlds
        while (y > level.getMinY() && y < (level.getMaxY() + 1)) {
            entity.setPos(entity.getX(), y, entity.getZ());
            if (level.noCollision(entity)) break;
            y += 1.0;
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setXRot(0.0F);
    }
}
