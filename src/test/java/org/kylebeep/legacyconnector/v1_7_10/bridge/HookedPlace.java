package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** A hook of a test class bound to a place as a start of the game binds it: found by its name and descriptor, with the op the loader listed. */
public final class HookedPlace {
    private HookedPlace() {}

    /** What runs while the hook is there. */
    public interface Body {
        void run() throws Exception;
    }

    @SuppressWarnings("unchecked")
    public static void with(String version, CoremodSites.Site site, Class<?> hooks, String name, String desc, String op, Body body) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> modsBefore = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var mod = new LegacyModRecord(version, "test", hooks.getName(), null, null, meta);
        mod.mainClass = hooks;
        var ready = CoremodSites.class.getDeclaredField("ready");
        var listed = CoremodSites.Site.class.getDeclaredField("listed");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var bound = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(ready, listed, any, bound)) f.setAccessible(true);
        Object readyBefore = ready.get(null), boundBefore = bound.get(site), anyBefore = any.get(site);
        var hook = new CoremodSites.Listed("test#place", hooks.getName().replace('.', '/'), name, desc, op);
        try {
            mods.clear();
            mods.add(mod);
            ready.set(null, true);
            ((List<Object>) listed.get(site)).add(hook);
            Allocated.set(site, CoremodSites.Site.class, "any", true);
            bound.set(site, null);
            assertTrue(site.active(), name + " is bound");
            int failures = site.failureCount();
            body.run();
            assertEquals(failures, site.failureCount(), name + " failed");
        } finally {
            ((List<Object>) listed.get(site)).remove(hook);
            Allocated.set(site, CoremodSites.Site.class, "any", anyBefore);
            bound.set(site, boundBefore);
            ready.set(null, readyBefore);
            mods.clear();
            mods.addAll(modsBefore);
        }
    }
}
