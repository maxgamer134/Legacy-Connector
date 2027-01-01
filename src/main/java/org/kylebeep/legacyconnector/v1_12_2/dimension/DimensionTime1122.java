package org.kylebeep.legacyconnector.v1_12_2.dimension;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelTimeAccess;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.LoggerFactory;

/**
 * A 1.12.2 dimension's sun, moon and weather come from its provider, as 1.12.2's did: {@code calculateCelestialAngle} and
 * {@code getMoonPhase} for the modern level's {@code getTimeOfDay} / {@code getMoonPhase} (the sky, sky light, night mobs and beds then
 * agree with the mod, for example a dimension kept at dusk), and {@code updateWeather} each tick for a provider that runs weather of its own.
 * A provider may also keep the world's time itself (Mystcraft's ages): it is counted, set and sent to the players then as 1.12.2 did.
 * The provider also decides which mobs may spawn ({@code setAllowedSpawnTypes}) and in which chunks lightning strikes and snow and ice form.
 * Only providers that declare the method are asked; others keep the modern answer.
 */
public final class DimensionTime1122 {
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<ResourceKey<Level>, Boolean> LEGACY = new ConcurrentHashMap<>();
    private static final java.util.Set<Class<?>> WEATHER_FAILURES = ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> HOOK_FAILURES = ConcurrentHashMap.newKeySet();

    /** Per provider class: declares calculateCelestialAngle, getMoonPhase, updateWeather, setAllowedSpawnTypes, canDoLightning, canDoRainSnowIce, getSunBrightnessFactor, canBlockFreeze, canSnowAt, calculateInitialWeather, getWorldTime, setWorldTime. */
    private static final ClassValue<boolean[]> OVERRIDES = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            return new boolean[] {declares(type, "calculateCelestialAngle", long.class, float.class), declares(type, "getMoonPhase", long.class),
                    declares(type, "updateWeather"), declares(type, "setAllowedSpawnTypes", boolean.class, boolean.class),
                    declares(type, "canDoLightning", legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.class),
                    declares(type, "canDoRainSnowIce", legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.class),
                    declares(type, "getSunBrightnessFactor", float.class),
                    declares(type, "canBlockFreeze", legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, boolean.class),
                    declares(type, "canSnowAt", legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, boolean.class),
                    declares(type, "calculateInitialWeather"),
                    declares(type, "getWorldTime"), declares(type, "setWorldTime", long.class)};
        }
    };

    private DimensionTime1122() {}

    static boolean declares(Class<?> type, String name, Class<?>... params) {
        for (Class<?> k = type; k != null && k != WorldProvider.class && k != Object.class; k = k.getSuperclass()) {
            if (k.getName().startsWith("legacyconnector.")) return false; // the shim's own providers keep the modern answer
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, name, params)) return true;
        }
        return false;
    }

    private static boolean legacyDimension(Level level) {
        if (level.dimension() == Level.NETHER) return Dimensions1122.replacedNether() != null; // not remembered: the next world of the session may have the game's
        return LEGACY.computeIfAbsent(level.dimension(), key -> Dimensions1122.idOf(key.location()) != null);
    }

    private static WorldProvider provider(World view) {
        return view == null ? null : World.mcc$get$provider(view);
    }

    /** The provider of a mod dimension that keeps the world's time itself (Forge asked it: {@code World.getWorldTime} and {@code setWorldTime}), else null. */
    private static WorldProvider clock(Level level, int hook) {
        if (!legacyDimension(level)) return null;
        WorldProvider provider = provider(WorldBridge1122.wrap(level));
        return provider != null && OVERRIDES.get(provider.getClass())[hook] ? provider : null;
    }

    /** {@code getDayTime} of a server level, which is also what its players are sent. */
    public static long dayTime(Level level, long nativeTime) {
        if (level.isClientSide() || ACTIVE.get()) return nativeTime;
        ACTIVE.set(Boolean.TRUE);
        try {
            WorldProvider provider = clock(level, 10);
            return provider == null ? nativeTime : provider.getWorldTime();
        } catch (RuntimeException | LinkageError e) {
            return nativeTime;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /** Sets the time of a dimension that keeps it itself; false when it does not. */
    public static boolean setTime(Level level, long time) {
        return change(level, provider -> provider.setWorldTime(time));
    }

    /** One tick of {@code doDaylightCycle}: 1.12.2 counted the time of every world through its provider. */
    public static void count(Level level) {
        change(level, DimensionTime1122::counted);
    }

    static void counted(WorldProvider provider) {
        provider.setWorldTime(provider.getWorldTime() + 1L);
    }

    /** Everyone has slept: the next morning on the dimension's own clock ({@code WorldServer.tick}); false when it has none. */
    public static boolean slept(Level level) {
        return change(level, DimensionTime1122::morning);
    }

    static void morning(WorldProvider provider) {
        long next = provider.getWorldTime() + 24000L;
        provider.setWorldTime(next - next % 24000L);
    }

    private static boolean change(Level level, java.util.function.Consumer<WorldProvider> change) {
        if (ACTIVE.get()) return false;
        ACTIVE.set(Boolean.TRUE);
        WorldProvider provider = null;
        try {
            provider = clock(level, 11);
            if (provider == null) return false;
            change.accept(provider);
            return true;
        } catch (RuntimeException | LinkageError e) {
            failed(provider, "setWorldTime", e);
            return false;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /** {@code getTimeOfDay}: the provider's celestial angle for the world's time. */
    public static float timeOfDay(LevelTimeAccess access, float partialTick, float nativeAngle) {
        if (ACTIVE.get() || !(access instanceof Level level) || !legacyDimension(level)) return nativeAngle;
        ACTIVE.set(Boolean.TRUE);
        try {
            World view = WorldBridge1122.wrap(level);
            WorldProvider provider = provider(view);
            if (provider == null || !OVERRIDES.get(provider.getClass())[0]) return nativeAngle;
            float angle = provider.calculateCelestialAngle(view.getWorldTime(), partialTick);
            return Float.isFinite(angle) ? angle : nativeAngle;
        } catch (RuntimeException | LinkageError e) {
            return nativeAngle;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /** {@code getMoonPhase}: the provider's moon phase for the world's time. */
    public static int moonPhase(LevelTimeAccess access, int nativePhase) {
        // a coremod that changed the game's own getter is asked in every dimension
        boolean changed = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122.MOON.any();
        if (ACTIVE.get() || !(access instanceof Level level) || !changed && !legacyDimension(level)) return nativePhase;
        ACTIVE.set(Boolean.TRUE);
        try {
            World view = WorldBridge1122.wrap(level);
            WorldProvider provider = provider(view);
            if (provider == null || !OVERRIDES.get(provider.getClass())[1]
                    && !org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122.MOON.of(provider.getClass())) return nativePhase;
            return Math.floorMod(provider.getMoonPhase(view.getWorldTime()), 8);
        } catch (RuntimeException | LinkageError e) {
            return nativePhase;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }

    /**
     * {@code getMoonBrightness} (slimes, the difficulty of a place, cats): the modern game works the phase out from the time once more, 1.12.2's
     * {@code World.getCurrentMoonPhaseFactor} asked the provider. Only with a changed getter.
     */
    public static float moonBrightness(LevelTimeAccess access, float own) {
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122.MOON.any()) return own;
        int phase = moonPhase(access, -1);
        return phase < 0 ? own : net.minecraft.world.level.dimension.DimensionType.MOON_BRIGHTNESS_PER_PHASE[phase];
    }

    /**
     * {@code Level.updateSkyBrightness}: how much darker than full daylight a dimension is whose provider answers Forge's {@code getSunBrightnessFactor} itself.
     * The client asks once, while its level is made and before the world has its capabilities, as {@code WorldClient} did.
     */
    public static int skyDarken(Level level, int nativeDarken) {
        if (!legacyDimension(level)) return nativeDarken;
        try {
            World view = WorldBridge1122.wrap(level);
            WorldProvider provider = provider(view);
            if (provider == null || !OVERRIDES.get(provider.getClass())[6]) return nativeDarken;
            float sun = level.isClientSide ? view.mcc$beforeCapabilities(() -> provider.getSunBrightnessFactor(1.0F)) : provider.getSunBrightnessFactor(1.0F);
            return Float.isFinite(sun) ? Math.max(0, Math.min(11, (int) ((1.0F - sun) * 11.0F))) : nativeDarken;
        } catch (RuntimeException | LinkageError e) {
            return nativeDarken;
        }
    }

    /** The server set which mobs may spawn (start, change of difficulty): 1.12.2 asked each dimension's provider, which may decide otherwise. */
    public static void spawnTypes(net.minecraft.server.level.ServerLevel level, boolean hostile, boolean peaceful) {
        if (!legacyDimension(level) && !(level.dimension() == Level.OVERWORLD && SwitchGenerator1122.replaced())) return;
        WorldProvider provider = null;
        try {
            provider = provider(WorldBridge1122.wrap(level));
            if (provider != null && OVERRIDES.get(provider.getClass())[3]) provider.setAllowedSpawnTypes(hostile, peaceful);
        } catch (RuntimeException | LinkageError e) {
            failed(provider, "setAllowedSpawnTypes", e);
        }
    }

    /** Whether ice or snow forms at a place: the provider's {@code canBlockFreeze} / {@code canSnowAt} when it overrides them, else null (the biome decides). */
    public static Boolean forms(Level level, net.minecraft.core.BlockPos pos, boolean ice) {
        if (!legacyDimension(level)) return null;
        WorldProvider provider = null;
        try {
            provider = provider(WorldBridge1122.wrap(level));
            return formsAt(provider, pos, ice);
        } catch (RuntimeException | LinkageError e) {
            failed(provider, ice ? "canBlockFreeze" : "canSnowAt", e);
            return null;
        }
    }

    static Boolean formsAt(WorldProvider provider, net.minecraft.core.BlockPos pos, boolean ice) {
        if (provider == null || !OVERRIDES.get(provider.getClass())[ice ? 7 : 8]) return null;
        return ice ? provider.canBlockFreeze(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), true) : provider.canSnowAt(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), true);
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
            World view = WorldBridge1122.wrap(level);
            provider = provider(view);
            if (provider == null || !OVERRIDES.get(provider.getClass())[hook]) return true;
            var chunk = view.getChunk(chunkX, chunkZ);
            return hook == 4 ? provider.canDoLightning(chunk) : provider.canDoRainSnowIce(chunk);
        } catch (RuntimeException | LinkageError e) {
            failed(provider, hook == 4 ? "canDoLightning" : "canDoRainSnowIce", e);
            return true;
        }
    }

    private static void failed(WorldProvider provider, String hook, Throwable e) {
        if (provider != null && HOOK_FAILURES.add(provider.getClass().getName() + "#" + hook)) {
            LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("{} of {} failed (logged once)", hook, provider.getClass().getName(), e);
        }
    }

    /**
     * {@code updateWeather} of a dimension that declares its own, or with {@code start} its {@code calculateInitialWeather}. 1.12.2's {@code World.updateWeather}
     * was the provider's on both sides; on the server it is the weather step ({@code WeatherStep}). False when the dimension has none.
     */
    public static boolean weather(Level level, boolean start) {
        if (!legacyDimension(level)) return false;
        WorldProvider provider;
        try {
            provider = provider(WorldBridge1122.wrap(level));
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        if (provider == null || !OVERRIDES.get(provider.getClass())[start ? 9 : 2]) return false;
        try {
            if (start) {
                org.kylebeep.legacyconnector.core.WeatherStep.clear(level);
                provider.calculateInitialWeather();
            } else {
                provider.updateWeather();
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (WEATHER_FAILURES.add(provider.getClass())) {
                LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("The weather of {} failed (logged once)", provider.getClass().getName(), e);
            }
            return false;
        }
    }

    /** The 1.12.2 dimensions' own weather. */
    public static final class OwnWeather implements org.kylebeep.legacyconnector.core.WeatherStep.Own {
        @Override
        public boolean step(net.minecraft.server.level.ServerLevel level) {
            return weather(level, false);
        }

        @Override
        public void start(Level level) {
            weather(level, true);
        }
    }
}
