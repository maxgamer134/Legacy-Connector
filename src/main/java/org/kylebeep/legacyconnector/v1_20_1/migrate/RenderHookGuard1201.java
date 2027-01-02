package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.kylebeep.legacyconnector.core.event.DeadClass;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The guard the loader puts around a legacy mixin's handler in a client render class ({@code RenderHookGuard1201Pass}). A handler that fails because a class
 * of its own mod could not be initialized can never work again: it is left out from then on (the game gets the value it had, as without the mod) and said
 * once. Every other error, and one out of another mod's class, is thrown on as it was.
 */
public final class RenderHookGuard1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/LoadGuard");
    private static final Set<String> DEAD = ConcurrentHashMap.newKeySet();
    /** Whether any handler was left out: the guards look one up only then. */
    public static volatile boolean any;

    private RenderHookGuard1201() {}

    public static boolean dead(String handler) {
        return DEAD.contains(handler);
    }

    public static void failed(Throwable t, String handler, String mods) throws Throwable {
        failed(t, handler, mods, RenderHookGuard1201::modOf);
    }

    static void failed(Throwable t, String handler, String mods, Function<String, String> modOf) throws Throwable {
        String method = handler.substring(0, handler.indexOf('('));
        method = method.substring(method.lastIndexOf('.') + 1);
        // the trace is read down to the handler itself, merged into the game's class under a longer name: the events posted below it are not its own
        String merged = method;
        String dead = DeadClass.of(t, f -> f.getMethodName().equals(merged) || f.getMethodName().endsWith("$" + merged));
        String mod = dead == null ? null : modOf.apply(dead);
        if (mod == null || !List.of(mods.split(",")).contains(mod)) throw t;
        if (DEAD.add(handler)) {
            String reason = DeadClass.reason(t);
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, "render hook removed", "class " + dead + " cannot be initialized: " + reason);
            LOG.error("Legacy {} mod {}: its render hook {} is not run any more, because the class {} cannot be initialized (first cause: {}). The game draws "
                    + "that part as without the mod; look for an earlier error of this mod in the log", Forge1201Runtime.sourceVersion(mod), name(mod),
                    handler.substring(0, handler.indexOf('(')), dead, reason, t);
        }
        any = true;
    }

    private static String modOf(String className) {
        try {
            return LoadGuard1201.hostedModOf(Class.forName(className, false, RenderHookGuard1201.class.getClassLoader()));
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static String name(String mod) {
        try {
            return net.neoforged.fml.ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getDisplayName() + " (" + mod + ")").orElse(mod);
        } catch (RuntimeException e) {
            return mod;
        }
    }
}
