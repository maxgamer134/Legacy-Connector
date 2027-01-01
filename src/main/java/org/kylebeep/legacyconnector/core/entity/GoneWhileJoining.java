package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.world.entity.Entity;

/**
 * An entity that a listener removes while it joins the world: a mod puts an entity of its own in its place and kills the first one, without cancelling the
 * event. {@code World.spawnEntity} of 1.7.10 and 1.12.2 looks only at the event's cancelling: it took the dead entity into its list and answered true, and
 * {@code World.updateEntities} threw it out before its first tick. Today's game never looks at a removed entity again: added all the same, it stayed for the
 * players to see, and nobody could touch it, until its chunk was unloaded. It is not added, and the answer stays "added", as it was: a caller told "not
 * added" would keep what it has just put into the world.
 */
public final class GoneWhileJoining {
    private GoneWhileJoining() {}

    /** Whether {@code joining}, for which the join event was posted and not cancelled, is already gone. */
    public static boolean test(Object joining) {
        return joining instanceof Entity entity && entity.isRemoved();
    }
}
