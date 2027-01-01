package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import net.minecraft.world.level.WorldGenLevel;
import org.slf4j.LoggerFactory;

/**
 * The seed a chunk's generators start from. Forge asked {@code World.getSeed()} for every chunk, which asks the dimension's own provider. It may answer
 * something else for the next chunk, so nothing is kept here.
 */
public final class DimensionSeed {
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private DimensionSeed() {}

    /** What {@code own} answers; the level's seed when it fails (said once for each kind of failure), so the chunk is still made. */
    public static long of(WorldGenLevel level, LongSupplier own) {
        try {
            return own.getAsLong();
        } catch (RuntimeException | LinkageError e) {
            var at = level.getLevel() == null ? null : level.getLevel().dimension().location();
            if (TOLD.size() < 100 && TOLD.add(at + " " + e.getClass().getName())) {
                LoggerFactory.getLogger("LegacyConnector/WorldGen").warn("The seed of {} could not be asked from its provider: its generators get the world's", at, e);
            }
            return level.getSeed();
        }
    }
}
