package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Failures of 1.7.10 mods' mixin handlers in the layer's classes: the loader ({@code MixinsInPlace1710}) lets a handler that fails on something the layer's
 * object lacks end there, and this names it, once per handler.
 */
public final class MixinFaults {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Mixins");
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private MixinFaults() {}

    /** Called by the handler {@code <mixin>.<method>} with what it failed on. */
    public static void told(Throwable failure, String handler) {
        if (TOLD.add(handler)) LOG.warn("The mixin handler {} failed and did nothing here; the method goes on without it (said once)", handler, failure);
    }

    /** Whether the handler has failed (diagnostics and tests). */
    public static boolean failed(String handler) {
        return TOLD.contains(handler);
    }
}
