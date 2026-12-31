package org.kylebeep.legacyconnector.util;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;

/**
 * Forge's 1.7.10 event bus, which every test of a run shares, with the listeners it had: for a test of an old registration call (Forge 1 to 3's handlers)
 * that puts a listener of its own on the bus and gives nothing back to unregister. A handler left there answers for later tests.
 */
public final class BusAsItWas1710 {
    private final Set<Object> before = registered();

    private BusAsItWas1710() {}

    public static BusAsItWas1710 now() {
        return new BusAsItWas1710();
    }

    public void restore() {
        for (Object listener : registered()) if (!before.contains(listener)) MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private static Set<Object> registered() {
        Set<Object> out = Collections.newSetFromMap(new IdentityHashMap<>());
        out.addAll(EventBus.mcc$get$listeners(MinecraftForge.EVENT_BUS).keySet());
        return out;
    }
}
