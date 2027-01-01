package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_6_4.net.minecraft.src.ModLoader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.crossversion.VersionBridges;

/**
 * A declared version bridge in the 1.7.10 mod list: while a hosted 1.12.2 release answers for the old one, the list holds the old release's id, name and
 * version (mods compare the version, and take the container of a mod {@code isModLoaded} says is there); without it, or beside the real old release, not.
 */
class BridgedModListTest {
    private static final VersionBridges.Bridge BRIDGE =
            new VersionBridges.Bridge("1.7.10", "OldThing", "Old Thing", "1.7.10-2.3", "1.12.2", "newthing", Map.of(), Map.of());

    @TempDir
    static java.nio.file.Path gameDir;

    private List<LegacyModRecord> mods;
    private Map<String, LegacyModRecord> byId;
    private List<LegacyModRecord> modsBefore;
    private Map<String, LegacyModRecord> byIdBefore;

    @BeforeAll
    static void paths() {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(String name) throws Exception {
        Field f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    @BeforeEach
    void emptyGame() throws Exception {
        mods = field("MODS");
        byId = field("BY_LEGACY_ID");
        modsBefore = new ArrayList<>(mods);
        byIdBefore = new HashMap<>(byId);
        mods.clear();
        byId.clear();
        VersionBridges.declare(BRIDGE);
    }

    @AfterEach
    void restore() {
        VersionBridges.bridges().remove(BRIDGE);
        mods.clear();
        mods.addAll(modsBefore);
        byId.clear();
        byId.putAll(byIdBefore);
        ModOrderForTests.forget();
    }

    private static LegacyModRecord mod(String version, String id) {
        var meta = new JsonObject();
        meta.addProperty("modernId", id.toLowerCase(java.util.Locale.ROOT));
        meta.addProperty("name", id);
        meta.addProperty("version", "5.3.72");
        return new LegacyModRecord(version, id, "example.Main", null, null, meta);
    }

    /** Railcraft 5.0.0 (1.2.5) asks in its constructor whether it is loaded and refuses to start if so; 1.4.7 had the whole list before the first constructor. */
    @Test
    void aModFor125IsNotInTheListDuringItsConstructor() {
        LegacyModRecord old = mod("1.4.7", "mod_Old"), newer = mod("1.4.7", "mod_Newer");
        old.metadata.addProperty("sourceVersion", "1.2.5");
        LegacyMods.add(old);
        LegacyMods.add(newer);
        var before = Loader.instance().getLoaderState();
        Map<String, Boolean> own = new HashMap<>(), other = new HashMap<>();
        try {
            for (var state : List.of(LoaderState.CONSTRUCTING, LoaderState.PREINITIALIZATION)) {
                Loader.mcc$setState(state);
                LegacyLifecycle.phase(List.of(old, newer), "test", m -> {
                    own.put(state + " " + m.legacyId, ModLoader.isModLoaded(m.legacyId));
                    other.put(state + " " + m.legacyId, ModLoader.isModLoaded(m == old ? "mod_Newer" : "mod_Old"));
                });
            }
        } finally {
            Loader.mcc$setState(before);
        }
        assertEquals(Map.of("CONSTRUCTING mod_Old", false, "CONSTRUCTING mod_Newer", true, "PREINITIALIZATION mod_Old", true, "PREINITIALIZATION mod_Newer", true), own);
        assertTrue(!other.containsValue(false) && other.size() == 4, other.toString());
    }

    @Test
    void theHostedReleaseIsListedAsTheOldOne() {
        LegacyMods.add(mod("1.12.2", "newthing"));
        List<ModContainer> found = Loader.instance().getModList().stream().filter(c -> "OldThing".equalsIgnoreCase(c.getModId())).toList();
        assertEquals(1, found.size());
        assertEquals("OldThing", found.getFirst().getModId());
        assertEquals("Old Thing", found.getFirst().getName());
        assertEquals("1.7.10-2.3", found.getFirst().getVersion());
        assertEquals("1.7.10-2.3", Loader.instance().getIndexedModList().get("oldthing").getVersion(), "any case, as isModLoaded");
        assertTrue(Loader.isModLoaded("OldThing"));
        assertTrue(Loader.instance().getModList().stream().noneMatch(c -> "newthing".equals(c.getModId())), "the hosted release stays out under its own id");
    }

    @Test
    void notWithoutTheHostedReleaseOrBesideTheRealOldOne() {
        assertFalse(Loader.instance().getIndexedModList().containsKey("OldThing"));
        LegacyMods.add(mod("1.12.2", "newthing"));
        LegacyMods.add(mod("1.7.10", "OldThing"));
        assertTrue(VersionBridges.active("1.7.10").isEmpty());
        assertTrue(Loader.instance().getModList().stream().noneMatch(c -> "1.7.10-2.3".equals(c.getVersion())));
    }

    /** Mods walk the list and compare the id with equals: a library a modern mod stands for has the id of its release for that Minecraft. */
    @Test
    void aBridgedLibraryHasTheIdOfItsOwnRelease() {
        String property = "legacyconnector.bridgedMods", before = System.getProperty(property);
        System.setProperty(property, "Baubles");
        try {
            List<String> old = Loader.instance().getModList().stream().map(ModContainer::getModId).filter("baubles"::equalsIgnoreCase).toList();
            assertEquals(List.of("Baubles"), old);
            var list = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getModList().stream().filter(c -> "baubles".equalsIgnoreCase(c.getModId())).toList();
            assertEquals(List.of("baubles"), list.stream().map(c -> c.getModId()).toList());
            assertEquals("Baubles", list.getFirst().getName());
            var index = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList();
            assertTrue(index.containsKey("baubles") && index.containsKey("Baubles"), "any case, as isModLoaded");
        } finally {
            if (before == null) System.clearProperty(property);
            else System.setProperty(property, before);
        }
    }
}
