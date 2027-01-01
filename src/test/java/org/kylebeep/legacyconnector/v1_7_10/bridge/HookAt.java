package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** A coremod's hook at a 1.7.10 place, bound as a start binds it, while something runs. */
public final class HookAt {
    private HookAt() {}

    public interface Body {
        void run() throws Exception;
    }

    @SuppressWarnings("unchecked")
    public static void with(CoremodSites.Site site, Class<?> hooksOf, String name, String desc, String op, Body run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.7.10", "test", hooksOf.getName(), null, null, meta);
        rec.mainClass = hooksOf;
        var ready = CoremodSites.class.getDeclaredField("ready");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(ready, list, any, hooks)) f.setAccessible(true);
        Object readyBefore = ready.get(null), hooksBefore = hooks.get(site), anyBefore = any.get(site);
        var listed = new CoremodSites.Listed("test#head", hooksOf.getName().replace('.', '/'), name, desc, op);
        try {
            mods.clear();
            mods.add(rec);
            ready.set(null, true);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, null);
            if (!site.active()) throw new AssertionError(name + " is not bound");
            int failed = site.failureCount();
            run.run();
            if (site.failureCount() != failed) throw new AssertionError(name + " failed");
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, anyBefore);
            hooks.set(site, hooksBefore);
            ready.set(null, readyBefore);
            mods.clear();
            mods.addAll(previous);
        }
    }
}
