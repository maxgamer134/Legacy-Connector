package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import org.kylebeep.legacyconnector.mixin.ServerLevelSleepStatusAccess;

/**
 * 1.16's {@code ServerLevel.allPlayersSleeping}: the flag {@code updateSleepingPlayerList} set and {@code tick} skipped the night by. 1.17 counts the
 * sleepers ({@code SleepStatus}) and compares them with a game rule each tick. The field reads as that comparison; a mod that writes another value
 * (one that skips the night itself, for a share of the players) decides until it writes again, which it does each time the sleepers are counted.
 */
public final class SleepFlag1165 {
    private static final Map<ServerLevel, Boolean> WRITTEN = Collections.synchronizedMap(new WeakHashMap<>());

    private SleepFlag1165() {}

    public static boolean allPlayersSleeping(ServerLevel level) {
        return ((ServerLevelSleepStatusAccess) level).legacyconnector$sleepStatus()
                .areEnoughSleeping(org.kylebeep.legacyconnector.core.OldRules.of(level).get(GameRules.PLAYERS_SLEEPING_PERCENTAGE));
    }

    public static void setAllPlayersSleeping(ServerLevel level, boolean sleeping) {
        if (sleeping == allPlayersSleeping(level)) WRITTEN.remove(level);
        else WRITTEN.put(level, sleeping);
    }

    /** The game's own answer, or the one a mod wrote. */
    public static boolean apply(ServerLevel level, boolean enough) {
        if (WRITTEN.isEmpty()) return enough;
        Boolean written = WRITTEN.get(level);
        return written == null ? enough : written;
    }
}
