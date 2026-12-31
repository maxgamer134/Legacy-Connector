package org.kylebeep.legacyconnector.core.degraded;

import java.lang.reflect.InvocationTargetException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tells of a method, field or constructor of a mod's class that the layer reached by name and that failed, where the game goes on with an answer of its
 * own: without a word in the log, that answer would look like the mod's.
 */
public final class FailedCalls {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private FailedCalls() {}

    /** The mod of the class, for a message. */
    public static String modOf(Class<?> type) {
        String mod = DegradedOwners.ofMod(type);
        // before the mod list exists the question has no answer, and the first answer is kept
        if (mod == null && net.neoforged.fml.ModList.get() != null) mod = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.hostedModOf(type);
        return mod == null ? "unknown" : mod;
    }

    /** What the member itself threw, else the error. */
    public static Throwable reason(Throwable error) {
        return error instanceof InvocationTargetException && error.getCause() != null ? error.getCause() : error;
    }

    /** Logs mod, class and reason, once per class and {@code what} (the member and what is used in its place). */
    public static void report(Class<?> type, String what, Throwable error) {
        if (!TOLD.add(type.getName() + ' ' + what)) return;
        Throwable reason = reason(error);
        LOG.warn("Mod {}, class {}: {} (told once): {}", modOf(type), type.getName(), what, reason.toString(), reason);
    }

    /** As {@link #report}; a class that simply has no such member is no failure. */
    public static void reportUnlessMissing(Class<?> type, String what, Throwable error) {
        if (!(error instanceof NoSuchMethodException) && !(error instanceof NoSuchFieldException)) report(type, what, error);
    }
}
