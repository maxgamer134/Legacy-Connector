package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;

/**
 * A legacy listener that replaces a mob struck by lightning (a villager by a witch) removes the mob and lets the event pass. The game goes on with the removed
 * mob, and its own conversion, which does not ask whether the mob is still there, makes a second one.
 */
public final class StruckByLightning {
    private StruckByLightning() {}

    /**
     * Whether the game's own reaction must be left out: the listeners removed the mob, and the old game made nothing of it then. 1.12.2's pig and villager
     * checked that. 1.7.10 had no villager conversion, and its pig became a zombie pigman even when a listener had removed it, so there the pig goes on
     * ({@code pigGoesOn}). A hosted mob goes on in both: its own code was run in the old game too.
     */
    public static boolean leaveOut(Entity struck, boolean goneBefore, boolean hosted, boolean pigGoesOn) {
        return !goneBefore && struck.isRemoved() && !hosted && !(pigGoesOn && struck instanceof net.minecraft.world.entity.animal.pig.Pig);
    }
}
