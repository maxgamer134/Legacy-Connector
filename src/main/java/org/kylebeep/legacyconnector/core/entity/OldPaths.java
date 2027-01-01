package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.world.level.pathfinder.Path;

/**
 * What the old game's path search answered when no step brings the mob closer: nothing. Since 1.14 it answers a path of the one point the mob stands on,
 * so a mob that is shut in counted as walking and its tasks never came to what they do without a way (a pet teleports to its owner).
 */
public final class OldPaths {
    private OldPaths() {}

    /** Beta to 1.7.10: a mob that stands on its target has a path, of that point. */
    public static Path orNone(Path path) {
        return path == null || path.getNodeCount() < 2 && !path.canReach() ? null : path;
    }

    /** 1.8 to 1.13.2: none then either. */
    public static Path orNoneThere(Path path) {
        return path == null || path.getNodeCount() < 2 ? null : path;
    }
}
