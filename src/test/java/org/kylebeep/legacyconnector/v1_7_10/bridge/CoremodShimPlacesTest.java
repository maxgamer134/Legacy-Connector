package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** Code a coremod added to a method runs in the shim's method unless a place of the modern game calls the same hook. */
class CoremodShimPlacesTest {
    public static class Hooks {
        public static void told(int id) {}

        public static void elsewhere(String text) {}
    }

    private static final String OWNER = Hooks.class.getName().replace('.', '/');

    private static String spec(String site, String name, String desc) {
        return Base64.getEncoder().encodeToString(String.join("\t", site, OWNER, name, desc).getBytes(StandardCharsets.UTF_8));
    }

    /** Whether a method is hooked at all decides if the modern game's event has to go through it. */
    @Test
    void aHookedMethodIsFoundInTheList() {
        var keys = java.util.Set.of("test/Gen.grow(I)Z#head", CoremodSites.SWAPPED + "test/Gen.other()V#tail");
        assertTrue(CoremodSites.lists(keys, "test/Gen.grow(I)"));
        assertTrue(CoremodSites.lists(keys, "test/Gen.other("));
        assertFalse(CoremodSites.lists(keys, "test/Gen.grow(II)"));
        assertFalse(CoremodSites.lists(keys, "test/Gen.gro("));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aHookRunsAtOnePlace() throws Exception {
        String key = "test/Type.func_1_a()V#head", beside = "test/Type.func_2_b()V#head";
        assertFalse(CoremodShimPlaces.open(spec("test/Type.func_9_z()V#head", "told", "(I)V")), "no mod is constructed yet");
        var site = CoremodSites.site("test", new Class<?>[] {int.class}, key);
        var also = CoremodSites.site("test, beside", new Class<?>[] {int.class}, beside).besideShim();
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        var sitesField = CoremodSites.class.getDeclaredField("SITES");
        var ready = CoremodSites.class.getDeclaredField("ready");
        var made = CoremodSites.class.getDeclaredField("allMade");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        for (var f : List.of(modsField, sitesField, ready, made, list)) f.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        Object readyBefore = ready.get(null), madeBefore = made.get(null);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.12.2", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        try {
            mods.clear();
            mods.add(rec);
            ready.set(null, true);
            made.set(null, true);
            ((List<Object>) list.get(site)).add(new CoremodSites.Listed(key, OWNER, "told", "(I)V", ""));
            ((List<Object>) list.get(site)).add(new CoremodSites.Listed(key, OWNER, "elsewhere", "(Ljava/lang/String;)V", ""));
            ((List<Object>) list.get(also)).add(new CoremodSites.Listed(beside, OWNER, "told", "(I)V", ""));
            assertFalse(CoremodShimPlaces.open(spec(key, "told", "(I)V")), "the place calls it");
            assertFalse(CoremodShimPlaces.has(key, OWNER, "told", "(I)V"));
            assertTrue(CoremodShimPlaces.open(spec(key, "elsewhere", "(Ljava/lang/String;)V")), "the place has no text to give");
            assertTrue(CoremodShimPlaces.has(key, OWNER, "elsewhere", "(Ljava/lang/String;)V"));
            assertTrue(CoremodShimPlaces.open(spec("test/Type.func_1_a()V#tail", "told", "(I)V")), "another place of the method");
            assertTrue(CoremodShimPlaces.open(spec(beside, "told", "(I)V")), "the modern game does not reach the shim's method there");
            assertTrue(CoremodShimPlaces.open(""), "code without a listed hook");
            assertTrue(CoremodShimPlaces.open(spec("test/Type.func_9_z()V#head", "told", "(I)V")), "what was not known at first is asked again");
        } finally {
            ((java.util.Collection<Object>) sitesField.get(null)).removeAll(List.of(site, also));
            ready.set(null, readyBefore);
            made.set(null, madeBefore);
            mods.clear();
            mods.addAll(previous);
        }
        assertEquals(previous, mods);
    }
}
