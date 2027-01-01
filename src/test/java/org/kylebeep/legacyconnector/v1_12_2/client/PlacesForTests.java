package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** Gives coremod places hooks of a test, as if the loader had listed them, and takes them back. */
final class PlacesForTests implements AutoCloseable {
    private final Class<?> hooks;
    private final Map<CoremodSites.Site, Object[]> before = new LinkedHashMap<>();
    private final List<LegacyModRecord> mods, previous;

    @SuppressWarnings("unchecked")
    PlacesForTests(Class<?> hooks) throws Exception {
        this.hooks = hooks;
        Field all = LegacyMods.class.getDeclaredField("MODS");
        all.setAccessible(true);
        mods = (List<LegacyModRecord>) all.get(null);
        previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        LegacyModRecord rec = new LegacyModRecord("1.12.2", "test", hooks.getName(), null, null, meta);
        rec.mainClass = hooks;
        mods.clear();
        mods.add(rec);
    }

    private static Field field(String name) throws Exception {
        Field f = CoremodSites.Site.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** The place gets the hook of this name; {@code result} is what the place's hooks return. */
    @SuppressWarnings("unchecked")
    PlacesForTests hook(CoremodSites.Site site, String name) throws Exception {
        Method hook = null;
        for (Method m : hooks.getDeclaredMethods()) if (m.getName().equals(name)) hook = m;
        assertNotNull(hook, name);
        Class<?> listedType = Class.forName(CoremodSites.class.getName() + "$Listed");
        var made = listedType.getDeclaredConstructor(String.class, String.class, String.class, String.class, String.class, String.class);
        made.setAccessible(true);
        Object listed = made.newInstance("test#head", hooks.getName().replace('.', '/'), name, org.objectweb.asm.Type.getMethodDescriptor(hook), "", "");
        Method bind = CoremodSites.class.getDeclaredMethod("bind", listedType, Class[].class, boolean.class, Class.class, String.class);
        bind.setAccessible(true);
        Object bound = bind.invoke(null, listed, field("offered").get(site), field("plain").getBoolean(site), field("result").get(site), null);
        assertNotNull(bound, "the place offers what the hook takes and keeps its answer: " + name);
        before.put(site, new Object[] {field("hooks").get(site), field("any").get(site)});
        ((List<Object>) field("listed").get(site)).add(listed);
        field("any").set(site, true);
        Object all = Array.newInstance(bound.getClass(), 1);
        Array.set(all, 0, bound);
        field("hooks").set(site, all);
        return this;
    }

    @Override
    public void close() throws Exception {
        for (var e : before.entrySet()) {
            List<?> listed = (List<?>) field("listed").get(e.getKey());
            listed.remove(listed.size() - 1);
            field("hooks").set(e.getKey(), e.getValue()[0]);
            field("any").set(e.getKey(), e.getValue()[1]);
        }
        mods.clear();
        mods.addAll(previous);
    }
}
