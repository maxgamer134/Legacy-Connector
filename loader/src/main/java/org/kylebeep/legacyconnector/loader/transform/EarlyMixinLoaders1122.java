package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import java.util.function.Consumer;

/**
 * MixinBooter asked a 1.12.2 coremod plugin that is an {@code IEarlyMixinLoader} for its configs and, for each, whether it is to be queued (a setting of the
 * mod, the side, another coremod). The same questions are asked here once the plugins have run. An answer that fails leaves the config undecided.
 */
final class EarlyMixinLoaders1122 {
    private static final String LOADER = "zone.rong.mixinbooter.IEarlyMixinLoader";

    private EarlyMixinLoaders1122() {}

    /** Hands the configs the plugin wants to {@code wanted}. */
    static void queued(Object plugin, Consumer<String> wanted) {
        try {
            Class<?> loader = loader(plugin.getClass());
            if (loader == null) return;
            var ask = loader.getMethod("shouldMixinConfigQueue", String.class);
            if (!(loader.getMethod("getMixinConfigs").invoke(plugin) instanceof List<?> configs)) return;
            for (Object config : configs) {
                try {
                    if (config instanceof String name && Boolean.TRUE.equals(ask.invoke(plugin, name))) wanted.accept(name);
                } catch (ReflectiveOperationException | LinkageError e) {
                    // this one stays undecided
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // all stay undecided
        }
    }

    private static Class<?> loader(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) for (Class<?> i : c.getInterfaces()) if (i.getName().equals(LOADER)) return i;
        return null;
    }
}
