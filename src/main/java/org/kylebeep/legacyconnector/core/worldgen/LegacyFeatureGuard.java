package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The feature guard of {@code LegacyFeatureGuardMixin}: which features belong to a hosted legacy mod of the in-place Forge pipeline (1.16.5 to 1.20.1;
 * the feature class's module is that mod's), and the throttled report of one that threw while a chunk generated (logged with its stack the first
 * time, then counted; recorded once per feature for the mod's report). Structure starts, and what a placed feature runs before its feature (the
 * placement modifiers), go through {@link #placeOne}.
 */
public final class LegacyFeatureGuard {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FeatureGuard");
    private static final Map<Class<?>, Boolean> LEGACY = new ConcurrentHashMap<>();
    private static final Map<String, AtomicLong> FAILURES = new ConcurrentHashMap<>();

    private LegacyFeatureGuard() {}

    /** How deep the calling thread is in legacy features ({@link #enter} / {@link #exit}); see {@link LegacyLevelRandom}. */
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** A hosted legacy mod's feature starts placing on this thread. */
    public static void enter() {
        DEPTH.get()[0]++;
    }

    /** That feature is done (placed, or threw). */
    public static void exit() {
        int[] d = DEPTH.get();
        if (d[0] > 0) d[0]--;
    }

    /** Whether a hosted legacy mod's feature is placing on this thread. */
    public static boolean inLegacyFeature() {
        return DEPTH.get()[0] > 0;
    }

    public static boolean isLegacy(Object feature) {
        return feature != null && LEGACY.computeIfAbsent(feature.getClass(), LegacyFeatureGuard::ofLegacyMod);
    }

    private static boolean ofLegacyMod(Class<?> type) {
        try {
            Module module = type.getModule();
            return module.isNamed() && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(module.getName());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The hosted legacy mod whose code threw {@code error} (the first frame, through its causes, in a module of a hosted mod), or null. */
    public static String legacyModIn(Throwable error) {
        java.util.Set<String> mods;
        try {
            mods = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        return legacyModIn(error, mods::contains);
    }

    /**
     * {@link #legacyModIn(Throwable)} for an error that came out of {@code feature}. After many throws from one place the VM throws the same kind of
     * error without a stack ({@code OmitStackTraceInFastThrow}); it is charged to the mod whose code threw that kind in this feature before.
     */
    public static String legacyModIn(Object feature, Throwable error) {
        String mod = legacyModIn(error);
        return mod != null || !stackless(error) ? mod : THREW.get(kind(feature, error));
    }

    /** The mod (or the layer) by feature class and kind of error, see {@link #legacyModIn(Object, Throwable)}. */
    private static final Map<String, String> THREW = new ConcurrentHashMap<>();

    private static String kind(Object feature, Throwable error) {
        return feature.getClass().getName() + " " + error.getClass().getName();
    }

    private static boolean stackless(Throwable error) {
        return error.getCause() == null && error.getStackTrace().length == 0;
    }

    static String legacyModIn(Throwable error, java.util.function.Predicate<String> hosted) {
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable t = error; t != null && seen.add(t); t = t.getCause()) {
            for (StackTraceElement frame : t.getStackTrace()) {
                String module = frame.getModuleName();
                if (module != null && hosted.test(module)) return module;
            }
        }
        return null;
    }

    /**
     * The layer's module when its code threw {@code error} inside a configured feature: a frame of it above (called by) the innermost
     * {@code ConfiguredFeature}. The vanilla feature then ran with an object of the layer that answers for a hosted mod's (a rule test, a provider).
     */
    public static String layerIn(Throwable error) {
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable t = error; t != null && seen.add(t); t = t.getCause()) {
            for (StackTraceElement frame : t.getStackTrace()) {
                if (frame.getClassName().equals("net.minecraft.world.level.levelgen.feature.ConfiguredFeature")) break;
                if (LAYER.equals(frame.getModuleName())) return LAYER;
            }
        }
        return null;
    }

    private static final String LAYER = "legacyconnector";

    /** A feature that is no legacy mod's threw from {@code mod}'s code: logged once per mod and feature class, then counted, as {@link #failed}. */
    public static void failedIn(String mod, Object feature, String id, BlockPos origin, Throwable error) {
        String name = named(feature, id);
        THREW.putIfAbsent(kind(feature, error), mod);
        long n = FAILURES_IN.computeIfAbsent(mod + " " + name, k -> new AtomicLong()).incrementAndGet();
        if (n == 1) {
            LOG.error("Legacy mod {}'s code threw inside feature {} while a chunk generated at {}; the feature places nothing there (logged once, counted after)",
                    mod, name, origin, error);
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, "inside feature " + name, String.valueOf(error));
        } else if (Long.bitCount(n) == 1) {
            LOG.warn("Legacy mod {}'s code has thrown {} times inside feature {} while chunks generated ({})", mod, n, name, error);
        }
    }

    private static final Map<String, AtomicLong> FAILURES_IN = new ConcurrentHashMap<>();

    public static void failed(Object feature, String id, BlockPos origin, Throwable error) {
        String name = named(feature, id);
        long n = FAILURES.computeIfAbsent(name, t -> new AtomicLong()).incrementAndGet();
        String mod = feature.getClass().getModule().getName();
        if (n == 1) {
            LOG.error("Legacy mod {}'s feature {} threw while a chunk generated at {}; it places nothing there (logged once, counted after)",
                    mod, name, origin, error);
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, "feature " + name, String.valueOf(error));
        } else if (Long.bitCount(n) == 1) {
            LOG.warn("Legacy mod {}'s feature {} has thrown {} times while chunks generated ({})", mod, name, n, error);
        }
    }

    /** What the log calls a feature: its class, and the id it is registered under when it has one (a mod places many features of one class). */
    private static String named(Object feature, String id) {
        return id == null ? feature.getClass().getName() : feature.getClass().getName() + " (" + id + ")";
    }

    /** The id {@code thing} is registered under in the level's {@code registry}, or null; it is only asked for after a failure. */
    public static <T> String id(net.minecraft.world.level.LevelReader level, net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<T>> registry, T thing) {
        try {
            var key = level.registryAccess().registryOrThrow(registry).getKey(thing);
            return key == null ? null : key.toString();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** What the log calls a placed feature: its id, else that of the feature it places (a mod of 1.16.5 gives a biome such ones), else that one's class. */
    public static String name(net.minecraft.world.level.LevelReader level, net.minecraft.world.level.levelgen.placement.PlacedFeature placed) {
        String id = id(level, net.minecraft.core.registries.Registries.PLACED_FEATURE, placed);
        if (id != null) return id;
        var places = placed.feature().value();
        id = id(level, net.minecraft.core.registries.Registries.CONFIGURED_FEATURE, places);
        return id != null ? id : places.feature().getClass().getName();
    }

    /**
     * Places one structure start or one placed feature of a chunk that is being made ({@code StructureStartGuardMixin}, {@code PlacedFeatureGuardMixin}).
     * While legacy mods are hosted one that throws ends with what it placed, and the chunk's next ones still come: the game gives every structure and
     * every feature a random of its own, so they come out as without it. Only a second start of the same structure in the chunk shares its random and
     * goes on from where the broken one stopped; nothing is seeded anew for it, so that starts that do not fail are the game's own. What the failing
     * one built before it threw stays. The log names each failing one once, with the chunk and the mod the failure names, whichever that is. With no
     * legacy mod hosted the failure goes on as in the game.
     */
    public static void placeOne(String what, java.util.function.Supplier<String> id, net.minecraft.world.level.ChunkPos chunk, Runnable place) {
        try {
            place.run();
        } catch (RuntimeException | Error e) {
            if (LegacyGeneratorSteps.fatal(e)) throw e;
            String name = id.get(), mod = LegacyGeneratorSteps.legacyMod(null, e);
            if (mod == null) throw e;
            if (mod.equals(LegacyGeneratorSteps.UNNAMED)) mod = blamed(name, e, LegacyFeatureGuard::isMod);
            failedOne(what, name, mod, chunk, e);
        }
    }

    /** The mod a failure without a legacy mod's code belongs to: the first mod in its stack, else the one of the id; else {@link LegacyGeneratorSteps#UNNAMED}. */
    static String blamed(String id, Throwable error, java.util.function.Predicate<String> mod) {
        String named = legacyModIn(error, mod);
        if (named != null) return named;
        int colon = id == null ? -1 : id.indexOf(':');
        return colon > 0 && mod.test(id.substring(0, colon)) ? id.substring(0, colon) : LegacyGeneratorSteps.UNNAMED;
    }

    /** Whether {@code id} is a mod other than the game, NeoForge and the layer. */
    private static boolean isMod(String id) {
        if (id.equals("minecraft") || id.equals("neoforge") || id.equals(LAYER)) return false;
        var mods = net.neoforged.fml.ModList.get();
        return mods != null && mods.isLoaded(id);
    }

    private static final Map<String, AtomicLong> FAILURES_ONE = new ConcurrentHashMap<>();

    private static void failedOne(String what, String id, String mod, net.minecraft.world.level.ChunkPos chunk, Throwable error) {
        long n = FAILURES_ONE.computeIfAbsent(what + " " + id, k -> new AtomicLong()).incrementAndGet();
        if (n == 1) {
            LOG.error("Mod {}: {} {} threw while chunk {} generated; it ends there with what it placed and the chunk's others still come (logged once, counted after)",
                    mod, what, id, chunk, error);
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, what + " " + id, String.valueOf(error));
        } else if (Long.bitCount(n) == 1) {
            LOG.warn("Mod {}: {} {} has thrown {} times while chunks generated, now chunk {} ({})", mod, what, id, n, chunk, error);
        }
    }
}
