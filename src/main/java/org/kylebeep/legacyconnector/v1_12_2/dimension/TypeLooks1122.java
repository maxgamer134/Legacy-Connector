package org.kylebeep.legacyconnector.v1_12_2.dimension;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.slf4j.LoggerFactory;

/**
 * What a mod's world type says about the sky of its world. 1.12.2's {@code WorldProvider} handed three questions on to the type, in every dimension: the height of the
 * clouds, the horizon, and how fast the fog darkens towards the bottom. Only an answer of the mod's own counts here; the game's types leave today's.
 */
public final class TypeLooks1122 {
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static final Map<String, Boolean> OWN = new ConcurrentHashMap<>();

    private TypeLooks1122() {}

    /** The mod's type of the world {@code level} belongs to; null for the game's types and in another version's or a modern mod's dimension. */
    private static WorldType of(Level level) {
        if (level == null || !WorldType.mcc$anyOfMods()) return null;
        var key = level.dimension();
        if (key != Level.OVERWORLD && key != Level.NETHER && key != Level.END && Dimensions1122.idOf(key.location()) == null) return null;
        try {
            return ofMod(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level).getWorldInfo().getTerrainType());
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static WorldType ofMod(WorldType type) {
        return type == null || type.mcc$owner == null ? null : type;
    }

    private static boolean own(WorldType type, String method, Class<?>... params) {
        String key = type.getClass().getName() + "." + method;
        return !FAILED.contains(key) && OWN.computeIfAbsent(key, k -> LegacyBlockAdapter.overrides(type, method, params));
    }

    public static float cloudHeight(Level level, float current) {
        return Float.isNaN(current) ? current : cloudHeight(of(level), current); // none are drawn there
    }

    static float cloudHeight(WorldType type, float current) {
        if (type == null || !own(type, "getCloudHeight")) return current;
        try {
            return type.getCloudHeight();
        } catch (RuntimeException | LinkageError e) {
            failed(type, "getCloudHeight", e);
            return current;
        }
    }

    public static float voidFogFactor(Level level, float current) {
        return voidFogFactor(of(level), current);
    }

    static float voidFogFactor(WorldType type, float current) {
        if (type == null || !own(type, "voidFadeMagnitude")) return current;
        try {
            return (float) type.voidFadeMagnitude();
        } catch (RuntimeException | LinkageError e) {
            failed(type, "voidFadeMagnitude", e);
            return current;
        }
    }

    /** Null: today's own. */
    static Double horizon(Level level) {
        WorldType type = of(level);
        return type == null ? null : horizon(type, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
    }

    static Double horizon(WorldType type, World world) {
        if (!own(type, "getHorizon", World.class)) return null;
        try {
            return type.getHorizon(world);
        } catch (RuntimeException | LinkageError e) {
            failed(type, "getHorizon", e);
            return null;
        }
    }

    private static void failed(WorldType type, String method, Throwable e) {
        if (FAILED.add(type.getClass().getName() + "." + method)) {
            LoggerFactory.getLogger("LegacyConnector/WorldTypes").warn("World type {}: {} failed; the game's own is used from now on", type.getName(), method, e);
        }
    }
}
