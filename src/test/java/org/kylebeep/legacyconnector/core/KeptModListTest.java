package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The mod lists of the 1.7.10 and the 1.12.2 loader are made once when the mods are loaded and kept until something they are made of changes. A mod gets a
 * list of its own, but for the active mods of 1.7.10: those are the load controller's live list, as in FML, and what a mod changes in it stays.
 */
class KeptModListTest {
    private static final String PRESENT = "legacyconnector.presentLegacyMods";

    @TempDir
    static java.nio.file.Path gameDir;

    private String presentBefore;
    private legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState before1710;
    private Object activeBefore, listedBefore;
    private legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState before1122;

    @BeforeAll
    static void paths() {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void loaded() throws ReflectiveOperationException {
        presentBefore = System.getProperty(PRESENT);
        activeBefore = controllers("activeModList").get(controller());
        listedBefore = controllers("mcc$listed").get(controller());
        controllers("activeModList").set(controller(), null); // the tests clear the list they get: one made for them, not the one put back afterwards
        before1710 = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getLoaderState();
        before1122 = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getLoaderState();
        state(true);
    }

    @AfterEach
    void restore() throws ReflectiveOperationException {
        // the loader is one for all tests of this JVM
        controllers("activeModList").set(controller(), activeBefore);
        controllers("mcc$listed").set(controller(), listedBefore);
        if (presentBefore == null) System.clearProperty(PRESENT);
        else System.setProperty(PRESENT, presentBefore);
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(before1710);
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.mcc$setState(before1122);
    }

    private static legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController controller() throws ReflectiveOperationException {
        var f = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.class.getDeclaredField("modController");
        f.setAccessible(true);
        return (legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController) f.get(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance());
    }

    private static java.lang.reflect.Field controllers(String name) throws ReflectiveOperationException {
        var f = legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void state(boolean available) {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(available ? legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE
                : legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.INITIALIZATION);
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.mcc$setState(available ? legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState.AVAILABLE
                : legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState.INITIALIZATION);
    }

    private static final Class<?>[] LOADERS = {legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.class, legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.class};

    private static Map<?, ?> kept(Class<?> loader) throws Exception {
        Method m = loader.getDeclaredMethod("mcc$mods");
        m.setAccessible(true);
        return (Map<?, ?>) m.invoke(null);
    }

    private static Map<?, ?> indexed(Class<?> loader) throws Exception {
        return (Map<?, ?>) loader.getMethod("getIndexedModList").invoke(loader.getMethod("instance").invoke(null));
    }

    @Test
    void keptWhileNothingChanges() throws Exception {
        for (Class<?> loader : LOADERS) {
            assertSame(kept(loader), kept(loader), loader.getName());
            state(false);
            assertNotSame(kept(loader), kept(loader), "made anew while the mods load");
            state(true);
        }
    }

    @Test
    void aChangeOfTheLoadersListShows() throws Exception {
        for (Class<?> loader : LOADERS) {
            System.setProperty(PRESENT, "");
            assertFalse(indexed(loader).keySet().contains("LaterThing"));
            System.setProperty(PRESENT, "LaterThing");
            assertTrue(indexed(loader).keySet().contains("LaterThing"), loader.getName());
        }
    }

    @Test
    void whatAModDoesToItsListStaysWithIt() throws Exception {
        for (Class<?> loader : LOADERS) {
            Map<?, ?> own = indexed(loader);
            int size = own.size();
            assertTrue(size > 0);
            own.clear();
            assertEquals(size, indexed(loader).size(), loader.getName());
        }
        var active = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getActiveModList();
        int size = active.size();
        assertTrue(size > 0);
        active.clear();
        assertEquals(size, legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getActiveModList().size());
    }

    /** FML 1.7.10's Loader.getActiveModList hands out the load controller's own list. */
    @Test
    void whatAModDoesToTheActiveModsOf1710Stays() {
        var loader = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance();
        var active = loader.getActiveModList();
        int size = active.size();
        assertTrue(size > 0);
        var out = active.remove(0);
        assertSame(active, loader.getActiveModList());
        assertEquals(size - 1, loader.getActiveModList().size());
        assertFalse(loader.getActiveModList().contains(out));
        assertTrue(loader.getModList().contains(out), "the loader still knows the mod");
        active.clear();
        assertTrue(loader.getActiveModList().isEmpty());
        assertFalse(loader.getModList().isEmpty());
    }
}
