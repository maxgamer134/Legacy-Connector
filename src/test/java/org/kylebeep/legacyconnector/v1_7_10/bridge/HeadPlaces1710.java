package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.world.entity.player.Player;

/** The 1.7.10 places the table of head hooks asks, without a player, a mob or a screen. */
public final class HeadPlaces1710 {
    private HeadPlaces1710() {}

    public static Boolean staysAsleep(Player.BedSleepingProblem problem, boolean stays) {
        return CoremodSites.staysAsleep(problem, stays, null);
    }

    public static void askBed(net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent event) {
        CoremodSites.askBed(event);
    }

    public static boolean turnsOn() {
        return CoremodSitesWorld.turnsOn(null, null, 1);
    }
}
