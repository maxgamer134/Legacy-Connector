package org.kylepitcock.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import org.kylepitcock.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The feature guard of {@code LegacyFeatureGuardMixin}: which features belong to a hosted legacy mod of the in-place Forge pipeline (1.16.5 to 1.20.1;
 * the feature class's module is that mod's), and the throttled report of one that threw while a chunk generated (logged with its stack the first
 * time, then counted; recorded once per feature class for the mod's report).
 */
public final class LegacyFeatureGuard {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FeatureGuard");
    private static final Map<Class<?>, Boolean> LEGACY = new ConcurrentHashMap<>();
    private static final Map<Class<?>, AtomicLong> FAILURES = new ConcurrentHashMap<>();

    private LegacyFeatureGuard() {}

    public static boolean isLegacy(Object feature) {
        return feature != null && LEGACY.computeIfAbsent(feature.getClass(), LegacyFeatureGuard::ofLegacyMod);
    }

    private static boolean ofLegacyMod(Class<?> type) {
        try {
            Module module = type.getModule();
            return module.isNamed() && org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(module.getName());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void failed(Object feature, BlockPos origin, Throwable error) {
        Class<?> type = feature.getClass();
        long n = FAILURES.computeIfAbsent(type, t -> new AtomicLong()).incrementAndGet();
        String mod = type.getModule().getName();
        if (n == 1) {
            LOG.error("Legacy mod {}'s feature {} threw while a chunk generated at {}; it places nothing there (logged once, counted after)",
                    mod, type.getName(), origin, error);
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, "feature " + type.getName(), String.valueOf(error));
        } else if (Long.bitCount(n) == 1) {
            LOG.warn("Legacy mod {}'s feature {} has thrown {} times while chunks generated ({})", mod, type.getName(), n, error);
        }
    }
}
