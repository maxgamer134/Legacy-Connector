package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * 1.20.1's {@code Entity.getPortalWaitTime()}: the ticks an entity stands in a nether portal before it travels (players 80, 1 in creative; other
 * entities at once). 1.21 moved the answer to {@code NetherPortalBlock.getPortalTransitionTime(level, entity)} (two game rules for players, 0 for the
 * rest). The layer puts the method back on {@code Entity} and {@code Player} ({@code EntityPortalWaitMixin}, {@code PlayerPortalWaitMixin}; their
 * answer is 1.21.1's), so a mod's override or its mixin of the method still has a method to change, and the portal asks it ({@code
 * NetherPortalWaitMixin}). Not {@code getDimensionChangingDelay}: that is the cooldown after travelling (300 ticks, 10 for players).
 */
public final class PortalWait1201 {
    private PortalWait1201() {
    }

    /** The put-back method, implemented on every entity by the layer's mixin. */
    public interface Waits {
        int getPortalWaitTime();
    }

    /** A call of {@code entity.getPortalWaitTime()} (call table): the entity's own answer, a mod's override included. */
    public static int waitTime(Entity entity) {
        return ((Waits) entity).getPortalWaitTime();
    }

    /** A super call of {@code getPortalWaitTime()} from a mod's override: what Minecraft's own classes answer. */
    public static int base(Entity entity) {
        return vanilla(entity, entity.level() instanceof ServerLevel level ? level : null);
    }

    /** 1.21.1's nether portal transition time for {@code entity} ({@code NetherPortalBlock.getPortalTransitionTime}); without a server level, 1.20.1's. */
    public static int vanilla(Entity entity, ServerLevel level) {
        if (!(entity instanceof Player player)) return 0;
        boolean creative = player.getAbilities().invulnerable;
        if (level == null) return creative ? 1 : 80;
        return Math.max(1, org.kylebeep.legacyconnector.core.OldRules.of(level).get(creative ? GameRules.RULE_PLAYERS_NETHER_PORTAL_CREATIVE_DELAY : GameRules.RULE_PLAYERS_NETHER_PORTAL_DEFAULT_DELAY));
    }
}
