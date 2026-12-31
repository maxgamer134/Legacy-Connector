package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.Test;

/** A hosted addon sorted {@code BEFORE} the mod it needs: Forge started both constructors at once, FML 4 waits. */
class ForgeConstructionOrderTest {
    private static IModInfo.ModVersion dep(String id, IModInfo.Ordering ordering) {
        return (IModInfo.ModVersion) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.ModVersion.class}, (p, m, a) -> switch (m.getName()) {
            case "getModId" -> id;
            case "getOrdering" -> ordering;
            default -> null;
        });
    }

    private static IModInfo mod(String id, IModInfo.ModVersion... deps) {
        return (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class}, (p, m, a) -> switch (m.getName()) {
            case "getModId", "toString" -> id;
            case "getDependencies" -> List.of(deps);
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> null;
        });
    }

    @Test
    void theBaseModDoesNotWaitForTheHostedAddonSortedBeforeIt() {
        IModInfo runtime = mod("legacyconnector"), base = mod("base"), willing = mod("willing", dep("addon", IModInfo.Ordering.AFTER));
        IModInfo addon = mod("addon", dep("legacyconnector", IModInfo.Ordering.AFTER), dep("base", IModInfo.Ordering.BEFORE), dep("willing", IModInfo.Ordering.BEFORE));
        IModInfo nativeAddon = mod("nativeaddon", dep("base", IModInfo.Ordering.BEFORE));
        Map<IModInfo, List<IModInfo>> waits = new HashMap<>(Map.of(runtime, List.of(), addon, List.of(runtime), nativeAddon, List.of(),
                base, List.of(addon, nativeAddon), willing, List.of(addon)));
        List<String> report = ForgeConstructionOrder.startTogether(waits, m -> m == addon);
        assertEquals(List.of(nativeAddon), waits.get(base), "a native mod's order is NeoForge's");
        assertEquals(List.of(addon), waits.get(willing), "a mod that asks to come after the addon still waits");
        assertEquals(List.of(runtime), waits.get(addon));
        assertEquals(1, report.size(), String.valueOf(report));
        assertTrue(report.get(0).startsWith("base does not wait for addon"), report.get(0));
    }
}
