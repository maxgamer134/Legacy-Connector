package org.kylebeep.legacyconnector.core.entity;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Hosted mobs that name a team without being on its list. The old games asked {@code getTeam()} of the mob, and mods answered it
 * from the mob's own data (a mercenary of team BLU), never entering the mob in the scoreboard. In the modern game a mod takes the
 * answer for membership: a preview takes the mob out of {@code getTeam()} while it draws (no name tag) and puts it back, and
 * {@link Scoreboard#removePlayerFromTeam(String, PlayerTeam)} throws for a name that is not on the list. Leaving a team the mob
 * only names has nothing to undo, so it does nothing. Everybody else's names keep the game's rule.
 */
public final class NamedTeams {
    /** The team a hosted mob answered last; the mob keeps it, the caches below hold it weakly. */
    public static final class Named {
        private volatile PlayerTeam team;
    }

    /** The same mob has the same name on both sides of a single player game. */
    private static final Cache<String, Named> CLIENT = CacheBuilder.newBuilder().weakValues().build();
    private static final Cache<String, Named> SERVER = CacheBuilder.newBuilder().weakValues().build();

    private NamedTeams() {}

    /** {@code team} as the hosted mob's own answer to {@code getTeam()}. */
    public static PlayerTeam answered(Entity mob, Named named, PlayerTeam team) {
        return answered(mob.getScoreboardName(), mob.level().isClientSide(), named, team);
    }

    static PlayerTeam answered(String name, boolean client, Named named, PlayerTeam team) {
        named.team = team;
        var names = client ? CLIENT : SERVER;
        if (team != null && names.getIfPresent(name) != named) names.put(name, named);
        return team;
    }

    /** Whether {@code name} is a hosted mob that names {@code team} and is not on its list. */
    public static boolean onlyNamed(Scoreboard scoreboard, String name, PlayerTeam team) {
        return team != null && scoreboard.getPlayersTeam(name) != team && (names(CLIENT, name, team) || names(SERVER, name, team));
    }

    private static boolean names(Cache<String, Named> names, String name, PlayerTeam team) {
        Named named = names.getIfPresent(name);
        return named != null && named.team == team;
    }
}
