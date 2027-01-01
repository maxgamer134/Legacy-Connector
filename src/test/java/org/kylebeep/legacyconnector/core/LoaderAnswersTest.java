package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;

/** What FML's loader told mods about themselves: the words for a mod's state, the order of the list, a mod's description. */
class LoaderAnswersTest {
    @BeforeAll
    static void paths(@TempDir Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static final String WORDS = "[Unloaded, Loaded, Constructed, Pre-initialized, Initialized, Post-initialized, Available, Disabled, Errored]";

    @Test
    void theStateOfAModReadsAsWords() {
        var now = legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState.ModState.values();
        var old = legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.ModState.values();
        assertEquals(WORDS, Arrays.toString(now));
        assertEquals(WORDS, Arrays.toString(old));
        StringBuilder letters = new StringBuilder();
        for (var s : now) letters.append(s.getMarker());
        for (var s : old) letters.append(s.getMarker());
        assertEquals("ULCHIJADEULCHIJADE", letters.toString());
    }

    private static LegacyModRecord mod(String version, String id) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("name", "The " + id);
        meta.addProperty("version", "1.0");
        return new LegacyModRecord(version, id, "example.Main", null, null, meta);
    }

    private static Object field(String name) throws Exception {
        Field f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void forgesOwnContainersComeBeforeTheMods() throws Exception {
        var all = (List<LegacyModRecord>) field("MODS");
        var byId = (Map<String, LegacyModRecord>) field("BY_LEGACY_ID");
        var previous = new ArrayList<>(all);
        var ids = new HashMap<>(byId);
        try {
            all.clear();
            byId.clear();
            LegacyModRecord now = mod("1.12.2", "loaderanswersnew"), old = mod("1.7.10", "loaderanswersold");
            now.platformData = new LegacyModContainer1122(now);
            old.platformData = new LegacyModContainer1710(old);
            LegacyMods.add(now);
            LegacyMods.add(old);
            List<String> listed = new ArrayList<>(legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList().keySet());
            assertEquals(List.of("minecraft", "mcp", "FML", "forge"), listed.subList(0, 4));
            assertTrue(listed.indexOf("loaderanswersnew") > 3, listed.toString());
            listed = new ArrayList<>(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getIndexedModList().keySet());
            assertEquals(List.of("mcp", "FML", "Forge"), listed.subList(0, 3));
            assertTrue(listed.indexOf("loaderanswersold") > listed.indexOf("Forge"), listed.toString());
        } finally {
            all.clear();
            all.addAll(previous);
            byId.clear();
            byId.putAll(ids);
            ModOrderForTests.forget();
        }
    }

    @Test
    void aModIsDescribedToOtherModSystems(@TempDir Path dir) throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        Path jar = org.kylebeep.legacyconnector.SignedJars.unsigned(dir, "described.jar");
        var none = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer("x");
        assertSame(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer.EMPTY_PROPERTIES, none.getCustomModProperties());
        assertEquals(null, none.getSharedModDescriptor());
        var now = new LegacyModContainer1122(org.kylebeep.legacyconnector.HostedRecords.of("1.12.2", "described", jar, jar));
        var old = new LegacyModContainer1710(org.kylebeep.legacyconnector.HostedRecords.of("1.7.10", "described", jar, jar));
        for (Map<String, String> told : List.of(now.getSharedModDescriptor(), old.getSharedModDescriptor())) {
            assertEquals(java.util.Set.of("modsystem", "id", "version", "name", "url", "authors", "description"), told.keySet());
            assertEquals("FML", told.get("modsystem"));
            assertEquals("described", told.get("id"));
            assertEquals("described", told.get("name"));
            assertEquals("1", told.get("version"));
        }
    }
}
