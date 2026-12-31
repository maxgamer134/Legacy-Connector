package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A 1.12.2 add-on that looks its parent mod up in the active mod list (Botania Tweaks: {@code getActiveModList()}, the container whose
 * {@code getModId()} is {@code "botania"}) while the pack runs the parent's 1.7.10 release: the list holds it under the 1.12-style lower-case
 * id when its API links for 1.12.2's mods, not only {@code isModLoaded}.
 */
class OtherVersionModListTest {
    @TempDir
    static java.nio.file.Path gameDir;

    @BeforeAll
    static void paths() {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static LegacyModRecord mod(String version, String id) {
        var meta = new JsonObject();
        meta.addProperty("modernId", id.toLowerCase(java.util.Locale.ROOT));
        meta.addProperty("name", id);
        meta.addProperty("version", "r1.8-249");
        return new LegacyModRecord(version, id, "example.Main", null, null, meta);
    }

    private static Field field(String name) throws Exception {
        Field f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Test
    @SuppressWarnings("unchecked")
    void aLinkableModOfAnotherVersionIsInTheActiveModList() throws Exception {
        var all = (List<LegacyModRecord>) field("MODS").get(null);
        var byId = (Map<String, LegacyModRecord>) field("BY_LEGACY_ID").get(null);
        var previous = new ArrayList<>(all);
        var ids = new HashMap<>(byId);
        String key = "legacyconnector.crossVersionMods";
        String flag = System.getProperty(key);
        try {
            all.clear();
            byId.clear();
            LegacyMods.add(mod("1.7.10", "Botania"));
            System.setProperty(key, "1.12.2:botania");
            List<ModContainer> found = new ArrayList<>();
            for (ModContainer c : Loader.instance().getActiveModList()) if ("botania".equals(c.getModId())) found.add(c);
            assertEquals(1, found.size(), "listed once, under the lower-case id");
            assertEquals("r1.8-249", found.getFirst().getVersion());
            System.setProperty(key, "");
            assertTrue(Loader.instance().getActiveModList().stream().noneMatch(c -> "botania".equals(c.getModId())),
                    "a mod whose API does not link for 1.12.2 stays out");
        } finally {
            if (flag == null) System.clearProperty(key);
            else System.setProperty(key, flag);
            all.clear();
            all.addAll(previous);
            byId.clear();
            byId.putAll(ids);
            ModOrderForTests.forget();
        }
    }
}
