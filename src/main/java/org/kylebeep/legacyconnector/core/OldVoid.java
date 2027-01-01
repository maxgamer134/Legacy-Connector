package org.kylebeep.legacyconnector.core;

/**
 * Where a hosted legacy entity has fallen out of the world. {@code Entity.onEntityUpdate} (1.7.10 to 1.12.2) told an entity at every tick below y -64, 64
 * blocks under a world that began at 0. The game now counts those 64 blocks from the floor of each dimension: an overworld from -64 up told a mod's entity
 * at -128 only, and one that comes back by itself from below -64 fell on. Land goes down to the floor today, so a dimension whose floor is lower than -64
 * tells below its floor.
 */
public final class OldVoid {
    private OldVoid() {}

    private static final int BELOW = -64;

    /** Whether an entity at this height is out of a world that begins at {@code floor}. */
    public static boolean below(double y, int floor) {
        return y < Math.min(BELOW, floor);
    }
}
