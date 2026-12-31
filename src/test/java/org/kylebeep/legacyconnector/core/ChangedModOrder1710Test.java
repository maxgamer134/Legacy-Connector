package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;

/** A 1.7.10 mod that changes FML's list of active mods hears the lifecycle events in its new place, as FML went through that list for every event. */
class ChangedModOrder1710Test {
    private final List<LegacyModRecord> kept = new ArrayList<>();
    private final Map<String, LegacyModRecord> keptIds = new HashMap<>();
    private Object keptList, keptListed;

    @SuppressWarnings("unchecked")
    private static <T> T field(Class<?> of, String name, Object on) throws ReflectiveOperationException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(on);
    }

    /** As the mods find it. */
    private static LoadController controller() throws ReflectiveOperationException {
        return field(Loader.class, "modController", Loader.instance());
    }

    private static Field activeModList() throws ReflectiveOperationException {
        Field f = LoadController.class.getDeclaredField("activeModList");
        f.setAccessible(true);
        return f;
    }

    private static LegacyModRecord mod(String version, String id) {
        var meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("version", "1.0");
        meta.addProperty("dependencies", "");
        var record = new LegacyModRecord(version, id, "example.Main", null, null, meta);
        if (version.equals("1.7.10")) record.platformData = new LegacyModContainer1710(record);
        return record;
    }

    private final LegacyModRecord a = mod("1.7.10", "aaa"), b = mod("1.7.10", "bbb"), c = mod("1.7.10", "ccc"), other = mod("1.12.2", "bbc");

    /** The loader reads the game folder when its class starts; a game always has one. */
    @BeforeAll
    static void folder(@TempDir java.nio.file.Path gameDir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void theLoaderStartsWithAControllerThatListsItsMods() throws ReflectiveOperationException {
        assertNotNull(controller());
        assertEquals(Loader.instance().getModList(), Loader.instance().getActiveModList());
        assertTrue(Loader.instance().getActiveModList().containsAll(List.of((ModContainer) a.platformData, (ModContainer) b.platformData, (ModContainer) c.platformData)));
    }

    @BeforeEach
    void mods() throws ReflectiveOperationException {
        List<LegacyModRecord> all = field(LegacyMods.class, "MODS", null);
        Map<String, LegacyModRecord> ids = field(LegacyMods.class, "BY_LEGACY_ID", null);
        kept.addAll(all);
        keptIds.putAll(ids);
        all.clear();
        ids.clear();
        keptList = activeModList().get(controller());
        keptListed = field(LoadController.class, "mcc$listed", controller());
        for (var mod : List.of(a, b, other, c)) LegacyMods.add(mod);
    }

    @AfterEach
    void back() throws ReflectiveOperationException {
        List<LegacyModRecord> all = field(LegacyMods.class, "MODS", null);
        Map<String, LegacyModRecord> ids = field(LegacyMods.class, "BY_LEGACY_ID", null);
        all.clear();
        all.addAll(kept);
        ids.clear();
        ids.putAll(keptIds);
        ModOrderForTests.forget();
        activeModList().set(controller(), keptList);
        Field listed = LoadController.class.getDeclaredField("mcc$listed");
        listed.setAccessible(true);
        listed.set(controller(), keptListed);
    }

    private static List<LegacyModRecord> next() {
        return LoadController.mcc$eventOrder(LegacyMods.ordered());
    }

    @Test
    void theOrderStaysWhileNobodyChangesIt() throws ReflectiveOperationException {
        assertEquals(List.of(a, b, other, c), LegacyMods.ordered());
        assertEquals(List.of(a, b, other, c), next());
        assertSame(controller().getActiveModList(), Loader.instance().getActiveModList(), "one live list");
        assertSame(controller().getActiveModList(), controller().getActiveModList());
        assertEquals(List.of(a, b, other, c), next());
    }

    /** What the mod does: its container goes to the end of a new list, which it puts into the field. */
    @Test
    void aModThatMovesItselfToTheEndIsLast() throws ReflectiveOperationException {
        List<ModContainer> list = controller().getActiveModList();
        List<ModContainer> sorted = new ArrayList<>(list);
        assertTrue(sorted.remove(a.platformData));
        sorted.add((ModContainer) a.platformData);
        activeModList().set(controller(), sorted);
        assertEquals(List.of(b, c, other, a), next(), "the mod of another version keeps its place");
        assertSame(sorted, Loader.instance().getActiveModList());
    }

    @Test
    void changesInTheListItselfCount() throws ReflectiveOperationException {
        List<ModContainer> list = controller().getActiveModList();
        list.remove(c.platformData);
        list.add(0, (ModContainer) c.platformData);
        assertEquals(List.of(c, a, other, b), next());
        list.remove(b.platformData);
        assertEquals(List.of(c, other, a), next(), "one that is not active hears nothing");
    }

    @Test
    void aModThatComesLaterFollowsTheChangedOrder() throws ReflectiveOperationException {
        List<ModContainer> list = controller().getActiveModList();
        list.remove(a.platformData);
        list.add((ModContainer) a.platformData);
        var late = mod("1.7.10", "aab");
        LegacyMods.add(late);
        assertEquals(List.of(a, late, b, other, c), LegacyMods.ordered());
        List<ModContainer> now = controller().getActiveModList();
        assertEquals(now.size() - 1, now.indexOf(late.platformData));
        assertEquals(List.of(b, c, a, other, late), next());
    }
}
