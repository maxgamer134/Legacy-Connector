package org.kylebeep.legacyconnector.v1_7_10.dimension;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelTimeAccess;

/**
 * 1.7.10's time of a world, for the modern level that hosts it.
 *
 * <ul>
 *   <li>A world's time came from its {@code worldInfo}, which mods replace by reflection: LOTR installs a {@code LOTRWorldInfo} on its
 *   dimensions that runs LOTR's own clock. The server sent each world's own {@code getWorldTime()} to the players in it
 *   ({@code S03PacketTimeUpdate}). Here the modern {@code ServerLevel.getDayTime()} answers that clock, which also syncs it to clients.</li>
 *   <li>The sun's angle and the moon phase came from the provider: {@code provider.calculateCelestialAngle(worldTime, partial)},
 *   {@code provider.getMoonPhase(worldTime)}. LOTR's Middle-earth day is 48000 ticks and its moon follows the Shire date. A legacy
 *   dimension whose provider overrides either one gets it for the modern level's {@code getTimeOfDay} / {@code getMoonPhase}, on both
 *   sides, so the sky, sky light, night mobs and beds agree with the mod.</li>
 *   <li>A provider may keep the time itself (Mystcraft's ages): {@code World.getWorldTime} and {@code setWorldTime} are its own then, on both sides.</li>
 *   <li>Sleeping through the night ended with {@code provider.resetRainAndThunder()} (LOTR advances its clock to the morning there).</li>
 * </ul>
 */
public final class DimensionTime1710 {
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<ResourceKey<Level>, Boolean> LEGACY = new ConcurrentHashMap<>();

    /** Per provider class: overrides calculateCelestialAngle, getMoonPhase, resetRainAndThunder, setAllowedSpawnTypes, canDoLightning, canDoRainSnowIce, getSunBrightnessFactor, canBlockFreeze, canSnowAt, getWorldTime, setWorldTime. */
    private static final ClassValue<boolean[]> OVERRIDES = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            return new boolean[] {declares(type, "calculateCelestialAngle", long.class, float.class), declares(type, "getMoonPhase", long.class),
                    declares(type, "resetRainAndThunder"), declares(type, "setAllowedSpawnTypes", boolean.class, boolean.class),
                    declares(type, "canDoLightning", legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.class),
                    declares(type, "canDoRainSnowIce", legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.class),
                    declares(type, "getSunBrightnessFactor", float.class),
                    declares(type, "canBlockFreeze", int.class, int.class, int.class, boolean.class), declares(type, "canSnowAt", int.class, int.class, int.class, boolean.class),
                    declares(type, "getWorldTime"), declares(type, "setWorldTime", long.class)};
        }
    };

    private static final java.util.Set<String> HOOK_FAILURES = ConcurrentHashMap.newKeySet();

    private DimensionTime1710() {}

    /** Whether a provider class (below the shim's own WorldProvider) declares this method. */
    static boolean declares(Class<?> type, String name, Class<?>... params) {
        for (Class<?> k = type; k != null && k != WorldProvider.class && k != Object.class; k = k.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, name, params)) return true;
        }
        return false;
    }

    public static boolean overridesCelestialAngle(WorldProvider provider) {
        return provider != null && OVERRIDES.get(provider.getClass())[0];
    }

    public static boolean overridesMoonPhase(WorldProvider provider) {
        return provider != null && OVERRIDES.get(provider.getClass())[1];
    }

    /** The provider's angle for this time, or the modern one when it keeps vanilla's or fails. */
    static float celestialAngle(WorldProvider provider, long worldTime, float partialTick, float nativeAngle) {
        if (!overridesCelestialAngle(provider)) return nativeAngle;
        float angle = provider.calculateCelestialAngle(worldTime, partialTick);
        return Float.isFinite(angle) ? angle : nativeAngle;
    }

    static int moonPhase(WorldProvider provider, long worldTime, int nativePhase) {
        if (!overridesMoonPhase(provider)) return nativePhase;
        return Math.floorMod(provider.getMoonPhase(worldTime), 8);
    }

    private static boolean legacyDimension(Level level) {
        if (level.dimension() == Level.OVERWORLD) return ReplacedOverworld.provider() != null; // the next world of the session may have the game's again
        if (level.dimension() == Level.NETHER) return ReplacedNether.provider() != null;
        return LEGACY.computeIfAbsent(level.dimension(), key -> LegacyDimensions.idOf(key.location()) != null);
    }

    /** The legacy view a level already has (only a level legacy code reached can carry a mod's world info), or null. */
    private static World view(Level level) {
        if (org.kylebeep.legacyconnector.core.perf.Perf.WORLD_VIEW_CACHE) {
            return ((org.kylebeep.legacyconnector.core.perf.LegacySlot) level).legacyconnector$slot1710() instanceof World w ? w : null;
        }
        return legacyDimension(level) ? World.mcc$wrap(level) : null;
    }

    /** {@code Level.getDayTime()} of a server level: the clock of a mod's world info, as 1.7.10's {@code getWorldTime} read it. */
    public static long dayTime(Level level, long nativeTime) {
        if (level.isClientSide() || ACTIVE.get()) return nativeTime;
        World view = view(level);
        boolean legacy = legacyDimension(level);
        if (view == null && !legacy) return nativeTime;
        ACTIVE.set(Boolean.TRUE);
        try {
            WorldProvider provider = legacy ? clock(level, 9) : null;
            if (provider != null) return provider.getWorldTime();
            return view == null ? nativeTime : view.mcc$modWorldTime(nativeTime);
        } catch (RuntimeException | LinkageError e) {
            return nativeTime;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /** The provider of a mod dimension that keeps the world's time itself (Forge asked it: {@code World.getWorldTime} and {@code setWorldTime}), else null. */
    private static WorldProvider clock(Level level, int hook) {
        if (!legacyDimension(level)) return null;
        WorldProvider provider = provider(level, World.mcc$wrap(level));
        return provider != null && OVERRIDES.get(provider.getClass())[hook] ? provider : null;
    }

    /** Whether the provider keeps the world's time itself. */
    public static boolean keepsTime(WorldProvider provider) {
        return provider != null && OVERRIDES.get(provider.getClass())[10];
    }

    /** Sets the time of a dimension that keeps it itself (a command, or what the server sent this client); false when it does not. */
    public static boolean setTime(Level level, long time) {
        if (ACTIVE.get()) return false;
        ACTIVE.set(Boolean.TRUE);
        try {
            WorldProvider provider = clock(level, 10);
            if (provider == null) return false;
            provider.setWorldTime(time);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /**
     * Whether a night slept through leaves this dimension's time alone: 1.7.10's {@code WorldServer.tick} counted and moved the time of the world info
     * only, so a provider with a clock does both itself (Mystcraft in {@code updateWeather}).
     */
    public static boolean slept(Level level) {
        if (ACTIVE.get()) return false;
        ACTIVE.set(Boolean.TRUE);
        try {
            return clock(level, 10) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    private static WorldProvider provider(Level level, World view) {
        return legacyDimension(level) ? World.mcc$get$provider(view) : null;
    }

    /** {@code getTimeOfDay}: the provider's celestial angle for the world's time. */
    public static float timeOfDay(LevelTimeAccess access, float partialTick, float nativeAngle) {
        if (ACTIVE.get() || !(access instanceof Level level) || !legacyDimension(level)) return nativeAngle;
        ACTIVE.set(Boolean.TRUE);
        try {
            World view = World.mcc$wrap(level);
            return celestialAngle(provider(level, view), view.getWorldTime(), partialTick, nativeAngle);
        } catch (RuntimeException | LinkageError e) {
            return nativeAngle;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /** {@code getMoonPhase}: the provider's moon phase for the world's time. */
    public static int moonPhase(LevelTimeAccess access, int nativePhase) {
        if (ACTIVE.get() || !(access instanceof Level level) || !legacyDimension(level)) return nativePhase;
        ACTIVE.set(Boolean.TRUE);
        try {
            World view = World.mcc$wrap(level);
            return moonPhase(provider(level, view), view.getWorldTime(), nativePhase);
        } catch (RuntimeException | LinkageError e) {
            return nativePhase;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /** {@code Level.updateSkyBrightness}: how much darker than full daylight a dimension is whose provider answers Forge's {@code getSunBrightnessFactor} itself. */
    public static int skyDarken(Level level, int nativeDarken) {
        if (!legacyDimension(level)) return nativeDarken;
        try {
            WorldProvider provider = provider(level, World.mcc$wrap(level));
            if (provider == null || !OVERRIDES.get(provider.getClass())[6]) return nativeDarken;
            float sun = provider.getSunBrightnessFactor(1.0F);
            return Float.isFinite(sun) ? Math.max(0, Math.min(11, (int) ((1.0F - sun) * 11.0F))) : nativeDarken;
        } catch (RuntimeException | LinkageError e) {
            return nativeDarken;
        }
    }

    /** The server set which mobs may spawn (start, change of difficulty, a dimension made later): Forge asked each dimension's provider. */
    public static void spawnTypes(net.minecraft.server.level.ServerLevel level, boolean hostile, boolean peaceful) {
        if (!legacyDimension(level)) return;
        WorldProvider provider = null;
        try {
            provider = provider(level, World.mcc$wrap(level));
            if (provider != null && OVERRIDES.get(provider.getClass())[3]) provider.setAllowedSpawnTypes(hostile, peaceful);
        } catch (RuntimeException | LinkageError e) {
            failed(provider, "setAllowedSpawnTypes", e);
        }
    }

    /**
     * Whether ice or snow forms at a place: the provider's {@code canBlockFreeze} / {@code canSnowAt} when it overrides them, then a rule of the world a mod
     * replaced, else null (the biome decides).
     */
    public static Boolean forms(Level level, net.minecraft.core.BlockPos pos, boolean ice) {
        Boolean own = providerForms(level, pos, ice);
        return own != null ? own : org.kylebeep.legacyconnector.v1_7_10.bridge.WorldRules1710.forms(level, pos, ice);
    }

    private static Boolean providerForms(Level level, net.minecraft.core.BlockPos pos, boolean ice) {
        if (!legacyDimension(level)) return null;
        WorldProvider provider = null;
        try {
            provider = provider(level, World.mcc$wrap(level));
            return formsAt(provider, pos, ice);
        } catch (RuntimeException | LinkageError e) {
            failed(provider, ice ? "canBlockFreeze" : "canSnowAt", e);
            return null;
        }
    }

    static Boolean formsAt(WorldProvider provider, net.minecraft.core.BlockPos pos, boolean ice) {
        if (provider == null || !OVERRIDES.get(provider.getClass())[ice ? 7 : 8]) return null;
        return ice ? provider.canBlockFreeze(pos.getX(), pos.getY(), pos.getZ(), true) : provider.canSnowAt(pos.getX(), pos.getY(), pos.getZ(), true);
    }

    /** Whether lightning may strike in a chunk ({@code canDoLightning}). */
    public static boolean lightning(Level level, int chunkX, int chunkZ) {
        return weatherIn(level, chunkX, chunkZ, 4);
    }

    /** Whether water freezes and snow falls in a chunk ({@code canDoRainSnowIce}). */
    public static boolean snowAndIce(Level level, int chunkX, int chunkZ) {
        return weatherIn(level, chunkX, chunkZ, 5);
    }

    private static boolean weatherIn(Level level, int chunkX, int chunkZ, int hook) {
        if (!legacyDimension(level)) return true;
        WorldProvider provider = null;
        try {
            World view = World.mcc$wrap(level);
            provider = provider(level, view);
            if (provider == null || !OVERRIDES.get(provider.getClass())[hook]) return true;
            var chunk = view.getChunkFromChunkCoords(chunkX, chunkZ);
            return hook == 4 ? provider.canDoLightning(chunk) : provider.canDoRainSnowIce(chunk);
        } catch (RuntimeException | LinkageError e) {
            failed(provider, hook == 4 ? "canDoLightning" : "canDoRainSnowIce", e);
            return true;
        }
    }

    private static void failed(WorldProvider provider, String hook, Throwable e) {
        if (provider != null && HOOK_FAILURES.add(provider.getClass().getName() + "#" + hook)) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("{} of {} failed (logged once)", hook, provider.getClass().getName(), e);
        }
    }

    /** Everyone woke up after sleeping through the night: 1.7.10's {@code wakeAllPlayers} ended with the provider's resetRainAndThunder. */
    public static void wokeUp(Level level) {
        if (!legacyDimension(level)) return;
        try {
            WorldProvider provider = provider(level, World.mcc$wrap(level));
            if (provider != null && OVERRIDES.get(provider.getClass())[2]) provider.resetRainAndThunder();
        } catch (RuntimeException | LinkageError e) {
            // the modern wake-up goes on
        }
    }
}
