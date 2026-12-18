package org.kylepitcock.legacyconnector.v1_20_1;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The targets (a Class for its static handlers, an object for its instance handlers) registered on each event bus by a translated mod, whatever path did it:
 * the layer's {@code @EventBusSubscriber} injection ({@link AutoSubscribers1201}, which adds each mod-bus method behind the load guard), and the mod's own
 * {@code IEventBus.register} ({@code ForgeApi1201.busRegister} and its per-method fallbacks). Forge 1.20.1's {@code EventBus.register(target)} returned at
 * once for a target it already had, so a mod that registers its {@code @EventBusSubscriber} class by hand as well got each handler once; the paths here add
 * listeners one by one, which NeoForge's bus does not merge, so the handler would run twice. {@code unregister} frees the target again, as in Forge.
 */
public final class Subscriptions1201 {
    private Subscriptions1201() {}

    private static final Map<Object, Set<Object>> BY_BUS = Collections.synchronizedMap(new IdentityHashMap<>());

    private static Set<Object> targets(Object bus) {
        return BY_BUS.computeIfAbsent(bus, b -> Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>())));
    }

    /** True the first time {@code target} is registered on {@code bus}; false when it already is (Forge's register returned without adding anything). */
    public static boolean claim(Object bus, Object target) {
        return targets(bus).add(target);
    }

    /** Whether {@code target} is registered on {@code bus}. */
    public static boolean registered(Object bus, Object target) {
        Set<Object> s = BY_BUS.get(bus);
        return s != null && s.contains(target);
    }

    /** {@code unregister(target)}: the target may be registered again. */
    public static void release(Object bus, Object target) {
        Set<Object> s = BY_BUS.get(bus);
        if (s != null) s.remove(target);
    }
}
