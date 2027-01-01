package org.kylebeep.legacyconnector.core;

import java.util.function.LongConsumer;
import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122;
import org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionTime1710;

/**
 * Who counts a level's time of day when an old mod's provider keeps it. 1.12.2 counted and slept through the provider of every world; 1.7.10's
 * {@code WorldServer.tick} moved the world info's time only, which a dimension besides the overworld did not have, and such a provider counts by itself.
 * The level of the overworld counts itself today, the others do not.
 */
public final class LevelClocks {
    private static final ThreadLocal<Boolean> ITSELF = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private LevelClocks() {}

    /** Writes to the level's own time, past a provider that keeps one: what the world info of the old games held. */
    public static void itself(Runnable write) {
        if (ITSELF.get()) {
            write.run();
            return;
        }
        ITSELF.set(Boolean.TRUE);
        try {
            write.run();
        } finally {
            ITSELF.set(Boolean.FALSE);
        }
    }

    /** {@code setDayTime} of a level: whether a provider took the time. */
    public static boolean set(ServerLevel level, long time) {
        return !ITSELF.get() && (DimensionTime1710.setTime(level, time) || DimensionTime1122.setTime(level, time));
    }

    /** One tick of a level that counts itself, to {@code time}; {@code write} sets the level's. */
    public static void tick(ServerLevel level, long time, LongConsumer write) {
        if (!DimensionTime1122.count(level, time - level.getLevelData().getDayTime())) itself(() -> write.accept(time));
    }

    /** Everyone has slept until {@code morning}; {@code counts}: the level counts itself. */
    public static void slept(ServerLevel level, long morning, boolean counts, LongConsumer write) {
        if (DimensionTime1122.slept(level)) return;
        if (!DimensionTime1710.hasClock(level)) write.accept(morning);
        else if (counts) itself(() -> write.accept(morning));
    }
}
