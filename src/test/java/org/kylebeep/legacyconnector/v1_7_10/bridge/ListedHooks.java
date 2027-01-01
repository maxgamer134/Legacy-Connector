package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** For tests: one mod whose hooks stand in the coremods' list for places of the layer, until it is closed. */
public final class ListedHooks implements AutoCloseable {
    private final List<LegacyModRecord> previous;
    private final Object ready, made;
    private final List<CoremodSites.Site> sites = new ArrayList<>();

    public ListedHooks(String version, Class<?> hooks) throws ReflectiveOperationException {
        previous = new ArrayList<>(mods());
        ready = field(CoremodSites.class, "ready").get(null);
        made = field(CoremodSites.class, "allMade").get(null);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "listedhooks");
        var rec = new LegacyModRecord(version, "listedhooks", hooks.getName(), null, null, meta);
        rec.mainClass = hooks;
        mods().clear();
        mods().add(rec);
        field(CoremodSites.class, "ready").set(null, true);
        field(CoremodSites.class, "allMade").set(null, true);
    }

    public ListedHooks add(CoremodSites.Site site, String key, Class<?> owner, String name, String desc) throws ReflectiveOperationException {
        listed(site).add(new CoremodSites.Listed(key, owner.getName().replace('.', '/'), name, desc, ""));
        field(CoremodSites.Site.class, "hooks").set(site, null);
        sites.add(site);
        return this;
    }

    @Override
    public void close() throws ReflectiveOperationException {
        for (CoremodSites.Site site : sites) {
            listed(site).clear();
            field(CoremodSites.Site.class, "hooks").set(site, null);
        }
        field(CoremodSites.class, "ready").set(null, ready);
        field(CoremodSites.class, "allMade").set(null, made);
        mods().clear();
        mods().addAll(previous);
    }

    @SuppressWarnings("unchecked")
    private static List<LegacyModRecord> mods() throws ReflectiveOperationException {
        return (List<LegacyModRecord>) field(LegacyMods.class, "MODS").get(null);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listed(CoremodSites.Site site) throws ReflectiveOperationException {
        return (List<Object>) field(CoremodSites.Site.class, "listed").get(site);
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws NoSuchFieldException {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
