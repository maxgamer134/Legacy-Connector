package org.kylebeep.legacyconnector.v1_12_2.dimension;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.slf4j.LoggerFactory;

/** What the 1.12.2 game asked a dimension's provider about while it drew maps and the sky; null answers leave the game's own. */
public final class DimensionLooks1122 {
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static final Map<Class<?>, Boolean> OWN_HORIZON = new ConcurrentHashMap<>();

    private DimensionLooks1122() {}

    /** The provider of a mod; null for a dimension that has the game's. */
    private static WorldProvider provider(Level level) {
        return !Dimensions1122.ofAMod(level) ? null : World.mcc$get$provider(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
    }

    /** {@code shouldMapSpin}: whether a map's marker for this entity turns at random, by default in every dimension with a negative number. */
    public static Boolean mapSpin(Level level, String entity, double x, double z, double rotation) {
        try {
            WorldProvider p = provider(level);
            return p == null ? null : spins(p, entity, x, z, rotation);
        } catch (RuntimeException | LinkageError e) {
            return failed(level, "shouldMapSpin", e);
        }
    }

    static Boolean spins(WorldProvider p, String entity, double x, double z, double rotation) {
        return p.shouldMapSpin(entity, x, z, rotation);
    }

    /** {@code getHorizon}: the height below which the sky's lower half is dark, when the provider or else the world's type has its own. */
    public static Double horizon(Level level) {
        try {
            WorldProvider p = provider(level);
            Double own = p == null ? null : ownHorizon(p);
            return own != null ? own : TypeLooks1122.horizon(level);
        } catch (RuntimeException | LinkageError e) {
            return failed(level, "getHorizon", e);
        }
    }

    static Double ownHorizon(WorldProvider p) {
        return OWN_HORIZON.computeIfAbsent(p.getClass(), c -> LegacyBlockAdapter.overrides(p, "getHorizon")) ? p.getHorizon() : null;
    }

    private static <T> T failed(Level level, String what, Throwable e) {
        if (FAILED.add(level.dimension().location() + what)) {
            LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("1.12.2 dimension {} failed in {}", level.dimension().location(), what, e);
        }
        return null;
    }
}
