package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;
import org.kylebeep.legacyconnector.core.drive.Drive;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.LoggerFactory;

/**
 * Entities of old mods whose every tick fails on the server. Such an entity stands still for the rest of the session: it stays in the world, is saved with what
 * it has, and is tried again at the next start, when a setting or a mod it misses may be there. Removing it would take along what it carries.
 */
public final class StoppedTicks {
    /** So many server ticks in a row have to fail. */
    public static final int FAILURES = 200;
    /** A shot that stands still goes after as many ticks as the game's own arrow: nobody gets it back, and each new one would stay for good. */
    public static final int SHOT = 1200;
    private static final int LISTED = 10;

    private static final Set<UUID> STOPPED = ConcurrentHashMap.newKeySet();
    private static final Map<Class<?>, Integer> SAID = new ConcurrentHashMap<>();
    static {
        WorldStateReset.onServerStopped(() -> {
            STOPPED.clear();
            SAID.clear();
        });
    }

    private StoppedTicks() {}

    /**
     * A tick of {@code host} failed on the server.
     *
     * @param consecutive how many in a row by now
     * @return whether it ticks no more; at once for one that was stopped in this session and has been loaded again since
     */
    public static boolean failed(Entity host, Class<?> legacy, Throwable error, int consecutive) {
        // under the test driver it goes at once: one that throws every tick fills the log's counts and hides what else fails
        if (Drive.guards()) {
            host.discard();
            return true;
        }
        if (STOPPED.contains(host.getUUID())) return true;
        if (consecutive < FAILURES) return false;
        STOPPED.add(host.getUUID());
        String mod = DegradedOwners.of(legacy), kind = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType())),
                place = host.blockPosition().toShortString() + " in " + host.level().dimension().location();
        int said = SAID.merge(legacy, 1, Integer::sum);
        if (said <= LISTED) {
            LoggerFactory.getLogger("LegacyConnector/Entities").warn("{} of {} ({}) at {} failed {} ticks in a row: it stands still until the next start of the world. It is not removed"
                    + " and stays saved{}", kind, mod, legacy.getName(), place, consecutive, said == LISTED ? "; more of this kind are not listed" : "", error);
        }
        LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, "entity " + kind + " " + legacy.getName(),
                "every tick fails, so it stands still until the next start; it stays in the world and is saved. First one at " + place + ": " + error);
        return true;
    }
}
