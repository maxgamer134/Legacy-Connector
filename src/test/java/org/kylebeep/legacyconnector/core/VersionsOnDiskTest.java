package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** While the coremods run no mod is registered; the list of mods has the versions of the jars then, as the mods' containers have them in the game. */
class VersionsOnDiskTest {
    private static final String PRESENT = "legacyconnector.presentLegacyMods", VERSIONS = "legacyconnector.presentLegacyVersions";

    @TempDir
    static java.nio.file.Path gameDir;

    private String present, versions;

    @BeforeAll
    static void paths() {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void pack() {
        present = System.getProperty(PRESENT);
        versions = System.getProperty(VERSIONS);
        System.setProperty(PRESENT, "1.7.10:DiskVersionA,1.12.2:diskversionb,1.7.10:DiskVersionC,1.7.10:DiskVersionBoth,1.12.2:DiskVersionBoth");
        System.setProperty(VERSIONS, "1.7.10\tDiskVersionA\t1.62, build: 3\n1.12.2\tdiskversionb\t2.4\n1.12.2\tDiskVersionBoth\t12\n1.7.10\tDiskVersionBoth\t7\n");
    }

    @AfterEach
    void restore() {
        put(PRESENT, present);
        put(VERSIONS, versions);
    }

    private static void put(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }

    @Test
    void aMod1710HearsTheVersionOfTheJar() {
        Map<String, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> list = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getIndexedModList();
        assertEquals("1.62, build: 3", list.get("DiskVersionA").getVersion());
        assertEquals("7", list.get("DiskVersionBoth").getVersion(), "the jar of the asker's own release first");
        assertEquals("1.0.0", list.get("DiskVersionC").getVersion(), "a mod whose jar names none");
    }

    @Test
    void aMod1122HearsTheVersionOfTheJar() {
        Map<String, legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer> list =
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList();
        assertEquals("2.4", list.get("diskversionb").getVersion());
        assertEquals("12", list.get("DiskVersionBoth").getVersion());
    }
}
