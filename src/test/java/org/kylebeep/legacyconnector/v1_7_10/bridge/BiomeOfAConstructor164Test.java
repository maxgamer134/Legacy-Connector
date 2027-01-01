package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.net.URLClassLoader;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.v1_7_10.Platform1710Access;

/** A 1.6.4 mod that makes its biomes in its constructor (#847): the version of its classes is known before the main class is initialized. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BiomeOfAConstructor164Test {
    private static final class Own extends URLClassLoader {
        Own() {
            super(new URL[] {ModMain164.class.getProtectionDomain().getCodeSource().getLocation()}, ModMain164.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(ModMain164.class.getName())) return super.loadClass(name, resolve);
            Class<?> known = findLoadedClass(name);
            return known != null ? known : findClass(name);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LegacyModRecord mod(String version) {
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test_ctor");
        return new LegacyModRecord(version, "test_ctor", ModMain164.class.getName(), null, null, meta);
    }

    @Test
    void theVersionIsKnownBeforeTheMainClassRuns() throws Exception {
        try (Own loader = new Own()) {
            Class<?> main = Class.forName(ModMain164.class.getName(), false, loader);
            assertFalse(Ids.idEraClass(main));
            Platform1710Access.knowVersion(mod("1.6.4"), loader);
            assertTrue(Ids.idEraClass(main));
            assertEquals("1.6.4", Ids.versionOf(main));
            assertNull(System.getProperty(ModMain164.RAN), "looking the class up must not run the mod");
        }
        try (Own loader = new Own()) {
            Platform1710Access.knowVersion(mod("1.7.10"), loader);
            assertFalse(Ids.idEraClass(Class.forName(ModMain164.class.getName(), false, loader)), "1.7.10 has no such numbers");
        }
    }

    /** Ids 23 to 39 were free in 1.6.4 and are 1.7.10's own biomes: the biome of such a mod moves on, the game's stays. */
    @Test
    void itsBiomeDoesNotReplaceOneOfTheGames() throws Exception {
        var conflict = BiomeGenBase.class.getDeclaredMethod("mcc$resolveIdConflict", int.class, String.class, Class.class);
        conflict.setAccessible(true);
        BiomeGenBase beach = BiomeGenBase.getBiomeGenArray()[26];
        assertNotNull(beach);
        try (Own loader = new Own()) {
            Class<?> main = Class.forName(ModMain164.class.getName(), false, loader);
            assertEquals(26, conflict.invoke(null, 26, "test_ctor", main), "as a 1.7.10 mod: it replaces the game's");
            Platform1710Access.knowVersion(mod("1.6.4"), loader);
            assertTrue((int) conflict.invoke(null, 26, "test_ctor", main) >= 40);
            assertEquals(4, conflict.invoke(null, 4, "test_ctor", main), "a biome 1.6.4 had is replaced as there");
        }
        assertSame(beach, BiomeGenBase.getBiomeGenArray()[26]);
    }
}

/** Stands for a mod's main class, in a class loader of its own like a mod's jar. */
class ModMain164 {
    static final String RAN = "legacyconnector.test.modMain164";

    static {
        System.setProperty(RAN, "true");
    }
}
