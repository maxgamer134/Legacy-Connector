package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/**
 * Implemented by a mod boat item class that overrides 1.20.1's {@code BoatItem.getBoat(level, hit)} (opened by the mod's access transformer): the boat
 * {@code use} places. 1.21.1's {@code getBoat} is private with two more parameters; BoatItemLegacyBoat1201Mixin asks the override.
 */
public interface LegacyBoatSource {
    Boat getBoat(Level level, HitResult hit);
}
