package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.Entity;

/** Implemented by a mod entity class that overrides NeoForge 20.2 to 20.4's {@code Entity.getMyRidingOffset(vehicle)}. */
public interface LegacyRidingOffset204 {
    float getMyRidingOffset(Entity vehicle);
}
